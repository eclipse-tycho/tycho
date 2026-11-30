/*******************************************************************************
 * Copyright (c) 2022 Hannes Wellmann and others.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *     Hannes Wellmann - initial API and implementation
 *******************************************************************************/

package org.eclipse.tycho.test.packaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.stream.Stream;

import org.apache.maven.it.Verifier;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.tycho.test.AbstractTychoIntegrationTest;
import org.junit.jupiter.api.Test;

public class BuildQualifierTest extends AbstractTychoIntegrationTest {

	@Test
	public void testBuildQualifierMojoWithJGitTimestamp_jarPackagingType() throws Exception {
		Verifier verifier = getVerifier("/packaging.build-qualifier/jar-packaging", false);
		verifier.executeGoal("generate-sources");
		verifier.verifyErrorFreeLog();

		Path basedir = Path.of(verifier.getBasedir());
		Path buildQualifierFile = basedir.resolve(Path.of("target", "build-qualifier"));
		assertNotEquals("", Files.readString(buildQualifierFile));
	}

	@Test
	public void testJGitTimestampFollowsAdditionalPaths() throws Exception {
		Verifier verifier = getVerifier("/packaging.build-qualifier/jgit-additional-paths", false);
		Path basedir = Path.of(verifier.getBasedir());
		// a repository of its own, in which only the web sources changed after the bundle
		try (Repository repository = new FileRepositoryBuilder().setWorkTree(basedir.toFile())
				.setGitDir(basedir.resolve(".git").toFile()).build(); Git git = new Git(repository)) {
			repository.create();
			git.add().addFilepattern(".").call();
			commit(git, "2024-01-01T10:00:00Z");
			Files.writeString(basedir.resolve("web/index.html"), "changed web view");
			git.add().addFilepattern("web").call();
			commit(git, "2024-02-01T10:00:00Z");
		}
		// git stores its objects read-only, which on Windows keeps the next run from replacing this copy
		try (Stream<Path> files = Files.walk(basedir.resolve(".git"))) {
			files.forEach(file -> file.toFile().setWritable(true));
		}
		Path buildQualifierFile = basedir.resolve("bundle/target/build-qualifier");

		verifier.executeGoal("process-resources");
		verifier.verifyErrorFreeLog();
		assertEquals("changed web view", Files.readString(basedir.resolve("bundle/target/classes/web/index.html")),
				"the bundle ships the changed web sources");
		assertEquals("202401011000", Files.readString(buildQualifierFile).strip(),
				"without the option, the qualifier stays at the bundle's own last commit");

		verifier.addCliOption("-Dweb.path=../web");
		verifier.executeGoal("process-resources");
		verifier.verifyErrorFreeLog();
		assertEquals("202402011000", Files.readString(buildQualifierFile).strip(),
				"with the option, the qualifier follows the commit that changed the web sources");
	}

	private static void commit(Git git, String time) throws Exception {
		PersonIdent ident = new PersonIdent("Tycho", "tycho@example.org", Instant.parse(time), ZoneOffset.UTC);
		git.commit().setSign(false).setNoVerify(true).setMessage("commit at " + time).setAuthor(ident)
				.setCommitter(ident).call();
	}

}
