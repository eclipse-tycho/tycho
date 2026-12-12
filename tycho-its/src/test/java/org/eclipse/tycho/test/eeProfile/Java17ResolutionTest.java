/*******************************************************************************
 * Copyright (c) 2021, 2026 IBM Corporation and others.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *    IBM Corporation - initial API and implementation
 *******************************************************************************/
package org.eclipse.tycho.test.eeProfile;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.List;

import org.eclipse.tycho.test.verifier.Verifier;
import org.eclipse.tycho.test.AbstractTychoIntegrationTest;
import org.eclipse.tycho.test.util.P2RepositoryTool;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

public class Java17ResolutionTest extends AbstractTychoIntegrationTest {

	private static File buildResult;

	@BeforeAll
	public static void setUp() throws Exception {
		Verifier verifier = new Java17ResolutionTest().getVerifier("eeProfile.java17", false);
		verifier.executeGoal("verify");
		verifier.verifyErrorFreeLog();
		buildResult = new File(verifier.getBasedir());
	}

	@Test
	public void testProductBuildForJava17() throws Exception {
		// a p2 repository that contains a product for Java 17
		P2RepositoryTool productRepo = P2RepositoryTool.forEclipseRepositoryModule(new File(buildResult, "repository"));
		List<String> jreUnitVersions = productRepo.getUnitVersions("a.jre.javase");
		// Tycho knows Java 11+ profiles only from the JDKs in the Maven toolchains and the
		// running JVM, so this needs a JDK 17 toolchain (as on CI) unless the build runs on 17
		assertTrue(jreUnitVersions.contains("17.0.0"), jreUnitVersions.toString());
	}

}
