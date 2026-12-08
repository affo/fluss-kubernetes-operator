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
public class FlussClusterSpec {

    // The server.yaml keys that the operator sets, quoted and comma-separated, so the CEL rule and
    // the field description below can both embed them. Annotation values must be compile-time
    // constants, so this is a String rather than a List rendered with String.join().
    private static final String OPERATOR_RESERVED_CONFIGURATION_KEYS =
            "'bind.listeners', 'advertised.listeners', 'internal.listener.name',"
                    + " 'coordinator.host', 'coordinator.port', 'tablet-server.host',"
                    + " 'tablet-server.port', 'data.dir', 'data.dirs', 'tablet-server.id'";

    @Required
    @Size(min = 1)
    @JsonPropertyDescription(
            "Fluss image for all pods, such as apache/fluss:1.0.0. coordinator.image and"
                    + " tabletServer.image override it.")
    private String image;

    @JsonPropertyDescription(
            "Pull policy for the Fluss images. When unset, Kubernetes picks one from the image"
                    + " tag.")
    private ImagePullPolicy imagePullPolicy;

    @JsonPropertyDescription("Secrets for pulling the Fluss images from a private registry.")
    private List<LocalObjectReference> imagePullSecrets;

    @JsonPropertyDescription(
            "server.yaml entries for all servers, such as zookeeper.address. Any Fluss"
                    + " server.yaml key is accepted, except the keys the operator sets: "
                    + OPERATOR_RESERVED_CONFIGURATION_KEYS
                    + ". Values are stored in plain text, so don't put credentials here.")
    @ValidationRule(
            value = "[" + OPERATOR_RESERVED_CONFIGURATION_KEYS + "].all(k, !(k in self))",
            messageExpression =
                    "\"configurationOverrides can't set keys that the operator sets, such as \" + "
                            + "["
                            + OPERATOR_RESERVED_CONFIGURATION_KEYS
                            + "].filter(k, k in self)[0]",
            message = "configurationOverrides can't set keys that the operator sets")
    private Map<String, String> configurationOverrides;

    @Default("{}")
    @JsonPropertyDescription("The CoordinatorServers.")
    private CoordinatorServerSpec coordinator;

    @Default("{}")
    @JsonPropertyDescription("The TabletServers.")
    private TabletServerSpec tabletServer;

    @Default("{}")
    @JsonPropertyDescription(
            "Fluss listeners. They set the listener entries in server.yaml and the Services the"
                    + " operator creates.")
    private ListenersSpec listeners;

    @Default("{}")
    @JsonPropertyDescription("How the operator restarts servers.")
    private RollingUpgradeSpec rollingUpgrade;

    public String getImage() {
        return image;
    }

    public void setImage(String image) {
        this.image = image;
    }

    public ImagePullPolicy getImagePullPolicy() {
        return imagePullPolicy;
    }

    public void setImagePullPolicy(ImagePullPolicy imagePullPolicy) {
        this.imagePullPolicy = imagePullPolicy;
    }

    public List<LocalObjectReference> getImagePullSecrets() {
        return imagePullSecrets;
    }

    public void setImagePullSecrets(List<LocalObjectReference> imagePullSecrets) {
        this.imagePullSecrets = imagePullSecrets;
    }

    public Map<String, String> getConfigurationOverrides() {
        return configurationOverrides;
    }

    public void setConfigurationOverrides(Map<String, String> configurationOverrides) {
        this.configurationOverrides = configurationOverrides;
    }

    public CoordinatorServerSpec getCoordinator() {
        return coordinator;
    }

    public void setCoordinator(CoordinatorServerSpec coordinator) {
        this.coordinator = coordinator;
    }

    public TabletServerSpec getTabletServer() {
        return tabletServer;
    }

    public void setTabletServer(TabletServerSpec tabletServer) {
        this.tabletServer = tabletServer;
    }

    public ListenersSpec getListeners() {
        return listeners;
    }

    public void setListeners(ListenersSpec listeners) {
        this.listeners = listeners;
    }

    public RollingUpgradeSpec getRollingUpgrade() {
        return rollingUpgrade;
    }

    public void setRollingUpgrade(RollingUpgradeSpec rollingUpgrade) {
        this.rollingUpgrade = rollingUpgrade;
    }
}
