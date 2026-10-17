/*******************************************************************************
 * Copyright (c) 2021, 2023 Christoph Läubrich and others.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *     Christoph Läubrich - initial API and implementation
 *******************************************************************************/
package org.eclipse.tycho.test.compiler;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import org.eclipse.tycho.test.verifier.VerificationException;
import org.eclipse.tycho.test.verifier.Verifier;
import org.eclipse.tycho.test.AbstractTychoIntegrationTest;
import org.junit.jupiter.api.Test;

public class CompilerClasspathEntryTest extends AbstractTychoIntegrationTest {

	@Test
	public void testJUnit5ContainerWithoutTarget() throws Exception {
		Verifier verifier = getVerifier("compiler.junitcontainer/junit5-without-target", false, true);
		verifier.executeGoal("test");
		verifier.verifyErrorFreeLog();
		verifier.verifyTextInLog("-- in bundle.test.AdderTest");
		verifier.verifyTextInLog("-- in bundle.test.SubtractorTest");
		verifier.verifyTextInLog("Tests run: 5, Failures: 0, Errors: 0, Skipped: 0");
	}

	@Test
	public void testJUnit5ContainerWithLinkedResources() throws Exception {
		Verifier verifier = getVerifier("compiler.junitcontainer/junit5-with-linked-resources", false, true);
		verifier.executeGoal("test");
		verifier.verifyErrorFreeLog();
		verifier.verifyTextInLog("Compiling 2 source files");
		verifier.verifyTextInLog("-- in bundle.test.AdderTest");
		verifier.verifyTextInLog("-- in bundle.test.SubtractorTest");
		verifier.verifyTextInLog("Tests run: 5, Failures: 0, Errors: 0, Skipped: 0");
	}

	@Test
	public void testJUnit4Container() throws Exception {
		Verifier verifier = getVerifier("compiler.junitcontainer/junit4-in-bundle", true);
		verifier.executeGoal("test");
		verifier.verifyErrorFreeLog();
		verifier.verifyTextInLog("Tests run: 5, Failures: 0, Errors: 0, Skipped: 0");
	}

	@Test
	public void testJUnit4ContainerWithDependencies() throws Exception {
		Verifier verifier = getVerifier("compiler.junitcontainer/junit4-in-bundle-with-dependencies", true);
		verifier.executeGoal("test");
		verifier.verifyErrorFreeLog();
		verifier.verifyTextInLog("Tests run: 5, Failures: 0, Errors: 0, Skipped: 0");
	}

	@Test
	public void testLibEntry() throws Exception {
		Verifier verifier = getVerifier("compiler.libentry/my.bundle", false);
		verifier.executeGoal("compile");
		verifier.verifyErrorFreeLog();
	}

	@Test
	public void testDSComponents() throws Exception {
		Verifier verifier = getVerifier("tycho-ds", true, true);
		// first test to consume from target platform
		verifyDs(verifier);
		// now test consume from maven directly
		verifier.addCliOption("-Pfiltered");
		verifyDs(verifier);
	}

	private void verifyDs(Verifier verifier) throws VerificationException {
		verifier.executeGoals(List.of("clean", "verify"));
		verifier.verifyErrorFreeLog();
		File generated = new File(verifier.getBasedir(), "target/classes/OSGI-INF");
		assertTrue(new File(generated, "tycho.ds.TestComponent.xml").isFile());
		assertFalse(new File(generated, "tycho.ds.TestComponent2.xml").isFile());
	}

	@Test
	public void testTransitiveDSComponents() throws Exception {
		Verifier verifier = getVerifier("tycho-ds-dependency", true, true);
		verifier.executeGoals(List.of("clean", "verify"));
		verifier.verifyErrorFreeLog();
		Path generated = Path.of(verifier.getBasedir(), "plugin.a/target/classes/OSGI-INF");
		assertTrue(Files.isRegularFile(generated.resolve("foo.bar.MyComponent.xml")));
	}

	@Test
	public void testComponentPropertyTypeFromReactorBundle() throws Exception {
		Verifier verifier = getVerifier("tycho-ds-reactor-property-type", true, true);
		verifier.executeGoals(List.of("clean", "verify"));
		verifier.verifyErrorFreeLog();
		Path generated = Path.of(verifier.getBasedir(), "plugin.b/target/classes/OSGI-INF/foo.b.FlavoredComponent.xml");
		assertTrue(Files.isRegularFile(generated));
		assertTrue(Files.readString(generated).contains("name=\"flavor\""));
	}

	@Test
	public void testOSGiAnnotations() throws Exception {
		Verifier verifier = getVerifier("compiler.annotations", false, true);
		verifier.executeGoal("verify");
		verifier.verifyErrorFreeLog();
		File dependencies = new File(verifier.getBasedir(), "target/dependencies-list.txt");
		assertTrue(dependencies.isFile(), dependencies.getAbsoluteFile() + " not found!");
		List<String> lines = Files.readAllLines(dependencies.toPath());
		String collect = lines.stream().collect(Collectors.joining(",\r\n"));
		assertTrue(lines.stream().anyMatch(s -> s.contains("org.osgi.service.component.annotations")),
				"org.eclipse.osgi.services not found in dependencies: " + collect);
		assertTrue(lines.stream().anyMatch(s -> s.contains("org.osgi.annotation.bundle")),
				"org.osgi.annotation.bundle not found in dependencies: " + collect);
		assertTrue(lines.stream().anyMatch(s -> s.contains("org.osgi.annotation.versioning")),
				"org.osgi.annotation.versioning not found in dependencies: " + collect);
	}

	@Test
	public void testImplicitJDTAnnotations() throws Exception {
		Verifier verifier = getVerifier("compiler.annotations", false, true);
		verifier.executeGoal("verify");
		verifier.verifyErrorFreeLog();
		File dependencies = new File(verifier.getBasedir(), "target/dependencies-list.txt");
		assertTrue(dependencies.isFile(), dependencies.getAbsoluteFile() + " not found!");
		List<String> lines = Files.readAllLines(dependencies.toPath());
		String collect = lines.stream().collect(Collectors.joining(",\r\n"));
		assertTrue(lines.stream().anyMatch(s -> s.contains("org.eclipse.jdt.annotation")),
				"org.eclipse.osgi.services not found in dependencies: " + collect);
	}

	@Test
	public void testIgnoreOptionalProblems() throws Exception {
		Verifier verifier = getVerifier("compiler.ignoreWarnings", false, true);
		verifier.executeGoal("compile");
		verifier.verifyErrorFreeLog();
	}
}
