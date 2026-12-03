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

import org.apache.fluss.kubernetes.operator.api.spec.FlussClusterSpec;
import org.apache.fluss.kubernetes.operator.api.status.FlussClusterStatus;

import io.fabric8.kubernetes.api.model.Namespaced;
import io.fabric8.kubernetes.client.CustomResource;
import io.fabric8.kubernetes.model.annotation.Group;
import io.fabric8.kubernetes.model.annotation.ShortNames;
import io.fabric8.kubernetes.model.annotation.Version;

/**
 * A Fluss cluster, the root of the {@code fluss.apache.org/v1alpha1} API.
 *
 * <p>There are no printer columns yet: they show status fields, so they arrive with the reconcilers
 * that fill those fields in.
 */
@Group(FlussCluster.GROUP)
@Version(FlussCluster.VERSION)
@ShortNames("fc")
public class FlussCluster extends CustomResource<FlussClusterSpec, FlussClusterStatus>
        implements Namespaced {

    /** The API group of the resource. */
    public static final String GROUP = "fluss.apache.org";

    /** The API version of the resource. */
    public static final String VERSION = "v1alpha1";
}
