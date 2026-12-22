package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class SaveCodecTest {
    private val start = OpeningScenario.create(CommanderDraft("Raen Sol", EntityId("system.naboo"), 28, "sie/ihr"))

    @Test
    fun formatThreeBackfillsOnlyMissingNpcsAndRecoversBadBase64Once() {
        val old = start.copy(
            people = start.people.map { it.copy(portrait = null) },
            portrait = CommanderPortrait("not base64!"),
        )
        val fixture = envelope(SaveCodec.encode(old))
        val migrated = SaveCodec.decode(repack(fixture, Json.parseToJsonElement(fixture.payload).jsonObject, 3))
        assertTrue(migrated.needsBackup)
        // The personal chronicle opens with its first page. Nothing else differs.
        assertEquals(listOf("begin"), migrated.world.story.entries.map { it.key })
        assertEquals(start, migrated.world.copy(story = start.story))
        val next = SaveCodec.decode(SaveCodec.encode(migrated.world))
        assertFalse(next.needsBackup)
        assertEquals(migrated.world, next.world)
        // A known figure without a cleared picture has none, also inside the save. Before, a pool face was stored there and only hidden.
        val (known, own) = start.people.filterNot { it.id == start.playerId }.partition { CanonRegister.forPerson(it.id) != null }
        assertTrue(own.all { it.portrait != null })
        assertTrue(known.filter { it.portrait != null }.all { it.id.value == "person.mon-mothma" })
    }

    @Test
    fun roundTripPreservesAllDomainStateIncludingInFlightAndPaidOrders() {
        val fleet = start.fleet(EntityId("fleet.first"))
        val ship = start.ships.first()
        val voyage = Order.Move(EntityId("cmd.fly"), start.playerId, fleet.id, EntityId("system.anaxes"), ship.id)
        val enroute = (Simulation.dispatch(start, voyage) as OrderResult.Applied).world
        val order = Order.Commission(EntityId("cmd.build"), start.playerId, EntityId("facility.kuat"), EntityId("hull.pelta"))
        val paid = (Simulation.dispatch(enroute, order) as OrderResult.Applied).world
        val evolved = Simulation.advance(paid, 8).world
        val read = SaveCodec.decode(SaveCodec.encode(evolved))
        assertEquals(SaveCodec.VERSION, read.sourceVersion)
        assertEquals(evolved, read.world)
        assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(read.world, order))
        assertEquals(Simulation.advance(evolved, 28), Simulation.advance(read.world, 28))
    }

    @Test
    fun migratesVersionTwoWrittenByPremiumWithActiveOrdersAndPortrait() {
        val decoded = SaveCodec.decode(legacyFixture())
        assertEquals(2, decoded.sourceVersion)
        val world = decoded.world
        assertEquals("Raen Sol", world.player.name)
        assertEquals(8L, world.hour)
        assertNotNull(world.portrait)
        assertEquals(Resources(10_800, 195, 168), world.account.balance)
        assertEquals(3, world.ships.size)
        assertEquals(20L, world.fleet(EntityId("fleet.first")).voyage?.arrivalHour)
        assertEquals(36L, world.orders.single().readyHour)
        assertEquals(listOf(DispatchKind.BRIEFING, DispatchKind.DEPARTURE, DispatchKind.ORDER), world.dispatches.map { it.kind })
        assertTrue(world.canCommand(world.playerId, world.fleet(EntityId("fleet.first"))))
        assertEquals(71, world.systems.size)
        assertEquals(world, SaveCodec.decode(SaveCodec.encode(world)).world)
        val completed = Simulation.advance(world, 28).world
        assertEquals(EntityId("system.anaxes"), completed.fleet(EntityId("fleet.first")).systemId)
        assertTrue(completed.orders.isEmpty())
        assertEquals(4, completed.ships.size)
    }

    @Test
    fun migratesVersionOneWithoutPortraitField() {
        val fixture = envelope(legacyFixture())
        val payload = Json.parseToJsonElement(fixture.payload).jsonObject.toMutableMap().apply { remove("portrait") }
        val decoded = SaveCodec.decode(repack(fixture, JsonObject(payload), version = 1))
        assertEquals(1, decoded.sourceVersion)
        val expected = SaveCodec.decode(legacyFixture()).world.copy(portrait = null)
        assertEquals(expected, decoded.world)
        assertEquals(SaveCodec.VERSION, SaveCodec.decode(SaveCodec.encode(decoded.world)).sourceVersion)
    }

    @Test
    fun incompleteLegacyWorldIsRejectedInsteadOfInventingLostProgress() {
        val fixture = envelope(legacyFixture())
        val payload = Json.parseToJsonElement(fixture.payload).jsonObject.toMutableMap().apply { remove("ships") }
        assertThrows(IllegalArgumentException::class.java) { SaveCodec.decode(repack(fixture, JsonObject(payload))) }
    }

    @Test
    fun validEmptyMilitaryAndCivilOrganizationsRoundTrip() {
        val empty = start.copy(
            fleets = emptyList(), ships = emptyList(), shipyards = emptyList(), dispatches = emptyList(),
            squadrons = emptyList(), groundFormations = emptyList(),
            organizations = start.organizations + Organization(
                EntityId("org.unstaffed"), "Leere Organisation", "", start.player.factionId,
            ),
        )
        assertEquals(empty, SaveCodec.decode(SaveCodec.encode(empty)).world)
        val advanced = Simulation.advance(empty, 100, false).world
        assertTrue(advanced.fleets.isEmpty())
        assertEquals(CorridorStatus.DISRUPTED, advanced.corridor.status)
        SaveCodec.validate(advanced)
    }

    @Test
    fun refusesCyclesAndAppointmentsWithoutMembership() {
        val organization = start.organizations.first()
        val cyclic = start.copy(organizations = start.organizations.map {
            if (it.id == organization.id) it.copy(parentId = EntityId("org.first")) else it
        })
        assertThrows(IllegalArgumentException::class.java) { SaveCodec.validate(cyclic) }
        val orphan = start.copy(memberships = start.memberships.filterNot { it.personId == start.playerId })
        assertThrows(IllegalArgumentException::class.java) { SaveCodec.validate(orphan) }
    }

    @Test
    fun scenarioIntegrityIncludesUniquePeopleBodiesAndConnectedRoutes() {
        SaveCodec.validate(start)
        assertEquals(1, start.factions.count { it.allegiance == Allegiance.REPUBLIC })
        assertEquals(start.people.size, start.people.map { it.id }.distinct().size)
        assertTrue(start.people.size >= 101)
        assertTrue(start.bodies.size >= 100)
        val root = EntityId("system.coruscant")
        val visited = linkedSetOf(root)
        val queue = ArrayDeque(listOf(root))
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (route in start.routesBySystem[current].orEmpty()) {
                val neighbor = if (route.from == current) route.to else route.from
                if (visited.add(neighbor)) queue.addLast(neighbor)
            }
        }
        assertEquals(start.systemsById.keys, visited)
    }

    @Test fun previousServiceFreeFormats() {
        val fixture = envelope(SaveCodec.encode(start))
        val original = JsonObject(Json.parseToJsonElement(fixture.payload).jsonObject - "service")
        for (version in 4..6) {
            val loaded = SaveCodec.decode(repack(fixture, original, version))
            assertTrue(loaded.needsBackup)
            // The help is offered to new campaigns only.
            assertEquals(start.copy(service = start.service.copy(guide = GuideRecord()), story = loaded.world.story), loaded.world)
            assertEquals(listOf("begin"), loaded.world.story.entries.map { it.key })
            assertNotNull(DutyDesk.current(loaded.world))
        }
    }

    private fun envelope(bytes: ByteArray) =
        Json.decodeFromString(SaveCodec.Envelope.serializer(), bytes.decodeToString())

    private fun repack(fixture: SaveCodec.Envelope, data: JsonObject, version: Int = fixture.version): ByteArray {
        val payload = data.toString()
        val changed = fixture.copy(version = version, payload = payload, sha256 = SaveCodec.digest(payload))
        return Json.encodeToString(SaveCodec.Envelope.serializer(), changed).encodeToByteArray()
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

internal fun legacyFixture(): ByteArray =
    checkNotNull(SaveCodecTest::class.java.getResourceAsStream("/legacy/v011-active.json")).use { it.readBytes() }
