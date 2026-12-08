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

import org.apache.fluss.kubernetes.operator.api.spec.ClientListenerSpec;
import org.apache.fluss.kubernetes.operator.api.spec.CoordinatorServerSpec;
import org.apache.fluss.kubernetes.operator.api.spec.FlussClusterSpec;
import org.apache.fluss.kubernetes.operator.api.spec.ImagePullPolicy;
import org.apache.fluss.kubernetes.operator.api.spec.InternalListenerSpec;
import org.apache.fluss.kubernetes.operator.api.spec.ListenersSpec;
import org.apache.fluss.kubernetes.operator.api.spec.PersistenceSpec;
import org.apache.fluss.kubernetes.operator.api.spec.RollingUpgradeSpec;
import org.apache.fluss.kubernetes.operator.api.spec.ServiceType;
import org.apache.fluss.kubernetes.operator.api.spec.StorageSpec;
import org.apache.fluss.kubernetes.operator.api.spec.TabletServerSpec;

import io.fabric8.kubeapitest.junit.EnableKubeAPIServer;
import io.fabric8.kubernetes.api.model.GenericKubernetesResource;
import io.fabric8.kubernetes.api.model.ObjectMetaBuilder;
import io.fabric8.kubernetes.api.model.Quantity;
import io.fabric8.kubernetes.api.model.ResourceRequirements;
import io.fabric8.kubernetes.api.model.ResourceRequirementsBuilder;
import io.fabric8.kubernetes.api.model.apiextensions.v1.CustomResourceDefinition;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientException;
import io.fabric8.kubernetes.client.dsl.base.ResourceDefinitionContext;
import io.fabric8.kubernetes.client.utils.KubernetesSerialization;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests the CRD's defaults and validation rules against a real API server.
 *
 * <p>The API server runs Kubernetes 1.29, the minimum version FIP-41 proposes, so the CEL functions
 * the rules use, such as {@code isQuantity()}, are known to exist there.
 */
@EnableKubeAPIServer(kubeAPIVersion = "1.29.0")
class FlussClusterValidationTest {

    private static final String NAMESPACE = "default";

    private static final KubernetesSerialization SERIALIZATION = new KubernetesSerialization();

    private static final YAMLMapper YAML = new YAMLMapper();

    /** Injected by kube-api-test. */
    static KubernetesClient client;

    @BeforeAll
    static void installCrd() {
        var crd = CrdTest.generatedCrd();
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
        // Starts from a spec without the parent objects, unlike minimal(), so the defaults of the
        // parents, such as coordinator: {}, are tested along with the defaults of their fields.
        createRaw("defaults", "{}");
        var spec =
                client.resources(FlussCluster.class)
                        .inNamespace(NAMESPACE)
                        .withName("defaults")
                        .get()
                        .getSpec();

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
        createRaw(
                "coordinator-pdb",
                """
                coordinator:
                  podDisruptionBudget:
                    maxUnavailable: 1
                """);

        var created =
                client.resources(FlussCluster.class)
                        .inNamespace(NAMESPACE)
                        .withName("coordinator-pdb")
                        .get();

        assertThat(created.getSpec().getCoordinator().getPodDisruptionBudget().getEnabled())
                .isTrue();
    }

    /**
     * Sends each example YAML to the API server as is and reads it back. The API server silently
     * drops fields its schema doesn't define, so a field that is missing afterwards means the
     * example and the CRD disagree. The status goes through the status subresource, because the API
     * server ignores it on create.
     */
    @ParameterizedTest
    @ValueSource(strings = {"flusscluster-minimal.yaml", "flusscluster-full.yaml"})
    void storesTheExamplesWithoutDroppingFields(String file) {
        var yaml = FlussClusterSerializationTest.read(file);
        var original = YAML.readTree(yaml);
        var resource = SERIALIZATION.unmarshal(yaml, GenericKubernetesResource.class);
        resource.getMetadata().setNamespace(NAMESPACE);
        var resources =
                client.genericKubernetesResources(
                        ResourceDefinitionContext.fromResourceType(FlussCluster.class));

        var stored = resources.resource(resource).create();
        if (original.has("status")) {
            stored.setAdditionalProperty(
                    "status", resource.getAdditionalProperties().get("status"));
            stored = resources.resource(stored).updateStatus();
        }

        var storedTree = YAML.readTree(SERIALIZATION.asYaml(stored));
        // The stored object has the defaults filled in, so it may have more fields, never fewer.
        assertContains(original.get("spec"), storedTree.get("spec"), "spec");
        if (original.has("status")) {
            assertContains(original.get("status"), storedTree.get("status"), "status");
        }
    }

    private static void assertContains(JsonNode expected, JsonNode actual, String path) {
        assertThat(actual).as("%s is missing", path).isNotNull();
        if (expected.isObject()) {
            for (var field : expected.properties()) {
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

    @Test
    void persistenceOffNeedsNoClaimSettings() {
        var cluster = minimal("no-persistence");
        var persistence = persistence(cluster);
        persistence.setEnabled(false);
        persistence.setStorageClassName(null);
        persistence.setSize(null);

        assertThat(create(cluster).getSpec().getTabletServer().getStorage().getPersistence())
                .extracting(PersistenceSpec::getEnabled)
                .isEqualTo(false);
    }

    /** A spec change that the API server must reject with {@code message}. */
    record InvalidSpec(String name, Consumer<FlussClusterSpec> change, String message) {
        @Override
        public String toString() {
            return name;
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidSpecs")
    void rejectsInvalidSpec(InvalidSpec invalid) {
        var cluster = minimal("invalid");
        invalid.change().accept(cluster.getSpec());

        assertThatThrownBy(() -> create(cluster))
                .isInstanceOf(KubernetesClientException.class)
                .hasMessageContaining(invalid.message());
    }

    static Stream<InvalidSpec> invalidSpecs() {
        var requests = "resources.requests can't exceed resources.limits";
        var claimSettings =
                "persistence.storageClassName and persistence.size are required when persistence"
                        + " is enabled";
        var listenerName = "should match '^[A-Za-z][A-Za-z0-9_]*$'";
        var size = "persistence.size must be a positive Kubernetes quantity";
        var timeout = "must be a duration of at least 1s";
        var operatorKeys =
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
                                                s -> s.setConfigurationOverrides(Map.of(key, "x")),
                                                "keys that the operator sets, such as " + key));
        return Stream.concat(
                operatorKeys,
                Stream.of(
                        new InvalidSpec(
                                "same listener names",
                                s -> s.getListeners().getClient().setName("FLUSS"),
                                "listeners.internal.name and listeners.client.name must differ"),
                        new InvalidSpec(
                                "listener name with separators",
                                s -> s.getListeners().getClient().setName("A:B,C"),
                                listenerName),
                        new InvalidSpec(
                                "same listener ports",
                                s -> s.getListeners().getClient().setPort(9123),
                                "listeners.internal.port and listeners.client.port must differ"),
                        new InvalidSpec(
                                "coordinator cpu requests over limits",
                                s -> s.getCoordinator().setResources(resources("cpu", "2", "1")),
                                requests),
                        new InvalidSpec(
                                "tablet server memory requests over limits",
                                s ->
                                        s.getTabletServer()
                                                .setResources(resources("memory", "8Gi", "4Gi")),
                                requests),
                        new InvalidSpec(
                                "ephemeral-storage requests over limits",
                                s ->
                                        s.getTabletServer()
                                                .setResources(
                                                        resources(
                                                                "ephemeral-storage", "2Gi", "1Gi")),
                                requests),
                        new InvalidSpec(
                                "relative data directory",
                                s -> s.getTabletServer().getStorage().setDataDir("data"),
                                "should match '^/.+'"),
                        new InvalidSpec(
                                "root data directory",
                                s -> s.getTabletServer().getStorage().setDataDir("/"),
                                "should match '^/.+'"),
                        new InvalidSpec(
                                "persistence without size",
                                s -> persistence(s).setSize(null),
                                claimSettings),
                        new InvalidSpec(
                                "persistence without storage class",
                                s -> persistence(s).setStorageClassName(null),
                                claimSettings),
                        new InvalidSpec(
                                "size not a quantity", s -> persistence(s).setSize("banana"), size),
                        new InvalidSpec("zero size", s -> persistence(s).setSize("0"), size),
                        new InvalidSpec("negative size", s -> persistence(s).setSize("-1Gi"), size),
                        new InvalidSpec(
                                "timeout not a duration",
                                s ->
                                        s.getRollingUpgrade()
                                                .setControlledShutdownTimeout("5 minutes"),
                                timeout),
                        new InvalidSpec(
                                "zero timeout",
                                s -> s.getRollingUpgrade().setControlledShutdownTimeout("0s"),
                                timeout),
                        new InvalidSpec(
                                "sub-second timeout",
                                s -> s.getRollingUpgrade().setControlledShutdownTimeout("500ms"),
                                timeout)));
    }

    @Test
    void acceptsResourcesWithoutAPairToCompare() {
        // The rule compares a resource only when both requests and limits set it.
        var requestsOnly = minimal("requests-only");
        requestsOnly
                .getSpec()
                .getCoordinator()
                .setResources(
                        new ResourceRequirementsBuilder()
                                .addToRequests("cpu", new Quantity("2"))
                                .build());
        create(requestsOnly);

        var limitsOnly = minimal("limits-only");
        limitsOnly
                .getSpec()
                .getCoordinator()
                .setResources(
                        new ResourceRequirementsBuilder()
                                .addToLimits("cpu", new Quantity("1"))
                                .build());
        create(limitsOnly);

        // A large cpu request with only a memory limit has nothing to compare against.
        var differentResources = minimal("different-resources");
        differentResources
                .getSpec()
                .getCoordinator()
                .setResources(
                        new ResourceRequirementsBuilder()
                                .addToRequests("cpu", new Quantity("64"))
                                .addToLimits("memory", new Quantity("1Gi"))
                                .build());
        create(differentResources);
    }

    @Test
    void comparesIntegerAndStringQuantities() {
        // Quantities are int-or-string. The rule must handle both, such as cpu: 4 against "2".
        assertThatThrownBy(
                        () ->
                                createRaw(
                                        "int-over",
                                        """
                                        coordinator:
                                          resources:
                                            requests: {cpu: 4}
                                            limits: {cpu: "2"}
                                        """))
                .hasMessageContaining("resources.requests can't exceed resources.limits");

        createRaw(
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
        var message = "persistence.size can't change after creation";
        var created = create(minimal("size"));

        persistence(created).setSize("1Ti");
        assertThatThrownBy(() -> update(created)).hasMessageContaining(message);

        persistence(created).setSize(null);
        assertThatThrownBy(() -> update(created)).hasMessageContaining(message);
    }

    @Test
    void storageClassNameCantChange() {
        var message = "persistence.storageClassName can't change after creation";

        var unset = minimal("unset-class");
        persistence(unset).setEnabled(false);
        persistence(unset).setStorageClassName(null);
        var createdUnset = create(unset);
        persistence(createdUnset).setStorageClassName("fast-ssd");
        assertThatThrownBy(() -> update(createdUnset)).hasMessageContaining(message);

        var created = create(minimal("set-class"));

        persistence(created).setStorageClassName("slow-hdd");
        assertThatThrownBy(() -> update(created)).hasMessageContaining(message);

        persistence(created).setStorageClassName(null);
        assertThatThrownBy(() -> update(created)).hasMessageContaining(message);
    }

    @Test
    void acceptsAnEmptyStorageClassName() {
        // In Kubernetes, "" turns off dynamic provisioning, so claims bind only to pre-provisioned
        // volumes without a class. It's an explicit choice, unlike leaving the field out.
        var cluster = minimal("empty-class");
        persistence(cluster).setStorageClassName("");
        var created = create(cluster);
        assertThat(persistence(created).getStorageClassName()).isEmpty();

        persistence(created).setStorageClassName("standard");
        assertThatThrownBy(() -> update(created))
                .hasMessageContaining("persistence.storageClassName can't change after creation");
    }

    @Test
    void persistenceCantBeSwitched() {
        var created = create(minimal("switch"));

        persistence(created).setEnabled(false);

        assertThatThrownBy(() -> update(created))
                .hasMessageContaining("persistence.enabled can't change after creation");
    }

    @Test
    void acceptsUpdatesThatChangeNothingImmutable() {
        var created = create(minimal("update"));

        created.getSpec().getCoordinator().setReplicas(3);
        created.getSpec().getTabletServer().setReplicas(5);
        created.getSpec().setImagePullPolicy(ImagePullPolicy.Always);

        var updated = update(created).getSpec();
        assertThat(updated.getCoordinator().getReplicas()).isEqualTo(3);
        assertThat(updated.getTabletServer().getReplicas()).isEqualTo(5);
    }

    /**
     * The smallest valid cluster: an image, and the claim settings that persistence requires. It
     * builds the whole spec tree with empty objects, which the API server fills in from the CRD
     * defaults, so tests can change any field without creating its parents first.
     */
    private static FlussCluster minimal(String name) {
        var persistence = new PersistenceSpec();
        persistence.setStorageClassName("standard");
        persistence.setSize("10Gi");
        var storage = new StorageSpec();
        storage.setPersistence(persistence);
        var tabletServer = new TabletServerSpec();
        tabletServer.setStorage(storage);
        var listeners = new ListenersSpec();
        listeners.setInternal(new InternalListenerSpec());
        listeners.setClient(new ClientListenerSpec());

        var spec = new FlussClusterSpec();
        spec.setImage("apache/fluss:1.0.0");
        spec.setCoordinator(new CoordinatorServerSpec());
        spec.setTabletServer(tabletServer);
        spec.setListeners(listeners);
        spec.setRollingUpgrade(new RollingUpgradeSpec());

        var cluster = new FlussCluster();
        cluster.setMetadata(
                new ObjectMetaBuilder().withName(name).withNamespace(NAMESPACE).build());
        cluster.setSpec(spec);
        return cluster;
    }

    private static PersistenceSpec persistence(FlussCluster cluster) {
        return persistence(cluster.getSpec());
    }

    private static PersistenceSpec persistence(FlussClusterSpec spec) {
        return spec.getTabletServer().getStorage().getPersistence();
    }

    private static FlussCluster create(FlussCluster cluster) {
        return client.resource(cluster).create();
    }

    private static FlussCluster update(FlussCluster cluster) {
        return client.resource(cluster).update();
    }

    /**
     * Creates a cluster from a YAML spec, to send values the Java types can't hold. Adds the image,
     * and the claim settings unless the spec has its own {@code tabletServer}.
     */
    private static void createRaw(String name, String specYaml) {
        Map<String, Object> spec =
                new HashMap<>(
                        YAML.readValue(specYaml, new TypeReference<Map<String, Object>>() {}));
        spec.put("image", "apache/fluss:1.0.0");
        spec.putIfAbsent(
                "tabletServer",
                Map.of(
                        "storage",
                        Map.of(
                                "persistence",
                                Map.of("storageClassName", "standard", "size", "10Gi"))));

        var resource = new GenericKubernetesResource();
        resource.setApiVersion(FlussCluster.GROUP + "/" + FlussCluster.VERSION);
        resource.setKind("FlussCluster");
        resource.setMetadata(
                new ObjectMetaBuilder().withName(name).withNamespace(NAMESPACE).build());
        resource.setAdditionalProperty("spec", spec);
        client.genericKubernetesResources(
                        ResourceDefinitionContext.fromResourceType(FlussCluster.class))
                .resource(resource)
                .create();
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

    private static ResourceRequirements resources(String resource, String request, String limit) {
        var resources = new ResourceRequirements();
        resources.setRequests(Map.of(resource, new Quantity(request)));
        resources.setLimits(Map.of(resource, new Quantity(limit)));
        return resources;
    }
}
