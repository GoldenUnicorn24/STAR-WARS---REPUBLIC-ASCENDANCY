package ascendancy.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import ascendancy.model.WorldState

enum class SaveKind { AUTO, MANUAL, RECOVERY }

data class SaveSlot(
    val id: Long,
    val name: String,
    val kind: SaveKind,
    val hour: Long,
    val savedAt: Long,
    val damaged: Boolean,
)

internal data class StoredSave(val slot: SaveSlot, val bytes: ByteArray)

internal class SaveDatabase(context: Context, name: String = "campaign.db") :
    SQLiteOpenHelper(context, name, null, VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE saves (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                kind TEXT NOT NULL,
                hour INTEGER NOT NULL,
                saved_at INTEGER NOT NULL,
                damaged INTEGER NOT NULL DEFAULT 0,
                data BLOB NOT NULL
            )""",
        )
        db.execSQL("CREATE INDEX save_kind_idx ON saves(kind, id)")
        db.execSQL("CREATE TABLE preferences (name TEXT PRIMARY KEY, value TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("Keine Migration für Datenbankschema $oldVersion → $newVersion.")
    }

    fun write(
        world: WorldState,
        name: String,
        kind: SaveKind,
        previous: StoredSave? = null,
        previousName: String = "Sicherung vor Formatmigration",
        clearPreference: String? = null,
    ): SaveSlot {
        val bytes = SaveCodec.encode(world)
        return writableDatabase.transaction {
            if (previous != null) {
                val exists = slots(SaveKind.RECOVERY).any {
                    it.name == previousName && read(it.id)?.bytes?.contentEquals(previous.bytes) == true
                }
                if (!exists) {
                    insert(previousName, SaveKind.RECOVERY, previous.slot.hour, previous.bytes)
                }
            }
            val saved = insert(name, kind, world.hour, bytes)
            if (clearPreference != null) delete("preferences", "name = ?", arrayOf(clearPreference))
            if (kind == SaveKind.AUTO) pruneAutosaves()
            saved
        }
    }

    fun import(name: String, hour: Long, bytes: ByteArray): SaveSlot =
        writableDatabase.transaction { insert(name, SaveKind.MANUAL, hour, bytes) }

    fun read(id: Long): StoredSave? {
        val db = readableDatabase
        val args = arrayOf(id.toString())
        val header = db.query(
            "saves", META + "length(data)", "id = ?", args, null, null, null,
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            cursor.toSlot() to cursor.getInt(META.size)
        }
        val (slot, size) = header
        if (size !in 1..SaveCodec.MAX_BYTES) return StoredSave(slot, byteArrayOf())
        val bytes = ByteArray(size)
        // Android CursorWindow has a finite capacity even when SQLite accepts larger BLOBs.
        for (offset in 0 until size step CHUNK_SIZE) {
            db.rawQuery(
                "SELECT substr(data, ?, ?) FROM saves WHERE id = ?",
                arrayOf((offset + 1).toString(), CHUNK_SIZE.toString(), id.toString()),
            ).use { cursor ->
                check(cursor.moveToFirst())
                cursor.getBlob(0).copyInto(bytes, offset)
            }
        }
        return StoredSave(slot, bytes)
    }

    fun slots(kind: SaveKind? = null): List<SaveSlot> = readableDatabase.query(
        "saves", META, kind?.let { "kind = ?" }, kind?.let { arrayOf(it.name) }, null, null, "id DESC",
    ).use { cursor ->
        buildList { while (cursor.moveToNext()) add(cursor.toSlot()) }
    }

    fun damage(id: Long) {
        writableDatabase.update("saves", ContentValues().apply { put("damaged", 1) }, "id = ?", arrayOf(id.toString()))
    }

    fun preference(name: String): String? = readableDatabase.query(
        "preferences", arrayOf("value"), "name = ?", arrayOf(name), null, null, null,
    ).use { if (it.moveToFirst()) it.getString(0) else null }

    fun swapPreferences(first: String, second: String) {
        writableDatabase.transaction {
            val a = preference(first).orEmpty()
            val b = preference(second).orEmpty()
            putPreference(first, b)
            putPreference(second, a)
        }
    }

    fun putPreference(name: String, value: String) {
        writableDatabase.insertWithOnConflict(
            "preferences", null, ContentValues().apply { put("name", name); put("value", value) },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    private fun SQLiteDatabase.insert(name: String, kind: SaveKind, hour: Long, bytes: ByteArray): SaveSlot {
        val now = System.currentTimeMillis()
        val id = insertOrThrow("saves", null, ContentValues().apply {
            put("name", name)
            put("kind", kind.name)
            put("hour", hour)
            put("saved_at", now)
            put("data", bytes)
        })
        return SaveSlot(id, name, kind, hour, now, damaged = false)
    }

    private fun SQLiteDatabase.pruneAutosaves() {
        val candidates = slots(SaveKind.AUTO).filterNot { it.damaged }.drop(3)
        for (slot in candidates) {
            val saved = read(slot.id) ?: continue
            try {
                SaveCodec.decode(saved.bytes)
                delete("saves", "id = ?", arrayOf(slot.id.toString()))
            } catch (error: Exception) {
                if (!SaveCodec.isInvalid(error)) throw error
                damage(slot.id)
            }
        }
    }

    private fun Cursor.toSlot(): SaveSlot = SaveSlot(
        getLong(0), getString(1), SaveKind.valueOf(getString(2)), getLong(3), getLong(4), getInt(5) != 0,
    )

    private inline fun <T> SQLiteDatabase.transaction(block: SQLiteDatabase.() -> T): T {
        beginTransaction()
        try {
            val result = block()
            setTransactionSuccessful()
            return result
        } finally {
            endTransaction()
        }
    }

    companion object {
        const val VERSION = 1
        private const val CHUNK_SIZE = 256 * 1024
        private val META = arrayOf("id", "name", "kind", "hour", "saved_at", "damaged")
    }
}
