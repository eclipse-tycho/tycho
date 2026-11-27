/*******************************************************************************
 * Copyright (c) 2023, 2026 Christoph Läubrich and others.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *    Christoph Läubrich - inital API and implementation
 *******************************************************************************/
package org.eclipse.tycho.test.p2Repository;

import static org.eclipse.equinox.p2.repository.IRepository.ENABLED;
import static org.eclipse.equinox.p2.repository.IRepository.TYPE_ARTIFACT;
import static org.eclipse.equinox.p2.repository.IRepository.TYPE_METADATA;
import static org.eclipse.tycho.test.util.ResourceUtil.P2Repositories.ECLIPSE_342;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.Set;

import org.eclipse.tycho.test.verifier.Verifier;
import org.eclipse.tycho.test.AbstractTychoIntegrationTest;
import org.eclipse.tycho.test.util.P2RepositoryTool;
import org.eclipse.tycho.test.util.P2RepositoryTool.RepositoryReference;
import org.junit.jupiter.api.Test;

public class RepositoryIncludeTest extends AbstractTychoIntegrationTest {

	@Test
	public void testFilterProvided() throws Exception {
		Verifier verifier = getVerifier("p2Repository.filter", false, true);
		verifier.addCliOption("-De342-url=" + ECLIPSE_342.toString());
		verifier.executeGoal("package");
		verifier.verifyErrorFreeLog();
		P2RepositoryTool p2Repo = P2RepositoryTool
				.forEclipseRepositoryModule(new File(verifier.getBasedir(), "repository"));
		p2Repo.getUniqueIU("bundle");
		p2Repo.assertNumberOfUnits(1, u -> u.id().equals("a.jre.javase") || u.id().endsWith(".test.category"));
		assertTrue(p2Repo.findBundleArtifact("bundle").isPresent(), "Bundle artifact not found!");
		p2Repo.assertNumberOfBundles(1);
		p2Repo.assertNumberOfFeatures(0);
		// the reference from the pom is only kept if it provides content of the repository, so this makes sure the
		// dependencies were included and then filtered, not left out
		String e342 = ECLIPSE_342.toString().replaceAll("/$", "");
		assertEquals(
				Set.of(new RepositoryReference(e342, TYPE_METADATA, ENABLED),
						new RepositoryReference(e342, TYPE_ARTIFACT, ENABLED)),
				Set.copyOf(p2Repo.getAllRepositoryReferences()));
	}

}
