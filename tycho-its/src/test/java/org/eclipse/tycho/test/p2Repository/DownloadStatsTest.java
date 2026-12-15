/*******************************************************************************
 * Copyright (c) 2018, 2026 Red Hat Inc. and others.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *    Mickael Istria (Red Hat Inc.) - initial API and implementation
 *******************************************************************************/
package org.eclipse.tycho.test.p2Repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.jar.JarFile;

import org.eclipse.tycho.test.verifier.Verifier;
import org.eclipse.tycho.test.AbstractTychoIntegrationTest;
import org.eclipse.tycho.test.util.ResourceUtil.P2Repositories;
import org.junit.jupiter.api.Test;

import eu.maveniverse.domtrip.Document;
import eu.maveniverse.domtrip.Element;

public class DownloadStatsTest extends AbstractTychoIntegrationTest {

	@Test
	public void testNoDownloadStatsByDefault() throws Exception {
		Verifier verifier = getVerifier("p2Repository.reactor", false);
		verifier.addCliOption("-De352-repo=" + P2Repositories.ECLIPSE_352.toString());

		verifier.executeGoal("package");
		verifier.verifyErrorFreeLog();
		File artifactXml = new File(verifier.getBasedir(), "eclipse-repository/target/repository/artifacts.xml");
		assertTrue(captureDownloadStatsFromArtifactsXML(artifactXml, null).isEmpty());
	}

	@Test
	public void testDownloadStatsAddedUponProperty() throws Exception {
		Verifier verifier = getVerifier("p2Repository.reactor", false);
		verifier.addCliOption("-De352-repo=" + P2Repositories.ECLIPSE_352.toString());
		verifier.addCliOption("-Dtycho.generateDownloadStatsProperty=true");

		verifier.executeGoal("package");
		verifier.verifyErrorFreeLog();
		File artifactXml = new File(verifier.getBasedir(), "eclipse-repository/target/repository/artifacts.xml");
		assertEquals(4, captureDownloadStatsFromArtifactsXML(artifactXml, null).size());
	}

	public static List<String> captureDownloadStatsFromArtifactsJar(JarFile artifactJar,
			Predicate<Element> elementFilter) throws IOException, FileNotFoundException {
		List<String> downloadStats = new ArrayList<>();
		try (InputStream stream = artifactJar.getInputStream(artifactJar.getJarEntry("artifacts.xml"))) {
			downloadStats.addAll(captureDownloadStatsFromArtifactsXml(Document.of(stream), elementFilter));
		}
		return downloadStats;
	}

	private static List<String> captureDownloadStatsFromArtifactsXml(Document document,
			Predicate<Element> elementFilter) {
		if (elementFilter == null) {
			elementFilter = _ -> true;
		}
		List<String> downloadStats = new ArrayList<>();
		for (Element element : document.root().childElement("artifacts").orElse(null).childElements("artifact")
				.toList()) {
			if (elementFilter.test(element)) {
				for (Element property : element.childElement("properties").orElse(null).childElements("property")
						.toList()) {
					if (property.attribute("name").equals("download.stats")) {
						downloadStats.add(property.attribute("value"));
					}
				}
			}
		}
		return downloadStats;
	}

	private static List<String> captureDownloadStatsFromArtifactsXML(File artifactsXml,
			Predicate<Element> elementFilter) {
		return captureDownloadStatsFromArtifactsXml(Document.of(artifactsXml.toPath()), elementFilter);
	}
}
