package ascendancy.app

import androidx.compose.ui.test.*
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Assert.*
import org.junit.Test

/** The new pages of a commander, each reached by touch from the five areas and used once. */
abstract class CommandLegacyFlow : UiFlow(LifePath.COMMANDER, { w -> val x = Simulation.advance(w, 72, false).world
    val f = StaffDesk.fleets(x).first(); val hurt = x.shipsByFleet.getValue(f.id).first { it.combatant }; x.copy(ships = x.ships.map { if (it.id == hurt.id) it.copy(condition = 62, systems = it.systems.copy(supply = 55, ammo = 55, fuel = 55)) else it }, journeys = emptyList()) }) {
    @Test fun staffAndFolder() {
        enter(); arrive(); listed("open_dossier"); shot("zentrale"); tap("open_dossier"); tag("dossier"); shot("dienstmappe"); back()
        tab("nav_MANAGE"); settle { true }; listed("command_tools"); shot("kommando"); tap("tool_office"); shot("stab"); tap("post_LOGISTICS"); shot("stab-logistik-leer")
        val who = OfficeDesk.candidates(world, OfficePost.LOGISTICS).first(); tap("pick_${who.id.value}"); settle { world.legacy.office.size == 1 }; assertTrue(content("office_file").contains(who.name)); shot("stab-logistik")
        val before = world.account.balance; tap("proposal_0"); settle { world.account.balance != before }
        tap("post_delegate"); settle { world.legacy.office.single().delegated }; back(); shot("stab-besetzt")
        tab("nav_MORE"); settle { true }; tap("more_ledger"); tag("account_period"); shot("dienstkonto"); back()
    }
    @Test fun exercise() {
        enter(); arrive(); tab("nav_MANAGE"); settle { true }; tap("tool_academy"); shot("akademie"); val ships = world.ships; tap("drill_lead"); settle { vm.exercise != null }; tag("tactical_screen"); shot("uebung-beginn")
        if (seen("briefing_close")) tap("briefing_close")
        tag("battle_pause").performClick(); compose.waitUntil(Host.PATIENCE) { idle(); (vm.exerciseSession.value?.tick ?: 0) > 60 }; compose.runOnUiThread { vm.playBattle(0) }; compose.waitUntil(20_000) { idle(); !vm.battleClockActive }; shot("uebung-gefecht")
        compose.runOnUiThread { vm.delegateBattle() }; compose.waitUntil(Host.PATIENCE) { idle(); vm.exerciseSession.value?.finished == true }
        compose.runOnUiThread { vm.concludeBattle(vm.exerciseSession.value!!.battleId) {} }; settle { vm.exercise == null && world.legacy.drills.size == 1 }
        assertEquals("kein Schiff verloren oder beschädigt", ships.map { it.id to it.condition }, world.ships.filter { s -> ships.any { it.id == s.id } }.map { it.id to it.condition }); assertTrue(world.legacy.drills.single().led)
        tag("drill_result"); shot("akademie-auswertung"); tap("open_laboratory"); shot("labor"); tap("lab_result_only"); settle { vm.trial != null }; tag("lab_result"); shot("labor-ergebnis")
    }
    @Test fun sequenceAndWorks() {
        enter(); arrive(); tab("nav_MANAGE"); settle { true }; tap("tool_sequence"); type("Name der Folge", "Nordrunde")
        repeat(2) { val node = compose.onAllNodes(SemanticsMatcher("Ziel") { n -> n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.TestTag) { null }?.startsWith("target_") == true }).fetchSemanticsNodes()[it].config[androidx.compose.ui.semantics.SemanticsProperties.TestTag]; tap(node); tag("stage_$it") }
        shot("einsatzfolge-planen"); tap("sequence_go"); settle { world.legacy.sequences.size == 1 }; tab("nav_MANAGE"); settle { true }; tap("tool_sequence"); tag("sequence_file"); shot("einsatzfolge"); back()
        tab("nav_MANAGE"); settle { true }; tap("tool_works"); shot("ausbau"); tap("work_SICKBAY"); tap("work_build_SICKBAY"); settle { world.legacy.works.size == 1 }; shot("ausbau-laeuft"); back()
    }
    @Test fun aboardTemplatesAndReport() {
        enter(); arrive(); val fleet = StaffDesk.fleets(world).first(); tab("nav_MANAGE"); settle { true }; tap("fleet_card_${fleet.id.value}"); tap("open_aboard")
        for (place in listOf("Brücke", "Hangar", "Technik", "Krankenstation", "Kantine", "Quartier")) { words(place); shot("bord-${place.lowercase()}") }; back()
        words("Verwaltung"); tap("office_LEAD"); type("Name der Vorlage", "Stammverband"); tap("template_keep"); settle { world.legacy.templates.size == 1 }; tap("template_${world.legacy.templates.single().id.value}"); shot("vorlage"); back()
        tab("nav_MORE"); settle { true }; tap("more_chronicle"); tap("chronicle_filters"); shot("chronik-filter"); back()
        tab("nav_MORE"); settle { true }; tap("more_guide"); tap("difficulty_CALM"); settle { world.rules.difficulty == Difficulty.CALM }; shot("schwierigkeit")
    }
}

/** A civil life: an event in the region that is decided step by step, and an office with a region of its own. */
abstract class CivilLegacyFlow : UiFlow(LifePath.DELEGATE, { w -> val x = Simulation.advance(w, 72, false).world; val place = x.systems.first { it.controllerId == x.player.factionId && (it.economy?.population?.total ?: 0) > 0 && it.id != x.player.locationId }
    RegionDesk.begin(x.copy(service = x.service.copy(successes = 2, serial = maxOf(3, x.service.serial))), ChainKind.PARLEY, place, x.people.first { !it.important && it.factionId == x.player.factionId && it.age >= 18 }) }) {
    @Test fun eventAndOffice() {
        enter(); arrive(); tap("open_dossier"); tap("dossier_chain"); shot("ereignis"); tap("chain_getrennt"); settle { !RegionDesk.current(world)!!.asks }; shot("ereignis-laeuft")
        wait("chain_wait") { RegionDesk.current(world)?.steps?.size == 1 }; shot("ereignis-zweite-stufe"); tap("chain_probe"); settle { RegionDesk.current(world)?.asks == false }; wait("chain_wait") { RegionDesk.current(world) == null }; tag("chain_result"); shot("ereignis-ende"); back()
        tab("nav_MORE"); settle { true }; tap("more_chains"); shot("ereignis-journal"); back()
        tab("nav_MANAGE"); settle { true }; tap("open_portfolio"); tap("ressort_BUILDING"); shot("ressort-waehlen"); tap("portfolio_take"); settle { world.legacy.portfolio != null }; shot("ressort")
        tap("project_REPAIR"); val place = PortfolioDesk.places(world, world.legacy.portfolio!!).first(); tap("project_at_${place.id.value}"); settle { world.legacy.portfolio!!.projects.size == 1 }; shot("ressort-vorhaben")
        val saved = saveLeaveAndLoad("Ressort"); assertEquals(saved.legacy, world.legacy)
    }
}
