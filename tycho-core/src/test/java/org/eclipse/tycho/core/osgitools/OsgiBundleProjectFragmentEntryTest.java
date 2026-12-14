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
package org.eclipse.tycho.core.osgitools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.eclipse.tycho.ArtifactKey;
import org.eclipse.tycho.ArtifactType;
import org.eclipse.tycho.ClasspathEntry;
import org.eclipse.tycho.ClasspathEntry.AccessRule;
import org.eclipse.tycho.DefaultArtifactKey;
import org.eclipse.tycho.core.osgitools.DefaultClasspathEntry.DefaultAccessRule;
import org.junit.jupiter.api.Test;

/**
 * Covers how {@link OsgiBundleProject} adds the fragments of its dependencies to the classpath.
 */
class OsgiBundleProjectFragmentEntryTest {

    private static final String FRAGMENT = "org.example.fragment.linux.x86_64";

    private static final List<AccessRule> RULES = List.of(new DefaultAccessRule("org/example/*", false),
            new DefaultAccessRule("org/example/internal/*", true));

    @Test
    void fragmentThatIsAlreadyADependencyKeepsItsAccessRules() {
        // the reactor fragment, as resolved through its host, after it was replaced with the baseline
        ClasspathEntry reactorFragment = new DefaultClasspathEntry(null, pluginKey(FRAGMENT, "1.0.0.v20260101-0000"),
                List.of(new File("fragment/target/classes")), RULES);
        List<ClasspathEntry> classpath = new ArrayList<>(List.of(reactorFragment));

        OsgiBundleProject.addFragmentEntry(classpath, pluginKey(FRAGMENT, "1.0.0.v20260101-0000"),
                new File("p2/osgi/bundle/" + FRAGMENT + "_1.0.0.v20260101-0000.jar"));

        assertEquals(1, classpath.size(), "the baseline jar of the fragment must not be added a second time");
        assertSame(reactorFragment, classpath.get(0));
        assertEquals(RULES, classpath.get(0).getAccessRules());
    }

    @Test
    void sameBundleIsRecognisedWhateverTheKeyImplementation() {
        List<ClasspathEntry> classpath = new ArrayList<>(List.of(new DefaultClasspathEntry(null,
                otherKey(FRAGMENT, "1.0.0.v20260101-0000"), List.of(new File("fragment/target/classes")), RULES)));

        OsgiBundleProject.addFragmentEntry(classpath, pluginKey(FRAGMENT, "1.0.0.v20260101-0000"),
                new File(FRAGMENT + ".jar"));

        assertEquals(1, classpath.size());
    }

    @Test
    void fragmentThatIsNotADependencyIsAddedWithoutAccessRules() {
        List<ClasspathEntry> classpath = new ArrayList<>(List.of(new DefaultClasspathEntry(null,
                pluginKey("org.example.host", "1.0.0.v20260101-0000"), List.of(new File("host/target/classes")),
                RULES)));
        File location = new File(FRAGMENT + ".jar");

        OsgiBundleProject.addFragmentEntry(classpath, pluginKey(FRAGMENT, "1.0.0.v20260101-0000"), location);

        assertEquals(2, classpath.size());
        ClasspathEntry added = classpath.get(1);
        assertEquals(pluginKey(FRAGMENT, "1.0.0.v20260101-0000"), added.getArtifactKey());
        assertEquals(List.of(location), added.getLocations());
        assertNull(added.getAccessRules());
    }

    @Test
    void otherVersionOfAFragmentIsStillAdded() {
        // without a replaced baseline, the reactor fragment's manifest still has its unexpanded qualifier
        List<ClasspathEntry> classpath = new ArrayList<>(List.of(new DefaultClasspathEntry(null,
                pluginKey(FRAGMENT, "1.0.0.v20260101-0000"), List.of(new File("fragment/target/classes")), RULES)));

        OsgiBundleProject.addFragmentEntry(classpath, pluginKey(FRAGMENT, "1.0.0.qualifier"), new File("fragment"));

        assertEquals(2, classpath.size());
    }

    private static ArtifactKey pluginKey(String id, String version) {
        return new DefaultArtifactKey(ArtifactType.TYPE_ECLIPSE_PLUGIN, id, version);
    }

    private static ArtifactKey otherKey(String id, String version) {
        return new ArtifactKey() {

            @Override
            public String getType() {
                return ArtifactType.TYPE_ECLIPSE_PLUGIN;
            }

            @Override
            public String getId() {
                return id;
            }

            @Override
            public String getVersion() {
                return version;
            }
        };
    }
}
