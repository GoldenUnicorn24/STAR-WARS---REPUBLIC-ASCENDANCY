package ascendancy.data

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest

/** Metadata displayed before an archive is allowed to change the database. */
@ConsistentCopyVisibility
data class ArchivePreview internal constructor(
    val slots: Int,
    val damagedSlots: Int,
    val settings: Int,
    internal val checksum: String,
)

/** A versioned stream of original SQLite save records and preferences. Only one save is read at a time. */
internal object CampaignArchive {
    private const val MAGIC = 0x52415343 // RASC
    private const val VERSION = 1
    private const val MAX_RECORDS = 10_000
    private const val MAX_PREFERENCES = 1_000
    private const val MAX_PAYLOAD_BYTES = 512L * 1024 * 1024
    private const val MAX_LABEL_BYTES = 512

    fun write(output: OutputStream, slots: List<SaveSlot>, preferences: Map<String, String>, readSlot: (Long) -> StoredSave) {
        require(slots.size <= MAX_RECORDS && preferences.size <= MAX_PREFERENCES)
        val digest = MessageDigest.getInstance("SHA-256")
        val stream = DigestOutputStream(output, digest)
        val data = DataOutputStream(stream)
        val budget = Budget()
        data.writeInt(MAGIC)
        data.writeInt(VERSION)
        data.writeInt(slots.size)
        data.writeInt(preferences.size)
        for (slot in slots) {
            val bytes = readSlot(slot.id).bytes
            require(bytes.isNotEmpty()) { "Speicherstand ${slot.id} konnte nicht gesichert werden." }
            data.writeLong(slot.id)
            data.writeField(slot.name.encodeToByteArray(), budget, MAX_LABEL_BYTES)
            data.writeByte(slot.kind.ordinal)
            data.writeLong(slot.hour)
            data.writeLong(slot.savedAt)
            data.writeBoolean(slot.damaged)
            data.writeField(bytes, budget, SaveCodec.MAX_BYTES)
        }
        for ((key, value) in preferences) {
            data.writeField(key.encodeToByteArray(), budget, MAX_LABEL_BYTES)
            data.writeField(value.encodeToByteArray(), budget, SaveCodec.MAX_BYTES)
        }
        stream.on(false)
        data.write(digest.digest())
        data.flush()
    }

    fun read(input: InputStream, onSlot: (StoredSave) -> Unit = {}, onPreference: (String, String) -> Unit = { _, _ -> }): ArchivePreview {
        val digest = MessageDigest.getInstance("SHA-256")
        val stream = DigestInputStream(input, digest)
        val data = DataInputStream(stream)
        val budget = Budget()
        require(data.readInt() == MAGIC && data.readInt() == VERSION) { "Unbekanntes Sicherungsformat." }
        val slotCount = data.readInt().also { require(it in 0..MAX_RECORDS) }
        val preferenceCount = data.readInt().also { require(it in 0..MAX_PREFERENCES) }
        val ids = HashSet<Long>()
        var damagedCount = 0
        repeat(slotCount) {
            val id = data.readLong()
            require(id in 1L until Long.MAX_VALUE && ids.add(id)) { "Ungültige oder doppelte Spielstand-ID." }
            val name = data.readText(budget, MAX_LABEL_BYTES)
            val kind = requireNotNull(SaveKind.entries.getOrNull(data.readUnsignedByte()))
            val hour = data.readLong()
            val savedAt = data.readLong()
            val damaged = data.readBoolean()
            val bytes = data.readField(budget, SaveCodec.MAX_BYTES)
            require(bytes.isNotEmpty())
            if (damaged) damagedCount++ else SaveCodec.decode(bytes)
            onSlot(StoredSave(SaveSlot(id, name, kind, hour, savedAt, damaged), bytes))
        }
        val keys = HashSet<String>()
        repeat(preferenceCount) {
            val key = data.readText(budget, MAX_LABEL_BYTES)
            require(key.isNotBlank() && keys.add(key)) { "Ungültiger oder doppelter Einstellungsschlüssel." }
            onPreference(key, data.readText(budget, SaveCodec.MAX_BYTES))
        }
        stream.on(false)
        val checksum = digest.digest()
        val storedChecksum = ByteArray(checksum.size).also(data::readFully)
        require(MessageDigest.isEqual(checksum, storedChecksum) && data.read() == -1) { "Die Sicherungsdatei ist beschädigt." }
        return ArchivePreview(slotCount, damagedCount, preferenceCount, checksum.joinToString("") { "%02x".format(it) })
    }

    private fun DataOutputStream.writeField(bytes: ByteArray, budget: Budget, max: Int) {
        budget.claim(bytes.size, max)
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.readField(budget: Budget, max: Int): ByteArray {
        val size = readInt()
        budget.claim(size, max)
        return ByteArray(size).also(::readFully)
    }

    private fun DataInputStream.readText(budget: Budget, max: Int): String =
        readField(budget, max).decodeToString(throwOnInvalidSequence = true)

    private class Budget {
        private var remaining = MAX_PAYLOAD_BYTES

        fun claim(size: Int, maximum: Int) {
            require(size in 0..maximum && size <= remaining) { "Die Sicherungsdatei überschreitet das Größenlimit." }
            remaining -= size
        }
    }
}
