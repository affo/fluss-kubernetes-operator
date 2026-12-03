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
 * How the operator restarts servers.
 *
 * <p>{@code controlledShutdownTimeout} is a {@code String}, not fabric8's {@code Duration}: the
 * generator would render its default as {@code 300000000000ns} instead of {@code 5m}. Parse it with
 * {@code io.fabric8.kubernetes.api.model.Duration.parse}.
 */
public class RollingUpgradeSpec {

    @Default("5m")
    @JsonPropertyDescription(
            "How long a server gets to shut down cleanly, including handing over leadership,"
                    + " before it's killed. A Go duration of at least 1s, such as 5m or 90s.")
    @ValidationRule(
            value = "duration(self) >= duration('1s')",
            message =
                    "rollingUpgrade.controlledShutdownTimeout must be a duration of at least 1s,"
                            + " such as 5m")
    private String controlledShutdownTimeout;

    public String getControlledShutdownTimeout() {
        return controlledShutdownTimeout;
    }

    public void setControlledShutdownTimeout(String controlledShutdownTimeout) {
        this.controlledShutdownTimeout = controlledShutdownTimeout;
    }
}
