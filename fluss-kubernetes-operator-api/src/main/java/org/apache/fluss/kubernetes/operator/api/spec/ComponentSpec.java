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
import io.fabric8.generator.annotation.Size;
import io.fabric8.generator.annotation.ValidationRule;
import io.fabric8.kubernetes.api.model.ResourceRequirements;

/** Settings that the CoordinatorServers and the TabletServers share. */
public abstract class ComponentSpec {

    @Size(min = 1)
    @JsonPropertyDescription(
            "Image for this component's pods. Overrides spec.image. Omit it to use spec.image.")
    private String image;

    // Checks a fixed list of resources rather than every key of the requests map: an all() over
    // an unbounded map can exceed the CEL cost budget, and then the CRD fails to install.
    // Quantities are int-or-string, so string() turns integers such as "cpu: 2" into strings.
    @JsonPropertyDescription(
            "Resource requests and limits of the Fluss server container. Requests can't exceed"
                    + " limits for cpu, memory, or ephemeral-storage.")
    @ValidationRule(
            value =
                    "!has(self.requests) || !has(self.limits)"
                            + " || ['cpu', 'memory', 'ephemeral-storage'].all(r,"
                            + " !(r in self.requests) || !(r in self.limits)"
                            + " || quantity(string(self.requests[r]))"
                            + ".compareTo(quantity(string(self.limits[r]))) <= 0)",
            message =
                    "resources.requests can't exceed resources.limits for cpu, memory, or"
                            + " ephemeral-storage")
    private ResourceRequirements resources;

    @JsonPropertyDescription("Scheduling and metadata settings for this component's pods.")
    private PodTemplate podTemplate;

    public String getImage() {
        return image;
    }

    public void setImage(String image) {
        this.image = image;
    }

    public ResourceRequirements getResources() {
        return resources;
    }

    public void setResources(ResourceRequirements resources) {
        this.resources = resources;
    }

    public PodTemplate getPodTemplate() {
        return podTemplate;
    }

    public void setPodTemplate(PodTemplate podTemplate) {
        this.podTemplate = podTemplate;
    }
}
