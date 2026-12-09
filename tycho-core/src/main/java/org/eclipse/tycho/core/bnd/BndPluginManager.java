/*******************************************************************************
 * Copyright (c) 2024, 2026 Christoph Läubrich and others.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *    Christoph Läubrich - initial API and implementation
 *******************************************************************************/
package org.eclipse.tycho.core.bnd;

import java.util.Map;

import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.LegacySupport;
import org.codehaus.plexus.component.annotations.Component;
import org.codehaus.plexus.component.annotations.Requirement;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.repository.MirrorSelector;
import org.eclipse.aether.repository.RemoteRepository;
import org.eclipse.tycho.bndlib.MavenCentralUrl;

import aQute.bnd.build.Workspace;
import aQute.bnd.service.RepositoryPlugin;

/**
 * Manager that collects BndPlugins in the plexus domain and installs them into a workspace
 */
@Component(role = BndPluginManager.class)
public class BndPluginManager {
    @Requirement
    private Map<String, RepositoryPlugin> repositoryPlugins;

    @Requirement
    private LegacySupport legacySupport;

    public void setupWorkspace(Workspace ws) {
        setMavenCentralUrl(ws);
        repositoryPlugins.values().forEach(ws::addBasicPlugin);
        ws.refresh();
    }

    private void setMavenCentralUrl(Workspace ws) {
        MavenSession session = legacySupport.getSession();
        if (session == null || session.getUserProperties().containsKey(MavenCentralUrl.PROPERTY)) {
            // an explicit -Dmaven.central.url is already visible to bnd as a system property
            return;
        }
        MavenCentralUrl.apply(ws, getMavenCentralUrl(session.getRepositorySession()));
    }

    private static String getMavenCentralUrl(RepositorySystemSession repositorySession) {
        if (repositorySession != null) {
            MirrorSelector mirrorSelector = repositorySession.getMirrorSelector();
            if (mirrorSelector != null) {
                RemoteRepository mirror = mirrorSelector.getMirror(
                        new RemoteRepository.Builder(MavenCentralUrl.REPOSITORY_ID, "default", MavenCentralUrl.DEFAULT_URL)
                                .build());
                if (mirror != null) {
                    return mirror.getUrl();
                }
            }
        }
        return MavenCentralUrl.DEFAULT_URL;
    }
}
