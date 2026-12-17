package ascendancy.data

import androidx.test.core.app.ApplicationProvider
import ascendancy.model.*
import ascendancy.simulation.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationAndRestartTest {
    private val json = Json { encodeDefaults = true }
    private var counter = 0
    private fun id() = EntityId("cmd.restart-${++counter}")

    /** The shape 0.3.3 wrote: no joint command, no explicit ground rights, none of the new keys. */
    private fun format7(world: WorldState): ByteArray {
        val added = setOf("org.joint", "org.harbor")
        val old = world.copy(
            organizations = world.organizations.filterNot { it.id.value in added }.map {
                if (it.id.value == "org.first") it.copy(parentId = EntityId("org.sector-command")) else it },
            positions = world.positions.filterNot { it.organizationId.value in added || it.id.value in setOf("position.gar-trooper", "position.gar-sergeant") },
            ranks = world.ranks.filterNot { it in JointCommand.ranks },
            roles = world.roles.filterNot { it.id.value in setOf("role.joint-command", "role.field-command") }
                .map { it.copy(permissions = it.permissions - Permission.COMMAND_GROUND - Permission.TRAIN_TROOPS) },
            people = world.people.filterNot { it.id == JointCommand.harborMaster },
            memberships = world.memberships.filterNot { it.organizationId.value in added },
            appointments = world.appointments.filterNot { it.personId == JointCommand.harborMaster },
            accounts = world.accounts.filterNot { it.ownerId?.value in added || it.ownerId == JointCommand.harborMaster },
            encounters = emptyList(),
        )
        val fresh = setOf("circle", "encounters", "journeys", "portraits", "standingOrders", "tactical")
        val payload = JsonObject(json.parseToJsonElement(json.encodeToString(WorldState.serializer(), old)).jsonObject.filterKeys { it !in fresh }).toString()
        return json.encodeToString(SaveCodec.Envelope.serializer(), SaveCodec.Envelope(7, SaveCodec.digest(payload), payload)).encodeToByteArray()
    }

    @Test fun format7KeepsTheCampaignAndGainsOnlyTheVacantCommand() {
        for (path in listOf(LifePath.COMMANDER, LifePath.PADAWAN, LifePath.GAR, LifePath.CIS)) {
            var start = OpeningScenario.create(path.draft().copy(name = "Ari Sol").commander())
            val duty = checkNotNull(DutyDesk.current(start))
            start = (Simulation.dispatch(start, SocietyOrder.Service(id(), start.playerId, duty.serial, DutyAction.ACCEPT)) as OrderResult.Applied).world
            val decoded = SaveCodec.decode(format7(start))
            val world = decoded.world
            assertTrue(decoded.needsBackup)
            assertEquals(start.player, world.player)
            assertEquals(start.service, world.service)
            assertEquals(start.ships, world.ships)
            assertEquals(start.groundFormations, world.groundFormations)
            assertEquals(start.account, world.account)
            assertEquals(start.appointments.filter { it.personId == start.playerId }, world.appointments.filter { it.personId == world.playerId })
            assertTrue(world.encounters.isEmpty())
            assertTrue(world.positionsById.containsKey(JointCommand.general) && JointCommand.general !in world.appointmentsByPosition)
            for (fleet in world.fleets) assertEquals(start.canCommand(start.playerId, fleet), world.canCommand(world.playerId, fleet))
            for (unit in world.groundFormations) assertEquals(start.canCommandGround(start.playerId, unit), world.canCommandGround(world.playerId, unit))
            val again = SaveCodec.decode(SaveCodec.encode(world))
            assertFalse(again.needsBackup)
            assertEquals(world, again.world)
        }
    }

    /** 0.3.4 wrote format 8: the same world without a wish. A battle in progress and a partner come along unchanged. */
    @Test fun format8KeepsPartnerAndRunningBattle() {
        val partner = CompanionDraft(name = "Mira Vale", age = 27)
        var start = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = partner).commander()).withoutCommands()
        fun run(order: Order) { start = (Simulation.dispatch(start, order) as OrderResult.Applied).world }
        val fleet = EntityId("fleet.first")
        run(SocietyOrder.Board(id(), start.playerId, fleet))
        run(MilitaryOrder.IssueMission(id(), start.playerId, fleet, MissionKind.ATTACK, EntityId("system.umbara")))
        while (start.contacts().isEmpty()) start = Simulation.advance(start, 100, true).world
        run(TacticalOrder.Begin(id(), start.playerId, start.contacts().single().id))
        start = start.copy(tactical = TacticalEngine.advance(start.tactical!!, 120))
        val payload = JsonObject(json.parseToJsonElement(json.encodeToString(WorldState.serializer(), start)).jsonObject.filterKeys { it != "wish" }).toString()
        val old = json.encodeToString(SaveCodec.Envelope.serializer(), SaveCodec.Envelope(8, SaveCodec.digest(payload), payload)).encodeToByteArray()
        val decoded = SaveCodec.decode(old)
        assertTrue("the original is kept", decoded.needsBackup)
        assertEquals(start.copy(story = LifeStory()), decoded.world.asBefore())
        assertNull("nobody is posted afterwards", decoded.world.wish)
        val again = SaveCodec.decode(SaveCodec.encode(decoded.world))
        assertFalse(again.needsBackup)
        assertEquals(decoded.world, again.world)
    }

    /** 0.3.4.1 wrote format 9. A battle in progress knows neither batteries nor projectiles and is finished without them, once. */
    @Test fun format9FinishesTheRunningBattleUnderItsOldRules() {
        val begun = LegacyBattle.world()
        val battle = begun.battles.single()
        val session = TacticalEngine.advance(TacticalEngine.delegate(LegacyBattle.begin(begun, battle, begun.playerId)), 150)
        val start = begun.copy(tactical = session)
        val unitKeys = setOf("heading", "turn", "weapons", "power", "stance", "aim", "docked", "jump", "ion", "disrupted", "weaponLoss", "engineLoss", "ammoAtStart")
        val sessionKeys = setOf("rules", "width", "height", "salvos", "impacts", "tallies", "serial")
        val full = json.parseToJsonElement(json.encodeToString(WorldState.serializer(), start)).jsonObject
        val tactical = full.getValue("tactical").jsonObject
        assertTrue("the test removes fields that exist", tactical.keys.containsAll(sessionKeys) && tactical.getValue("units").jsonArray.first().jsonObject.keys.containsAll(unitKeys))
        val units = JsonArray(tactical.getValue("units").jsonArray.map { unit -> JsonObject(unit.jsonObject.filterKeys { it !in unitKeys }) })
        val payload = JsonObject(full + ("tactical" to JsonObject(tactical.filterKeys { it !in sessionKeys } + ("units" to units)))).toString()
        val decoded = SaveCodec.decode(json.encodeToString(SaveCodec.Envelope.serializer(), SaveCodec.Envelope(9, SaveCodec.digest(payload), payload)).encodeToByteArray())
        assertTrue("the original is kept", decoded.needsBackup)
        // Format 12 counts munition and fuel on their own. Both begin with the one number the old format had.
        assertEquals("nothing but the ships' files is touched", start.copy(ships = decoded.world.ships, story = LifeStory()), decoded.world.asBefore())
        for (ship in decoded.world.ships) {
            val old = start.ships.single { it.id == ship.id }
            assertEquals("nothing is refilled or repaired", old.copy(systems = old.systems.copy(ammo = old.systems.supply, fuel = old.systems.supply), history = ship.history, stores = ship.stores), ship)
        }
        var running = decoded.world.tactical!!
        assertEquals(1, running.rules)
        while (!running.finished) running = TacticalEngine.advance(running, 50)
        assertTrue(running.salvos.isEmpty() && running.units.all { it.weapons.isEmpty() })
        val conclude = TacticalOrder.Conclude(id(), start.playerId, battle.id)
        val after = (Simulation.dispatch(decoded.world.copy(tactical = running), conclude) as OrderResult.Applied).world
        assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(after, conclude))
        assertNull("no values are invented for the old rules", after.battleReports.single().record)
        for (ship in after.ships) assertTrue(ship.condition <= start.ships.single { it.id == ship.id }.condition)
        val again = SaveCodec.decode(SaveCodec.encode(after))
        assertFalse(again.needsBackup)
        assertEquals(after, again.world)
    }

    /** Salvos on their way, empty tubes, silenced guns and orders are part of the save. The battle goes on as if nothing had happened. */
    @Test fun aSavedBattleContinuesWithEverySalvoInFlight() {
        val (world, begun) = Skirmish.session(Skirmish.Side(listOf("venator", "arquitens"), listOf("v-19", "arc-170")), Skirmish.Side(listOf("providence", "munificent"), listOf("vulture", "hyena")), 17)
        var session = TacticalEngine.delegate(begun)
        repeat(6) {
            session = TacticalEngine.advance(session, 97)
            val read = SaveCodec.decode(SaveCodec.encode(world.copy(tactical = session)))
            assertFalse(read.needsBackup)
            assertEquals(session, read.world.tactical)
            assertEquals(TacticalEngine.advance(session, 200), TacticalEngine.advance(read.world.tactical!!, 200))
            session = read.world.tactical!!
        }
        assertTrue(session.serial > 50)
    }

    /** A battle of two hundred units in the middle of the fire, saved and read. The limit of a save is sixteen megabytes. */
    @Test fun aHugeBattleFitsIntoASave() {
        for (count in listOf(5, 25, 75)) {
            val (world, begun) = Skirmish.session(Skirmish.Side(List(count) { listOf("venator", "arquitens", "acclamator")[it % 3] }, List(count / 3) { "v-19" }),
                Skirmish.Side(List(count) { listOf("providence", "munificent", "recusant")[it % 3] }, List(count / 3) { "vulture" }), 5)
            val session = TacticalEngine.advance(TacticalEngine.delegate(begun), 300)
            val before = System.nanoTime()
            val bytes = SaveCodec.encode(world.copy(tactical = session))
            val written = System.nanoTime()
            assertEquals(session, SaveCodec.decode(bytes).world.tactical)
            println("SPEICHER | ${session.units.size} Einheiten, ${session.salvos.size} Salven | ${bytes.size / 1024} KiB, davon Gefecht ${(bytes.size - SaveCodec.encode(world.copy(tactical = null)).size) / 1024} KiB | schreiben ${(written - before) / 1_000_000} ms, lesen ${(System.nanoTime() - written) / 1_000_000} ms")
            assertTrue(bytes.size < SaveCodec.MAX_BYTES / 4)
        }
    }

    /** A draft parked in 0.3.4 knows neither age, page, rank nor posting. It still starts the same life. */
    @Test fun draftOfTheVersionBeforeStartsTheSameLife() {
        val draft = LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = CompanionDraft(name = "Mira Vale", age = 27))
        val full = json.parseToJsonElement(json.encodeToString(OriginDraft.serializer(), draft)).jsonObject
        val companion = JsonObject(full.getValue("companion").jsonObject.filterKeys { it !in setOf("rank", "posting") })
        val old = JsonObject(full.filterKeys { it !in setOf("age", "page") } + ("companion" to companion)).toString()
        val read = Json { ignoreUnknownKeys = true }.decodeFromString(OriginDraft.serializer(), old)
        assertEquals(draft, read)
        assertEquals(OpeningScenario.create(draft.commander()), OpeningScenario.create(read.commander()))
        assertNull(StartAge.problem(read))
        assertEquals(34, GalacticCalendar.age(OpeningScenario.create(read.commander()).player, 0))
    }

    @Test fun battleSurvivesProcessEndAndIsBookedOnce() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "battle-${UUID.randomUUID()}.db"
        val first = CampaignRepository(context, name)
        first.start(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol").commander())
        val player = first.world.value!!.playerId
        val fleet = EntityId("fleet.first")
        assertTrue(first.order(SocietyOrder.Board(id(), player, fleet)) is OrderResult.Applied)
        assertTrue(first.order(MilitaryOrder.IssueMission(id(), player, fleet, MissionKind.ATTACK, EntityId("system.umbara"))) is OrderResult.Applied)
        while (first.world.value!!.contacts().isEmpty()) first.advance(100, true)
        val battle = first.world.value!!.contacts().single().id
        assertTrue(first.order(TacticalOrder.Begin(id(), player, battle)) is OrderResult.Applied)
        first.fight(90)
        val hour = first.world.value!!.hour
        first.advance(24, true)
        assertEquals("campaign time waits for the battle", hour, first.world.value!!.hour)
        val paused = first.battle.value
        first.checkpoint()
        // The process ends here: no close, no goodbye.
        val second = CampaignRepository(context, name)
        second.resumeLatest()
        assertEquals(paused, second.battle.value)
        second.delegateBattle()
        assertTrue(second.battle.value!!.finished)
        val conclude = TacticalOrder.Conclude(id(), player, battle)
        assertTrue(second.order(conclude) is OrderResult.Applied)
        assertEquals(OrderResult.AlreadyApplied, second.order(conclude))
        val booked = second.world.value
        second.close()
        val third = CampaignRepository(context, name)
        third.resumeLatest()
        assertEquals(booked, third.world.value)
        assertNull(third.battle.value)
        assertTrue(third.order(conclude.copy(id = id())) is OrderResult.Refused)
        assertEquals(1, third.world.value!!.battleReports.size)
        first.close(); third.close()
        context.deleteDatabase(name)
        Unit
    }

    @Test fun sharedTimeMovesTheCampaignClock() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "time-${UUID.randomUUID()}.db"
        val repository = CampaignRepository(context, name)
        repository.start(LifePath.CITIZEN.draft().copy(name = "Ari Sol").commander())
        val world = repository.world.value!!
        val result = repository.order(SocietyOrder.Interact(id(), world.playerId, JointCommand.harborMaster, Interaction.TALK))
        assertTrue("$result", result is OrderResult.Applied)
        assertEquals(world.hour + Interaction.TALK.hours, repository.world.value!!.hour)
        repository.close()
        context.deleteDatabase(name)
        Unit
    }

    /** The shape both 0.3.5 builds wrote: no funding, no grants, no help, no number of the last paid assignment. */
    private fun format10(world: WorldState): ByteArray {
        val tree = json.parseToJsonElement(json.encodeToString(WorldState.serializer(), world)).jsonObject
        val payload = JsonObject(tree.filterKeys { it != "grants" }.mapValues { (key, value) -> when (key) {
            "rules" -> JsonObject(value.jsonObject.filterKeys { it != "funding" })
            "service" -> JsonObject(value.jsonObject.filterKeys { it !in setOf("paid", "guide") })
            else -> value
        } }).toString()
        assertFalse("funding" in payload)
        return json.encodeToString(SaveCodec.Envelope.serializer(), SaveCodec.Envelope(10, SaveCodec.digest(payload), payload)).encodeToByteArray()
    }

    @Test fun format10KeepsMoneyRulesAndTheRunningHardpointBattle() {
        for (rules in listOf(RuleProfile(), RuleProfile(GameMode.SANDBOX, reserveBudget = true), RuleProfile(GameMode.CREATIVE, unlimitedResources = true))) {
            var w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", mode = rules.mode, rules = rules).commander()).withoutCommands()
            fun run(order: Order) { w = (Simulation.dispatch(w, order) as OrderResult.Applied).world }
            run(Order.Commission(id(), w.playerId, EntityId("facility.kuat"), EntityId("hull.consular")))
            run(SocietyOrder.Board(id(), w.playerId, EntityId("fleet.first")))
            run(MilitaryOrder.IssueMission(id(), w.playerId, EntityId("fleet.first"), MissionKind.ATTACK, EntityId("system.umbara")))
            while (w.contacts().isEmpty()) w = Simulation.advance(w, 100).world
            run(TacticalOrder.Begin(id(), w.playerId, w.contacts().single().id))
            var session = TacticalEngine.delegate(w.tactical!!)
            while (session.salvos.isEmpty() || session.units.none { u -> u.weapons.any { it.cooldown > 0 } }) session = TacticalEngine.advance(session, 1)
            w = w.copy(tactical = session).let { it.copy(service = it.service.copy(guide = GuideRecord())) }
            val decoded = SaveCodec.decode(format10(w))
            assertTrue(decoded.needsBackup)
            assertEquals("not one credit and not one shot differs", w.copy(story = LifeStory()), decoded.world.asBefore())
            assertEquals(if (rules.reserveBudget) Funding.RESERVE else Funding.STANDARD, decoded.world.rules.funding)
            assertEquals(Resources(360, 12, 8), Finance.daily(decoded.world))
            assertEquals(GuideMode.OFF, decoded.world.service.guide.mode)
            assertEquals(TacticalEngine.advance(session, 400), TacticalEngine.advance(decoded.world.tactical!!, 400))
            assertFalse(SaveCodec.decode(SaveCodec.encode(decoded.world)).needsBackup)
        }
    }

    @Test fun aProcessEndDuringProductionCostsAndPaysNothingTwice() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "production.db"
        context.deleteDatabase(name)
        val yard = EntityId("facility.kuat")
        var repository = CampaignRepository(context, name)
        repository.start(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", rules = RuleProfile().funded(Funding.BUILDUP)).commander())
        val actor = repository.world.value!!.playerId
        val offer = DutyDesk.offers(repository.world.value!!).first { it.kind == DutyKind.BUILDUP }
        assertTrue(repository.order(SocietyOrder.Service(id(), actor, offer.serial, DutyAction.ACCEPT, offer.kind)) is OrderResult.Applied)
        val order = BulkOrder.Ships(id(), actor, yard, EntityId("hull.consular"), 2)
        assertTrue(repository.order(order) is OrderResult.Applied)
        val before = repository.world.value!!
        repository.close()

        repository = CampaignRepository(context, name)
        assertTrue(repository.resumeLatest().loaded)
        assertEquals(before, repository.world.value)
        assertTrue("the same order again costs nothing", repository.order(order) is OrderResult.AlreadyApplied)
        assertEquals(before.account, repository.world.value!!.account)
        while (!repository.world.value!!.service.active!!.phase.terminal) repository.advanceTo(repository.world.value!!.hour + 24)
        val done = repository.world.value!!
        repository.close()

        repository = CampaignRepository(context, name)
        repository.resumeLatest()
        assertEquals(done, repository.world.value)
        repository.advanceTo(done.hour + 48)
        val after = repository.world.value!!
        assertEquals(1, after.ledger.count { it.reason == LedgerReason.MISSION_GRANT })
        assertEquals(after.hour / 24, after.ledger.count { it.reason == LedgerReason.DAILY_ALLOCATION }.toLong())
        val start = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", rules = RuleProfile().funded(Funding.BUILDUP)).commander())
        assertEquals(start.account.balance + after.ledger.fold(Resources(0, 0, 0)) { sum, it -> sum + it.change }, after.account.balance)
        repository.close()
    }

    @Test fun changingTheRulesKeepsTheStateBeforeInTheArchive() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        context.deleteDatabase("rules.db")
        val repository = CampaignRepository(context, "rules.db")
        repository.start(LifePath.COMMANDER.draft().copy(name = "Ari Sol").commander())
        val before = repository.world.value!!
        assertTrue(repository.adoptBuildup(id()) is OrderResult.Applied)
        val after = repository.world.value!!
        assertEquals(Finance.start(Funding.BUILDUP, Allegiance.REPUBLIC), after.account.balance)
        assertTrue(repository.adoptBuildup(id()) is OrderResult.Refused)
        val backup = repository.slots().single { it.name == "Sicherung vor Aufbau-Regelsatz" }
        assertEquals(before, repository.preview(backup.id))
        repository.restore(backup.id)
        assertEquals(Funding.STANDARD, repository.world.value!!.rules.funding)
        repository.close()
    }

    /** The same for a fight on the ground: the process ends in the middle, the fight goes on where it was and is booked once. */
    @Test fun groundBattleAndOperationSurviveProcessEnd() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val name = "ground-${UUID.randomUUID()}.db"
        val first = CampaignRepository(context, name)
        first.start(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())
        first.desk { GroundWorlds.landed(mapOf("clone-p1" to 6), mapOf("b1" to 4), it) }
        val player = first.world.value!!.playerId
        assertTrue(first.order(MilitaryOrder.StartGroundOp(id(), player, GroundWorlds.exp, GroundWorlds.umbara)) is OrderResult.Applied)
        val op = first.world.value!!.groundOperations.single { GroundWorlds.exp in it.attackerFormationIds }.id
        assertTrue(first.order(GroundOrder.Begin(id(), player, op)) is OrderResult.Applied)
        first.fightGround(80)
        val hour = first.world.value!!.hour
        first.advance(24, true)
        assertEquals("campaign time waits for the battle", hour, first.world.value!!.hour)
        val paused = first.ground.value
        assertEquals(80, paused!!.tick)
        first.checkpoint()
        val second = CampaignRepository(context, name)
        second.resumeLatest()
        assertEquals(paused, second.ground.value)
        // Right before the result is taken over: finished, but not yet part of the campaign.
        second.delegateGround(); second.checkpoint()
        assertTrue(second.ground.value!!.finished)
        val third = CampaignRepository(context, name)
        third.resumeLatest()
        assertEquals(second.ground.value, third.ground.value)
        assertTrue(third.world.value!!.groundReports.isEmpty())
        val conclude = GroundOrder.Conclude(id(), player, op)
        assertTrue(third.order(conclude) is OrderResult.Applied)
        assertEquals(OrderResult.AlreadyApplied, third.order(conclude))
        assertTrue(third.order(conclude.copy(id = id())) is OrderResult.Refused)
        // A prisoner, an appointment and a running operation are part of every save.
        third.desk { w -> w.copy(rendezvous = listOf(Rendezvous(EntityId("date.run.1"), w.people.first { it.id != w.playerId && it.id !in w.hidden }.id, w.hour + 30, w.player.locationId, "ein Abendessen", Chats.direct(w.people.first { it.id != w.playerId && it.id !in w.hidden }.id)))) }
        repeat(10) { third.advance(24, false) }
        val booked = third.world.value
        third.close()
        val last = CampaignRepository(context, name)
        last.resumeLatest()
        assertEquals(booked, last.world.value); assertNull(last.ground.value)
        assertEquals(1, last.world.value!!.groundReports.count { it.operationId == op })
        first.close(); second.close(); last.close()
        context.deleteDatabase(name)
        Unit
    }
}
