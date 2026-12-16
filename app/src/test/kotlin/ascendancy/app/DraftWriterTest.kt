package ascendancy.app

import ascendancy.model.OriginDraft
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class DraftWriterTest {
    @Test
    fun slowWriterNeverStoresAnOlderRevisionLast() = runBlocking {
        val stored = mutableListOf<String>()
        val gate = CompletableDeferred<Unit>()
        val writer = DraftWriter(this, { if (stored.isEmpty()) gate.await(); stored += it.name }, { throw it })
        writer.submit(OriginDraft(name = "A"))
        yield()
        for (name in listOf("Ar", "Ari", "Ari Sol")) writer.submit(OriginDraft(name = name))
        assertTrue("typing must not wait for SQLite", stored.isEmpty())
        val flush = async { writer.flush() }
        yield()
        assertFalse(flush.isCompleted)
        gate.complete(Unit)
        flush.await()
        assertEquals(listOf("A", "Ari Sol"), stored)
        assertNull(writer.unsaved)
    }

    @Test
    fun failedWriteKeepsTheInputAndIsRetriedByFlush() = runBlocking {
        var broken = true
        val errors = mutableListOf<Exception>()
        val stored = mutableListOf<String>()
        val writer = DraftWriter(this, { check(!broken) { "disk" }; stored += it.name }, { errors += it })
        writer.submit(OriginDraft(name = "Ari"))
        yield(); yield()
        assertEquals(1, errors.size)
        assertEquals("Ari", writer.unsaved?.name)
        assertTrue(runCatching { writer.flush() }.isFailure)
        broken = false
        writer.flush()
        assertEquals(listOf("Ari"), stored)
    }

    @Test
    fun discardedGenerationIsNotWrittenAgain() = runBlocking {
        val stored = mutableListOf<String>()
        val gate = CompletableDeferred<Unit>()
        val writer = DraftWriter(this, { gate.await(); stored += it.name }, { throw it })
        writer.submit(OriginDraft(name = "alt"))
        yield()
        writer.submit(OriginDraft(name = "neuer"))
        val end = async { writer.discard() }
        yield()
        gate.complete(Unit)
        end.await()
        yield()
        assertEquals(listOf("alt"), stored)
    }
}
