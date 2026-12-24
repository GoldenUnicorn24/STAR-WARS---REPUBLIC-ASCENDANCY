package ascendancy.app.npc

import java.io.File

/** llama.cpp behind five functions. Loaded only inside [NpcModelService], never in the process of the game. */
internal object NativeModel {
    val ready: Boolean by lazy {
        // Newer processors have an instruction that makes the work several times faster. Older ones would stop at it.
        val quick = runCatching { File("/proc/cpuinfo").readText().let { "asimddp" in it && "fphp" in it } }.getOrDefault(false)
        (if (quick) listOf("npcmodel_dot", "npcmodel") else listOf("npcmodel")).any { runCatching { System.loadLibrary(it) }.isSuccess }
    }
    external fun load(fd: Int, context: Int, threads: Int): Long
    external fun write(handle: Long, parts: Array<ByteArray>, limit: Int, seed: Int, drafts: Int): ByteArray?
    external fun figures(handle: Long): LongArray
    external fun stop(handle: Long)
    external fun free(handle: Long)
}
