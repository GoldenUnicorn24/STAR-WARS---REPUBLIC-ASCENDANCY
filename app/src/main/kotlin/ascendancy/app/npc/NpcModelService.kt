package ascendancy.app.npc

import android.app.Service
import android.content.Intent
import android.os.*
import java.util.concurrent.Executors

/**
 * The language model in a process of its own without any right: no files, no network, no part of the campaign. It gets one open file and a few lines of text and gives text back.
 * If the memory does not suffice or the library fails, this process ends and the game goes on with the answers of the rules.
 */
class NpcModelService : Service() {
    companion object { const val LOAD = 1; const val WRITE = 2; const val STOP = 3; const val DONE = 4 }
    private val work = Executors.newSingleThreadExecutor()
    @Volatile private var handle = 0L

    private val inbox = Messenger(object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(m: Message) { val back = m.replyTo; val data = m.data; val ticket = m.arg1
            data.classLoader = NpcModelService::class.java.classLoader
            when (m.what) {
                LOAD -> work.execute { val start = SystemClock.elapsedRealtime(); val file: ParcelFileDescriptor? = @Suppress("DEPRECATION") data.getParcelable("file")
                    if (handle != 0L) { NativeModel.free(handle); handle = 0L }
                    if (file != null && NativeModel.ready) handle = NativeModel.load(file.detachFd(), data.getInt("context"), Runtime.getRuntime().availableProcessors().let { if (it >= 8) 4 else (it / 2).coerceAtLeast(2) })
                    answer(back, ticket) { putBoolean("ok", handle != 0L); putLong("millis", SystemClock.elapsedRealtime() - start) } }
                WRITE -> work.execute { val n = data.getInt("parts"); val parts = Array(n) { data.getByteArray("part$it")!! }; val out = if (handle == 0L) null else NativeModel.write(handle, parts, data.getInt("limit"), data.getInt("seed"), data.getInt("drafts", 1))
                    answer(back, ticket) { putByteArray("text", out); if (handle != 0L) putLongArray("figures", NativeModel.figures(handle)); putLong("memory", Debug.getPss()) } }
                STOP -> if (handle != 0L) NativeModel.stop(handle)
            } }
    })
    private fun answer(to: Messenger?, ticket: Int, fill: Bundle.() -> Unit) { runCatching { to?.send(Message.obtain(null, DONE, ticket, 0).apply { data = Bundle().apply(fill) }) } }

    override fun onBind(intent: Intent?): IBinder = inbox.binder
    /** Nobody is talking any more. The process goes at once and with it all of its memory. */
    override fun onDestroy() { super.onDestroy(); Process.killProcess(Process.myPid()) }
}
