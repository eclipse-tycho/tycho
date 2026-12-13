/*******************************************************************************
 * Copyright (c) 2026 Sonatype Inc. and others.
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
package org.eclipse.tycho.test.verifier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.eclipse.tycho.test.verifier.Verifier.LogLineOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Covers how {@link Verifier} writes, reads and quotes the log of the forked build, without launching
 * Maven.
 */
class LogHandlingTest {

	@TempDir
	Path dir;

	@Test
	void tailOfAHugeLogReadsOnlyItsEnd() throws Exception {
		Path log = dir.resolve("log.txt");
		try (BufferedWriter writer = Files.newBufferedWriter(log, StandardCharsets.UTF_8)) {
			for (int i = 0; i < 2_000_000; i++) {
				writer.write("[INFO] line " + i + "\n");
			}
		}
		assertTrue(Files.size(log) > 30_000_000L);

		String tail = Verifier.tail(log.toFile());

		String[] lines = tail.split("\n");
		assertEquals(200, lines.length);
		assertEquals("[INFO] line 1999800", lines[0]);
		assertEquals("[INFO] line 1999999", lines[199]);
	}

	@Test
	void tailOfAShortLogIsTheWholeLog() throws Exception {
		Path log = dir.resolve("log.txt");
		Files.writeString(log, "[INFO] first\r\n[ERROR] second\r\n", StandardCharsets.UTF_8);

		assertEquals("[INFO] first\n[ERROR] second", Verifier.tail(log.toFile()));
	}

	@Test
	void tailReplacesBytesThatAreNotUtf8() throws Exception {
		Path log = dir.resolve("log.txt");
		// "café" in windows-1252, as a forked build on Windows wrote it before the output was UTF-8
		Files.write(log, new byte[] { 'c', 'a', 'f', (byte) 0xE9, '\n' });

		assertEquals("caf�", Verifier.tail(log.toFile()));
	}

	@Test
	void logLinesReplaceBytesThatAreNotUtf8() throws Exception {
		Path log = dir.resolve("log.txt");
		// a process that Maven started can write the log in its platform encoding, here windows-1252
		Files.write(log, new byte[] { '[', 'I', 'N', 'F', 'O', ']', ' ', 'c', 'a', 'f', (byte) 0xE9, '\n', '#', '\n',
				'[', 'E', 'R', 'R', 'O', 'R', ']', '\n' });

		assertEquals(List.of("[INFO] caf�", "[ERROR]"), Verifier.readLines(log.toFile()));
	}

	@Test
	void outputAndErrorAreWrittenToTheLogInWholeLines() throws Exception {
		ByteArrayOutputStream log = new ByteArrayOutputStream();
		OutputStream out = new LogLineOutputStream(log);
		OutputStream err = new LogLineOutputStream(log);

		out.write("[INFO] first ".getBytes(StandardCharsets.UTF_8));
		err.write("WARNING: from the JVM\n".getBytes(StandardCharsets.UTF_8));
		out.write("half\n[INFO] last, without a line end".getBytes(StandardCharsets.UTF_8));
		out.close();
		err.close();

		assertEquals("WARNING: from the JVM\n[INFO] first half\n[INFO] last, without a line end",
				log.toString(StandardCharsets.UTF_8));
		// closing the streams leaves the log open
		log.write('!');
	}

	@Test
	void aLineLongerThanTheLimitIsWrittenInParts() throws Exception {
		ByteArrayOutputStream log = new ByteArrayOutputStream();
		OutputStream out = new LogLineOutputStream(log);
		byte[] longLine = new byte[LogLineOutputStream.MAX_LINE_BYTES + 10];
		Arrays.fill(longLine, (byte) 'x');

		out.write(longLine);

		assertEquals(LogLineOutputStream.MAX_LINE_BYTES, log.size());
		out.close();
		assertEquals(longLine.length, log.size());
	}

	@Test
	void tailOfAMissingLogSaysSo() {
		assertTrue(Verifier.tail(new File(dir.toFile(), "missing.txt")).startsWith("(log not readable: "));
	}

	@Test
	void mavenOptsAskForUtf8OutputAndKeepWhatIsThere() {
		assertEquals("-Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8", Verifier.withUtf8Output(null));
		assertEquals("-Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8", Verifier.withUtf8Output(" "));
		assertEquals("-Xmx1g -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8", Verifier.withUtf8Output("-Xmx1g"));
	}
}
