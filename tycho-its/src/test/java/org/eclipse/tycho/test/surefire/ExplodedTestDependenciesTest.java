/*******************************************************************************
 * Copyright (c) 2008, 2026 Sonatype Inc. and others.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *    Sonatype Inc. - initial API and implementation
 *******************************************************************************/
package org.eclipse.tycho.test.surefire;

import java.io.File;

import org.eclipse.tycho.test.verifier.Verifier;
import org.eclipse.tycho.test.AbstractTychoIntegrationTest;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

public class ExplodedTestDependenciesTest extends AbstractTychoIntegrationTest {

	@Test
	public void testLocalMavenRepository() throws Exception {
		// project that marks org.apache.ant as "exploded" (unpacked) for the test
		// runtime -> supported since TYCHO-340
		Verifier v01 = getVerifier("surefire.bundleUnpack");
		v01.executeGoal("install");
		v01.verifyErrorFreeLog();
		// TODO this is only an indirect test; it should test that the bundles nested
		// jars are accessible as file URLs
		File plugins = new File(v01.getBasedir(), "tycho340.test/target/work/plugins");
		File[] antHomes = plugins.listFiles(f -> f.isDirectory() && f.getName().startsWith("org.apache.ant_"));
		Assertions.assertNotNull(antHomes, plugins + " does not exist");
		Assertions.assertEquals(1, antHomes.length, "org.apache.ant should be unpacked in " + plugins);
	}

}
