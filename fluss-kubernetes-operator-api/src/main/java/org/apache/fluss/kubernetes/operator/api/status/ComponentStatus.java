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

package org.apache.fluss.kubernetes.operator.api.status;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

import java.util.List;

/** The observed state that the CoordinatorServers and the TabletServers share. */
public abstract class ComponentStatus {

    @JsonPropertyDescription("Number of ready pods of this component.")
    private Integer ready;

    @JsonPropertyDescription("Number of pods of this component that the spec asks for.")
    private Integer desired;

    @JsonPropertyDescription("State of each pod of this component.")
    private List<ServerPodStatus> pods;

    public Integer getReady() {
        return ready;
    }

    public void setReady(Integer ready) {
        this.ready = ready;
    }

    public Integer getDesired() {
        return desired;
    }

    public void setDesired(Integer desired) {
        this.desired = desired;
    }

    public List<ServerPodStatus> getPods() {
        return pods;
    }

    public void setPods(List<ServerPodStatus> pods) {
        this.pods = pods;
    }
}
