# Eclipse Tycho 6: Release notes

This page describes the noteworthy improvements provided by each release of Eclipse Tycho.
If you are reading this in the browser, then you can quickly jump to specific versions by using the rightmost button above the headline:
![grafik](https://github.com/eclipse-tycho/tycho/assets/406876/7025e8cb-0cdb-4211-8239-fc01867923af)

## 6.0.0 (under development)

### `bnd-test` supports `excludes`

The `bnd-test` goal of `tycho-surefire-plugin` now honors the `excludes` parameter when running with the default `biz.aQute.tester.junit-platform` tester.
Tycho registers a JUnit `PostDiscoveryFilter` (provided by the new `org.eclipse.tycho.bnd.postdiscoveryfilter` bundle, which is compatible with Java 8) that excludes matching test classes or, with a `#method` suffix, single test methods:

```xml
<excludes>
 <exclude>**/ProblematicTest.java</exclude>
 <exclude>**/OtherTest.java#testFlaky*</exclude>
</excludes>
```

### UI test harness no longer requires the IDE application bundle when a custom application is configured

Previously `tycho-surefire-plugin` always added a requirement on the `org.eclipse.ui.ide.application` bundle to the test runtime when `useUIHarness` was enabled, even if a custom `application` was configured.
This made it impossible to run UI tests against RCP applications whose target platform does not contain the Eclipse IDE bundles.
The `org.eclipse.ui.ide.application` bundle is now only required if no `application` is configured and the default application `org.eclipse.ui.ide.workbench` is used, otherwise only `org.eclipse.ui.workbench` is required.

### Java 25 required to run Tycho build

Tycho now requires to run with Java 25, in line with the Eclipse Platform requiring Java 25 starting with the 2026-12 release.
As before it can still compile / test for older Java releases.

### Multi-Release JAR compilation using JDT's `release` classpath attribute

Tycho now natively supports the [JDT multi-release JAR compilation feature](https://eclipse.dev/eclipse/markdown/?f=news/4.38/jdt.md#multi-release-jar-compilation-support)
introduced in Eclipse 4.38.
If a project has a `Multi-Release: true` header in its `MANIFEST.MF` and its checked-in `.classpath` file contains
source folders marked with a `release` attribute, Tycho compiles each of those source folders against the given
release and places the resulting classes in `META-INF/versions/<release>/` of the built JAR - matching what the
JDT compiler already does inside the IDE.

```xml
<classpathentry kind="src" path="src9">
    <attributes>
        <attribute name="release" value="9"/>
    </attributes>
</classpathentry>
```

Unlike the previous, purely convention-based support (which required fixed source folder names such as `src9`/`src11`
plus supplemental manifests under `META-INF/versions/N/`), this approach allows arbitrary source folder names and
takes precedence over the automatic directory-name based detection whenever such classpath attributes are present.
See the new `multi-release-jar-classpath` demo project for a complete example.

### JUnit 6 provider support

Tycho now offers a `org.eclipse.tycho.surefire.junit6` bundle so `eclipse-test-plugin` projects can be run
using JUnit 6's `org.junit.platform.engine.TestEngine` service, alongside the already supported JUnit 3/4/5
providers used by `tycho-surefire-plugin`.

### New mojos to modify an existing P2 repository's metadata and composite children

`tycho-p2-repository-plugin` gained two new mojos that operate directly on the metadata of an already
assembled (and potentially remote) P2 repository, without requiring a full re-publish:

- `modify-repository-properties` sets the repository name and adds/removes arbitrary repository properties.
- `modify-composite-repository` adds/removes children of a composite repository and can enforce a maximum
  number of children (oldest children are dropped first), optionally validating that added children exist.

Both mojos can modify only the `artifact` or only the `metadata` part of a repository, and can write the
result to a different location than the source repository, e.g. to stage changes before copying them back
to a remote server.

```xml
<plugin>
    <groupId>org.eclipse.tycho</groupId>
    <artifactId>tycho-p2-repository-plugin</artifactId>
    <version>${tycho-version}</version>
    <executions>
        <execution>
            <goals>
                <goal>modify-composite-repository</goal>
            </goals>
            <configuration>
                <repository>
                    <url>file:${project.build.directory}/composite-repository</url>
                </repository>
                <childrenToAdd>
                    <childToAdd>nightly/${maven.build.timestamp}</childToAdd>
                </childrenToAdd>
                <childCountLimit>10</childCountLimit>
            </configuration>
        </execution>
    </executions>
</plugin>
```

### New `tycho-cleancode:manifest` mojo to automate PDE's "Organize Manifest" cleanups

PDE offers a way to clean up bundle manifests (compute `uses` directives, remove unused dependencies and
unused `bundle-localization` keys), but this has to be triggered manually by a developer inside the IDE.
The new `tycho-cleancode:manifest` mojo runs these same cleanups as part of a Maven build and writes a
Markdown report of the applied changes, making it easy to keep manifests tidy automatically or as part of CI.

```xml
<plugin>
    <groupId>org.eclipse.tycho</groupId>
    <artifactId>tycho-cleancode-plugin</artifactId>
    <version>${tycho-version}</version>
    <executions>
        <execution>
            <goals>
                <goal>manifest</goal>
            </goals>
            <configuration>
                <calculateUses>true</calculateUses>
                <removeUnusedDependencies>true</removeUnusedDependencies>
                <removeUnusedKeys>true</removeUnusedKeys>
            </configuration>
        </execution>
    </executions>
</plugin>
```

### PDE OSGi Testing Framework integration

When a project's JDT JUnit 4 or JUnit 5 classpath container is used, Tycho now automatically adds the
matching [OSGi Testing Support](https://enroute.osgi.org/services/org.osgi.test.html) bundles
(`org.osgi.test.common`, `org.osgi.test.junit4`/`org.osgi.test.junit5` and their transitive AssertJ/Byte
Buddy dependencies) to the test classpath - just like PDE does in the IDE. This removes the need to
manually list these bundles when writing OSGi-aware tests with the JUnit container.
See the new `testing/tycho/osgitest` demo project for a complete example.

### New `classpathDependencies` target platform configuration option

The new `<classpathDependencies>` option under `<dependency-resolution>` in `target-platform-configuration`
controls how missing `jars.extra.classpath` entries (declared in `build.properties`) are handled during
target platform resolution and classpath construction:

```xml
<plugin>
    <groupId>org.eclipse.tycho</groupId>
    <artifactId>target-platform-configuration</artifactId>
    <version>${tycho-version}</version>
    <configuration>
        <dependency-resolution>
            <classpathDependencies>optional</classpathDependencies>
        </dependency-resolution>
    </configuration>
</plugin>
```

- `require` (default): a missing extra classpath entry fails the build.
- `optional`: a missing entry only prints a warning (previous default behaviour).
- `ignore`: missing entries are silently skipped.

### New `categoryName` parameter for `tycho-p2-extras:mirror`

The `mirror` goal now supports an optional `categoryName` parameter that injects a synthetic top-level
category into the destination repository, under which all category IUs from the mirrored source
repositories are grouped. This is useful when mirroring several independent repositories (e.g. multiple
tools) into a single site, so users see one combined entry instead of many unrelated top-level categories
in the "Install New Software" dialog.

### New `jgit.additionalPaths` option for the jgit build timestamp provider

The `jgit` build timestamp provider only considers the history of the project folder, so a bundle whose content is
generated from sources elsewhere in the repository (e.g. web resources built by the `frontend-maven-plugin`) kept its
qualifier when only those sources changed. Such paths can now be listed in `jgit.additionalPaths` of the
`tycho-packaging-plugin`, one per line. The qualifier then also follows the last commit in these paths, and uncommitted
changes in them are handled per `jgit.dirtyWorkingTree` like those in the project folder. The `jgit.ignore` patterns
apply to these paths as well; patterns with a `/` at the start or in the middle (e.g. `/docs` or `web/dist`) are
matched from the repository root, not the project folder. Relative `jgit.additionalPaths` entries are resolved against
the project folder, so configure the option in the project that needs it. Paths inside submodules are not supported.

```xml
<configuration>
    <jgit.additionalPaths>../../web-sources</jgit.additionalPaths>
</configuration>
```

### Surefire 3.6.0: JUnit 4 and TestNG tests are executed via the JUnit Platform

Tycho now uses Maven Surefire 3.6.0 which has removed its dedicated JUnit 3, JUnit 4 and TestNG providers in favour of one
unified [JUnit Platform provider](https://maven.apache.org/surefire/maven-surefire-plugin/whats-new-3-6-0.html).
Tycho follows this change, which has the following consequences for `eclipse-test-plugin` projects and `tycho-surefire-plugin`:

- JUnit 4 (and JUnit 3 style) tests are now executed by the JUnit Platform using the JUnit Vintage engine.
  The target platform must therefore provide the JUnit Platform (`org.junit.platform.launcher`) and the JUnit Vintage engine
  (`org.junit.vintage.engine`, version 5.x), as it is the case for all Eclipse releases since a long time. JUnit 4.12 or higher is required.
- TestNG tests are now executed by the JUnit Platform using the [TestNG Engine for the JUnit Platform](https://github.com/junit-team/testng-engine).
  The target platform must therefore provide the JUnit Platform (`org.junit.platform.launcher`). TestNG 6.14.3 or higher is required,
  it must be available as bundle `org.testng` (e.g. TestNG 7.x from Maven Central) as before.
- The `suiteXmlFiles` parameter of `tycho-surefire-plugin` is not supported anymore and is ignored (with a warning), TestNG test classes
  are discovered using the `includes`/`excludes` patterns instead.
- The `groups` and `excludedGroups` parameters now refer to JUnit 4 categories, JUnit 5 tags or TestNG groups depending on the
  selected test framework provider.

### new `tycho-p2-extras:p2-manager` mojo for managing P2 update sites

The new `tycho-p2-extras:p2-manager` goal provides a convenient way to maintain, update, and manage the integrity of public update sites. This mojo wraps the [P2 Manager application from JustJ Tools](https://eclipse.dev/justj/?page=tools) and makes it much easier to use compared to the previous approach using the eclipse-run goal.

The P2 Manager helps with:
- Promoting builds to update sites (nightly, milestone, or release)
- Generating composite repositories
- Managing repository history and retention policies
- Creating browsable HTML pages for your update sites
- Maintaining repository integrity

```xml
<plugin>
    <groupId>org.eclipse.tycho.extras</groupId>
    <artifactId>tycho-p2-extras-plugin</artifactId>
    <version>${tycho-version}</version>
    <executions>
        <execution>
            <id>promote-build</id>
            <goals>
                <goal>p2-manager</goal>
            </goals>
            <configuration>
                <root>${project.build.directory}/updatesite</root>
                <promote>file:${project.build.directory}/repository</promote>
                <timestamp>${maven.build.timestamp}</timestamp>
                <type>nightly</type>
            </configuration>
        </execution>
    </executions>
</plugin>
```

### new `tycho-test-plugin` for unified testing of OSGi bundles

Historically Tycho has provided something similar to [maven-surefire-plugin](https://maven.apache.org/surefire/maven-surefire-plugin/) and also actually using it internally.
This was to give a kind of "like maven" and as surefire is acting as an abstraction over different test-engines and offering a unified configuration, but this has had its shortcomings:

- surefire was never designed to run inside OSGi so we have to use several kinds of workarounds to mitigate for that fact
- as we need special setup and consideration, we never really extended the surefire mojo and only emulated to be similar to maven-surefire-plugin settings leading to slight diverging over time
- due to the design we often are bound to the specific test framework by a so called "provider" that helps in setting things up so it plays well with OSGi requirements and surefire demands
- In the meanwhile there are other techniques like junit-platform that offer similar features like surefire (e.g. the abstraction of test engines) or better integrate into OSGi (e.g. bnd-testing framework) and new features have to be implemented that are often missing.

This now introduces a new `tycho-test-plugin` to make clear it is no longer bound to surefire and open it up for a more unified testing of OSGi bundles, e.g. we might offer different implementations.

#### the new `tycho-test:junit-platform` mojo

With that new approach we now support a new `tycho-test:junit-platform` that integrates the [tests-console-launcher](https://docs.junit.org/current/user-guide/#running-tests-console-launcher) into any OSGi Framework
what has several advantages over the previous approaches:

1. As we are calling it via a commandline interface, this now makes Tycho completely independent from the used junit-framework version
2. A better and more natural integration of selecting test-engines in the pom.xml or with the target platform
3. You can use any of the junit provided test engines or new features that might be added

You can find a demo project [here}(https://github.com/eclipse-tycho/tycho/tree/main/demo/testing/junit-platform).

### new `tycho-wrap:verify` to test a maven-project with a generated manifest can resolve

A common way to ensure compatibility and integration of java libraries is to enable the generation of an OSGi manifest automatically.
As one can not expect such project to be OSGi experts there is often a problem that these do not feel comfortable with adding such without any mean to validate the outcome.
Also it is often not obvious when using a new dependency if this would hinder integration with OSGi or to ensure the actual result is usable without complex and hard to maintain full
blown integration-test scenarios that project hardly can handle over a long time.

This now introduces a new `tycho-wrap:verify` mojo that tries to fill the gap here between full integration testing and a basic validation with the intention to give clear hint how to handle issues.

```xml
<plugin>
    <groupId>org.eclipse.tycho</groupId>
    <artifactId>tycho-wrap-plugin</artifactId>
    <version>${tycho-version}</version>
    <executions>
        <execution>
            <goals>
                <goal>verify</goal>
            </goals>
            <phase>verify</phase>
        </execution>
    </executions>
</plugin>
```

A very important part here is that it is possible to ignore problems (either temporary or permanent) so it never completely blocks further development:

```xml
<execution>
    <goals>
        <goal>verify</goal>
    </goals>
    <phase>verify</phase>
    <configuration>
    <ignored>
        <!-- This is currently not an OSGi bundle, we would need help from other to resolve the problem, so please feel free to suggest ways to fix this -->
        <ignore>Import-Package: x.y.z</ignore>
        <!-- We are working on this, will be fixed in next release cycle -->
        <ignore>Import-Package: work.in.progress</ignore>
    </ignored>
    </configuration>
</execution>
```

This has likely to improve over time when we find new issues, or get feedback from users!

### new `tycho-sbom:generator mojo` to create SBOM from existing products

While creating SBOMs for individual reactor projects is [already possible](https://github.com/eclipse-tycho/tycho/blob/tycho-5.0.x/RELEASE_NOTES.md#support-for-cyclonedx-maven-plugin)
It is often more useful to generate one for an actual deployed product, as these can be extended afterwards. Also there are some short comings when it comes to identify licenses.

There is currently an [eclipse tool](https://github.com/eclipse-cbi/p2repo-sbom/blob/main/docs/index.md) in development that allows feed with a product and then gathers a lot of
information from different sources (e.g. maven central, clearly defined, ...) and generates a SBOM from that.

Tycho now supports calling this tool from CLI (e.g. `mvn org.eclipse.tycho:tycho-sbom-plugin:6.0.0-SNAPSHOT:generator -Dinstallations=<some folder>`) or as part of a maven build:


```xml
<plugin>
    <groupId>org.eclipse.tycho</groupId>
    <artifactId>tycho-sbom-plugin</artifactId>
    <version>${tycho-version}</version>
    <executions>
      <execution>
        <id>generate-sbom</id>
        <goals>
          <goal>generator</goal> 
        </goals>
        <configuration>
            <installations>${project.build.directory}/target/myproducts</installations>
        </configuration>
      </execution>
    </executions>
</plugin>
```

### new `tycho-dependency-tools:usage` mojo to analyze target platform dependency usage

Managing target platform dependencies can be challenging, especially when it comes to identifying which dependencies are actually needed versus which can be removed.
The new `tycho-dependency-tools:usage` mojo helps solve this problem by analyzing the actual usage of dependencies from target platform definitions across all projects in the reactor.

This mojo compares the content of target definitions against what is actually used in your projects, making it easy to:
- Identify unused dependencies that can be safely removed
- See which dependencies are used directly versus indirectly (through transitive dependencies)
- Understand the relationship between target platform units and the projects that use them

You can run it from the command line:

```bash
mvn org.eclipse.tycho.extras:tycho-dependency-tools-plugin:6.0.0-SNAPSHOT:usage
```

The mojo supports two report layouts:
- **tree** (default): Organizes units by target file and location with a hierarchical view
- **simple**: One-line-per-unit format

You can switch layouts using the `usage.layout` property:

```bash
mvn org.eclipse.tycho.extras:tycho-dependency-tools-plugin:6.0.0-SNAPSHOT:usage -Dusage.layout=simple
```

For more detailed output showing which projects use each dependency, add the `verbose` flag:

```bash
mvn org.eclipse.tycho.extras:tycho-dependency-tools-plugin:6.0.0-SNAPSHOT:usage -Dverbose=true
```

### Migration Guide 5.x > 6.x


## 5.x

For release notes of the Tycho 5 see [here](https://github.com/eclipse-tycho/tycho/blob/tycho-5.0.x/RELEASE_NOTES.md)

## 4.x

For release notes of the Tycho 4 see [here](https://github.com/eclipse-tycho/tycho/blob/tycho-4.0.x/RELEASE_NOTES.md)

## 3.x

For release notes of the Tycho 3 see [here](https://github.com/eclipse-tycho/tycho/blob/tycho-3.0.x/RELEASE_NOTES.md)

## 2.x

For release notes of the Tycho 2 see [here](https://github.com/eclipse-tycho/tycho/blob/tycho-2.7.x/RELEASE_NOTES.md)