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

package org.apache.fluss.kubernetes.operator.api.spec;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.fabric8.generator.annotation.Default;
import io.fabric8.generator.annotation.Min;
import io.fabric8.generator.annotation.Size;
import io.fabric8.generator.annotation.ValidationRule;
import io.fabric8.kubernetes.api.model.ResourceRequirements;

/** The desired state of the TabletServers. */
@ValidationRule(
        value = ComponentSpec.RESOURCES_RULE,
        message = ComponentSpec.RESOURCES_RULE_MESSAGE,
        fieldPath = ".resources")
public record TabletServerSpec(
        @Size(min = 1) @JsonPropertyDescription(ComponentSpec.IMAGE_DESCRIPTION) String image,
        @JsonPropertyDescription(ComponentSpec.RESOURCES_DESCRIPTION)
                ResourceRequirements resources,
        @JsonPropertyDescription(ComponentSpec.POD_TEMPLATE_DESCRIPTION) PodTemplate podTemplate,
        @Default("3") @Min(0) @JsonPropertyDescription("Number of TabletServer pods.")
                Integer replicas,
        @Default("{}") @JsonPropertyDescription("Where each TabletServer stores its data.")
                StorageSpec storage,
        @Default("{}")
                @JsonPropertyDescription(
                        """
                        The PodDisruptionBudget for the TabletServer pods. On by default, and \
                        allows no evictions.""")
                PodDisruptionBudgetSpec podDisruptionBudget)
        implements ComponentSpec {}
