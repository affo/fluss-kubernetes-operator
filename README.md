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

# Apache Fluss Kubernetes Operator

The Apache Fluss Kubernetes Operator is being developed to deploy and manage
Apache Fluss clusters on Kubernetes. Its design uses a `FlussCluster` custom
resource to describe the desired state of a cluster.

Read the [design proposal (FIP-41)](https://cwiki.apache.org/confluence/pages/viewpage.action?pageId=421957775).
[DEVIATIONS.md](DEVIATIONS.md) lists where the implementation differs from it.

## Building

You need JDK 17 or later. The Maven wrapper downloads the right Maven version.

```bash
./mvnw clean verify     # Build, run tests, and run all checks
./mvnw spotless:apply   # Format Java code
```

The build runs Spotless (google-java-format, AOSP style), Checkstyle, and
Apache RAT, and fails on any violation. Run `./mvnw spotless:apply` to fix
formatting before you open a pull request.

The project has 2 modules:

- `fluss-kubernetes-operator-api`: the `FlussCluster` custom resource types and
  the generated CRD.
- `fluss-kubernetes-operator`: the controller.

The build generates the CRD from the API types. A copy is committed at
`helm/fluss-kubernetes-operator/crds/`, and the build fails if the copy is out
of date. After you change the API types, update it:

```bash
tools/update-crd.sh
```

The CRD validation tests run a real Kubernetes API server with
[kube-api-test](https://github.com/fabric8io/kubernetes-client/tree/main/junit/kube-api-test).
The first run downloads about 210 MB of binaries to `~/.kubeapitest`.

## Contributing

Use the [operator issue tracker](https://github.com/apache/fluss-kubernetes-operator/issues)
to report bugs and propose improvements. For design discussions, contact the
[Fluss developer mailing list](https://lists.apache.org/list.html?dev@fluss.apache.org).
Contributors and coding agents should read [AGENTS.md](AGENTS.md).

## License

This project is licensed under the [Apache License, Version 2.0](LICENSE).
