package ascendancy.app.battle

import java.util.Locale
import kotlin.math.roundToInt

/** Frame times of the last four seconds or so, measured on the device that shows them. Runs only when the player asks for it. */
class FrameMeter(private val size: Int = 240) {
    private val tenths = IntArray(size)
    private var count = 0

    /** True when there is a new result to show. */
    fun add(nanos: Long): Boolean {
        if (nanos !in 1..1_000_000_000L) return false
        tenths[count++ % size] = (nanos / 100_000).toInt()
        return count % 30 == 0
    }

    fun clear() { count = 0 }

    fun text(units: Int, flights: Int): String {
        val sorted = tenths.take(minOf(count, size)).sorted()
        fun ms(percent: Int) = "%.1f ms".format(Locale.GERMANY, sorted[sorted.size * percent / 100] / 10f)
        val rate = (10_000 / sorted.average().coerceAtLeast(1.0)).roundToInt()
        val heap = Runtime.getRuntime().let { (it.totalMemory() - it.freeMemory()) / 1_048_576 }
        return "$rate Bilder/s · Median ${ms(50)} · p95 ${ms(95)} · p99 ${ms(99)}\n$units Einheiten · $flights Salven · $heap MiB Speicher"
    }
}
