#!/usr/bin/env bash
#
# Licensed to the Apache Software Foundation (ASF) under one
# or more contributor license agreements.  See the NOTICE file
# distributed with this work for additional information
# regarding copyright ownership.  The ASF licenses this file
# to you under the Apache License, Version 2.0 (the
# "License"); you may not use this file except in compliance
# with the License.  You may obtain a copy of the License at
#
#   http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing,
# software distributed under the License is distributed on an
# "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
# KIND, either express or implied.  See the License for the
# specific language governing permissions and limitations
# under the License.
#

# Regenerates the FlussCluster CRD from the API types and writes the committed copy, with a
# license header, to helm/fluss-kubernetes-operator/crds/. Run it after changing the API types.
# CrdTest fails while the committed copy is out of date.

set -euo pipefail

cd "$(dirname "$0")/.."

crd=flussclusters.fluss.apache.org-v1.yml
generated=fluss-kubernetes-operator-api/target/classes/META-INF/fabric8/$crd
committed=helm/fluss-kubernetes-operator/crds/$crd

./mvnw --quiet process-classes -pl fluss-kubernetes-operator-api

{
    cat <<'HEADER'
#
# Licensed to the Apache Software Foundation (ASF) under one
# or more contributor license agreements.  See the NOTICE file
# distributed with this work for additional information
# regarding copyright ownership.  The ASF licenses this file
# to you under the Apache License, Version 2.0 (the
# "License"); you may not use this file except in compliance
# with the License.  You may obtain a copy of the License at
#
#   http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing,
# software distributed under the License is distributed on an
# "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
# KIND, either express or implied.  See the License for the
# specific language governing permissions and limitations
# under the License.
#
# Generated from the fluss-kubernetes-operator-api types. Don't edit this file: change the types
# and run tools/update-crd.sh.
#
HEADER
    cat "$generated"
} > "$committed"

echo "Updated $committed"
