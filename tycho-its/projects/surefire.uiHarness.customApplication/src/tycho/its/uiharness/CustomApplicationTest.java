package tycho.its.uiharness;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.eclipse.core.runtime.Platform;
import org.junit.jupiter.api.Test;

/**
 * Not executed by this integration test, the configured application does not exist, but the test
 * runtime must contain at least one test class to be launched at all.
 */
class CustomApplicationTest {

	@Test
	void platformIsRunning() {
		assertNotNull(Platform.getBundle("org.eclipse.core.runtime"));
	}
}
