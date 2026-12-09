/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.apache.fluss.kubernetes.operator.api;

import org.apache.fluss.kubernetes.operator.api.spec.FlussClusterSpec;
import org.apache.fluss.kubernetes.operator.api.spec.ImagePullPolicy;
import org.apache.fluss.kubernetes.operator.api.spec.PersistenceSpec;
import org.apache.fluss.kubernetes.operator.api.spec.ServiceType;

import io.fabric8.kubeapitest.junit.EnableKubeAPIServer;
import io.fabric8.kubernetes.api.model.GenericKubernetesResource;
import io.fabric8.kubernetes.api.model.GenericKubernetesResourceList;
import io.fabric8.kubernetes.api.model.apiextensions.v1.CustomResourceDefinition;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientException;
import io.fabric8.kubernetes.client.dsl.MixedOperation;
import io.fabric8.kubernetes.client.dsl.Resource;
import io.fabric8.kubernetes.client.dsl.base.PatchContext;
import io.fabric8.kubernetes.client.dsl.base.PatchType;
import io.fabric8.kubernetes.client.dsl.base.ResourceDefinitionContext;
import io.fabric8.kubernetes.client.utils.KubernetesSerialization;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests the CRD's defaults and validation rules against a real API server.
 *
 * <p>The API server runs Kubernetes 1.29, the minimum version FIP-41 proposes, so the CEL functions
 * the rules use, such as {@code isQuantity()}, are known to exist there.
 *
 * <p>Each test starts from {@code flusscluster-minimal.yaml} and changes its spec with a YAML merge
 * patch, so a test shows only the fields it's about.
 */
@EnableKubeAPIServer(kubeAPIVersion = "1.29.0")
class FlussClusterValidationTest {

    private static final String NAMESPACE = "default";

    private static final String MINIMAL_EXAMPLE = "flusscluster-minimal.yaml";

    private static final String ZOOKEEPER_REQUIRED =
            "configurationOverrides must set zookeeper.address";

    private static final String REMOTE_DATA_REQUIRED =
            "configurationOverrides must set remote.data.dir or remote.data.dirs";

    private static final String REQUESTS_OVER_LIMITS =
            "resources.requests can't exceed resources.limits";

    private static final String CLAIM_SETTINGS_REQUIRED =
            "persistence.storageClassName and persistence.size are required when persistence is"
                    + " enabled";

    private static final String SIZE_NOT_POSITIVE =
            "persistence.size must be a positive Kubernetes quantity";

    private static final String TIMEOUT_TOO_SHORT = "must be a duration of at least 1s";

    private static final String STORAGE_CLASS_FIXED =
            "persistence.storageClassName can't change after creation";

    private static final KubernetesSerialization SERIALIZATION = new KubernetesSerialization();

    private static final YAMLMapper YAML = new YAMLMapper();

    /** Injected by kube-api-test. */
    static KubernetesClient client;

    @BeforeAll
    static void installCrd() {
        CustomResourceDefinition crd = CrdTest.generatedCrd();
        // A CRD that the API server rejects fails here, for example a rule on an object with
        // default: {} that reads a child field without has().
        client.resource(crd).serverSideApply();
        client.apiextensions()
                .v1()
                .customResourceDefinitions()
                .withName(crd.getMetadata().getName())
                .waitUntilCondition(FlussClusterValidationTest::isEstablished, 1, TimeUnit.MINUTES);
    }

    @AfterEach
    void deleteClusters() {
        client.resources(FlussCluster.class).inNamespace(NAMESPACE).delete();
    }

    @Test
    void fillsInDefaults() {
        // The minimal example sets only the image, the required configuration, and the claim
        // settings, so the API server fills in everything else, including parent objects such as
        // coordinator: {}.
        FlussClusterSpec spec = create("defaults").getSpec();

        assertThat(spec.getCoordinator().getReplicas()).isEqualTo(1);
        assertThat(spec.getCoordinator().getPodDisruptionBudget().getEnabled()).isFalse();
        assertThat(spec.getTabletServer().getReplicas()).isEqualTo(3);
        assertThat(spec.getTabletServer().getStorage().getDataDir()).isEqualTo("/var/fluss/data");
        assertThat(spec.getTabletServer().getStorage().getPersistence().getEnabled()).isTrue();
        assertThat(spec.getTabletServer().getPodDisruptionBudget().getEnabled()).isTrue();
        assertThat(spec.getTabletServer().getPodDisruptionBudget().getMaxUnavailable()).isZero();
        assertThat(spec.getListeners().getInternal().getName()).isEqualTo("FLUSS");
        assertThat(spec.getListeners().getInternal().getPort()).isEqualTo(9123);
        assertThat(spec.getListeners().getClient().getName()).isEqualTo("CLIENT");
        assertThat(spec.getListeners().getClient().getPort()).isEqualTo(9124);
        assertThat(spec.getListeners().getClient().getServiceType())
                .isEqualTo(ServiceType.ClusterIP);
        assertThat(spec.getRollingUpgrade().getControlledShutdownTimeout()).isEqualTo("5m");
    }

    @Test
    void enablesACoordinatorBudgetThatOnlySetsMaxUnavailable() {
        // The coordinator's budget defaults to {enabled: false} as a whole. Once a user writes the
        // object, the field defaults apply, so setting only maxUnavailable turns the budget on.
        FlussCluster cluster =
                create(
                        "coordinator-pdb",
                        """
                        coordinator:
                          podDisruptionBudget: {maxUnavailable: 1}
                        """);

        assertThat(cluster.getSpec().getCoordinator().getPodDisruptionBudget().getEnabled())
                .isTrue();
    }

    /**
     * Sends each example YAML to the API server as is and reads it back. The API server silently
     * drops fields its schema doesn't define, so a field that is missing afterwards means the
     * example and the CRD disagree. The status goes through the status subresource, because the API
     * server ignores it on create.
     */
    @ParameterizedTest
    @ValueSource(strings = {MINIMAL_EXAMPLE, "flusscluster-full.yaml"})
    void storesTheExamplesWithoutDroppingFields(String file) {
        String yaml = FlussClusterSerializationTest.read(file);
        JsonNode original = YAML.readTree(yaml);
        GenericKubernetesResource resource =
                SERIALIZATION.unmarshal(yaml, GenericKubernetesResource.class);
        resource.getMetadata().setNamespace(NAMESPACE);

        GenericKubernetesResource stored = genericClusters().resource(resource).create();
        if (original.has("status")) {
            stored.setAdditionalProperty(
                    "status", resource.getAdditionalProperties().get("status"));
            stored = genericClusters().resource(stored).updateStatus();
        }

        JsonNode storedTree = YAML.readTree(SERIALIZATION.asYaml(stored));
        // The stored object has the defaults filled in, so it may have more fields, never fewer.
        assertContains(original.get("spec"), storedTree.get("spec"), "spec");
        if (original.has("status")) {
            assertContains(original.get("status"), storedTree.get("status"), "status");
        }
    }

    @Test
    void persistenceOffNeedsNoClaimSettings() {
        FlussCluster cluster =
                create(
                        "no-persistence",
                        persistencePatch("enabled: false, storageClassName: null, size: null"));

        assertThat(persistence(cluster).getEnabled()).isFalse();
    }

    /** A spec patch that the API server must reject with {@code message}. */
    record InvalidSpec(String name, String patch, String message) {
        @Override
        public String toString() {
            return name;
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidSpecs")
    void rejectsInvalidSpec(InvalidSpec invalid) {
        assertThatThrownBy(() -> create("invalid", invalid.patch()))
                .isInstanceOf(KubernetesClientException.class)
                .hasMessageContaining(invalid.message());
    }

    static Stream<InvalidSpec> invalidSpecs() {
        Stream<InvalidSpec> operatorKeys =
                Stream.of(
                                "bind.listeners",
                                "advertised.listeners",
                                "internal.listener.name",
                                "coordinator.host",
                                "coordinator.port",
                                "tablet-server.host",
                                "tablet-server.port",
                                "data.dir",
                                "data.dirs",
                                "tablet-server.id")
                        .map(
                                key ->
                                        new InvalidSpec(
                                                key,
                                                "configurationOverrides: {%s: x}".formatted(key),
                                                "keys that the operator sets, such as " + key));
        Stream<InvalidSpec> others =
                Stream.of(
                        new InvalidSpec(
                                "no zookeeper.address",
                                "configurationOverrides: {zookeeper.address: null}",
                                ZOOKEEPER_REQUIRED),
                        new InvalidSpec(
                                "blank zookeeper.address",
                                "configurationOverrides: {zookeeper.address: \" \"}",
                                ZOOKEEPER_REQUIRED),
                        new InvalidSpec(
                                "no remote data directory",
                                "configurationOverrides: {remote.data.dir: null}",
                                REMOTE_DATA_REQUIRED),
                        new InvalidSpec(
                                "blank remote.data.dir",
                                "configurationOverrides: {remote.data.dir: \"\"}",
                                REMOTE_DATA_REQUIRED),
                        new InvalidSpec(
                                "blank remote.data.dirs",
                                "configurationOverrides: {remote.data.dir: null, remote.data.dirs: \" \"}",
                                REMOTE_DATA_REQUIRED),
                        new InvalidSpec(
                                "same listener names",
                                """
                                listeners:
                                  client: {name: FLUSS}
                                """,
                                "listeners.internal.name and listeners.client.name must differ"),
                        new InvalidSpec(
                                "listener name with separators",
                                """
                                listeners:
                                  client: {name: "A:B,C"}
                                """,
                                "should match '^[A-Za-z][A-Za-z0-9_]*$'"),
                        new InvalidSpec(
                                "same listener ports",
                                """
                                listeners:
                                  client: {port: 9123}
                                """,
                                "listeners.internal.port and listeners.client.port must differ"),
                        new InvalidSpec(
                                "coordinator cpu requests over limits",
                                """
                                coordinator:
                                  resources: {requests: {cpu: "2"}, limits: {cpu: "1"}}
                                """,
                                REQUESTS_OVER_LIMITS),
                        new InvalidSpec(
                                "tablet server memory requests over limits",
                                """
                                tabletServer:
                                  resources: {requests: {memory: 8Gi}, limits: {memory: 4Gi}}
                                """,
                                REQUESTS_OVER_LIMITS),
                        new InvalidSpec(
                                "ephemeral-storage requests over limits",
                                """
                                tabletServer:
                                  resources:
                                    requests: {ephemeral-storage: 2Gi}
                                    limits: {ephemeral-storage: 1Gi}
                                """,
                                REQUESTS_OVER_LIMITS),
                        new InvalidSpec(
                                "relative data directory",
                                """
                                tabletServer:
                                  storage: {dataDir: data}
                                """,
                                "should match '^/.+'"),
                        new InvalidSpec(
                                "root data directory",
                                """
                                tabletServer:
                                  storage: {dataDir: /}
                                """,
                                "should match '^/.+'"),
                        new InvalidSpec(
                                "persistence without size",
                                persistencePatch("size: null"),
                                CLAIM_SETTINGS_REQUIRED),
                        new InvalidSpec(
                                "persistence without storage class",
                                persistencePatch("storageClassName: null"),
                                CLAIM_SETTINGS_REQUIRED),
                        new InvalidSpec(
                                "size not a quantity",
                                persistencePatch("size: banana"),
                                SIZE_NOT_POSITIVE),
                        new InvalidSpec(
                                "zero size", persistencePatch("size: \"0\""), SIZE_NOT_POSITIVE),
                        new InvalidSpec(
                                "negative size", persistencePatch("size: -1Gi"), SIZE_NOT_POSITIVE),
                        new InvalidSpec(
                                "timeout not a duration",
                                "rollingUpgrade: {controlledShutdownTimeout: 5 minutes}",
                                TIMEOUT_TOO_SHORT),
                        new InvalidSpec(
                                "zero timeout",
                                "rollingUpgrade: {controlledShutdownTimeout: 0s}",
                                TIMEOUT_TOO_SHORT),
                        new InvalidSpec(
                                "sub-second timeout",
                                "rollingUpgrade: {controlledShutdownTimeout: 500ms}",
                                TIMEOUT_TOO_SHORT));
        return Stream.concat(operatorKeys, others);
    }

    @Test
    void acceptsRemoteDataDirsInsteadOfRemoteDataDir() {
        // The minimal example sets remote.data.dir, so every other test covers that branch.
        create(
                "remote-data-dirs",
                """
                configurationOverrides:
                  remote.data.dir: null
                  remote.data.dirs: s3://fluss/a,s3://fluss/b
                """);
    }

    @Test
    void acceptsResourcesWithoutAPairToCompare() {
        // The rule compares a resource only when both requests and limits set it.
        create(
                "requests-only",
                """
                coordinator:
                  resources: {requests: {cpu: "2"}}
                """);
        create(
                "limits-only",
                """
                coordinator:
                  resources: {limits: {cpu: "1"}}
                """);
        // A large cpu request with only a memory limit has nothing to compare against.
        create(
                "different-resources",
                """
                coordinator:
                  resources: {requests: {cpu: "64"}, limits: {memory: 1Gi}}
                """);
    }

    @Test
    void comparesIntegerAndStringQuantities() {
        // Quantities are int-or-string. The rule must handle both, such as cpu: 4 against "2".
        assertThatThrownBy(
                        () ->
                                create(
                                        "int-over",
                                        """
                                        coordinator:
                                          resources: {requests: {cpu: 4}, limits: {cpu: "2"}}
                                        """))
                .hasMessageContaining(REQUESTS_OVER_LIMITS);

        create(
                "int-within",
                """
                coordinator:
                  resources:
                    requests: {cpu: 500m, memory: 1073741824}
                    limits: {cpu: 1, memory: 2Gi}
                """);
    }

    @Test
    void sizeCantChange() {
        String message = "persistence.size can't change after creation";
        create("size");

        assertThatThrownBy(() -> update("size", persistencePatch("size: 1Ti")))
                .hasMessageContaining(message);
        assertThatThrownBy(() -> update("size", persistencePatch("size: null")))
                .hasMessageContaining(message);
    }

    @Test
    void storageClassNameCantChange() {
        create("unset-class", persistencePatch("enabled: false, storageClassName: null"));
        assertThatThrownBy(
                        () -> update("unset-class", persistencePatch("storageClassName: fast-ssd")))
                .hasMessageContaining(STORAGE_CLASS_FIXED);

        create("set-class");
        assertThatThrownBy(
                        () -> update("set-class", persistencePatch("storageClassName: slow-hdd")))
                .hasMessageContaining(STORAGE_CLASS_FIXED);
        assertThatThrownBy(() -> update("set-class", persistencePatch("storageClassName: null")))
                .hasMessageContaining(STORAGE_CLASS_FIXED);
    }

    @Test
    void acceptsAnEmptyStorageClassName() {
        // In Kubernetes, "" turns off dynamic provisioning, so claims bind only to pre-provisioned
        // volumes without a class. It's an explicit choice, unlike leaving the field out.
        FlussCluster cluster = create("empty-class", persistencePatch("storageClassName: \"\""));
        assertThat(persistence(cluster).getStorageClassName()).isEmpty();

        assertThatThrownBy(
                        () -> update("empty-class", persistencePatch("storageClassName: standard")))
                .hasMessageContaining(STORAGE_CLASS_FIXED);
    }

    @Test
    void persistenceCantBeSwitched() {
        create("switch");

        assertThatThrownBy(() -> update("switch", persistencePatch("enabled: false")))
                .hasMessageContaining("persistence.enabled can't change after creation");
    }

    @Test
    void acceptsUpdatesThatChangeNothingImmutable() {
        create("update");

        FlussClusterSpec updated =
                update(
                                "update",
                                """
                                imagePullPolicy: Always
                                coordinator: {replicas: 3}
                                tabletServer: {replicas: 5}
                                """)
                        .getSpec();

        assertThat(updated.getImagePullPolicy()).isEqualTo(ImagePullPolicy.Always);
        assertThat(updated.getCoordinator().getReplicas()).isEqualTo(3);
        assertThat(updated.getTabletServer().getReplicas()).isEqualTo(5);
    }

    private static FlussCluster create(String name) {
        return create(name, "{}");
    }

    /**
     * Creates the minimal example as {@code name}, with {@code specPatch} merged into its spec. The
     * patch is YAML with JSON merge patch semantics (RFC 7386): objects merge, and null removes a
     * field. The cluster is sent as a generic resource, so values reach the API server as written,
     * such as cpu: 4 as an integer.
     */
    private static FlussCluster create(String name, String specPatch) {
        ObjectNode cluster =
                (ObjectNode) YAML.readTree(FlussClusterSerializationTest.read(MINIMAL_EXAMPLE));
        ((ObjectNode) cluster.get("metadata")).put("name", name).put("namespace", NAMESPACE);
        merge((ObjectNode) cluster.get("spec"), YAML.readTree(specPatch));

        GenericKubernetesResource created =
                genericClusters()
                        .resource(
                                SERIALIZATION.unmarshal(
                                        cluster.toString(), GenericKubernetesResource.class))
                        .create();
        return SERIALIZATION.convertValue(created, FlussCluster.class);
    }

    /** Applies {@code specPatch} to the stored cluster as a JSON merge patch. */
    private static FlussCluster update(String name, String specPatch) {
        ObjectNode patch = YAML.createObjectNode();
        patch.set("spec", YAML.readTree(specPatch));
        return client.resources(FlussCluster.class)
                .inNamespace(NAMESPACE)
                .withName(name)
                .patch(PatchContext.of(PatchType.JSON_MERGE), patch.toString());
    }

    /** Merges {@code patch} into {@code target} the way a JSON merge patch does. */
    private static void merge(ObjectNode target, JsonNode patch) {
        for (Map.Entry<String, JsonNode> field : patch.properties()) {
            String key = field.getKey();
            JsonNode value = field.getValue();
            if (value.isNull()) {
                target.remove(key);
            } else if (value.isObject() && target.get(key) instanceof ObjectNode existing) {
                merge(existing, value);
            } else {
                target.set(key, value);
            }
        }
    }

    /** A spec patch that sets {@code fields}, in YAML flow style, of the TabletServer claims. */
    private static String persistencePatch(String fields) {
        return """
                tabletServer:
                  storage:
                    persistence: {%s}
                """
                .formatted(fields);
    }

    private static PersistenceSpec persistence(FlussCluster cluster) {
        return cluster.getSpec().getTabletServer().getStorage().getPersistence();
    }

    private static MixedOperation<
                    GenericKubernetesResource,
                    GenericKubernetesResourceList,
                    Resource<GenericKubernetesResource>>
            genericClusters() {
        return client.genericKubernetesResources(
                ResourceDefinitionContext.fromResourceType(FlussCluster.class));
    }

    private static void assertContains(JsonNode expected, JsonNode actual, String path) {
        assertThat(actual).as("%s is missing", path).isNotNull();
        if (expected.isObject()) {
            for (Map.Entry<String, JsonNode> field : expected.properties()) {
                assertContains(
                        field.getValue(), actual.get(field.getKey()), path + "." + field.getKey());
            }
        } else if (expected.isArray()) {
            assertThat(actual.size()).as("%s size", path).isEqualTo(expected.size());
            for (int i = 0; i < expected.size(); i++) {
                assertContains(expected.get(i), actual.get(i), path + "[" + i + "]");
            }
        } else {
            assertThat(actual.asString()).as(path).isEqualTo(expected.asString());
        }
    }

    private static boolean isEstablished(CustomResourceDefinition crd) {
        return crd != null
                && crd.getStatus() != null
                && crd.getStatus().getConditions().stream()
                        .anyMatch(
                                c ->
                                        "Established".equals(c.getType())
                                                && "True".equals(c.getStatus()));
    }
}
