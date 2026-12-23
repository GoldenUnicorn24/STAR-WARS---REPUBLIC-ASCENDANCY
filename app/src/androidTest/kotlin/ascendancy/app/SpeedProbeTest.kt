package ascendancy.app

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ascendancy.data.SaveCodec
import ascendancy.model.*
import ascendancy.simulation.OpeningScenario
import ascendancy.simulation.Simulation
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** How long a year takes and how long a save, on the machine that runs it. Only started by the comparison of versions, with the argument probe=1. Uses nothing that 1.0.0 did not have. */
@RunWith(AndroidJUnit4::class)
class SpeedProbeTest {
    private fun ms(work: () -> Unit): Double { val start = System.nanoTime(); work(); return (System.nanoTime() - start) / 1e6 }
    @Test fun yearAndSave() { assumeTrue(InstrumentationRegistry.getArguments().getString("probe") == "1")
        var w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander()); var total = 0.0
        for (day in listOf(7, 30, 90, 365)) { total += ms { while (w.hour < day * 24) w = Simulation.advance(w, minOf(96L, day * 24 - w.hour).toInt(), false).world }
            var file = ByteArray(0); val write = List(5) { ms { file = SaveCodec.encode(w) } }.sorted()[2]; val read = List(5) { ms { SaveCodec.decode(file) } }.sorted()[2]
            Log.i("RepublicOS", "YEAR_PROFILE day=$day simulated_ms=%.0f write_ms=%.0f read_ms=%.0f kb=${file.size / 1024}".format(total, write, read)) }
    }
}
