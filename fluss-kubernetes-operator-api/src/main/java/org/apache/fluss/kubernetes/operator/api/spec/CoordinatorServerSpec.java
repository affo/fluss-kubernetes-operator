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

/**
 * The desired state of the CoordinatorServers. One is the leader, and the others are standbys that
 * take over if it fails.
 */
@ValidationRule(
        value = ComponentSpec.RESOURCES_RULE,
        message = ComponentSpec.RESOURCES_RULE_MESSAGE,
        fieldPath = ".resources")
public record CoordinatorServerSpec(
        @Size(min = 1) @JsonPropertyDescription(ComponentSpec.IMAGE_DESCRIPTION) String image,
        @JsonPropertyDescription(ComponentSpec.RESOURCES_DESCRIPTION)
                ResourceRequirements resources,
        @JsonPropertyDescription(ComponentSpec.POD_TEMPLATE_DESCRIPTION) PodTemplate podTemplate,
        @Default("1")
                @Min(1)
                @JsonPropertyDescription(
                        """
                        Number of CoordinatorServer pods. With more than 1, one is the leader and \
                        the others are standbys that take over if it fails.""")
                Integer replicas,
        // Off by default: with a single CoordinatorServer, a budget that allows no evictions would
        // block every node drain. When it's off, the StatefulSet recreates an evicted pod
        // elsewhere.
        @Default("{\"enabled\": false}")
                @JsonPropertyDescription(
                        """
                        The PodDisruptionBudget for the CoordinatorServer pods. Off by default. \
                        Setting only maxUnavailable turns it on. Setting only enabled: true leaves \
                        maxUnavailable at 0, which blocks every eviction, including node drains, \
                        so set maxUnavailable too, for example to 1 when you run more than 1 \
                        CoordinatorServer.""")
                PodDisruptionBudgetSpec podDisruptionBudget)
        implements ComponentSpec {}
