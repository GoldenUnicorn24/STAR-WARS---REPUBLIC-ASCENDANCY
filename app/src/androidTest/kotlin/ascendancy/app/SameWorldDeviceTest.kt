package ascendancy.app

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import ascendancy.data.SaveCodec
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Test
import org.junit.runner.RunWith

/** The same campaign on Android and on the test host. The marks go into the log, SameWorldV120Test prints them for the host; both have to agree. */
@RunWith(AndroidJUnit4::class)
class SameWorldDeviceTest { @Test fun marks() { SameWorld.marks().forEach { Log.i("RepublicOS", "SAME_WORLD $it") } } }
