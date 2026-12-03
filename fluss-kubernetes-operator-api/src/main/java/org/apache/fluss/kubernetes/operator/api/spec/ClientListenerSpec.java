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
import io.fabric8.generator.annotation.Max;
import io.fabric8.generator.annotation.Min;
import io.fabric8.generator.annotation.Pattern;

import java.util.Map;

/** The Fluss listener clients connect to, exposed through a Service. */
public class ClientListenerSpec {

    @Default("CLIENT")
    @Pattern("^[A-Za-z][A-Za-z0-9_]*$")
    @JsonPropertyDescription(
            "Listener name: a letter followed by letters, digits, or underscores. Must differ"
                    + " from listeners.internal.name.")
    private String name;

    @Default("9124")
    @Min(1)
    @Max(65535)
    @JsonPropertyDescription("Port the listener binds. Must differ from listeners.internal.port.")
    private Integer port;

    @Default("ClusterIP")
    @JsonPropertyDescription(
            "Type of the client Service. Only ClusterIP is supported: the servers advertise"
                    + " in-cluster addresses, which clients outside the cluster can't reach.")
    private ServiceType serviceType;

    @JsonPropertyDescription("Annotations for the client Service.")
    private Map<String, String> annotations;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Integer getPort() {
        return port;
    }

    public void setPort(Integer port) {
        this.port = port;
    }

    public ServiceType getServiceType() {
        return serviceType;
    }

    public void setServiceType(ServiceType serviceType) {
        this.serviceType = serviceType;
    }

    public Map<String, String> getAnnotations() {
        return annotations;
    }

    public void setAnnotations(Map<String, String> annotations) {
        this.annotations = annotations;
    }
}
