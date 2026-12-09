<!--
Licensed to the Apache Software Foundation (ASF) under one
or more contributor license agreements.  See the NOTICE file
distributed with this work for additional information
regarding copyright ownership.  The ASF licenses this file
to you under the Apache License, Version 2.0 (the
"License"); you may not use this file except in compliance
with the License.  You may obtain a copy of the License at

  http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing,
software distributed under the License is distributed on an
"AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
KIND, either express or implied.  See the License for the
specific language governing permissions and limitations
under the License.
-->

# Deviations from FIP-41

This file lists every place where the implementation differs from
[FIP-41](https://cwiki.apache.org/confluence/pages/viewpage.action?pageId=421957775),
which covers the design of `fluss.apache.org/v1alpha1`.

Add or update an entry in the same pull request that introduces the deviation.
Discuss significant deviations on
[dev@fluss.apache.org](https://lists.apache.org/list.html?dev@fluss.apache.org)
first, and link the thread.

## Entry format

Add each deviation as a subsection under [Deviations](#deviations), titled with
the area it affects. Use these fields:

```markdown
### Pod disruption budget for tablet servers

- **FIP-41:** What the FIP specifies, with a link to the relevant section.
- **Implementation:** What the operator does instead.
- **Reason:** Why the implementation differs.
- **Discussion:** A link to the dev@fluss.apache.org thread, or "None" for minor
  deviations.
- **Pull request:** A link to the pull request that introduced the deviation.
```

## Deviations

### CoordinatorServer high availability

- **FIP-41:** The [CRD design](https://cwiki.apache.org/confluence/pages/viewpage.action?pageId=421957775) requires `spec.coordinator.replicas` to be
  1, because CoordinatorServer high availability wasn't supported. Its status
  has only the active CoordinatorServer, and its PodDisruptionBudget covers
  only the TabletServers.
- **Implementation:**
  - `spec.coordinator.replicas` defaults to 1 and accepts any value of at
    least 1. One CoordinatorServer is the leader, and the others are standbys.
  - `status.coordinator` has the same shape as `status.tabletServer`: the
    `ready` and `desired` pod counts and a `pods` list. `activePod` names the
    leader.
  - `spec.coordinator.podDisruptionBudget` is disabled by default.
- **Reason:** Fluss 1.0.0 added CoordinatorServer high availability, based on
  ZooKeeper leader election, with no extra configuration. The budget is off by
  default because with a single CoordinatorServer, a budget that allows no
  evictions would block every node drain.
- **Discussion:** None
- **Pull request:** [#9](https://github.com/apache/fluss-kubernetes-operator/pull/9)

### No `jvmOptions` field

- **FIP-41:** The [CRD design](https://cwiki.apache.org/confluence/pages/viewpage.action?pageId=421957775) has `jvmOptions.heap` and
  `jvmOptions.extraArgs` on each component.
- **Implementation:** There's no `jvmOptions` field. Users set the Fluss keys
  `env.java.opts.all`, `env.java.opts.coordinator-server`, and
  `env.java.opts.tablet-server` in `spec.configurationOverrides`.
- **Reason:** Fluss already reads JVM options from `server.yaml` through those
  keys, so the field would duplicate them. The apache/fluss Helm chart has no
  such field either. A later pull request can add a field that the operator
  reasons about, such as a heap derived from the memory limit, without breaking
  existing resources.
- **Discussion:** None
- **Pull request:** [#9](https://github.com/apache/fluss-kubernetes-operator/pull/9)

### Cluster-wide `configurationOverrides` only

- **FIP-41:** The [key design decisions](https://cwiki.apache.org/confluence/pages/viewpage.action?pageId=421957775) put `configurationOverrides` at
  3 levels: cluster-wide, and per component for the CoordinatorServers and the
  TabletServers.
- **Implementation:** Only `spec.configurationOverrides` exists.
- **Reason:** Most component-specific Fluss keys are prefixed, such as
  `coordinator.*` and `tablet-server.*`, so the other component ignores them,
  and JVM options have per-component keys. The apache/fluss Helm chart has only
  cluster-wide overrides too. Per-component maps can be added later without
  breaking existing resources.
- **Discussion:** None
- **Pull request:** [#9](https://github.com/apache/fluss-kubernetes-operator/pull/9)

### More operator-managed keys in `configurationOverrides`

- **FIP-41:** The [admission rules](https://cwiki.apache.org/confluence/pages/viewpage.action?pageId=421957775) reject `bind.listeners` and
  `advertised.listeners` in `configurationOverrides`.
- **Implementation:** These keys are rejected as well:
  - `internal.listener.name`, plus the deprecated `coordinator.host`,
    `coordinator.port`, `tablet-server.host`, and `tablet-server.port`.
    The operator derives the listener settings from `spec.listeners`.
  - `data.dir` and `data.dirs`, which `tabletServer.storage.dataDir` and the
    volume mount set. A TabletServer therefore has a single data directory on
    a single volume. Fluss's `data.dirs` can spread data over several local
    disks; supporting that needs a storage field for more than 1 volume,
    which can be added later without breaking this API.
  - `tablet-server.id`, which comes from each pod's StatefulSet number.
- **Reason:** The operator sets each of these keys. A user value either loses
  to the operator's value without any error, or breaks the cluster. For
  example, a `data.dir` outside the volume loses data when the pod restarts,
  and a shared `tablet-server.id` gives every tablet server the same ID.
- **Discussion:** None
- **Pull request:** [#9](https://github.com/apache/fluss-kubernetes-operator/pull/9)

### `zookeeper.address` and remote storage are required

- **FIP-41:** `configurationOverrides` is opaque server configuration. The
  [admission rules](https://cwiki.apache.org/confluence/pages/viewpage.action?pageId=421957775) only reject keys that collide with the
  operator's.
- **Implementation:** `spec.configurationOverrides` must set a non-blank
  `zookeeper.address`, and a non-blank `remote.data.dir` or `remote.data.dirs`.
- **Reason:** Fluss servers don't start without them. Rejecting the spec gives
  an error at `kubectl apply`, instead of servers that fail to start. Adding
  the requirement later would reject updates to existing resources that lack
  the keys (from Kubernetes 1.30, only updates that change
  `configurationOverrides`), while removing it later breaks nothing.
- **Discussion:** None
- **Pull request:** [#9](https://github.com/apache/fluss-kubernetes-operator/pull/9)

### The TabletServer PodDisruptionBudget is under `tabletServer`

- **FIP-41:** The [CRD design](https://cwiki.apache.org/confluence/pages/viewpage.action?pageId=421957775) has the TabletServers' budget at
  `spec.podDisruptionBudget`, enabled with `maxUnavailable: 0`.
- **Implementation:** It's at `spec.tabletServer.podDisruptionBudget`, with the
  same defaults.
- **Reason:** The apache/fluss Helm chart configures a PodDisruptionBudget per
  component, and the CoordinatorServers have their own budget (see
  [CoordinatorServer high availability](#coordinatorserver-high-availability)).
- **Discussion:** None
- **Pull request:** [#9](https://github.com/apache/fluss-kubernetes-operator/pull/9)

### Persistence can't be switched after creation

- **FIP-41:** The [admission rules](https://cwiki.apache.org/confluence/pages/viewpage.action?pageId=421957775) don't restrict
  `spec.tabletServer.storage.persistence.enabled`.
- **Implementation:** `persistence.enabled` can't change after creation. A CEL
  rule in the CRD rejects the change.
- **Reason:** Switching it moves each TabletServer's data between an
  `emptyDir` volume and a PersistentVolumeClaim. The data on the old volume
  would be lost, and migrating it is a separate feature.
- **Discussion:** None
- **Pull request:** [#9](https://github.com/apache/fluss-kubernetes-operator/pull/9)

### StorageClass and size are required

- **FIP-41:** The [CRD design](https://cwiki.apache.org/confluence/pages/viewpage.action?pageId=421957775) shows `storageClassName` and `size` in its
  example, but doesn't say whether they're required.
- **Implementation:** Both are required when persistence is enabled, which is
  the default. `storageClassName: ""` is accepted: as in Kubernetes, it binds
  the claims only to pre-provisioned PersistentVolumes that have no
  StorageClass.
- **Reason:** Neither can change after creation, `size` until the Storage
  Resize work lands, so the API asks for an explicit choice. Without a
  `storageClassName`, claims use the cluster's default StorageClass when
  they're created, so a change of default would give TabletServers added later
  a different class.
- **Discussion:** None
- **Pull request:** [#9](https://github.com/apache/fluss-kubernetes-operator/pull/9)
