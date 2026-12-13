package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class SaveCodecTest {
    private val start = OpeningScenario.create(CommanderDraft("Raen Sol", EntityId("system.naboo"), 28, "sie/ihr"))

    @Test
    fun roundTripPreservesAllDomainStateIncludingInFlightAndPaidOrders() {
        val fleet = start.fleets.single()
        val ship = start.ships.first()
        val voyage = Order.Move(EntityId("cmd.fly"), start.playerId, fleet.id, EntityId("system.anaxes"), ship.id)
        val enroute = (Simulation.dispatch(start, voyage) as OrderResult.Applied).world
        val order = Order.Commission(EntityId("cmd.build"), start.playerId, start.shipyards.single().id, EntityId("hull.pelta"))
        val paid = (Simulation.dispatch(enroute, order) as OrderResult.Applied).world
        val evolved = Simulation.advance(paid, 8).world
        val read = SaveCodec.decode(SaveCodec.encode(evolved))
        assertEquals(SaveCodec.VERSION, read.sourceVersion)
        assertEquals(evolved, read.world)
        assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(read.world, order))
        assertEquals(Simulation.advance(evolved, 28), Simulation.advance(read.world, 28))
    }

    @Test
    fun migratesVersionOneFixtureWithoutPortraitField() {
        val fixture = Json.decodeFromString(SaveCodec.Envelope.serializer(), SaveCodec.encode(start).decodeToString())
        val payload = Json.parseToJsonElement(fixture.payload).jsonObject.toMutableMap().apply { remove("portrait") }
        val text = JsonObject(payload).toString()
        val old = fixture.copy(version = 1, payload = text, sha256 = SaveCodec.digest(text))
        val decoded = SaveCodec.decode(Json.encodeToString(SaveCodec.Envelope.serializer(), old).encodeToByteArray())
        assertEquals(1, decoded.sourceVersion)
        assertEquals(start, decoded.world)
        assertEquals(2, SaveCodec.decode(SaveCodec.encode(decoded.world)).sourceVersion)
    }

    @Test
    fun rejectsTamperedPayloadEvenWhenJsonIsValid() {
        val encoded = SaveCodec.encode(start).decodeToString()
        val tampered = encoded.replace("Raen Sol", "Stolen Campaign")
        assertThrows(IllegalArgumentException::class.java) { SaveCodec.decode(tampered.encodeToByteArray()) }
    }

    @Test
    fun rejectsOrphanedShipEvenWithValidChecksum() {
        val orphan = start.copy(ships = start.ships.map { it.copy(fleetId = EntityId("fleet.unknown")) })
        assertThrows(IllegalArgumentException::class.java) { SaveCodec.decode(SaveCodec.encode(orphan)) }
    }

    @Test
    fun rejectsDuplicateStaticIdsAndNegativeStock() {
        val duplicate = start.copy(systems = start.systems + start.systems.first())
        assertThrows(IllegalArgumentException::class.java) { SaveCodec.validate(duplicate) }
        val debt = start.copy(account = start.account.copy(balance = Resources(-1, 0, 0)))
        assertThrows(IllegalArgumentException::class.java) { SaveCodec.validate(debt) }
    }
}
