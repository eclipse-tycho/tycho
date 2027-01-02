/*******************************************************************************
 * Copyright (c) 2026 Christoph Läubrich and others.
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
package org.eclipse.tycho.test.surefire;

import org.eclipse.tycho.test.AbstractTychoIntegrationTest;
import org.eclipse.tycho.test.verifier.Verifier;
import org.junit.jupiter.api.Test;

/**
 * The {@code excludes} parameter of the {@code bnd-test} goal must be applied to the executed
 * tests, both for whole test classes and for single test methods.
 */
public class BndTestExcludesTest extends AbstractTychoIntegrationTest {

    @Test
    public void testExcludedTestsAreNotExecuted() throws Exception {
        Verifier verifier = getVerifier("surefire.bndTestExcludes");
        verifier.executeGoal("verify");
        verifier.verifyErrorFreeLog();
    }
}
