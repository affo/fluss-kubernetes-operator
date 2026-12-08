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

import java.util.List;

/**
 * The observed state that the CoordinatorServers and the TabletServers share.
 *
 * <p>The descriptions sit on the record components of each implementation. The constants below keep
 * them in one place.
 */
public interface ComponentStatus {

    /** Description of {@link #ready()}. */
    String READY_DESCRIPTION = "Number of ready pods of this component.";

    /** Description of {@link #desired()}. */
    String DESIRED_DESCRIPTION = "Number of pods of this component that the spec asks for.";

    /** Description of {@link #pods()}. */
    String PODS_DESCRIPTION = "State of each pod of this component.";

    /** Number of ready pods of this component. */
    Integer ready();

    /** Number of pods of this component that the spec asks for. */
    Integer desired();

    /** State of each pod of this component. */
    List<ServerPodStatus> pods();
}
