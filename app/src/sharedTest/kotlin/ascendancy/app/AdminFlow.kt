package ascendancy.app

import androidx.compose.ui.test.*
import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Test

/** The two pages that were too long until 1.3: who runs a fleet, and what an organization is to the player. Every office is opened by touch, and every way leads back. */
abstract class AdminFlow : UiFlow(LifePath.COMMANDER) {
    @Test fun offices() {
        enter(); arrive(); shot("zentrale"); tab("nav_MANAGE"); settle { true }; shot("kommando")
        val fleet = world.fleets.first { world.canCommand(world.playerId, it) && world.shipsByFleet[it.id].orEmpty().isNotEmpty() }
        tap("fleet_card_${fleet.id.value}"); shot("verband"); words("Verwaltung"); settle { true }; shot("verwaltung")
        for (office in listOf("LEAD", "FORCE", "CADRE", "STATIONS", "SUPPORT", "QUARTERS", "HONOURS", "DEPUTY")) {
            tap("office_$office"); tag("office_back"); assertFalse("$office lässt die Liste stehen", seen("office_LEAD")); shot("verwaltung-${office.lowercase()}"); tap("office_back"); tag("office_LEAD") }
        tap("office_CADRE"); tap("init_core_clones"); settle { world.clones.isNotEmpty() }
        // The number on the button is the number that comes.
        assertEquals(MilitaryCommandCatalog.defaultCoreClones(fleet.factionId, null, null).size, world.clones.size); tap("office_back")
        assertTrue(content("office_CADRE").contains("${world.clones.size} von")); back()
    }
    @Test fun organization() {
        enter(); arrive(); tab("nav_MORE"); tap("more_organizations"); shot("organisationen"); back()
        tab("nav_MANAGE"); settle { true }; listed("manage_organizations")
        val own = world.membershipsByPerson[world.playerId]!!.first { m -> world.appointmentsByPerson[world.playerId]!!.any { world.positionsById[it.positionId]?.organizationId == m.organizationId } }.organizationId
        val post = world.appointmentsByPerson[world.playerId]!!.mapNotNull { world.positionsById[it.positionId] }.first { it.organizationId == own }
        tap("manage_organizations"); type("Organisation suchen", world.organizationsById.getValue(own).name); shot("organisationen-suche")
        compose.onAllNodes(hasText(world.organizationsById.getValue(own).name, substring = true) and hasClickAction() and !hasSetTextAction()).onFirst().performClick(); compose.waitForIdle()
        assertTrue(content("organization_place").contains(post.name)); shot("organisation"); words("Dienstposten"); compose.waitForIdle(); shot("organisation-posten"); words("Mitglieder"); shot("organisation-mitglieder"); words("Hierarchie"); shot("organisation-gliederung"); back()
    }
}
