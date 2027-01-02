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

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.junit.platform.engine.FilterResult;
import org.junit.platform.engine.TestDescriptor;
import org.junit.platform.engine.TestSource;
import org.junit.platform.engine.support.descriptor.ClassSource;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.PostDiscoveryFilter;

/**
 * Excludes tests matching comma separated patterns, usually read from the
 * {@value #PROPERTY} framework property. Patterns are formatted like the
 * surefire excludes (e.g. <code>**&#47;MyTest.java</code>), optionally
 * followed by <code>#method</code> to only exclude a single test method.
 */
public class ExcludesPostDiscoveryFilter implements PostDiscoveryFilter {

	public static final String PROPERTY = "tycho.bnd-test.excludes";

	private final List<Exclude> excludes = new ArrayList<>();

	public ExcludesPostDiscoveryFilter(String value) {
		if (value != null) {
			for (String pattern : value.split(",")) {
				pattern = pattern.trim();
				if (!pattern.isEmpty()) {
					excludes.add(Exclude.parse(pattern));
				}
			}
		}
	}

	@Override
	public FilterResult apply(TestDescriptor descriptor) {
		String className = null;
		String methodName = null;
		Optional<TestSource> source = descriptor.getSource();
		if (source.isPresent()) {
			TestSource testSource = source.get();
			if (testSource instanceof MethodSource) {
				MethodSource method = (MethodSource) testSource;
				className = method.getClassName();
				methodName = method.getMethodName();
			} else if (testSource instanceof ClassSource) {
				className = ((ClassSource) testSource).getClassName();
			}
		}
		if (className != null) {
			String path = className.replace('.', '/');
			for (Exclude exclude : excludes) {
				if (exclude.matches(path, methodName)) {
					return FilterResult.excluded("Excluded by " + exclude.pattern);
				}
			}
		}
		return FilterResult.included(null);
	}

	private static final class Exclude {
		final String pattern;
		final Pattern classPattern;
		final Pattern methodPattern;

		Exclude(String pattern, Pattern classPattern, Pattern methodPattern) {
			this.pattern = pattern;
			this.classPattern = classPattern;
			this.methodPattern = methodPattern;
		}

		static Exclude parse(String pattern) {
			String classPart = pattern;
			String methodPart = null;
			int idx = pattern.indexOf('#');
			if (idx >= 0) {
				classPart = pattern.substring(0, idx);
				methodPart = pattern.substring(idx + 1);
			}
			classPart = classPart.replace('\\', '/').replace('.', '/');
			if (classPart.endsWith("/java") || classPart.endsWith("/class")) {
				classPart = classPart.substring(0, classPart.lastIndexOf('/'));
			}
			if (!classPart.startsWith("**/") && !classPart.contains("/")) {
				classPart = "**/" + classPart;
			}
			return new Exclude(pattern, Pattern.compile(glob(classPart, true)),
					methodPart == null || methodPart.isEmpty() ? null : Pattern.compile(glob(methodPart, false)));
		}

		boolean matches(String classPath, String method) {
			if (!classPattern.matcher(classPath).matches()) {
				return false;
			}
			if (methodPattern == null) {
				return true;
			}
			return method != null && methodPattern.matcher(method).matches();
		}

		private static String glob(String glob, boolean paths) {
			StringBuilder regex = new StringBuilder();
			for (int i = 0; i < glob.length(); i++) {
				char c = glob.charAt(i);
				if (c == '*') {
					if (paths && i + 1 < glob.length() && glob.charAt(i + 1) == '*') {
						i++;
						if (i + 1 < glob.length() && glob.charAt(i + 1) == '/') {
							i++;
							regex.append("(?:.*/)?");
						} else {
							regex.append(".*");
						}
					} else {
						regex.append(paths ? "[^/]*" : ".*");
					}
				} else if (c == '?') {
					regex.append(paths ? "[^/]" : ".");
				} else {
					regex.append(Pattern.quote(String.valueOf(c)));
				}
			}
			return regex.toString();
		}
	}
}
