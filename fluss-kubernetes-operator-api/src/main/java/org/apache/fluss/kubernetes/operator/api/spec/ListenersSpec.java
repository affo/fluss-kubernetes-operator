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
import io.fabric8.generator.annotation.ValidationRule;

/**
 * The Fluss listeners. The operator derives {@code bind.listeners} and {@code advertised.listeners}
 * from them.
 */
@ValidationRule(
        value =
                "!has(self.internal) || !has(self.client)"
                        + " || self.internal.name != self.client.name",
        message = "listeners.internal.name and listeners.client.name must differ")
@ValidationRule(
        value =
                "!has(self.internal) || !has(self.client)"
                        + " || self.internal.port != self.client.port",
        message = "listeners.internal.port and listeners.client.port must differ")
public class ListenersSpec {

    @Default("{}")
    @JsonPropertyDescription("The listener the servers use to talk to each other.")
    private InternalListenerSpec internal;

    @Default("{}")
    @JsonPropertyDescription("The listener clients connect to.")
    private ClientListenerSpec client;

    public InternalListenerSpec getInternal() {
        return internal;
    }

    public void setInternal(InternalListenerSpec internal) {
        this.internal = internal;
    }

    public ClientListenerSpec getClient() {
        return client;
    }

    public void setClient(ClientListenerSpec client) {
        this.client = client;
    }
}
