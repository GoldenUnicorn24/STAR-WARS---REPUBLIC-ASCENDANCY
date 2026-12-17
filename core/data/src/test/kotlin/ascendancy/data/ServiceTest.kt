package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class ServiceTest {
    private fun start(path: LifePath) = OpeningScenario.create(path.draft().copy(name = "Ari Sol").commander())

    private fun act(world: WorldState, action: DutyAction): WorldState {
        val cmd = SocietyOrder.Service(EntityId("cmd.duty-${world.service.serial}-$action"), world.playerId, world.service.serial, action)
        val result = Simulation.dispatch(world, cmd) as OrderResult.Applied
        assertEquals(OrderResult.AlreadyApplied, Simulation.dispatch(result.world, cmd))
        assertTrue(Simulation.dispatch(result.world, cmd.copy(id = EntityId("cmd.retry"))) is OrderResult.Refused)
        return result.world
    }

    @Test fun limitedCommand() {
        val stock = start(LifePath.WATCH).groundFormations.sumOf { it.totalElements }
        for (path in listOf(LifePath.MILITIA, LifePath.GAR)) {
            val w = start(path)
            assertEquals(stock, w.groundFormations.sumOf { it.totalElements })
            val unit = w.groundFormations.single { w.canCommandGround(w.playerId, it) }
            assertEquals(w.player.locationId, unit.systemId)
            assertFalse(w.fleets.any { w.canCommand(w.playerId, it) })
            assertFalse(w.copy(appointments = emptyList()).canCommandGround(w.playerId, unit))
        }
    }

    @Test fun careers() {
        for (path in LifePath.entries) {
            var w = start(path)
            SaveCodec.validate(w)
            assertEquals(path.key, w.service.story)
            if (path == LifePath.COMMANDER) {
                assertTrue(w.canCommand(w.playerId, w.fleets.first()))
                assertFalse(w.canCommand(w.playerId, w.fleet(EntityId("fleet.patrol"))))
            }
            val long = path == LifePath.COMMANDER || path == LifePath.PADAWAN
            // Since 0.3.4 an experienced officer also receives assignments with several stages. The pilot plays
            // them through the same orders as the screens. The introductory part still runs step by step here.
            val results = mutableListOf<String>(); var idle = 0
            val plain = path in setOf(LifePath.TROOPER, LifePath.CITIZEN, LifePath.JEDI_GENERAL)
            while (if (long) w.hour < 2160 else if (plain) w.service.successes < 12 else !w.service.instructor) {
                check(w.service.serial < 80) { "$path $results" }
                // A lost battle can end in captivity. The time there passes without service, and afterwards the career goes on.
                val job = if (w.playerId in w.captivity) null else DutyDesk.current(w)
                if (job == null) {
                    check(w.custody.any { it.personId == w.playerId }) { "$path ${w.hour} without service: ${w.service}" }
                    check(idle++ < 400) { "$path ${w.hour} never comes back into service" }
                    w = Simulation.advance(w, 24, false).world; continue
                }
                if (job.steps.isNotEmpty()) {
                    val pilot = CampaignPilot(w) { d, state -> if (DutyDesk.canLeadTeam(state, d)) DutyAction.TEACH else DutyAction.CAREFUL }
                    pilot.sequence = job.serial.toInt() * 1_000
                    results += "${job.kind}:${pilot.play()}@${pilot.w.hour}"
                    pilot.check()
                    w = pilot.w
                    continue
                }
                w = act(w, DutyAction.ACCEPT)
                w = act(w, if (job.serial == 2L) DutyAction.DIRECT else if (DutyDesk.canLeadTeam(w, job)) DutyAction.TEACH else DutyAction.CAREFUL)
                if (job.serial == 1L || job.kind == DutyKind.PATROL) {
                    val loaded = SaveCodec.decode(SaveCodec.encode(w)).world
                    assertEquals(w.service, loaded.service)
                    w = loaded
                }
                while (!w.service.active!!.phase.terminal) w = Simulation.advance(w, 100).world
                results += "${job.kind}:${w.service.active!!.phase}@${w.hour}"
                w = act(w, DutyAction.FILE)
            }
            println("$path ${w.hour}h ${w.service.successes} Erfolge · ${SaveCodec.encode(w).size} B · $results")
            if (plain) assertTrue(w.service.successes >= 12)
            else { assertTrue(w.service.instructor); assertTrue(w.service.qualified) }
        }
    }

    @Test fun promotion() {
        var w = start(LifePath.PADAWAN)
        val original = w.appointmentsByPerson.getValue(w.playerId).single()
        val cmd = SocietyOrder.Review(EntityId("cmd.review"), w.playerId, EntityId("position.jedi-knight"))
        assertTrue(Simulation.dispatch(w, cmd) is OrderResult.Refused)
        repeat(24) {
            if (requireNotNull(DutyDesk.current(w)).steps.isNotEmpty()) {
                val pilot = CampaignPilot(w) { _, _ -> DutyAction.CAREFUL }
                pilot.sequence = w.service.serial.toInt() * 1_000
                pilot.play()
                w = pilot.w
            } else {
                w = act(act(w, DutyAction.ACCEPT), DutyAction.CAREFUL)
                w = act(Simulation.advance(w, 100, false).world, DutyAction.FILE)
            }
            if (ServiceReview.next(w)?.reason == null) {
                val result = (Simulation.dispatch(w, cmd) as OrderResult.Applied).world
                SaveCodec.validate(result)
                assertFalse(original in result.appointments)
                assertEquals(cmd.position, result.appointmentsByPerson.getValue(w.playerId).single().positionId)
                assertTrue(result.hasMandate(w.playerId, EntityId("org.jedi"), Permission.RECOMMEND))
                println("Ritterprüfung bei ${result.hour} h")
                return
            }
        }
        fail(ServiceReview.next(w).toString())
    }

    @Test fun controlAndDeadline() {
        val w = act(start(LifePath.WATCH), DutyAction.ACCEPT)
        val d = w.service.active!!
        val lost = w.copy(systems = w.systems.map { if (it.id == d.system) it.copy(controllerId = EntityId("faction.cis")) else it })
        assertEquals(DutyPhase.INVALID, Simulation.advance(lost, 1).world.service.active!!.phase)
        val late = Simulation.advance(Simulation.advance(w, 100, false).world, 100, false).world
        assertEquals(DutyPhase.FAILURE, late.service.active!!.phase)
        assertNotNull(DutyDesk.current(act(late, DutyAction.FILE)))
    }

    @Test fun promiseChangesAssignment() {
        val paths = listOf("act", "listen").map { promise ->
            val draft = OriginDraft(name = "Ari Sol", catalog = 2, choices = mapOf("v2.promise" to promise))
            var w = OpeningScenario.create(draft.commander())
            repeat(3) {
                w = act(act(w, DutyAction.ACCEPT), DutyAction.CAREFUL)
                w = act(Simulation.advance(w, 100, false).world, DutyAction.FILE)
            }
            requireNotNull(DutyDesk.current(SaveCodec.decode(SaveCodec.encode(w)).world)).skill
        }
        assertEquals(listOf(Skill.DISCIPLINE, Skill.DIPLOMACY), paths)
    }

    @Test fun stories() {
        val nodes = mutableSetOf<String>()
        OriginTrack.entries.forEach { track ->
            var d = OriginDraft(name = "Ari Sol", track = track, homeworldId = track.defaultHomeworld, catalog = 2)
            for (i in 0 until 20) {
                val scene = OriginsEngine.scenesFor(d)[i]
                nodes += scene.id
                d = d.copy(choices = d.choices + (scene.id to scene.choices.first().id))
            }
            assertEquals(7, OriginsEngine.scenesFor(d).map { it.chapter }.distinct().size)
            assertEquals(20, d.startFile().biography.size)
            assertEquals(d.startFile(), d.copy(gender = "x").startFile())
            SaveCodec.validate(OpeningScenario.create(d.commander()))
        }
        assertTrue(nodes.size >= 45)
        val d = OriginDraft(catalog = 2, homeworldId = "system.corellia")
        assertEquals(OriginTrack.MILITIA, d.copy(choices = mapOf("v2.direction" to "MILITIA")).startFile().track)
        assertNotEquals(OriginsEngine.scenesFor(d)[3], OriginsEngine.scenesFor(d.copy(choices = mapOf("v2.circle" to "listen")))[3])
    }
}
