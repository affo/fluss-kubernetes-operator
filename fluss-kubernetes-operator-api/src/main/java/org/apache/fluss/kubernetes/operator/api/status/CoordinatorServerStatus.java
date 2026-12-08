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

/** The observed state of the CoordinatorServers. */
public record CoordinatorServerStatus(
        @JsonPropertyDescription(ComponentStatus.READY_DESCRIPTION) Integer ready,
        @JsonPropertyDescription(ComponentStatus.DESIRED_DESCRIPTION) Integer desired,
        @JsonPropertyDescription(ComponentStatus.PODS_DESCRIPTION) List<ServerPodStatus> pods,
        @JsonPropertyDescription(
                        "Name of the pod that runs the leader CoordinatorServer. The other pods"
                                + " are standbys.")
                String activePod)
        implements ComponentStatus {}
