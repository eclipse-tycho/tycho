/*******************************************************************************
 * Copyright (c) 2021, 2026 Red Hat Inc.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/
package org.eclipse.tycho.plugins.p2.repository;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.maven.artifact.repository.ArtifactRepository;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugins.annotations.Component;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.eclipse.tycho.FileLockService;
import org.eclipse.tycho.p2.tools.FacadeException;
import org.eclipse.tycho.p2.tools.mirroring.facade.MirrorApplicationService;

/**
 * Modify the artifact metadata of the provided p2 repository by adding extra mapping rules for
 * artifacts the can be resolved to Maven repositories so the URL under Maven repository is used for
 * fetching and artifact is not duplicated inside this repo.
 */
@Mojo(name = "remap-artifacts-to-m2-repo", defaultPhase = LifecyclePhase.PREPARE_PACKAGE, threadSafe = true)
public class RemapArtifactToMavenRepositoriesMojo extends AbstractRepositoryMojo {

    @Component
    MirrorApplicationService mirrorApp;
    @Component
    private FileLockService fileLockService;

    @Override
    public void execute() throws MojoExecutionException, MojoFailureException {
        File location = getAssemblyRepositoryLocation();
        try (var locking = fileLockService.lockVirtually(location)) {
            mirrorApp.addMavenMappingRules(location, getMavenRepositories());
        } catch (IOException | FacadeException e) {
            throw new MojoExecutionException(e.getMessage(), e);
        }
    }

    /**
     * The mapping rules end up in the published repository, so they must point to the repositories
     * declared by the project and not to a mirror from the settings of the building machine. Whether
     * an artifact is available is still checked through the mirror, as the original repository might
     * not be reachable (or rate limited) from there. Only if a mirror stands in for several
     * repositories, the originals are checked directly, as the mirror can't tell which of them
     * provides the artifact.
     */
    private Map<URI, URI> getMavenRepositories() {
        Map<URI, URI> repositories = new LinkedHashMap<>();
        for (ArtifactRepository repository : getProject().getRemoteArtifactRepositories()) {
            List<ArtifactRepository> mirrored = repository.getMirroredRepositories();
            if (mirrored == null || mirrored.isEmpty()) {
                addRepository(repositories, repository, repository);
            } else if (mirrored.size() == 1) {
                addRepository(repositories, mirrored.get(0), repository);
            } else {
                mirrored.forEach(original -> addRepository(repositories, original, original));
            }
        }
        return repositories;
    }

    private static void addRepository(Map<URI, URI> repositories, ArtifactRepository repository,
            ArtifactRepository checkRepository) {
        if (repository.getLayout() != null && "default".equals(repository.getLayout().getId())) {
            repositories.putIfAbsent(URI.create(repository.getUrl()), URI.create(checkRepository.getUrl()));
        }
    }
}
