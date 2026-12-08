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
import io.fabric8.generator.annotation.Required;
import io.fabric8.generator.annotation.Size;
import io.fabric8.generator.annotation.ValidationRule;
import io.fabric8.kubernetes.api.model.LocalObjectReference;

import java.util.List;
import java.util.Map;

/** The desired state of a Fluss cluster. */
@ValidationRule(
        value =
                "!has(self.configurationOverrides) || ["
                        + FlussClusterSpec.OPERATOR_RESERVED_CONFIGURATION_KEYS
                        + "].all(k, !(k in self.configurationOverrides))",
        messageExpression =
                "\"configurationOverrides can't set keys that the operator sets, such as \" + ["
                        + FlussClusterSpec.OPERATOR_RESERVED_CONFIGURATION_KEYS
                        + "].filter(k, k in self.configurationOverrides)[0]",
        message = "configurationOverrides can't set keys that the operator sets",
        fieldPath = ".configurationOverrides")
public record FlussClusterSpec(
        @Required
                @Size(min = 1)
                @JsonPropertyDescription(
                        """
                        Fluss image for all pods, such as apache/fluss:1.0.0. coordinator.image \
                        and tabletServer.image override it.""")
                String image,
        @JsonPropertyDescription(
                        """
                        Pull policy for the Fluss images. When unset, Kubernetes picks one from \
                        the image tag.""")
                ImagePullPolicy imagePullPolicy,
        @JsonPropertyDescription("Secrets for pulling the Fluss images from a private registry.")
                List<LocalObjectReference> imagePullSecrets,
        @JsonPropertyDescription(
                        "server.yaml entries for all servers, such as zookeeper.address. Any Fluss"
                                + " server.yaml key is accepted, except the keys the operator"
                                + " sets: "
                                + OPERATOR_RESERVED_CONFIGURATION_KEYS
                                + ". Values are stored in plain text, so don't put credentials"
                                + " here.")
                Map<String, String> configurationOverrides,
        @Default("{}") @JsonPropertyDescription("The CoordinatorServers.")
                CoordinatorServerSpec coordinator,
        @Default("{}") @JsonPropertyDescription("The TabletServers.") TabletServerSpec tabletServer,
        @Default("{}")
                @JsonPropertyDescription(
                        """
                        Fluss listeners. They set the listener entries in server.yaml and the \
                        Services the operator creates.""")
                ListenersSpec listeners,
        @Default("{}") @JsonPropertyDescription("How the operator restarts servers.")
                RollingUpgradeSpec rollingUpgrade) {

    // The server.yaml keys that the operator sets, quoted and comma-separated, so the CEL rule and
    // the field description can both embed them. Annotation values must be compile-time
    // constants, so this is a String rather than a List rendered with String.join().
    static final String OPERATOR_RESERVED_CONFIGURATION_KEYS =
            """
            'bind.listeners', 'advertised.listeners', 'internal.listener.name', \
            'coordinator.host', 'coordinator.port', 'tablet-server.host', 'tablet-server.port', \
            'data.dir', 'data.dirs', 'tablet-server.id'""";
}
