/*******************************************************************************
 * Copyright (c) 2026 Aleksandar Kurtakov and others.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *    Aleksandar Kurtakov - initial API and implementation
 *******************************************************************************/
package org.eclipse.tycho.bndlib;

import aQute.bnd.build.Workspace;
import aQute.bnd.osgi.Processor;

/**
 * Provides the URL to use for Maven Central to a bnd workspace as the property
 * {@value #PROPERTY}, e.g. for
 * <code>releaseUrl=${def;maven.central.url;https://repo.maven.apache.org/maven2/}</code> of a
 * <code>MavenBndRepository</code>, as bnd does not apply the mirrors from the Maven settings
 * itself.
 */
public final class MavenCentralUrl {

	public static final String PROPERTY = "maven.central.url";

	public static final String REPOSITORY_ID = "central";

	public static final String DEFAULT_URL = "https://repo.maven.apache.org/maven2/";

	private MavenCentralUrl() {
	}

	/**
	 * Sets the property on the parent of the workspace, so a reload of the workspace files keeps
	 * it and a value from the workspace itself still takes precedence. If it replaces a previous
	 * value, the workspace is refreshed, as its plugins might already be configured with that.
	 */
	public static void apply(Workspace workspace, String url) {
		Processor parent = workspace.getParent();
		Processor target = parent != null ? parent : workspace;
		String previous = target.getProperties().getProperty(PROPERTY);
		if (url.equals(previous)) {
			return;
		}
		target.setProperty(PROPERTY, url);
		if (previous != null) {
			workspace.forceRefresh();
		}
	}
}
