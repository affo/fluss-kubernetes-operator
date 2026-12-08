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
 * The PersistentVolumeClaim of each TabletServer.
 *
 * <p>The claims come from the StatefulSet's {@code volumeClaimTemplates}, so none of these fields
 * can change after creation. The immutability rules compare presence as well as value: a rule on
 * the field itself runs only when the field exists in both the old and the new object, so adding or
 * removing it would bypass the rule.
 *
 * <p>The object has {@code default: {}}, so every rule guards the fields it reads with {@code
 * has()}. When the CRD is installed, the API server checks the default against these rules using
 * the literal {@code {}}, and an unguarded rule makes the CRD fail to install.
 */
@ValidationRule(
        value =
                "!has(self.enabled) || !self.enabled"
                        + " || (has(self.storageClassName) && has(self.size))",
        message =
                "persistence.storageClassName and persistence.size are required when persistence"
                        + " is enabled")
@ValidationRule(
        value =
                "has(self.enabled) == has(oldSelf.enabled)"
                        + " && (!has(self.enabled) || self.enabled == oldSelf.enabled)",
        message = "persistence.enabled can't change after creation")
@ValidationRule(
        value =
                "has(self.storageClassName) == has(oldSelf.storageClassName)"
                        + " && (!has(self.storageClassName)"
                        + " || self.storageClassName == oldSelf.storageClassName)",
        message = "persistence.storageClassName can't change after creation")
@ValidationRule(
        value =
                "has(self.size) == has(oldSelf.size) && (!has(self.size) || self.size == oldSelf.size)",
        message = "persistence.size can't change after creation")
public class PersistenceSpec {

    @Default("true")
    @JsonPropertyDescription(
            "Whether each TabletServer stores its data on a PersistentVolumeClaim. When it's"
                    + " false, the data is on an emptyDir volume and is lost when the pod is"
                    + " deleted. Can't change after creation.")
    private Boolean enabled;

    @JsonPropertyDescription(
            "StorageClass of the claims. Required when persistence is enabled. Set it to \"\" to"
                    + " bind only to pre-provisioned PersistentVolumes that have no StorageClass."
                    + " Can't change after creation.")
    private String storageClassName;

    @JsonPropertyDescription(
            "Size of each claim, as a Kubernetes quantity such as 500Gi. Required when"
                    + " persistence is enabled. Can't change after creation.")
    @ValidationRule(
            value = "isQuantity(self) && quantity(self).isGreaterThan(quantity('0'))",
            message = "persistence.size must be a positive Kubernetes quantity, such as 500Gi")
    private String size;

    public Boolean getEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }

    public String getStorageClassName() {
        return storageClassName;
    }

    public void setStorageClassName(String storageClassName) {
        this.storageClassName = storageClassName;
    }

    public String getSize() {
        return size;
    }

    public void setSize(String size) {
        this.size = size;
    }
}
