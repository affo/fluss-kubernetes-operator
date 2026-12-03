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
import io.fabric8.kubernetes.api.model.apiextensions.v1.CustomResourceDefinition;
import io.fabric8.kubernetes.client.KubernetesClient;
import io.fabric8.kubernetes.client.KubernetesClientException;
import io.fabric8.kubernetes.client.dsl.base.ResourceDefinitionContext;
import io.fabric8.kubernetes.client.utils.KubernetesSerialization;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;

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
        FlussClusterSpec spec = create(minimal("defaults")).getSpec();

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
                Map.of("coordinator", Map.of("podDisruptionBudget", Map.of("maxUnavailable", 1))));

        FlussCluster created =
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
        String yaml = FlussClusterSerializationTest.read(file);
        JsonNode original = YAML.readTree(yaml);
        GenericKubernetesResource resource =
                SERIALIZATION.unmarshal(yaml, GenericKubernetesResource.class);
        resource.getMetadata().setNamespace(NAMESPACE);
        var resources =
                client.genericKubernetesResources(
                        ResourceDefinitionContext.fromResourceType(FlussCluster.class));

        GenericKubernetesResource stored = resources.resource(resource).create();
        if (original.has("status")) {
            stored.setAdditionalProperty(
                    "status", resource.getAdditionalProperties().get("status"));
            stored = resources.resource(stored).updateStatus();
        }

        JsonNode storedTree = YAML.readTree(SERIALIZATION.asYaml(stored));
        // The stored object has the defaults filled in, so it may have more fields, never fewer.
        assertContains(original.get("spec"), storedTree.get("spec"), "spec");
        if (original.has("status")) {
            assertContains(original.get("status"), storedTree.get("status"), "status");
        }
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

    @Test
    void persistenceOffNeedsNoClaimSettings() {
        FlussCluster cluster = minimal("no-persistence");
        persistence(cluster.getSpec()).setEnabled(false);
        persistence(cluster.getSpec()).setStorageClassName(null);
        persistence(cluster.getSpec()).setSize(null);

        assertThat(create(cluster).getSpec().getTabletServer().getStorage().getPersistence())
                .extracting(PersistenceSpec::getEnabled)
                .isEqualTo(false);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidSpecs")
    void rejectsInvalidSpec(String name, Consumer<FlussClusterSpec> change, String message) {
        FlussCluster cluster = minimal("invalid");
        change.accept(cluster.getSpec());

        assertThatThrownBy(() -> create(cluster))
                .isInstanceOf(KubernetesClientException.class)
                .hasMessageContaining(message);
    }

    static Stream<Arguments> invalidSpecs() {
        String listenerKeys = "can't be set in configurationOverrides";
        String requests = "resources.requests can't exceed resources.limits";
        String claimSettings =
                "persistence.storageClassName and persistence.size are required when persistence"
                        + " is enabled";
        String listenerName = "should match '^[A-Za-z][A-Za-z0-9_]*$'";
        String size = "persistence.size must be a positive Kubernetes quantity";
        String timeout = "must be a duration of at least 1s";
        return Stream.of(
                arguments("no image", change(s -> s.setImage(null)), "spec.image: Required value"),
                arguments("empty image", change(s -> s.setImage("")), "at least 1 chars long"),
                arguments(
                        "empty coordinator image",
                        change(s -> coordinator(s).setImage("")),
                        "at least 1 chars long"),
                arguments(
                        "0 coordinators",
                        change(s -> coordinator(s).setReplicas(0)),
                        "should be greater than or equal to 1"),
                arguments(
                        "negative tablet servers",
                        change(s -> tabletServer(s).setReplicas(-1)),
                        "should be greater than or equal to 0"),
                arguments(
                        "bind.listeners",
                        change(s -> s.setConfigurationOverrides(Map.of("bind.listeners", "x"))),
                        listenerKeys),
                arguments(
                        "advertised.listeners",
                        change(
                                s ->
                                        s.setConfigurationOverrides(
                                                Map.of("advertised.listeners", "x"))),
                        listenerKeys),
                arguments(
                        "internal.listener.name",
                        change(
                                s ->
                                        s.setConfigurationOverrides(
                                                Map.of("internal.listener.name", "x"))),
                        listenerKeys),
                arguments(
                        "same listener names",
                        change(s -> client(s).setName("FLUSS")),
                        "listeners.internal.name and listeners.client.name must differ"),
                arguments(
                        "empty listener name", change(s -> internal(s).setName("")), listenerName),
                arguments(
                        "listener name with separators",
                        change(s -> client(s).setName("A:B,C")),
                        listenerName),
                arguments(
                        "same listener ports",
                        change(s -> client(s).setPort(9123)),
                        "listeners.internal.port and listeners.client.port must differ"),
                arguments(
                        "port 0",
                        change(s -> internal(s).setPort(0)),
                        "should be greater than or equal to 1"),
                arguments(
                        "port 65536",
                        change(s -> internal(s).setPort(65536)),
                        "should be less than or equal to 65535"),
                arguments(
                        "coordinator cpu requests over limits",
                        change(s -> coordinator(s).setResources(resources("cpu", "2", "1"))),
                        requests),
                arguments(
                        "tablet server memory requests over limits",
                        change(
                                s ->
                                        tabletServer(s)
                                                .setResources(resources("memory", "8Gi", "4Gi"))),
                        requests),
                arguments(
                        "persistence without size",
                        change(s -> persistence(s).setSize(null)),
                        claimSettings),
                arguments(
                        "persistence without storage class",
                        change(s -> persistence(s).setStorageClassName(null)),
                        claimSettings),
                arguments(
                        "size not a quantity", change(s -> persistence(s).setSize("banana")), size),
                arguments("zero size", change(s -> persistence(s).setSize("0")), size),
                arguments("negative size", change(s -> persistence(s).setSize("-1Gi")), size),
                arguments(
                        "timeout not a duration",
                        change(s -> rollingUpgrade(s).setControlledShutdownTimeout("5 minutes")),
                        timeout),
                arguments(
                        "zero timeout",
                        change(s -> rollingUpgrade(s).setControlledShutdownTimeout("0s")),
                        timeout),
                arguments(
                        "sub-second timeout",
                        change(s -> rollingUpgrade(s).setControlledShutdownTimeout("500ms")),
                        timeout));
    }

    @Test
    void rejectsValuesOutsideTheEnums() {
        assertThatThrownBy(() -> createRaw("pull-policy", Map.of("imagePullPolicy", "Sometimes")))
                .hasMessageContaining("Unsupported value: \"Sometimes\"");
        assertThatThrownBy(
                        () ->
                                createRaw(
                                        "service-type",
                                        Map.of(
                                                "listeners",
                                                Map.of(
                                                        "client",
                                                        Map.of("serviceType", "LoadBalancer")))))
                .hasMessageContaining("Unsupported value: \"LoadBalancer\"");
    }

    @Test
    void comparesIntegerAndStringQuantities() {
        // Quantities are int-or-string. The rule must handle both, such as cpu: 4 against "2".
        assertThatThrownBy(
                        () ->
                                createRaw(
                                        "int-over",
                                        Map.of(
                                                "coordinator",
                                                Map.of(
                                                        "resources",
                                                        Map.of(
                                                                "requests", Map.of("cpu", 4),
                                                                "limits", Map.of("cpu", "2"))))))
                .hasMessageContaining("resources.requests can't exceed resources.limits");

        createRaw(
                "int-within",
                Map.of(
                        "coordinator",
                        Map.of(
                                "resources",
                                Map.of(
                                        "requests", Map.of("cpu", "500m", "memory", 1073741824),
                                        "limits", Map.of("cpu", 1, "memory", "2Gi")))));
    }

    @Test
    void sizeCantChange() {
        String message = "persistence.size can't change after creation";
        FlussCluster created = create(minimal("size"));

        persistence(created.getSpec()).setSize("1Ti");
        assertThatThrownBy(() -> update(created)).hasMessageContaining(message);

        persistence(created.getSpec()).setSize(null);
        assertThatThrownBy(() -> update(created)).hasMessageContaining(message);
    }

    @Test
    void storageClassNameCantChange() {
        String message = "persistence.storageClassName can't change after creation";

        FlussCluster unset = minimal("unset-class");
        persistence(unset.getSpec()).setEnabled(false);
        persistence(unset.getSpec()).setStorageClassName(null);
        FlussCluster createdUnset = create(unset);
        persistence(createdUnset.getSpec()).setStorageClassName("fast-ssd");
        assertThatThrownBy(() -> update(createdUnset)).hasMessageContaining(message);

        FlussCluster created = create(minimal("set-class"));

        persistence(created.getSpec()).setStorageClassName("slow-hdd");
        assertThatThrownBy(() -> update(created)).hasMessageContaining(message);

        persistence(created.getSpec()).setStorageClassName(null);
        assertThatThrownBy(() -> update(created)).hasMessageContaining(message);
    }

    @Test
    void persistenceCantBeSwitched() {
        FlussCluster created = create(minimal("switch"));

        persistence(created.getSpec()).setEnabled(false);

        assertThatThrownBy(() -> update(created))
                .hasMessageContaining("persistence.enabled can't change after creation");
    }

    @Test
    void acceptsUpdatesThatChangeNothingImmutable() {
        FlussCluster created = create(minimal("update"));

        coordinator(created.getSpec()).setReplicas(3);
        tabletServer(created.getSpec()).setReplicas(5);
        created.getSpec().setImagePullPolicy(ImagePullPolicy.Always);

        FlussClusterSpec updated = update(created).getSpec();
        assertThat(updated.getCoordinator().getReplicas()).isEqualTo(3);
        assertThat(updated.getTabletServer().getReplicas()).isEqualTo(5);
    }

    /** The smallest valid cluster: an image, and the claim settings that persistence requires. */
    private static FlussCluster minimal(String name) {
        FlussClusterSpec spec = new FlussClusterSpec();
        spec.setImage("apache/fluss:1.0.0");
        PersistenceSpec persistence = persistence(spec);
        persistence.setStorageClassName("standard");
        persistence.setSize("10Gi");
        FlussCluster cluster = new FlussCluster();
        cluster.setMetadata(
                new ObjectMetaBuilder().withName(name).withNamespace(NAMESPACE).build());
        cluster.setSpec(spec);
        return cluster;
    }

    private static FlussCluster create(FlussCluster cluster) {
        return client.resource(cluster).create();
    }

    private static FlussCluster update(FlussCluster cluster) {
        return client.resource(cluster).update();
    }

    /**
     * Creates a cluster from untyped values, to send values the Java types can't hold. Adds the
     * image and the claim settings that the minimal cluster has.
     */
    private static void createRaw(String name, Map<String, Object> specFields) {
        GenericKubernetesResource resource = new GenericKubernetesResource();
        resource.setApiVersion(FlussCluster.GROUP + "/" + FlussCluster.VERSION);
        resource.setKind("FlussCluster");
        resource.setMetadata(
                new ObjectMetaBuilder().withName(name).withNamespace(NAMESPACE).build());
        Map<String, Object> spec = new HashMap<>(specFields);
        spec.put("image", "apache/fluss:1.0.0");
        spec.put(
                "tabletServer",
                Map.of(
                        "storage",
                        Map.of(
                                "persistence",
                                Map.of("storageClassName", "standard", "size", "10Gi"))));
        resource.setAdditionalProperty("spec", spec);
        ResourceDefinitionContext context =
                ResourceDefinitionContext.fromResourceType(FlussCluster.class);
        client.genericKubernetesResources(context).resource(resource).create();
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

    private static Consumer<FlussClusterSpec> change(Consumer<FlussClusterSpec> change) {
        return change;
    }

    private static ResourceRequirements resources(String resource, String request, String limit) {
        ResourceRequirements resources = new ResourceRequirements();
        resources.setRequests(Map.of(resource, new Quantity(request)));
        resources.setLimits(Map.of(resource, new Quantity(limit)));
        return resources;
    }

    private static CoordinatorServerSpec coordinator(FlussClusterSpec spec) {
        if (spec.getCoordinator() == null) {
            spec.setCoordinator(new CoordinatorServerSpec());
        }
        return spec.getCoordinator();
    }

    private static TabletServerSpec tabletServer(FlussClusterSpec spec) {
        if (spec.getTabletServer() == null) {
            spec.setTabletServer(new TabletServerSpec());
        }
        return spec.getTabletServer();
    }

    private static PersistenceSpec persistence(FlussClusterSpec spec) {
        TabletServerSpec tabletServer = tabletServer(spec);
        if (tabletServer.getStorage() == null) {
            tabletServer.setStorage(new StorageSpec());
        }
        if (tabletServer.getStorage().getPersistence() == null) {
            tabletServer.getStorage().setPersistence(new PersistenceSpec());
        }
        return tabletServer.getStorage().getPersistence();
    }

    private static ListenersSpec listeners(FlussClusterSpec spec) {
        if (spec.getListeners() == null) {
            spec.setListeners(new ListenersSpec());
        }
        return spec.getListeners();
    }

    private static InternalListenerSpec internal(FlussClusterSpec spec) {
        if (listeners(spec).getInternal() == null) {
            listeners(spec).setInternal(new InternalListenerSpec());
        }
        return listeners(spec).getInternal();
    }

    private static ClientListenerSpec client(FlussClusterSpec spec) {
        if (listeners(spec).getClient() == null) {
            listeners(spec).setClient(new ClientListenerSpec());
        }
        return listeners(spec).getClient();
    }

    private static RollingUpgradeSpec rollingUpgrade(FlussClusterSpec spec) {
        if (spec.getRollingUpgrade() == null) {
            spec.setRollingUpgrade(new RollingUpgradeSpec());
        }
        return spec.getRollingUpgrade();
    }
}
