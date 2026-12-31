/*******************************************************************************
 * Copyright (c) 2008, 2021 SAP SE and others.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *    SAP SE - added tests; re-write of all previously existing tests
 *    Christoph Läubrich - adjust to new API
 *******************************************************************************/
package org.eclipse.tycho.p2resolver;

import static org.eclipse.tycho.core.test.utils.ResourceUtil.resourceFile;
import static org.eclipse.tycho.p2resolver.ExecutionEnvironmentTestUtils.NOOP_EE_RESOLUTION_HANDLER;
import static org.eclipse.tycho.p2resolver.TargetDefinitionResolverTest.MAIN_BUNDLE;
import static org.eclipse.tycho.p2resolver.TargetDefinitionResolverTest.REFERENCED_BUNDLE_V1;
import static org.eclipse.tycho.p2resolver.TargetDefinitionResolverTest.REFERENCED_BUNDLE_V2;
import static org.eclipse.tycho.test.util.InstallableUnitMatchers.unit;
import static org.eclipse.tycho.test.util.InstallableUnitMatchers.unitWithId;
import static org.eclipse.tycho.test.util.InstallableUnitMatchers.unitWithIdAndVersion;
import static org.hamcrest.CoreMatchers.hasItem;
import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.inject.Inject;
import org.junit.jupiter.api.extension.ExtendWith;
import org.eclipse.tycho.test.util.TychoPlexusExtension;
import org.codehaus.plexus.PlexusContainer;
import org.eclipse.equinox.p2.core.IProvisioningAgent;
import org.eclipse.equinox.p2.metadata.IInstallableUnit;
import org.eclipse.equinox.p2.metadata.IVersionedId;
import org.eclipse.equinox.p2.metadata.VersionedId;
import org.eclipse.sisu.equinox.EquinoxServiceFactory;
import org.eclipse.sisu.osgi.connect.PlexusFrameworkConnectServiceFactory;
import org.eclipse.tycho.ArtifactType;
import org.eclipse.tycho.DefaultArtifactKey;
import org.eclipse.tycho.IDependencyMetadata.DependencyMetadataType;
import org.eclipse.tycho.IRawArtifactFileProvider;
import org.eclipse.tycho.PackagingType;
import org.eclipse.tycho.ReactorProject;
import org.eclipse.tycho.ReactorProjectIdentities;
import org.eclipse.tycho.TargetEnvironment;
import org.eclipse.tycho.core.ee.shared.ExecutionEnvironmentStub;
import org.eclipse.tycho.core.resolver.MavenTargetLocationFactory;
import org.eclipse.tycho.core.resolver.target.DuplicateReactorIUsException;
import org.eclipse.tycho.core.test.utils.ResourceUtil;
import org.eclipse.tycho.p2.publisher.DependencyMetadata;
import org.eclipse.tycho.p2.repository.GAV;
import org.eclipse.tycho.p2.repository.LocalMetadataRepository;
import org.eclipse.tycho.p2.target.facade.TargetPlatformConfigurationStub;
import org.eclipse.tycho.p2resolver.TargetDefinitionResolverTest.TargetDefinitionStub;
import org.eclipse.tycho.p2resolver.TargetDefinitionResolverTest.TestRepositories;
import org.eclipse.tycho.targetplatform.P2TargetPlatform;
import org.eclipse.tycho.targetplatform.TargetDefinition;
import org.eclipse.tycho.targetplatform.TargetDefinitionFile;
import org.eclipse.tycho.targetplatform.TargetPlatformFilter;
import org.eclipse.tycho.targetplatform.TargetPlatformFilter.CapabilityPattern;
import org.eclipse.tycho.targetplatform.TargetPlatformFilter.CapabilityType;
import org.eclipse.tycho.test.util.InstallableUnitUtil;
import org.eclipse.tycho.test.util.LogVerifier;
import org.eclipse.tycho.test.util.ReactorProjectIdentitiesStub;
import org.eclipse.tycho.test.util.ReactorProjectStub;
import org.eclipse.tycho.test.util.TestResolverFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@ExtendWith(TychoPlexusExtension.class)
public class TargetPlatformFactoryTest {

    @Inject
    protected PlexusContainer container;

    private static final ReactorProjectIdentities DUMMY_PROJECT = new ReactorProjectIdentitiesStub("dummy-artifact");

    // the joint artifact provider is tested in integration
    private static final List<IRawArtifactFileProvider> REACTOR_ARTIFACTS = Collections.emptyList();

    @RegisterExtension
    public LogVerifier logVerifier = new LogVerifier();

    @TempDir
    Path tempManager;

    private TargetPlatformConfigurationStub tpConfig;

    private TargetPlatformFactoryImpl subject;

    private PomDependencyCollectorImpl pomDependencyCollector;

    private Path localM2Repo;

    @BeforeEach
    public void setUpSubjectAndContext() throws Exception {
        TestResolverFactory testResolverFactory = new TestResolverFactory(logVerifier.getMavenLogger(),
                logVerifier.getLogger(), container.lookup(IProvisioningAgent.class), container.lookup(MavenTargetLocationFactory.class));
        subject = testResolverFactory.getTargetPlatformFactoryImpl();
        localM2Repo = testResolverFactory.mavenContext.getLocalRepositoryRoot().getAbsoluteFile().toPath();

        tpConfig = new TargetPlatformConfigurationStub();
        tpConfig.setEnvironments(Collections.singletonList(new TargetEnvironment(null, null, null))); // dummy value for target file resolution
        pomDependencyCollector = new PomDependencyCollectorImpl(logVerifier.getLogger(),
                new ReactorProjectStub(newFolder("temp"), "test"), container.lookup(IProvisioningAgent.class));
    }

    @Test
    public void testFinalTargetPlatformNotContainsPreliminaryReactorIU() throws Exception {
        List<ReactorProject> preliminaryReactor = Arrays.asList(createReactorProject("artifactId", "reactor.id", null));
        P2TargetPlatform preliminaryTP = subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER,
                preliminaryReactor);

        // final TP without any reactor content
        P2TargetPlatform finalTP = subject.createTargetPlatformWithUpdatedReactorUnits(preliminaryTP, null,
                REACTOR_ARTIFACTS, pomDependencyCollector);

        assertThat(finalTP.getInstallableUnits(), not(hasItem(unitWithId("reactor.id"))));
    }

    @Test
    public void testFinalTargetPlatformContainsExternalRepoIU() throws Exception {
        tpConfig.addP2Repository(ResourceUtil.resourceFile("repositories/launchers").toURI());
        P2TargetPlatform preliminaryTP = subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER, null);

        P2TargetPlatform finalTP = subject.createTargetPlatformWithUpdatedReactorUnits(preliminaryTP, null,
                REACTOR_ARTIFACTS, pomDependencyCollector);

        assertThat(finalTP.getInstallableUnits(), hasItem(unitWithId("org.eclipse.equinox.launcher")));
    }

    @Test
    public void testFinalTargetPlatformContainsTargetFileIU() {
        tpConfig.addTargetDefinition(targetDefinition(TestRepositories.V1_AND_V2, MAIN_BUNDLE));
        P2TargetPlatform preliminaryTP = subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER, null);

        P2TargetPlatform finalTP = subject.createTargetPlatformWithUpdatedReactorUnits(preliminaryTP, null,
                REACTOR_ARTIFACTS, pomDependencyCollector);

        assertThat(finalTP.getInstallableUnits(),
                hasItem(unit(MAIN_BUNDLE.getId(), MAIN_BUNDLE.getVersion().toString())));
    }

    @Test
    public void testFinalTargetPlatformContainsPomDependencyIU() throws Exception {
        pomDependencyCollector.addArtifactWithExistingMetadata(PomDependencyCollectorTest.artifactWithClassifier(null),
                PomDependencyCollectorTest.existingMetadata());
        P2TargetPlatform preliminaryTP = subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER, null);

        P2TargetPlatform finalTP = subject.createTargetPlatformWithUpdatedReactorUnits(preliminaryTP, null,
                REACTOR_ARTIFACTS, pomDependencyCollector);

        assertThat(finalTP.getInstallableUnits(), hasItem(unitWithId("test.unit")));
    }

    @Test
    public void testFinalTargetPlatformContainsExecutionEnvironmentIU() throws Exception {
        P2TargetPlatform preliminaryTP = subject.createTargetPlatform(tpConfig, ExecutionEnvironmentTestUtils
                .standardEEResolutionHintProvider(new ExecutionEnvironmentStub("J2SE-1.4")), null);

        P2TargetPlatform finalTP = subject.createTargetPlatformWithUpdatedReactorUnits(preliminaryTP, null,
                REACTOR_ARTIFACTS, pomDependencyCollector);

        assertThat(finalTP.getInstallableUnits(), hasItem(unit("a.jre.j2se", "1.4.0")));
    }

    @Test
    public void testFinalTargetPlatformContainsFinalReactorIU() throws Exception {
        P2TargetPlatform preliminaryTP = subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER, null);

        Map<IInstallableUnit, ReactorProjectIdentities> finalUnits = Collections
                .singletonMap(InstallableUnitUtil.createIU("bundle", "1.2.0"), DUMMY_PROJECT);
        P2TargetPlatform finalTP = subject.createTargetPlatformWithUpdatedReactorUnits(preliminaryTP, finalUnits,
                REACTOR_ARTIFACTS, pomDependencyCollector);

        assertThat(finalTP.getInstallableUnits(), hasItem(unit("bundle", "1.2.0")));
    }

    // TODO 372035 test logging for potential bugs in the explicit filters configuration

    @Test
    public void testConfiguredFiltersOnReactorIUsInPreliminaryTP() throws Exception {
        TargetPlatformFilter filter = TargetPlatformFilter.removeAllFilter(
                CapabilityPattern.patternWithoutVersion(CapabilityType.P2_INSTALLABLE_UNIT, "iu.p2.inf"));
        tpConfig.addFilters(Arrays.asList(filter));

        ReactorProject reactorProject = createReactorProject("artifactId", "test.feature.feature.group", "iu.p2.inf");
        P2TargetPlatform preliminaryTP = subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER,
                Collections.singletonList(reactorProject));

        assertThat(preliminaryTP.getInstallableUnits(), hasItem(unitWithId("test.feature.feature.group")));
        assertThat(preliminaryTP.getInstallableUnits(), not(hasItem(unitWithId("iu.p2.inf"))));
    }

    @Test
    public void testConfiguredFiltersOnReactorIUsInFinalTP() throws Exception {
        TargetPlatformFilter filter = TargetPlatformFilter.removeAllFilter(
                CapabilityPattern.patternWithoutVersion(CapabilityType.P2_INSTALLABLE_UNIT, "iu.p2.inf"));
        tpConfig.addFilters(Arrays.asList(filter));
        P2TargetPlatform preliminaryTP = subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER, null);

        Map<IInstallableUnit, ReactorProjectIdentities> finalUnits = new HashMap<>();
        finalUnits.put(InstallableUnitUtil.createIU("test.feature.feature.group"), DUMMY_PROJECT);
        finalUnits.put(InstallableUnitUtil.createIU("iu.p2.inf"), DUMMY_PROJECT);
        P2TargetPlatform finalTP = subject.createTargetPlatformWithUpdatedReactorUnits(preliminaryTP, finalUnits,
                REACTOR_ARTIFACTS, pomDependencyCollector);

        assertThat(finalTP.getInstallableUnits(), hasItem(unitWithId("test.feature.feature.group")));
        assertThat(finalTP.getInstallableUnits(), not(hasItem(unitWithId("iu.p2.inf"))));
    }

    @Test
    public void testConfiguredFiltersOnPomDependencies() throws Exception {
        pomDependencyCollector.addArtifactWithExistingMetadata(PomDependencyCollectorTest.artifactWithClassifier(null),
                PomDependencyCollectorTest.existingMetadata());

        TargetPlatformFilter filter = TargetPlatformFilter.removeAllFilter(
                CapabilityPattern.patternWithoutVersion(CapabilityType.P2_INSTALLABLE_UNIT, "test.unit"));
        tpConfig.addFilters(Arrays.asList(filter));

        P2TargetPlatform preliminaryTP = subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER, null);
        assertThat(preliminaryTP.getInstallableUnits(), not(hasItem(unitWithId("test.unit"))));

        P2TargetPlatform finalTP = subject.createTargetPlatformWithUpdatedReactorUnits(preliminaryTP, null,
                REACTOR_ARTIFACTS, pomDependencyCollector);
        assertThat(finalTP.getInstallableUnits(), not(hasItem(unitWithId("test.unit"))));
    }

    @Test
    public void testRepositoryLoadAfterFrameworkRestart() throws Exception {
        tpConfig.addP2Repository(ResourceUtil.resourceFile("targetresolver/v1_content").toURI());
        subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER, null);

        // stop the OSGi framework like TychoMavenLifecycleParticipant.afterSessionEnd does at the end of a build
        ((PlexusFrameworkConnectServiceFactory) container.lookup(EquinoxServiceFactory.class)).dispose();

        // the next build reuses the factory and loads a repository that is not cached yet
        tpConfig.addP2Repository(ResourceUtil.resourceFile("targetresolver/v2_content").toURI());
        P2TargetPlatform targetPlatform = subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER, null);

        assertThat(targetPlatform.getInstallableUnits(),
                hasItem(unit("trt.bundle.referenced", "2.0.0.201108051319")));
    }

    @Test
    public void testOtherVersionsOfReactorIUsAreFilteredFromExternalContent() throws Exception {
        // contains trt.bundle/1.0.0.201108051343
        tpConfig.addP2Repository(ResourceUtil.resourceFile("targetresolver/v1_content").toURI());

        // reactor artifact produces a unit with same ID
        ReactorProject reactorProject = createReactorProject("artifactId", "trt.bundle/1.5.5.qualifier", null);
        P2TargetPlatform preliminaryTP = subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER,
                Collections.singletonList(reactorProject));

        assertThat(preliminaryTP.getInstallableUnits(), hasItem(unit("trt.bundle", "1.5.5.qualifier")));
        assertThat(preliminaryTP.getInstallableUnits(), not(hasItem(unit("trt.bundle", "1.0.0.201108051343"))));

        Map<IInstallableUnit, ReactorProjectIdentities> finalUnits = Collections.singletonMap(
                InstallableUnitUtil.createIU("trt.bundle", "1.5.5.20140216"), reactorProject.getIdentities());
        P2TargetPlatform finalTP = subject.createTargetPlatformWithUpdatedReactorUnits(preliminaryTP, finalUnits,
                REACTOR_ARTIFACTS, pomDependencyCollector);

        assertThat(finalTP.getInstallableUnits(), hasItem(unit("trt.bundle", "1.5.5.20140216")));
        assertThat(finalTP.getInstallableUnits(), not(hasItem(unit("trt.bundle", "1.0.0.201108051343"))));
    }

    @Test
    public void testIncludeLocalMavenRepo() throws Exception {
        TestResolverFactory factory = new TestResolverFactory(logVerifier.getMavenLogger(), logVerifier.getLogger(),
                container.lookup(IProvisioningAgent.class), container.lookup(MavenTargetLocationFactory.class));
        LocalMetadataRepository localMetadataRepo = factory.getLocalMetadataRepository();
        // add one IU to local repo
        localMetadataRepo.addInstallableUnit(InstallableUnitUtil.createIU("locallyInstalledIU", "1.0.0"),
                new GAV("test", "foo", "1.0.0"));
        subject = factory.getTargetPlatformFactoryImpl();
        Collection<IInstallableUnit> iusIncludingLocalRepo = subject
                .createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER, null).getInstallableUnits();
        tpConfig.setIgnoreLocalArtifacts(true);
        Collection<IInstallableUnit> iusWithoutLocalRepo = subject
                .createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER, null).getInstallableUnits();
        Set<IInstallableUnit> retainedIUs = new HashSet<>(iusIncludingLocalRepo);
        retainedIUs.removeAll(iusWithoutLocalRepo);
        assertEquals(1, retainedIUs.size());
        assertEquals("locallyInstalledIU", retainedIUs.iterator().next().getId());
    }

    @Test
    public void testMultipleIndependentlyResolvedTargetFiles() throws Exception {
        tpConfig.addTargetDefinition(plannerTargetDefinition(TestRepositories.V1, REFERENCED_BUNDLE_V1));
        tpConfig.addTargetDefinition(plannerTargetDefinition(TestRepositories.V2, REFERENCED_BUNDLE_V2));
        P2TargetPlatform tp = subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER, null);
        // platforms must have been resolved in two planner calls because otherwise the singleton bundles would have collided

        assertThat(tp.getInstallableUnits(), hasItem(unitWithIdAndVersion(REFERENCED_BUNDLE_V1)));
        assertThat(tp.getInstallableUnits(), hasItem(unitWithIdAndVersion(REFERENCED_BUNDLE_V2)));
    }

    @Test
    public void testDuplicateReactorUnits() throws Exception {
        List<ReactorProject> reactorProjects = new ArrayList<>();
        reactorProjects.add(createReactorProject("project1", "unit.a", "unit.b"));
        reactorProjects.add(createReactorProject("project2", "unit.b", null));
        assertThrows(DuplicateReactorIUsException.class, () -> subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER, reactorProjects));
    }

    @Test
    @Disabled("This test don't work because maven provides a 'not real' local repo to the test")
    public void testMavenArtifactsInTargetDefinitionResolveToMavenPath() throws Exception {
        File targetDefinition = resourceFile("targetresolver/mavenDep.target");
        tpConfig.addTargetDefinition(TargetDefinitionFile.read(targetDefinition));
        P2TargetPlatform targetPlatform = subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER, List.of());
        File artifactLocation = targetPlatform.getArtifactLocation(
                new DefaultArtifactKey(ArtifactType.TYPE_ECLIPSE_PLUGIN, "org.apache.commons.logging", "1.2.0"));
        assertNotNull(artifactLocation);
        Path p2ArtifactPath = artifactLocation.toPath();
        assertTrue(p2ArtifactPath.startsWith(localM2Repo));
    }

    @Test
    public void testUnitsWithVersionRangeAndNoVersionInTargetDefinition() throws Exception {
        File targetDefinition = resourceFile("targetresolver/versionRanges.target");
        tpConfig.addTargetDefinition(TargetDefinitionFile.read(targetDefinition));
        P2TargetPlatform tp = subject.createTargetPlatform(tpConfig, NOOP_EE_RESOLUTION_HANDLER, List.of());
        Set<IInstallableUnit> ius = tp.getInstallableUnits();
        assertThat(ius, hasItem(unitWithIdAndVersion(new VersionedId("jakarta.activation-api", "2.1.3"))));
        assertThat(tp.getInstallableUnits(),
                hasItem(unitWithIdAndVersion(new VersionedId("jakarta.inject.jakarta.inject-api", "1.0.5"))));
    }

    private static TargetDefinition plannerTargetDefinition(TestRepositories repository, IVersionedId unit) {
        TargetDefinition.Location location = new TargetDefinitionResolverIncludeModeTest.PlannerLocationStub(repository,
                unit);
        return new TargetDefinitionStub(Collections.singletonList(location));
    }

    private static TargetDefinition targetDefinition(TestRepositories repository, IVersionedId unit) {
        TargetDefinition.Location location = new TargetDefinitionResolverTest.LocationStub(repository, unit);
        return new TargetDefinitionStub(Collections.singletonList(location));
    }

    private ReactorProject createReactorProject(String artifactId, String primaryUnitId, String secondaryUnitId) {
        return createReactorProject(artifactId, asArrayUnlessNull(primaryUnitId), asArrayUnlessNull(secondaryUnitId));
    }

    private String[] asArrayUnlessNull(String string) {
        return string == null ? null : new String[] { string };
    }

    private ReactorProject createReactorProject(String artifactId, String[] primaryUnitIds, String[] secondaryUnitIds) {
        File basedir = new File("tychotestdummy"); // not dereferenced in the code under test, so the path doesn't need to exist
        ReactorProjectStub result = new ReactorProjectStub(basedir, artifactId);
        result.setPackagingType(PackagingType.TYPE_ECLIPSE_PLUGIN);

        DependencyMetadata dependencyMetadata = new DependencyMetadata();
        dependencyMetadata.setDependencyMetadata(DependencyMetadataType.SEED, createUnits(primaryUnitIds));
        dependencyMetadata.setDependencyMetadata(DependencyMetadataType.RESOLVE, createUnits(secondaryUnitIds));
        result.setDependencyMetadata(dependencyMetadata);
        return result;
    }

    private static List<IInstallableUnit> createUnits(String[] unitIds) {
        if (unitIds == null) {
            return Collections.emptyList();
        } else {
            List<IInstallableUnit> result = new ArrayList<>();
            for (String unitId : unitIds) {
                result.add(InstallableUnitUtil.createIU(unitId));
            }
            return result;
        }
    }


    private File newFolder(String path) throws IOException {
        return Files.createDirectories(tempManager.resolve(path)).toFile();
    }
}
