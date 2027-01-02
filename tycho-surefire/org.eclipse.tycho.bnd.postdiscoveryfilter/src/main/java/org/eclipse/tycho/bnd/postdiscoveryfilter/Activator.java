/*******************************************************************************
 * Copyright (c) 2025 Christoph Läubrich and others.
 * This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License 2.0
 * which accompanies this distribution, and is available at
 * https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 *
 * Contributors:
 *    Christoph Läubrich - initial API and implementation
 ******************************************************************************/
package org.eclipse.tycho.bnd.postdiscoveryfilter;

import org.junit.platform.launcher.PostDiscoveryFilter;
import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;

/**
 * Registers the {@link ExcludesPostDiscoveryFilter} as a service, a plain activator is used so no
 * declarative services runtime is required in the test runtime.
 */
public class Activator implements BundleActivator {

	@Override
	public void start(BundleContext context) {
		ExcludesPostDiscoveryFilter filter = new ExcludesPostDiscoveryFilter(
				context.getProperty(ExcludesPostDiscoveryFilter.PROPERTY));
		// the service is unregistered automatically when the bundle stops
		context.registerService(PostDiscoveryFilter.class, filter, null);
	}

	@Override
	public void stop(BundleContext context) {
		// nothing to do
	}
}
