package ascendancy.app

import org.junit.Test

/** Prints the marks of the test host. The pipeline compares them with the ones a running Android system writes, see SameWorldDeviceTest. */
class SameWorldV120Test { @Test fun marks() { SameWorld.marks().forEach { println("MESSWERT | SAME_WORLD $it") } } }
