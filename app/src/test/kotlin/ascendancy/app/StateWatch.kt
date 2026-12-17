package ascendancy.app

import androidx.compose.runtime.snapshots.Snapshot
import org.junit.rules.ExternalResource
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Names what keeps a page from coming to rest: the states that change most and where the main thread is. Only for the probe workflow. */
class StateWatch : ExternalResource() {
    private val counts = ConcurrentHashMap<String, AtomicInteger>()
    private var stop: (() -> Unit)? = null
    @Volatile private var alive = false
    override fun before() {
        if (System.getProperty("captureQa") != "true") return
        val main = Thread.currentThread(); alive = true
        val handle = Snapshot.registerApplyObserver { changed, _ -> for (c in changed) counts.getOrPut(c.javaClass.simpleName + "@" + System.identityHashCode(c) + " " + runCatching { c.toString().replace("\n", " ").take(160) }.getOrDefault("?").replace(Regex("[0-9.E-]{6,}"), "#")) { AtomicInteger() }.incrementAndGet() }
        stop = { handle.dispose() }
        Thread { while (alive) { Thread.sleep(15_000)
            println("WATCH | ${Runtime.getRuntime().let { (it.totalMemory() - it.freeMemory()) / 1_000_000 }} MB | " + counts.entries.sortedByDescending { it.value.get() }.take(6).joinToString(" || ") { "${it.value.get()} ${it.key}" })
            println("WATCH STACK | " + main.stackTrace.filter { "ascendancy" in it.className || "compose.ui.test" in it.className }.take(8).joinToString(" < ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" })
            counts.clear() } }.apply { isDaemon = true }.start()
    }
    override fun after() { alive = false; stop?.invoke() }
}
