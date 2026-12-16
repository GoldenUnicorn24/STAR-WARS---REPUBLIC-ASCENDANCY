package ascendancy.app

import ascendancy.model.OriginDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Writes the newest draft behind the editor. Confined to the caller's (main) thread.
 *
 * There is never more than one write in flight, so an older revision cannot land after a newer one.
 * Revisions that were superseded while a write was running are skipped. [unsaved] keeps the newest
 * revision until SQLite has confirmed it.
 */
internal class DraftWriter(
    private val scope: CoroutineScope,
    private val write: suspend (OriginDraft) -> Unit,
    private val onError: (Exception) -> Unit,
) {
    var unsaved: OriginDraft? = null
        private set
    private var job: Job? = null

    fun submit(draft: OriginDraft) {
        unsaved = draft
        if (job?.isActive == true) return
        job = scope.launch {
            try {
                drain()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                onError(error)
            }
        }
    }

    /** Waits until the newest revision is stored. A failed background write is retried and reported here. */
    suspend fun flush() {
        job?.join()
        drain()
    }

    /** Ends this draft's generation, e.g. because its campaign has started. */
    suspend fun discard() {
        unsaved = null
        job?.join()
        unsaved = null
    }

    private suspend fun drain() {
        while (true) {
            val next = unsaved ?: return
            write(next)
            if (unsaved === next) unsaved = null
        }
    }
}
