package ascendancy.app.ui

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Work for an effect of a page that must not hold up the page. It runs on [dispatcher] and comes back on the main thread, whatever
 * dispatcher the effect itself has. An effect that comes back anywhere else would write its state, and compose, beside the main thread.
 */
internal suspend fun <T> aside(dispatcher: CoroutineDispatcher, work: suspend () -> T): T =
    withContext(Dispatchers.Main.immediate) { withContext(dispatcher) { work() } }
