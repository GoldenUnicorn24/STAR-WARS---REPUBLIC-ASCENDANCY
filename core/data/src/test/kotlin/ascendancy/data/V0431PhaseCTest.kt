package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

class V0431PhaseCTest {
    private var seq = 1
    private fun cmdId() = EntityId("cmd.v0431c-${seq++}")

    @Test
    fun citizenCannotRecruitClonesBuildStationsGrantAwardsOrFakeMilitaryHoloNet() {
        val citizenWorld = OpeningScenario.create(
            LifePath.CITIZEN.draft().copy(name = "Bürger Kor", age = 24, circle = CircleMode.NONE).commander(),
        )
        val me = citizenWorld.playerId
        val kuat = EntityId("system.kuat")

        // Citizen lacks military mandate -> all military commands refused without side effect
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(citizenWorld, MilitaryCommandOrder.InitializeCoreClones(cmdId(), me)))
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(citizenWorld, MilitaryCommandOrder.RecruitCoreClone(cmdId(), me, "CT-9901", "Rogue", CloneRole.SCOUT)))
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(citizenWorld, MilitaryCommandOrder.BuildStation(cmdId(), me, kuat, StationKind.DEFENSE_PLATFORM)))
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(citizenWorld, MilitaryCommandOrder.GrantAward(cmdId(), me, citizenWorld.people.first { it.id != me && it.factionId == citizenWorld.player.factionId }.id, AwardKind.CAMPAIGN_STAR, "Unbefugt")))
        // Citizen cannot publish official military dispatch, but CAN post on CIVIL_WIRE
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(citizenWorld, CompanionCommand.PublishHoloBroadcast(cmdId(), me, HoloChannel.FRONT_DISPATCH, "Fake Frontbericht", "Unbefugte Meldung")))
        val civilPost = Simulation.dispatch(citizenWorld, CompanionCommand.PublishHoloBroadcast(cmdId(), me, HoloChannel.CIVIL_WIRE, "Zivilmeldung", "Lagebericht vom Raumhafen"))
        assertTrue(civilPost is OrderResult.Applied)
    }

    @Test
    fun authorizedCommanderInitializesClonesWithCanonicalRexLinkAndBuildsNonInstantStation() {
        val base = OpeningScenario.create(
            LifePath.JEDI_GENERAL.draft().copy(name = "Leon Stark", age = 24, circle = CircleMode.NONE).commander(),
        )
        val world = base.copy(account = base.account.copy(balance = Resources(100_000, 1_000, 1_000)))
        val me = world.playerId

        val withClones = (Simulation.dispatch(world, MilitaryCommandOrder.InitializeCoreClones(cmdId(), me)) as OrderResult.Applied).world
        val rex = withClones.clones.single { it.ctNumber == "CT-7567" }
        assertEquals(CanonicalNpcCatalog.REX, rex.canonicalPersonId)

        // Cannot self-award
        assertEquals(OrderResult.Refused(Rejection.AUTHORITY), Simulation.dispatch(withClones, MilitaryCommandOrder.GrantAward(cmdId(), me, me, AwardKind.CAMPAIGN_STAR, "Selbstverleihung")))
        // Can award Rex once, duplicate identical award blocked
        val awarded = (Simulation.dispatch(withClones, MilitaryCommandOrder.GrantAward(cmdId(), me, rex.id, AwardKind.CAMPAIGN_STAR, "Einsatz bei Geonosis")) as OrderResult.Applied).world
        assertEquals(OrderResult.Refused(Rejection.ALREADY_EXISTS), Simulation.dispatch(awarded, MilitaryCommandOrder.GrantAward(cmdId(), me, rex.id, AwardKind.CAMPAIGN_STAR, "Einsatz bei Geonosis")))

        // Non-creative station starts under construction (<100% hull/shields), NOT instant 100% fortress
        val withStation = (Simulation.dispatch(awarded, MilitaryCommandOrder.BuildStation(cmdId(), me, EntityId("system.kuat"), StationKind.DEFENSE_PLATFORM)) as OrderResult.Applied).world
        val station = withStation.stations.last()
        assertTrue(station.hull < 100 && station.shieldGenerator < 100)
        SaveCodec.validate(withStation)
    }

    @Test
    fun unqualifiedCitizenCannotMentorJediMasterAndNpcCanDeclineRomanceWithoutServicePenalty() {
        val base = OpeningScenario.create(
            LifePath.CITIZEN.draft().copy(name = "Taro", age = 24, circle = CircleMode.NONE).commander(),
        )
        val withCanon = CanonicalNpcCatalog.ensureInstalled(base)
        val me = withCanon.playerId
        val obiWan = CanonicalNpcCatalog.OBI_WAN
        // Move player to Obi-Wan's location
        val together = withCanon.copy(
            people = withCanon.people.map {
                if (it.id == me) it.copy(locationId = withCanon.peopleById.getValue(obiWan).locationId, skills = CharacterSkills(Skill.entries.associateWith { 30 })) else it
            },
        )
        // Unqualified citizen cannot mentor Obi-Wan in Force/Discipline
        assertEquals(
            OrderResult.Refused(Rejection.AUTHORITY),
            Simulation.dispatch(together, CompanionCommand.RunMentoring(cmdId(), me, obiWan, MentoringFocus.DISCIPLINE, actorIsMentor = true)),
        )

        // CircleMode.NONE does NOT permanently ban adult romantic proposals (NOT refused with INVALID);
        // instead, because trust/sympathy is too low, Obi-Wan politely declines without service penalty!
        val proposal = Simulation.dispatch(together, CompanionCommand.PersonalInteraction(cmdId(), me, obiWan, PersonalInteractionKind.DEEPEN_BOND))
        assertTrue(proposal is OrderResult.Applied)
        val after = (proposal as OrderResult.Applied).world
        assertTrue(after.chronicle.recent.last().effect.contains("lehnt"))
        // Cooldown prevents click-farming immediately
        assertEquals(
            OrderResult.Refused(Rejection.COOLDOWN),
            Simulation.dispatch(after, CompanionCommand.PersonalInteraction(cmdId(), me, obiWan, PersonalInteractionKind.OFF_DUTY_DINNER)),
        )
    }
}
