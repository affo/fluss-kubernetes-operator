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

import io.fabric8.kubernetes.api.model.apiextensions.v1.CustomResourceDefinition;
import io.fabric8.kubernetes.api.model.apiextensions.v1.JSONSchemaProps;
import io.fabric8.kubernetes.client.utils.KubernetesSerialization;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Tests the CRD that crd-generator-maven-plugin generates from the API types. */
class CrdTest {

    static final String CRD_FILE = "flussclusters.fluss.apache.org-v1.yml";

    /** Where crd-generator-maven-plugin writes the CRD. It's on the test classpath. */
    static final String GENERATED_CRD_RESOURCE = "/META-INF/fabric8/" + CRD_FILE;

    /**
     * Fields whose types come from the Kubernetes API, such as {@code ResourceRequirements}. The
     * fabric8 model carries no descriptions for their nested fields, so only the field itself is
     * checked.
     */
    private static final Set<String> KUBERNETES_TYPES =
            Set.of(
                    "resources",
                    "affinity",
                    "tolerations",
                    "securityContext",
                    "imagePullSecrets",
                    "conditions");

    @Test
    void committedCrdMatchesGeneratedCrd() throws IOException {
        String generated = FlussClusterSerializationTest.read(GENERATED_CRD_RESOURCE.substring(1));
        String committed = Files.readString(committedCrd(), StandardCharsets.UTF_8);
        String outOfDate =
                "The committed CRD is out of date. From the repository root, run"
                        + " tools/update-crd.sh.";

        // tools/update-crd.sh writes a license header of comment lines, then the generated CRD.
        assertThat(committed).as(outOfDate).endsWith(generated);
        String header = committed.substring(0, committed.length() - generated.length());
        assertThat(header.lines())
                .as(
                        "The committed CRD has more than a comment header before the generated CRD. %s",
                        outOfDate)
                .allMatch(line -> line.startsWith("#"));
    }

    @Test
    void everyFieldHasADescription() {
        JSONSchemaProps root =
                generatedCrd().getSpec().getVersions().get(0).getSchema().getOpenAPIV3Schema();
        List<String> missing = new ArrayList<>();

        collectMissingDescriptions(root.getProperties().get("spec"), "spec", missing);
        collectMissingDescriptions(root.getProperties().get("status"), "status", missing);

        // kubectl explain shows these descriptions, so every field the API defines needs one.
        assertThat(missing)
                .as("Fields without a description. Add @JsonPropertyDescription to each one.")
                .isEmpty();
    }

    private static void collectMissingDescriptions(
            JSONSchemaProps schema, String path, List<String> missing) {
        Map<String, JSONSchemaProps> properties = schema.getProperties();
        if (properties == null) {
            return;
        }
        properties.forEach(
                (name, property) -> {
                    String fieldPath = path + "." + name;
                    if (property.getDescription() == null || property.getDescription().isBlank()) {
                        missing.add(fieldPath);
                    }
                    if (KUBERNETES_TYPES.contains(name)) {
                        return;
                    }
                    collectMissingDescriptions(property, fieldPath, missing);
                    if (property.getItems() != null && property.getItems().getSchema() != null) {
                        collectMissingDescriptions(
                                property.getItems().getSchema(), fieldPath + "[]", missing);
                    }
                });
    }

    /**
     * The committed copy. Found from the generated CRD, which is at {@code
     * <module>/target/classes/META-INF/fabric8/}, so the test doesn't depend on the working
     * directory.
     */
    private static Path committedCrd() {
        try {
            Path generated = Path.of(CrdTest.class.getResource(GENERATED_CRD_RESOURCE).toURI());
            Path repositoryRoot = generated;
            for (int i = 0; i < 6; i++) {
                repositoryRoot = repositoryRoot.getParent();
            }
            return repositoryRoot.resolve(
                    Path.of("helm", "fluss-kubernetes-operator", "crds", CRD_FILE));
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    static CustomResourceDefinition generatedCrd() {
        return new KubernetesSerialization()
                .unmarshal(
                        FlussClusterSerializationTest.read(GENERATED_CRD_RESOURCE.substring(1)),
                        CustomResourceDefinition.class);
    }
}
