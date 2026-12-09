<!-- SPDX-License-Identifier: Apache-2.0
     https://www.apache.org/licenses/LICENSE-2.0 -->

# Apache Fluss Kubernetes Operator - AI Agent Coding Guide

This guide helps AI coding agents and people contribute to the Apache Fluss Kubernetes Operator.

**Shared conventions:** This repository follows the [Apache Fluss AI Agent Coding Guide](https://github.com/apache/fluss/blob/main/AGENTS.md). Read it first.

This file lists only what is specific to this repository. If it conflicts with the Fluss guide, this file wins.

## 1. Project

The operator deploys and manages Apache Fluss clusters on Kubernetes through the `FlussCluster` custom resource. [FIP-41](https://cwiki.apache.org/confluence/pages/viewpage.action?pageId=421957775) covers the design of `fluss.apache.org/v1alpha1`, the first version of that API.

The operator is built on the [Java Operator SDK](https://javaoperatorsdk.io/) (JOSDK) 5.x and the [fabric8 Kubernetes client](https://github.com/fabric8io/kubernetes-client). It is versioned independently of Apache Fluss.

### Deviations from FIP-41

[`DEVIATIONS.md`](DEVIATIONS.md) records every place where the implementation differs from FIP-41. When a change makes the code differ from the FIP, add or update the entry in the same pull request, and say so in the pull request description. Discuss significant deviations on dev@fluss.apache.org first, and link the thread.

## 2. Modules

| Module | Package | Contents |
|--------|---------|----------|
| `fluss-kubernetes-operator-api` | `org.apache.fluss.kubernetes.operator.api` | The `FlussCluster` types and the CRD generated from them. |
| `fluss-kubernetes-operator` | `org.apache.fluss.kubernetes.operator` | The controller. Depends on the API module. |

The API module must not depend on the controller module or on JOSDK.

## 3. Differences from apache/fluss

### Java 17

The code targets Java 17 (`javaVersion` in the root `pom.xml`), because JOSDK 5.x requires it. The Fluss guide's Java 8 rules don't apply.

Prefer Java 17 features wherever they make the code shorter or clearer:

- Records for value types and for test cases, such as the inputs of a parameterized test.
- Text blocks for inline YAML or JSON, and for long annotation values such as CEL rules and field descriptions. End a description's lines with `\`, including the last one before the closing `"""` on its own line, to keep it on one line in the CRD without a trailing newline.
- Switch expressions, and pattern matching for `instanceof`.
- `List.of()`, `Map.of()`, and `Set.of()` for small immutable collections.

Write the type of a local variable. Use `var` only when the right-hand side names it, as in `new` or a cast.

Some code can't use these features. Each exception says why, so that it can be revisited when the reason goes away:

- **API types** (the spec and status classes in `fluss-kubernetes-operator-api`): classes, not records. On a record component, Java copies `@ValidationRule` to the accessor it generates, so the generator writes the rule twice unless each such accessor is written by hand. Classes keep each rule on the field it checks. Spec classes have getters and no setters: the API server fills in the defaults, Jackson fills the fields, and the operator only reads the spec to build the resources that depend on it. Status classes also have setters, because the operator builds a new status on each reconcile and writes it to the status subresource.

### Dependencies

The operator doesn't depend on Fluss artifacts yet. How it calls the Fluss Admin API, which the `FlussCluster` status needs, is still open, and it may add `fluss-client` and with it `fluss-common`. Until then:

- Use Jackson directly, not a shaded copy. fabric8 8 uses Jackson 3, so import annotations such as `@JsonProperty` from `com.fasterxml.jackson.annotation`, and everything else, such as `ObjectMapper`, from `tools.jackson`. Don't use the Jackson 2 `com.fasterxml.jackson.core` or `com.fasterxml.jackson.databind` packages.
- Use the JDK instead of Fluss utilities. For example, use `java.util.Objects.requireNonNull` instead of Fluss's `Preconditions`. Revisit this rule if the operator starts depending on `fluss-common`.
- Don't use Guava. Checkstyle bans `com.google.common`.

Pin new dependency versions in the root `pom.xml`, not in module POMs. Keep `fabric8.version` aligned with the version that the pinned JOSDK release is built against.

### Maven plugins

Configure plugins in the root `pom.xml`, following these rules:

- **Plugins that modules run**, such as Spotless, Checkstyle, and flatten: put the version and settings in `<pluginManagement>`, and activate the plugin in the root's `<plugins>`. A module that needs different settings declares the plugin again with only those settings.
- **Plugins that only some modules run**, such as the CRD generator: put them in `<pluginManagement>` only, and activate them in those modules' POMs.
- **Checks that cover the whole repository**, such as Apache RAT and the `LICENSE` and `NOTICE` check: configure them in the root's `<plugins>` and mark them `<inherited>false</inherited>`, so they run once, in the root project. Mark the execution, not the plugin, when the plugin also has executions that modules must inherit, as with `maven-enforcer-plugin`.

### Checkstyle

`tools/maven/checkstyle.xml` is a copy of the apache/fluss file. Its header comment lists the rules that differ. When the apache/fluss file changes, apply the same change here.

## 4. Build and format

**Prerequisites:** JDK 17 or later. The Maven wrapper downloads Maven.

```bash
./mvnw clean verify          # Build, run tests, and run all checks
./mvnw spotless:apply        # Format Java code (google-java-format, AOSP style)
./mvnw validate              # Run Spotless, Checkstyle, and Apache RAT only
./mvnw verify -pl fluss-kubernetes-operator -am                     # Build one module
./mvnw test -pl fluss-kubernetes-operator -Dtest=SomeTest           # Run one test
```

**CRD:** `crd-generator-maven-plugin` generates the CRD from the API types. The copy committed at `helm/fluss-kubernetes-operator/crds/` must match it, or `CrdTest` fails. After changing the API types, run `tools/update-crd.sh`, which regenerates the CRD and writes the committed copy with a license header. Describe every new field with `@JsonPropertyDescription`, not only Javadoc: the generator reads only the annotation, and `CrdTest` fails on a field without a description. A CEL rule on an object whose schema has `default: {}` must guard each child field it reads with `has()`, or the CRD fails to install.

Spotless, Checkstyle, and Apache RAT run in the `validate` phase and fail the build on any violation. Every new file needs the Apache license header, except the file types that the RAT configuration in `pom.xml` excludes, such as Markdown.

**Code style tools:** The build uses google-java-format 1.28.0 in AOSP style, and Checkstyle 9.3. In IntelliJ IDEA, install the google-java-format plugin version 1.28.0.x and turn on the AOSP style. This overrides the Fluss guide, which pins plugin version 1.7.0.6 for an older formatter. When you change `google-java-format.version` or `checkstyle.version` in `pom.xml`, update this paragraph too.

CI (`.github/workflows/ci.yaml`) runs `./mvnw verify` on JDK 17 for every pull request and every push to `main`. It resolves dependencies only from Maven Central. Use only GitHub Actions that the [ASF allows](https://infra.apache.org/github-actions-policy.html). Actions outside the `actions/*`, `github/*`, and `apache/*` namespaces must be pinned by commit SHA.

## 5. Git and pull requests

Follow section 12 of the Fluss guide, with these names:

- Upstream: `apache/fluss-kubernetes-operator`. Never push to it.
- Issues and pull requests: [apache/fluss-kubernetes-operator](https://github.com/apache/fluss-kubernetes-operator/issues). Each pull request links an issue in this repository.
- Component tags: `[api]`, `[controller]`, `[build]`, `[ci]`, `[docs]`, `[helm]`, `[test]`.
- Pull request description: use `.github/PULL_REQUEST_TEMPLATE.md`, including the generative AI disclosure.

## 6. References

- `README.md`: project overview and build commands
- `DEVIATIONS.md`: differences between the implementation and FIP-41
- `helm/fluss-kubernetes-operator/crds/`: the generated `FlussCluster` CRD
- `tools/update-crd.sh`: updates the committed CRD
- `pom.xml`: dependency versions and plugin configuration
- `tools/maven/checkstyle.xml`: enforced Java rules
- `.github/PULL_REQUEST_TEMPLATE.md`: contribution checklist and AI disclosure
- `.github/workflows/ci.yaml`: CI pipeline
