/*******************************************************************************
 * Copyright (c) 2023, 2026 Christoph Läubrich and others.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *******************************************************************************/
package org.eclipse.tycho.test.resolver;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.List;

import org.eclipse.tycho.test.verifier.Verifier;
import org.eclipse.tycho.test.AbstractTychoIntegrationTest;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

public class ResolverTests extends AbstractTychoIntegrationTest {

	private static final String SDK_42 = "org.eclipse.swt.gtk.linux.x86_64 3.136.0.v20261118-0924";
	private static final String SDK_41 = "org.eclipse.swt.gtk.linux.x86_64 3.135.0.v20260819-1952";
	private static final String SDK_40 = "org.eclipse.swt.gtk.linux.x86_64 3.134.0.v20260515-1429";

	/**
	 * This test case tests a combination that at a first glance looks very simple
	 * but is hard to resolve due to the structure of 'org.eclipse.core.runtime'
	 * bundle. One can force a failure by running the following commandline
	 * 
	 * <pre>
	 * mvn clean install -Dtycho.equinox.resolver.batch.size=1 -Dtycho.equinox.resolver.uses=true
	 * </pre>
	 * 
	 * what then fails with: Bundle was not resolved because of a uses constraint
	 * violation, so this test effectively ensures that the defaults are working
	 * without any special options
	 * 
	 * @throws Exception if anything goes wrong
	 */
	@Test
	public void testUsesConstraintViolations() throws Exception {

		Verifier verifier = getVerifier("resolver.usesConstraintViolations");
		verifier.executeGoal("compile");
		verifier.verifyErrorFreeLog();
	}

	@Test
	public void testMultipleVersionsWithSubstitution() throws Exception {

		Verifier verifier = getVerifier("multiple-gson");
		verifier.executeGoal("package");
		verifier.verifyErrorFreeLog();
	}

	/**
	 * This test case test a combination of plain maven build artifacts (using
	 * felix-bundle-plugin) and tycho eclipse-plugin build artifact.
	 * 
	 * @throws Exception if anything goes wrong
	 */
	@Test
	public void testMixedReactor() throws Exception {

		Verifier verifier = getVerifier("mixed.reactor", false);
		// FIXME see Issue #479 // verifier.executeGoal("compile");
		verifier.executeGoal("package");
		verifier.verifyErrorFreeLog();
	}

	@Test
	public void testMultipleFragmentsOnlyOneIsChoosen() throws Exception {

		Verifier verifier = getVerifier("resolver.multipleDownloads", false, false);
		verifier.executeGoal("compile");
		verifier.verifyErrorFreeLog();
		List<String> lines = verifier.loadFile(verifier.getBasedir(), verifier.getLogFileName(), false);

//        	[INFO] Resolved fragments:
//       		[INFO]  org.eclipse.swt.gtk.linux.x86_64 3.135.0.v20260819-1952
//       		[INFO]  org.eclipse.swt.gtk.linux.x86_64 3.136.0.v20261118-0924
//       		[INFO]  org.eclipse.swt.gtk.linux.x86_64 3.134.0.v20260515-1429
//       		[INFO] ------------------------------------------------------------------------
		boolean startLine = false;
		boolean highestVersionFound = false;
		for (String ansiLine : lines) {
			String line = Verifier.stripAnsi(ansiLine);
			if (startLine) {
				if (line.endsWith("------")) {
					break;
				}
				if (line.endsWith(SDK_40)) {
					fail("3.134 was found but should not be part of the result");
				}
				if (line.endsWith(SDK_41)) {
					fail("3.135 was found but should not be part of the result");
				}
				highestVersionFound |= line.endsWith(SDK_42);
			} else {
				startLine = line.endsWith("Resolved fragments:");
			}
		}
		assertTrue(startLine, "Start line not found!");
		assertTrue(highestVersionFound, "Highest version was not found");
	}

	@Test
	public void testConsiderResolutionWithUsesDirectiveIfVanillaResolutionFails() throws Exception {
		Verifier verifier = getVerifier("resolver.usesNecessary", false, false);
		verifier.executeGoal("compile");
		verifier.verifyErrorFreeLog();
	}

	@Test
	@Disabled
	// Due to technical reasons, the Maven artifact is rebundled during the
	// target-platform phase.
	// Therefore dependency:tree lists it as 'wrapped.com.squareup.okhttp3.okhttp'
	// See https://github.com/eclipse-tycho/tycho/issues/2053
	public void testResolveRebundledMavenDependencies() throws Exception {
		Verifier verifier = getVerifier("target.maven.wrapAsBundle", true);
		verifier.executeGoal("dependency:tree");
		verifier.verifyErrorFreeLog();
		verifier.verifyTextInLog("com.squareup.okhttp3:okhttp:jar:4.10.0:compile");
	}
}
