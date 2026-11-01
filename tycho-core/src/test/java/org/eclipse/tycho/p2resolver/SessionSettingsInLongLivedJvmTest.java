/*******************************************************************************
 * Copyright (c) 2026 Contributors to the Eclipse Foundation.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *    Contributors to the Eclipse Foundation - initial API and implementation
 *******************************************************************************/
package org.eclipse.tycho.p2resolver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.inject.Inject;

import org.apache.maven.AbstractMavenLifecycleParticipant;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.execution.DefaultMavenExecutionResult;
import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.LegacySupport;
import org.apache.maven.session.scope.internal.SessionScope;
import org.apache.maven.settings.Server;
import org.codehaus.plexus.PlexusContainer;
import org.eclipse.aether.DefaultRepositorySystemSession;
import org.eclipse.aether.util.repository.DefaultProxySelector;
import org.eclipse.tycho.MavenRepositoryLocation;
import org.eclipse.tycho.MavenRepositorySettings;
import org.eclipse.tycho.MavenRepositorySettings.Credentials;
import org.eclipse.tycho.core.TychoProjectManager;
import org.eclipse.tycho.core.osgitools.BundleReader;
import org.eclipse.tycho.p2maven.helper.ProxyHelper;
import org.eclipse.tycho.p2maven.transport.TransportCacheConfig;
import org.eclipse.tycho.targetplatform.TargetDefinitionFile;
import org.eclipse.tycho.test.util.TychoPlexusExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

/**
 * Singletons survive the session in a JVM that runs several builds (e.g. Maven Daemon). They must
 * use the settings of the current build, not those of the build in which they were created, and
 * must not keep data cached during an earlier build.
 */
@ExtendWith(TychoPlexusExtension.class)
public class SessionSettingsInLongLivedJvmTest {

    private static final URI REPOSITORY_URL = URI.create("https://repo.example.org/p2");

    @Inject
    private PlexusContainer container;

    @Test
    public void testCredentialsOfNextBuild() throws Exception {
        MavenRepositorySettings settings = container.lookup(MavenRepositorySettings.class);
        MavenRepositoryLocation location = new MavenRepositoryLocation("server", REPOSITORY_URL);
        assertNull(settings.getCredentials(location));

        MavenExecutionRequest request = new DefaultMavenExecutionRequest();
        Server server = new Server();
        server.setId("server");
        server.setUsername("user");
        server.setPassword("password");
        request.addServer(server);
        startNextBuild(request, new DefaultRepositorySystemSession());

        Credentials credentials = settings.getCredentials(location);
        assertNotNull(credentials);
        assertEquals("user", credentials.getUserName());
    }

    @Test
    public void testProxyOfNextBuildOnThreadOfPreviousBuild() throws Exception {
        ProxyHelper proxyHelper = container.lookup(ProxyHelper.class);
        assertEquals(Proxy.NO_PROXY, proxyHelper.getProxy(REPOSITORY_URL));
        // like the threads of an HTTP client, this thread is not managed by Maven and outlives the build
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            executor.submit(() -> {
            }).get();

            DefaultRepositorySystemSession repositorySession = new DefaultRepositorySystemSession();
            repositorySession.setProxySelector(new DefaultProxySelector()
                    .add(new org.eclipse.aether.repository.Proxy("http", "proxy.example.org", 8080), null));
            startNextBuild(new DefaultMavenExecutionRequest(), repositorySession);

            Proxy proxy = executor.submit(() -> proxyHelper.getProxy(REPOSITORY_URL)).get();
            assertEquals(Proxy.Type.HTTP, proxy.type());
            InetSocketAddress address = (InetSocketAddress) proxy.address();
            assertEquals("proxy.example.org", address.getHostString());
            assertEquals(8080, address.getPort());
        } finally {
            executor.shutdown();
        }
    }

    @Test
    public void testTransportSettingsOfNextBuild() throws Exception {
        TransportCacheConfig cacheConfig = container.lookup(TransportCacheConfig.class);
        assertFalse(cacheConfig.isOffline());

        MavenExecutionRequest request = new DefaultMavenExecutionRequest();
        request.setOffline(true);
        startNextBuild(request, new DefaultRepositorySystemSession());

        assertTrue(cacheConfig.isOffline());
    }

    @Test
    public void testTargetDefinitionVariablesOfNextBuild() throws Exception {
        TargetDefinitionVariableResolver resolver = container.lookup(TargetDefinitionVariableResolver.class);
        startNextBuild(requestWithUserProperty("repoUrl", "file:/repoA"), new DefaultRepositorySystemSession());
        assertEquals("file:/repoA", resolver.resolve("${system_property:repoUrl}"));

        startNextBuild(requestWithUserProperty("repoUrl", "file:/repoB"), new DefaultRepositorySystemSession());

        assertEquals("file:/repoB", resolver.resolve("${system_property:repoUrl}"));
    }

    private static MavenExecutionRequest requestWithUserProperty(String key, String value) {
        MavenExecutionRequest request = new DefaultMavenExecutionRequest();
        request.getUserProperties().setProperty(key, value);
        return request;
    }

    @Test
    public void testEclipseProjectOfNextBuild(@TempDir Path projectDir) throws Exception {
        TychoProjectManager projectManager = container.lookup(TychoProjectManager.class);
        File basedir = projectDir.toFile();
        assertTrue(projectManager.getEclipseProject(basedir).isEmpty());

        Files.writeString(projectDir.resolve(".project"),
                "<projectDescription><name>created-between-builds</name></projectDescription>");
        startNextBuild(new DefaultMavenExecutionRequest(), new DefaultRepositorySystemSession());

        assertEquals("created-between-builds", projectManager.getEclipseProject(basedir).orElseThrow().getName());
    }

    @Test
    public void testManifestOfNextBuild(@TempDir Path bundleDir) throws Exception {
        BundleReader bundleReader = container.lookup(BundleReader.class);
        Path manifest = bundleDir.resolve("META-INF/MANIFEST.MF");
        Files.createDirectories(manifest.getParent());
        Files.writeString(manifest, manifest("1.0.0"));
        assertEquals("1.0.0", bundleReader.loadManifest(bundleDir.toFile()).getBundleVersion());

        Files.writeString(manifest, manifest("2.0.0"));
        startNextBuild(new DefaultMavenExecutionRequest(), new DefaultRepositorySystemSession());

        assertEquals("2.0.0", bundleReader.loadManifest(bundleDir.toFile()).getBundleVersion());
    }

    private static String manifest(String version) {
        return "Manifest-Version: 1.0\nBundle-ManifestVersion: 2\nBundle-SymbolicName: bundle\nBundle-Version: "
                + version + "\n";
    }

    @Test
    public void testTargetFileOfNextBuild(@TempDir Path dir) throws Exception {
        File targetFile = dir.resolve("test.target").toFile();
        Files.writeString(targetFile.toPath(), targetFile("JavaSE-17"));
        assertEquals("JavaSE-17", TargetDefinitionFile.read(targetFile).getTargetEE());

        Files.writeString(targetFile.toPath(), targetFile("JavaSE-21"));
        startNextBuild(new DefaultMavenExecutionRequest(), new DefaultRepositorySystemSession());

        assertEquals("JavaSE-21", TargetDefinitionFile.read(targetFile).getTargetEE());
    }

    private static String targetFile(String executionEnvironment) {
        return "<target><targetJRE path=\"org.eclipse.jdt.launching.JRE_CONTAINER/"
                + "org.eclipse.jdt.internal.debug.ui.launcher.StandardVMType/" + executionEnvironment
                + "\"/></target>";
    }

    /**
     * Ends the session of the current build and starts a new one, as Maven does for each build.
     */
    @SuppressWarnings("deprecation")
    private void startNextBuild(MavenExecutionRequest request, DefaultRepositorySystemSession repositorySession)
            throws Exception {
        LegacySupport legacySupport = container.lookup(LegacySupport.class);
        container.lookup(AbstractMavenLifecycleParticipant.class, "TychoMavenLifecycleListener")
                .afterSessionEnd(legacySupport.getSession());

        MavenSession session = new MavenSession(container, repositorySession, request,
                new DefaultMavenExecutionResult());
        session.setProjects(List.of());
        SessionScope sessionScope = container.lookup(SessionScope.class);
        sessionScope.exit();
        sessionScope.enter();
        sessionScope.seed(MavenSession.class, session);
        legacySupport.setSession(session);
    }
}
