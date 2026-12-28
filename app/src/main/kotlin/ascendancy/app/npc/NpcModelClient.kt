package ascendancy.app.npc

import android.content.*
import android.os.*
import kotlinx.coroutines.*
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** The line to [NpcModelService]. One model, one question at a time, and every wait has an end. */
class NpcModelClient(private val context: Context) {
    /** [drafts] holds every answer to the same question, the one the model trusts most first. */
    data class Reply(val drafts: List<String>?, val read: Long, val written: Long, val first: Long, val total: Long, val memory: Long) { val text get() = drafts?.firstOrNull() }
    companion object { const val CONTEXT = 1024; const val BIND_LIMIT = 10_000L; const val LOAD_LIMIT = 60_000L; const val WRITE_LIMIT = 15_000L
        /** How long an answer may take. Only a test on a slow emulator waits longer. */
        @Volatile internal var patience = WRITE_LIMIT }

    private val open = ConcurrentHashMap<Int, CompletableDeferred<Bundle?>>(); private var ticket = 0
    private val inbox = Messenger(object : Handler(Looper.getMainLooper()) { override fun handleMessage(m: Message) { open.remove(m.arg1)?.complete(m.data) } })
    @Volatile private var line: Messenger? = null
    private var bound: CompletableDeferred<Boolean>? = null
    var loaded = false; private set

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) { line = binder?.let(::Messenger); bound?.complete(line != null) }
        override fun onServiceDisconnected(name: ComponentName?) = gone()
        override fun onBindingDied(name: ComponentName?) = gone()
        override fun onNullBinding(name: ComponentName?) = gone()
    }
    private fun gone() { line = null; loaded = false; bound?.complete(false); open.values.forEach { it.complete(null) }; open.clear() }

    private suspend fun ask(what: Int, limit: Long, fill: Bundle.() -> Unit): Bundle? { val to = line ?: return null; val id = ++ticket; val wait = CompletableDeferred<Bundle?>(); open[id] = wait
        return try { to.send(Message.obtain(null, what, id, 0).apply { data = Bundle().apply(fill); replyTo = inbox }); withTimeoutOrNull(limit) { wait.await() } } catch (_: RemoteException) { null } finally { open.remove(id) } }

    /** Milliseconds it took, or null if the model could not be loaded here. */
    suspend fun start(model: File): Long? = withContext(Dispatchers.Main) {
        if (loaded) return@withContext 0L
        if (line == null) { val wait = CompletableDeferred<Boolean>(); bound = wait; if (!context.bindService(Intent(context, NpcModelService::class.java), connection, Context.BIND_AUTO_CREATE)) return@withContext null
            if (withTimeoutOrNull(BIND_LIMIT.coerceAtLeast(patience.takeIf { it > WRITE_LIMIT } ?: 0)) { wait.await() } != true) { close(); return@withContext null } }
        val file = runCatching { ParcelFileDescriptor.open(model, ParcelFileDescriptor.MODE_READ_ONLY) }.getOrNull() ?: return@withContext null
        val back = file.use { ask(NpcModelService.LOAD, LOAD_LIMIT.coerceAtLeast(patience)) { putParcelable("file", it); putInt("context", CONTEXT) } }
        loaded = back?.getBoolean("ok") == true; if (!loaded) close(); back?.getLong("millis")?.takeIf { loaded } }

    suspend fun write(parts: List<String>, limit: Int = 60, seed: Int = 7, drafts: Int = 1): Reply? = withContext(Dispatchers.Main) {
        try { val back = ask(NpcModelService.WRITE, patience) { putInt("parts", parts.size); parts.forEachIndexed { i, p -> putByteArray("part$i", p.toByteArray()) }; putInt("limit", limit); putInt("seed", seed); putInt("drafts", drafts) }
            if (back == null) stop(); back?.let { val f = it.getLongArray("figures") ?: LongArray(4); Reply(it.getByteArray("text")?.toString(Charsets.UTF_8)?.split('\u001e'), f[0], f[1], f[2], f[3], it.getLong("memory")) } }
        catch (e: CancellationException) { stop(); throw e } }

    fun stop() { runCatching { line?.send(Message.obtain(null, NpcModelService.STOP)) } }
    fun close() { stop(); runCatching { context.unbindService(connection) }; gone() }
}
