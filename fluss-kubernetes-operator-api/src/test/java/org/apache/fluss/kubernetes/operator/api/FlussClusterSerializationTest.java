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

import org.apache.fluss.kubernetes.operator.api.spec.ImagePullPolicy;
import org.apache.fluss.kubernetes.operator.api.spec.ServiceType;

import io.fabric8.kubernetes.client.utils.KubernetesSerialization;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.dataformat.yaml.YAMLMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/** Tests that FlussCluster YAML maps to the Java types and back without losing anything. */
class FlussClusterSerializationTest {

    private static final KubernetesSerialization SERIALIZATION = new KubernetesSerialization();

    private static final YAMLMapper YAML = new YAMLMapper();

    @ParameterizedTest
    @ValueSource(strings = {"flusscluster-minimal.yaml", "flusscluster-full.yaml"})
    void roundTripKeepsEveryField(String file) {
        String original = read(file);

        FlussCluster cluster = SERIALIZATION.unmarshal(original, FlussCluster.class);
        String serialized = SERIALIZATION.asYaml(cluster);

        // Compares parsed trees, so formatting, key order, and comments don't matter. An unset
        // Java field must not come back as an explicit null, and a field the Java types don't
        // know about would be missing from the output.
        assertThat(tree(serialized)).isEqualTo(tree(original));
    }

    @Test
    void mapsFieldsToTheJavaTypes() {
        FlussCluster cluster =
                SERIALIZATION.unmarshal(read("flusscluster-full.yaml"), FlussCluster.class);

        assertThat(cluster.getSpec().getImagePullPolicy()).isEqualTo(ImagePullPolicy.IfNotPresent);
        assertThat(cluster.getSpec().getCoordinator().getReplicas()).isEqualTo(2);
        assertThat(cluster.getSpec().getCoordinator().getPodDisruptionBudget().getMaxUnavailable())
                .isEqualTo(1);
        assertThat(cluster.getSpec().getConfigurationOverrides())
                .containsEntry("kv.snapshot.interval", "30s");
        assertThat(cluster.getSpec().getTabletServer().getResources().getLimits().get("memory"))
                .hasToString("16Gi");
        assertThat(cluster.getSpec().getTabletServer().getStorage().getPersistence().getSize())
                .isEqualTo("500Gi");
        assertThat(cluster.getSpec().getListeners().getClient().getServiceType())
                .isEqualTo(ServiceType.ClusterIP);
        assertThat(cluster.getStatus().getCoordinator().getActivePod())
                .isEqualTo("production-fluss-coordinator-server-0");
        assertThat(cluster.getStatus().getTabletServer().getPods())
                .extracting("name")
                .containsExactly(
                        "production-fluss-tablet-server-0",
                        "production-fluss-tablet-server-1",
                        "production-fluss-tablet-server-2");
        assertThat(cluster.getStatus().getConditions())
                .singleElement()
                .satisfies(c -> assertThat(c.getType()).isEqualTo("Ready"));
    }

    private static JsonNode tree(String yaml) {
        return YAML.readTree(yaml);
    }

    static String read(String resource) {
        try (InputStream in =
                FlussClusterSerializationTest.class.getResourceAsStream("/" + resource)) {
            assertThat(in).as("test resource %s", resource).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
