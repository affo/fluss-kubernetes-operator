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
import io.fabric8.kubernetes.api.model.Condition;

import java.util.List;

/**
 * The observed state of a Fluss cluster.
 *
 * <p>The lifecycle is expressed through conditions only. There is deliberately no {@code phase}
 * field: independent conditions can overlap, such as degraded while upgrading, and a single enum
 * can't.
 */
public class FlussClusterStatus {

    @JsonPropertyDescription("metadata.generation of the spec the operator last reconciled.")
    private Long observedGeneration;

    @JsonPropertyDescription(
            "Hash of the server configuration the operator last rendered from the spec.")
    private String observedConfigHash;

    @JsonPropertyDescription("State of the CoordinatorServers.")
    private CoordinatorServerStatus coordinator;

    @JsonPropertyDescription("State of the TabletServers.")
    private TabletServerStatus tabletServer;

    @JsonPropertyDescription(
            """
            Current state of the cluster, such as Ready, Progressing, and Degraded, with one \
            entry per type.\
            """)
    private List<Condition> conditions;

    public Long getObservedGeneration() {
        return observedGeneration;
    }

    public void setObservedGeneration(Long observedGeneration) {
        this.observedGeneration = observedGeneration;
    }

    public String getObservedConfigHash() {
        return observedConfigHash;
    }

    public void setObservedConfigHash(String observedConfigHash) {
        this.observedConfigHash = observedConfigHash;
    }

    public CoordinatorServerStatus getCoordinator() {
        return coordinator;
    }

    public void setCoordinator(CoordinatorServerStatus coordinator) {
        this.coordinator = coordinator;
    }

    public TabletServerStatus getTabletServer() {
        return tabletServer;
    }

    public void setTabletServer(TabletServerStatus tabletServer) {
        this.tabletServer = tabletServer;
    }

    public List<Condition> getConditions() {
        return conditions;
    }

    public void setConditions(List<Condition> conditions) {
        this.conditions = conditions;
    }
}
