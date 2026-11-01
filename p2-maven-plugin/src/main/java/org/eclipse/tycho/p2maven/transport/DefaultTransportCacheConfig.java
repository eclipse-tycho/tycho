/*******************************************************************************
 * Copyright (c) 2022 Christoph Läubrich and others.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *    Christoph Läubrich - initial API and implementation
 *******************************************************************************/
package org.eclipse.tycho.p2maven.transport;

import java.io.File;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import org.apache.maven.execution.MavenSession;
import org.eclipse.aether.transfer.TransferListener;
import org.eclipse.tycho.TychoConstants;
import org.eclipse.tycho.p2maven.helper.MavenSessionHelper;

@Named
@Singleton
public class DefaultTransportCacheConfig implements TransportCacheConfig {

	private static final boolean DEBUG_REQUESTS = Boolean.getBoolean("tycho.p2.transport.debug");

	@Inject
	private MavenSessionHelper sessionHelper;

	private volatile File createdCacheLocation;

	@Override
	public boolean isOffline() {
		MavenSession session = sessionHelper.getSession();
		return session != null && session.isOffline();
	}

	@Override
	public boolean isUpdate() {
		MavenSession session = sessionHelper.getSession();
		return session != null && session.getRequest().isUpdateSnapshots();
	}

	@Override
	public boolean isInteractive() {
		MavenSession session = sessionHelper.getSession();
		return session != null && session.getRequest().isInteractiveMode() && showTransferProgress(session);
	}

	private boolean showTransferProgress(MavenSession session) {
		// TODO request the -ntp flag to be made available explicitly in
		// MavenExecutionRequest
		TransferListener transferListener = session.getRequest().getTransferListener();
		return transferListener == null
				|| !"QuietMavenTransferListener".equals(transferListener.getClass().getSimpleName());
	}

	@Override
	public File getCacheLocation() {
		File cacheLocation;
		String property = System.getProperty("tycho.p2.transport.cache");
		if (property == null || property.isBlank()) {
			cacheLocation = new File(getLocalRepository(), ".cache/tycho");
		} else {
			cacheLocation = new File(property);
		}
		if (!cacheLocation.equals(createdCacheLocation)) {
			cacheLocation.mkdirs();
			createdCacheLocation = cacheLocation;
		}
		return cacheLocation;
	}

	private File getLocalRepository() {
		MavenSession session = sessionHelper.getSession();
		if (session == null) {
			return TychoConstants.DEFAULT_USER_LOCALREPOSITORY;
		}
		return new File(session.getLocalRepository().getBasedir());
	}

	@Override
	public boolean isDebug() {
		return DEBUG_REQUESTS;
	}

}
