---
name: tycho-its
description: >
  Guide for writing and running Tycho integration tests (ITS).
  Use this skill when the user asks to create, modify, or run Tycho integration tests,
  or wants to test a Tycho feature or bug fix interactively before committing to the full ITS suite.
allowed-tools: shell
---

# Tycho Integration Test Skill

Tycho integration tests live in the `tycho-its` module.
Each test forks a real Maven build on a sample project stored under `tycho-its/projects/` and then asserts on the build result using the `Verifier` in `org.eclipse.tycho.test.verifier`, Tycho's own replacement for maven-verifier, built on maven-executor.

## Key locations

| Path | Purpose |
| ---------------------------------------- | ------------------------------------------- |
| `tycho-its/projects/<name>/`             | Sample Maven project(s) exercised by a test |
| `tycho-its/src/test/java/org/eclipse/tycho/test/<component>/` | Test Java source files |
| `tycho-its/src/test/java/org/eclipse/tycho/test/AbstractTychoIntegrationTest.java` | Base class all ITS tests extend |
| `tycho-its/settings.xml`                 | Maven settings used by forked builds |

## Recommended development workflow

Follow this incremental workflow to develop and validate a test fast.
**Never run the full ITS suite unless asked to**; use targeted commands instead.

### Step 1 – fast Tycho build & local install

First build Tycho and install it to the local Maven repository (skip tests for speed):

```bash
cd <repo-root>
mvn clean install -T1C -DskipTests
```

### Step 2 – iterate directly in the test project (optional but recommended)

Go into the sample project directory you created (or want to modify) and run Maven there directly.
This is much faster than triggering the JUnit harness because you get the full Maven output in your terminal in real time:

```bash
cd tycho-its/projects/<your-project-folder>
mvn clean verify -Dtycho-version=<version> -Dtarget-platform=<release-train-url>
```

Replace `<version>` with the snapshot version built in step 1 (the `<version>` in the root `pom.xml`), and
`<release-train-url>` with the target platform the harness would pass (`TychoConstants.ECLIPSE_LATEST`) if the project
uses `${target-platform}`. Also pass any other `-D` options the test class adds with `addCliOption`.

Additional useful flags for this step:
- `-X` – enable Maven debug output

You can even attach a remote debugger to the forked Maven build:

```bash
mvnDebug clean verify -Dtycho-version=<version>
# then attach Eclipse / IntelliJ remote debug on port 8000
```

Or mock an HTTP server, start a small Java snippet, or do any manual setup before running the above command.

### Step 3 – run the single ITS test class via Maven

Once the project behaves as expected, run the corresponding JUnit test to validate:

```bash
cd <repo-root>
mvn clean verify -f tycho-its/pom.xml -Dtest=<FullyQualifiedTestClassName>
```

Example:

```bash
mvn clean verify -f tycho-its/pom.xml -Dtest=org.eclipse.tycho.test.compiler.AnnotationProcessorTest
```

Or a single test method:

```bash
mvn clean verify -f tycho-its/pom.xml -Dtest=org.eclipse.tycho.test.compiler.AnnotationProcessorTest#testAnnotationProcessor
```

Useful system properties for this step (pass with `-D`):

| Property | Purpose |
| -------------------------------- | -------------------------------------------------- |
| `tycho.mvnDebug`                 | Attach debugger to the *forked* Maven build (port 8000 by default, or `tycho.mvnDebug=12345`) |
| `tycho.testSettings=<path>`      | Override the `settings.xml` used by forked builds  |
| `tychodev-maven.home=<path>`     | Override the Maven installation used by forked builds |
| `it.cliOptions=<opts>`           | Extra CLI options appended to every forked Maven invocation |


---

## Writing a new integration test

### 1. Create the sample Maven project

Create a new folder under `tycho-its/projects/`.
Use the naming scheme `<component>.<aspect>` (e.g., `compiler.errorMessages`, `packaging.reproducible`).
Avoid bug numbers as primary names; choose descriptive names so related tests sort together.

Minimal bundle `pom.xml` pattern:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <groupId>tycho-its-project.<component>.<aspect></groupId>
  <artifactId><unique-prefix>.<component>.<aspect></artifactId>
  <version>1.0.0-SNAPSHOT</version>
  <packaging>eclipse-plugin</packaging>

  <!-- the harness passes target-platform when the test calls getVerifier(..., true) -->
  <repositories>
    <repository>
      <id>platform</id>
      <url>${target-platform}</url>
      <layout>p2</layout>
    </repository>
  </repositories>

  <build>
    <plugins>
      <plugin>
        <groupId>org.eclipse.tycho</groupId>
        <artifactId>tycho-maven-plugin</artifactId>
        <!-- the harness passes the Tycho version under test -->
        <version>${tycho-version}</version>
        <extensions>true</extensions>
      </plugin>
    </plugins>
  </build>
</project>
```

Rules for IDs:
- **groupId**: `tycho-its-project.<component>.<aspect>` (unique across the whole `projects/` directory)
- **artifactId**: must equal the `Bundle-SymbolicName` in the project's `META-INF/MANIFEST.MF`; use a unique short prefix to avoid collisions
- Never use `install` as the goal in test projects; prefer `verify`

### 2. Create the test class

Place the test in `tycho-its/src/test/java/org/eclipse/tycho/test/<component>/`.
The class must extend `AbstractTychoIntegrationTest`.
Use JUnit 5 (`org.junit.jupiter.api.Test`, `@BeforeEach` …), like all existing tests.

Minimal test pattern:

```java
package org.eclipse.tycho.test.<component>;

import java.util.List;

import org.eclipse.tycho.test.AbstractTychoIntegrationTest;
import org.eclipse.tycho.test.verifier.Verifier;
import org.junit.jupiter.api.Test;

public class <TestClass> extends AbstractTychoIntegrationTest {

    @Test
    public void test() throws Exception {
        Verifier verifier = getVerifier("<project-folder-name>", true);
        verifier.executeGoals(List.of("verify"));
        verifier.verifyErrorFreeLog();
    }
}
```

`getVerifier(projectFolder, setTargetPlatform)`:
- `projectFolder` – subdirectory name inside `tycho-its/projects/`
- `setTargetPlatform` – pass `true` if the project needs a p2 repository target platform; pass `false` for pure Maven builds

#### Target platform and dependencies

Every unit a test needs is downloaded, so keep the target platform shared and the requirements small:
- Use the target platform the test harness manages: reference `${target-platform}` as in the pom above and pass
  `setTargetPlatform = true`. Don't hardcode a release train URL such as `https://download.eclipse.org/releases/latest`
  or `.../releases/2023-09/`: the harness's platform is shared by all tests and moves forward with Tycho. Pin an older
  release only when the test is about the behaviour with that release.
- Pass `false` when the project needs no p2 repository, e.g. when it builds only from reactor bundles or plain Maven
  dependencies.
- Require only what the code under test uses. Don't require features like `org.eclipse.sdk` or `org.eclipse.platform`,
  products or p2-installed test runtimes unless the test is about them.
- For test bundles, prefer the test artifacts themselves, e.g. require `org.junit.jupiter.api` rather than a feature
  that contains it, and use `useUIHarness` only to test UI behaviour.

### 3. Useful assertions

The `Verifier` class and helpers in `AbstractTychoIntegrationTest` provide:

```java
// Build succeeded with no [ERROR] lines; reports the first error with the lines that follow it
verifier.verifyErrorFreeLog();

// A specific text appeared in the log
verifier.verifyTextInLog("some expected text");

// A file exists in the build output
verifier.verifyFilePresent("target/my-artifact-1.0.0.jar");

// File-pattern helpers from AbstractTychoIntegrationTest
File[] jars = assertFileExists(new File(verifier.getBasedir()), "target/*.jar");
```

### 4. Test a build that is expected to fail

A failing build makes `executeGoal`/`executeGoals` throw a `VerificationException`, so expect it with
`assertThrows` and then check the log for the expected error:

```java
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.eclipse.tycho.test.verifier.VerificationException;

@Test
public void testExpectedFailure() throws Exception {
    Verifier verifier = getVerifier("my.failing.project", false);
    assertThrows(VerificationException.class, () -> verifier.executeGoals(List.of("verify")));
    verifier.verifyTextInLog("Expected error text");
}
```

---

## Naming cheat-sheet

| Artefact | Convention |
| -------------------- | ------------------------------------------- |
| Project folder       | `<component>.<aspect>` |
| Java package         | `org.eclipse.tycho.test.<component>` |
| Test class           | `<Aspect>Test` or `<Component><Aspect>Test` |
| Project groupId      | `tycho-its-project.<component>.<aspect>`    |
| Project artifactId   | Unique prefix + component + aspect; equals OSGi symbolic name |
