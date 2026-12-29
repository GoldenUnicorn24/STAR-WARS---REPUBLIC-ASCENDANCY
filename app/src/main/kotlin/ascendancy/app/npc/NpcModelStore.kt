package ascendancy.app.npc

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.*
import java.io.File
import java.security.MessageDigest

/** Models that were tried with this game. Only these files are taken: name, size and checksum have to fit, so a damaged or foreign file never reaches the library. */
enum class KnownModel(val title: String, val file: String, val bytes: Long, val sha256: String, val licence: String, val source: String, val muted: Boolean, val own: Boolean = false) {
    /** Made for this game, see docs/ASCENDANCY_AI_0.2_REPORT.md. The file is handed over in private and is neither in the app nor in the repository. */
    ASCENDANCY("ASCENDANCY AI 0.2, Q3_K_S", "ASCENDANCY-AI-0.2.gguf", 519_263_456, "b48a1862d03321bc5d5f2e15ef947a776b3e0d9f4953ade13998e25f6114657e", "Apache-2.0", "Für dieses Spiel trainiert, fine-tuned from huggingface.co/Boldt/Boldt-1B-IT-Preview, Stand 5140b1e1", false, own = true),
    EURO("EuroLLM 1.7B Instruct, Q4_K_M", "EuroLLM-1.7B-Instruct.Q4_K_M.gguf", 1_045_157_088, "1cade17f491ea46a686dbee51fbd52442e0f001f102380c3b9d66b4a77f84093", "Apache-2.0", "huggingface.co/mradermacher/EuroLLM-1.7B-Instruct-GGUF", false),
    QWEN35("Qwen3.5 0.8B, Q4_K_M", "Qwen3.5-0.8B-Q4_K_M.gguf", 532_517_120, "bd258782e35f7f458f8aced1adc053e6e92e89bc735ba3be89d38a06121dc517", "Apache-2.0", "huggingface.co/unsloth/Qwen3.5-0.8B-GGUF", true),
}

/** The one imported model, as a private copy inside the app. */
class NpcModelStore(private val context: Context) {
    private val folder get() = File(context.filesDir, "npcmodel")
    val file get() = File(folder, "model.gguf")
    private val mark get() = File(folder, "model.txt")
    fun installed(): KnownModel? = runCatching { mark.readText().trim() }.getOrNull()?.let { name -> KnownModel.entries.find { it.name == name } }?.takeIf { file.length() == it.bytes }

    /** A model that this version no longer knows, such as an earlier one of our own, only takes up room. */
    fun tidy() { if (folder.exists() && installed() == null) remove() }

    private fun size(uri: Uri) = runCatching { context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } }.getOrNull()?.takeIf { it > 0 }
    /** Only the beginning of a model says what it is. That is how the two halves find their order, whatever they are called. */
    private fun begins(uri: Uri) = runCatching { context.contentResolver.openInputStream(uri)?.use { from -> List(4) { from.read() } } }.getOrNull() == "GGUF".map { it.code }

    /** Copies and checks one file, or the two halves of one. Returns the reason in words if it is not taken, and leaves an earlier model untouched in that case. */
    suspend fun import(uris: List<Uri>, progress: (Float) -> Unit): String? = withContext(Dispatchers.IO) {
        if (uris.isEmpty() || uris.size > PARTS) return@withContext "Wähle eine Modelldatei aus oder beide Teile zusammen."
        val sizes = uris.map(::size); val size = if (sizes.any { it == null }) null else sizes.sumOf { it!! }
        if (size != null && KnownModel.entries.none { it.bytes == size }) return@withContext if (uris.size == 1) "Diese Datei passt zu keinem geprüften Modell. Hast du zwei Teile bekommen, wähle beide zusammen aus." else "Diese beiden Dateien ergeben kein geprüftes Modell. In den Hinweisen steht, welche es sind."
        val order = uris.sortedByDescending(::begins); if (!begins(order.first())) return@withContext "Das ist keine Modelldatei im Format GGUF."
        if (folder.apply { mkdirs() }.usableSpace < (size ?: KnownModel.entries.maxOf { it.bytes }) + 200_000_000L) return@withContext "Dafür ist nicht genug Speicher frei."
        val part = File(folder, "part"); val hash = MessageDigest.getInstance("SHA-256"); var done = 0L
        try {
            part.outputStream().use { to -> val block = ByteArray(1 shl 20); for (uri in order) { val input = context.contentResolver.openInputStream(uri) ?: return@withContext "Die Datei lässt sich nicht öffnen."
                input.use { from -> while (true) { ensureActive(); val n = from.read(block); if (n < 0) break
                    if (done + n > KnownModel.entries.maxOf { it.bytes }) return@withContext "Diese Datei ist zu groß."
                    to.write(block, 0, n); hash.update(block, 0, n); done += n; if (size != null) progress(done.toFloat() / size) } } } }
            val sum = hash.digest().joinToString("") { "%02x".format(it) }; val known = KnownModel.entries.find { it.sha256 == sum && it.bytes == done } ?: return@withContext "Die Prüfsumme stimmt nicht. Die Datei ist unvollständig oder eine andere."
            file.delete(); if (!part.renameTo(file)) return@withContext "Die Datei konnte nicht abgelegt werden."
            mark.writeText(known.name); null
        } catch (e: CancellationException) { throw e } catch (_: Exception) { "Der Import ist fehlgeschlagen. Es wurde nichts verändert." } finally { part.delete() }
    }
    fun remove() { folder.deleteRecursively() }
    companion object { const val PARTS = 2 }
}
