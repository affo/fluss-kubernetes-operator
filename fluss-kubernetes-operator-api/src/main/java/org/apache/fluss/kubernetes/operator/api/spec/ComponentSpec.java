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

import io.fabric8.kubernetes.api.model.ResourceRequirements;

/**
 * Settings that the CoordinatorServers and the TabletServers share, so the operator can build the
 * pods of either component the same way.
 *
 * <p>The schema annotations sit on the record components of each implementation. The constants
 * below keep the shared ones in one place.
 */
public interface ComponentSpec {

    /** Description of {@link #image()}. */
    String IMAGE_DESCRIPTION =
            "Image for this component's pods. Overrides spec.image. Omit it to use spec.image.";

    /** Description of {@link #resources()}. */
    String RESOURCES_DESCRIPTION =
            """
            Resource requests and limits of the Fluss server container. Requests can't exceed \
            limits for cpu, memory, or ephemeral-storage.""";

    // Checks a fixed list of resources rather than every key of the requests map: an all() over
    // an unbounded map can exceed the CEL cost budget, and then the CRD fails to install.
    // Quantities are int-or-string, so string() turns integers such as "cpu: 2" into strings.
    /** CEL rule of the implementing records: requests can't exceed limits. */
    String RESOURCES_RULE =
            """
            !has(self.resources) || !has(self.resources.requests) || !has(self.resources.limits)
            || ['cpu', 'memory', 'ephemeral-storage'].all(r,
                !(r in self.resources.requests) || !(r in self.resources.limits)
                || quantity(string(self.resources.requests[r]))
                    .compareTo(quantity(string(self.resources.limits[r]))) <= 0)""";

    /** Error message of {@link #RESOURCES_RULE}. */
    String RESOURCES_RULE_MESSAGE =
            "resources.requests can't exceed resources.limits for cpu, memory, or ephemeral-storage";

    /** Description of {@link #podTemplate()}. */
    String POD_TEMPLATE_DESCRIPTION = "Scheduling and metadata settings for this component's pods.";

    /** Image of this component's pods, or {@code null} to use {@code spec.image}. */
    String image();

    /** Resource requests and limits of the Fluss server container. */
    ResourceRequirements resources();

    /** Scheduling and metadata settings for this component's pods. */
    PodTemplate podTemplate();
}
