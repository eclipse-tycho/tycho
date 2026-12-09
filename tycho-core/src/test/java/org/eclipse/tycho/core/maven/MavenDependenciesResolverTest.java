/*******************************************************************************
 * Copyright (c) 2022, 2026 Red Hat, Inc. and others.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/
package org.eclipse.tycho.core.maven;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Collection;
import java.util.List;

import javax.inject.Inject;

import org.apache.commons.io.FileUtils;
import org.apache.maven.artifact.repository.ArtifactRepository;
import org.apache.maven.artifact.repository.LegacyLocalRepositoryManager;
import org.apache.maven.bridge.MavenRepositorySystem;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.execution.DefaultMavenExecutionRequestPopulator;
import org.apache.maven.execution.DefaultMavenExecutionResult;
import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.execution.MavenExecutionRequestPopulationException;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.LegacySupport;
import org.apache.maven.project.MavenProject;
import org.apache.maven.repository.internal.MavenRepositorySystemUtils;
import org.apache.maven.settings.Mirror;
import org.apache.maven.settings.Settings;
import org.apache.maven.settings.building.DefaultSettingsBuildingRequest;
import org.apache.maven.settings.building.SettingsBuilder;
import org.codehaus.plexus.PlexusContainer;
import org.codehaus.plexus.PlexusContainerException;
import org.codehaus.plexus.component.repository.exception.ComponentLookupException;
import org.eclipse.aether.DefaultRepositorySystemSession;
import org.eclipse.aether.RepositorySystem;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.util.repository.DefaultMirrorSelector;
import org.eclipse.tycho.MavenArtifactRepositoryReference;
import org.eclipse.tycho.core.DependencyResolutionException;
import org.eclipse.tycho.core.MavenDependenciesResolver;
import org.eclipse.tycho.osgi.configuration.MavenDependenciesResolverConfigurer;
import org.codehaus.plexus.testing.PlexusTest;
import org.junit.jupiter.api.Test;

@PlexusTest
public class MavenDependenciesResolverTest {

    @Inject
    private PlexusContainer container;

    @Test
    public void testResolveCommonsIO() throws DependencyResolutionException, PlexusContainerException,
            ComponentLookupException, MavenExecutionRequestPopulationException, IOException, Exception {
        File localRepo = Files.createTempDirectory("testResolveCommonsIO").toFile();
        
        // Create the Maven execution request
        MavenExecutionRequest request = new DefaultMavenExecutionRequest();
        
        DefaultMavenExecutionRequestPopulator populator = container
                .lookup(DefaultMavenExecutionRequestPopulator.class);
        // honor the settings of the environment (e.g. a mirror of Maven Central on CI)
        populator.populateFromSettings(request, loadSettings());
        // set after the settings, so a <localRepository> there does not override it
        request.setLocalRepositoryPath(localRepo);
        populator.populateDefaults(request);
        container.lookup(MavenRepositorySystem.class).injectMirror(request.getRemoteRepositories(),
                request.getMirrors());
        
        // Create a properly configured repository session using LegacyLocalRepositoryManager
        DefaultRepositorySystemSession baseSession = MavenRepositorySystemUtils.newSession();
        baseSession.setMirrorSelector(createMirrorSelector(request.getMirrors()));
        ArtifactRepository localRepository = request.getLocalRepository();
        RepositorySystemSession repositorySession = LegacyLocalRepositoryManager.overlay(localRepository, baseSession,
                container.lookup(RepositorySystem.class));
        
        // Create session with proper repository system session
        MavenSession session = new MavenSession(container, repositorySession, request, 
                new DefaultMavenExecutionResult());
        session.setCurrentProject(new MavenProject());
        
        container.lookup(LegacySupport.class).setSession(session);
        MavenDependenciesResolverConfigurer resolver = (MavenDependenciesResolverConfigurer) container
                .lookup(MavenDependenciesResolver.class);
        
        // Get the remote repositories from the request
        List<ArtifactRepository> remoteRepos = request.getRemoteRepositories();
        
        Collection<?> deps = resolver.resolve("commons-io", "commons-io", "2.11.0", "jar", null, List.of(),
                Integer.MAX_VALUE, remoteRepos.stream()
                        .map(repo -> new MavenArtifactRepositoryReference() {

                            @Override
                            public String getUrl() {
                                return repo.getUrl();
                            }

                            @Override
                            public String getId() {
                                return repo.getId();
                            }
                        }).map(MavenArtifactRepositoryReference.class::cast)
                        .toList(),
                session);
        assertEquals(1, deps.size(), deps.toString());
        FileUtils.deleteQuietly(localRepo);
    }

    /**
     * Loads the settings Maven itself would use: the global settings of the Maven installation
     * (if <code>maven.home</code> is known) and the user settings.
     */
    private Settings loadSettings() throws Exception {
        DefaultSettingsBuildingRequest settingsRequest = new DefaultSettingsBuildingRequest();
        settingsRequest.setSystemProperties(System.getProperties());
        String mavenHome = System.getProperty("maven.home");
        if (mavenHome != null) {
            settingsRequest.setGlobalSettingsFile(new File(mavenHome, "conf/settings.xml"));
        }
        settingsRequest.setUserSettingsFile(new File(System.getProperty("user.home"), ".m2/settings.xml"));
        return container.lookup(SettingsBuilder.class).build(settingsRequest).getEffectiveSettings();
    }

    private static DefaultMirrorSelector createMirrorSelector(List<Mirror> mirrors) {
        DefaultMirrorSelector selector = new DefaultMirrorSelector();
        for (Mirror mirror : mirrors) {
            selector.add(mirror.getId(), mirror.getUrl(), mirror.getLayout(), false, mirror.isBlocked(),
                    mirror.getMirrorOf(), mirror.getMirrorOfLayouts());
        }
        return selector;
    }
}
