package ascendancy.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.text.TextLayoutResult
import ascendancy.designsystem.*
import ascendancy.model.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Sixteen places of the app in three widths and once with type of double size. On every page each thing that can be touched has a name and room for a finger,
 * and no button loses its words. Findings are collected over the whole way, so that one run shows all of them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AuditV100Test : UiFlow(LifePath.JEDI_GENERAL, { it.copy(council = ascendancy.simulation.CouncilDesk.convene(it).council) }) {
    private val found = mutableListOf<String>(); private var pages = 0; private var touched = 0; private lateinit var size: String

    private fun look(name: String) {
        compose.waitForIdle(); pages++; shot("audit-$size-$name"); val density = compose.density.density; val root = compose.activity.window.decorView; val w = root.width.toFloat(); val h = root.height.toFloat()
        // Words never lie on other words. Two texts that share more than a sliver of the same ground are a finding.
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { n -> val b = runCatching { n.boundsInWindow }.getOrNull()?.takeIf { it.height > 4f && it.width > 4f } ?: return@mapNotNull null; Triple(n, b, n.config[SemanticsProperties.Text].joinToString(" ") { it.text }) }.filter { it.third.trim().length > 3 }
        for ((i, one) in texts.withIndex()) for (two in texts.drop(i + 1)) { val c = one.second.intersect(two.second); if (c.width > 6f && c.height > 6f * density && one.first.root == two.first.root && "map" !in name && name != "s09-karte" && name != "s09-ebenen") found += "$size $name: übereinander: „${one.third.take(30)}“ und „${two.third.take(30)}“" }
        val nodes = compose.onAllNodes(hasClickAction() and isEnabled()).fetchSemanticsNodes()
        for (n in nodes) { val b = runCatching { n.boundsInRoot }.getOrNull() ?: continue; if (b.top <= 1f || b.bottom >= h - 1f || b.left < 0f || b.right > w || b.width <= 0f) continue; touched++
            val c = n.config; val words = (c.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + c.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + listOfNotNull(c.getOrNull(SemanticsProperties.EditableText)?.text)).joinToString(" "); val id = c.getOrNull(SemanticsProperties.TestTag) ?: words.take(40)
            if (words.isBlank() && c.getOrNull(SemanticsActions.SetText) == null) found += "$size $name: ohne Namen: $id"
            // What the edge of a list cuts off is still as large once it is scrolled into view.
            val t = n.touchBoundsInRoot; val wide = maxOf(t.width, n.size.width.toFloat()); val high = maxOf(t.height, n.size.height.toFloat()); if (minOf(wide, high) / density < 47.5f) found += "$size $name: zu klein: $id ${(wide / density).toInt()}×${(high / density).toInt()}"
            if (c.getOrNull(SemanticsProperties.Role) == androidx.compose.ui.semantics.Role.Button) for (part in listOf(n) + n.children.flatMap { listOf(it) + it.children }) { val out = mutableListOf<TextLayoutResult>(); runCatching { part.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(out) }; out.firstOrNull()?.takeIf { it.lineCount > 0 && it.layoutInput.text.length < 34 && it.isLineEllipsized(it.lineCount - 1) }?.let { found += "$size $name: abgeschnitten: ${it.layoutInput.text}" } }
        }
    }

    private fun walk(name: String) {
        size = name; compose.waitUntil(60_000) { idle(); seen("continue_campaign") }; look("s01-start"); if (seen("news_open")) { tap("news_open"); look("s01-neu"); tap("news_seen"); assertFalse(vm.updated) }
        tap("new_campaign"); look("s02-geschichte"); tap("templates"); tap("v1.COMMANDER"); look("s02-schnellanlage"); vmPage("Begleitung")?.let { look("s03-begleitung") }; repeat(5) { if (!seen("continue_campaign")) { compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; idle(); compose.waitForIdle() } }
        enter(); look("s05-heute"); tab("nav_PROFILE"); look("s06-person"); tab("nav_HOLONET"); look("s08-chats"); tag("contacts_Menschen").performClick(); look("s08-menschen"); tag("contacts_Meldungen").performClick(); look("s08-meldungen")
        tab("nav_GALAXY"); look("s09-karte"); tag("map_filter_toggle").performClick(); look("s09-ebenen"); tag("map_filter_toggle").performClick()
        tab("nav_MANAGE"); for ((t, s) in listOf("Lage" to "s07-lage", "Stab" to "s07-stab", "Einsätze" to "s10-einsaetze", "Flotten" to "s10-flotten", "Truppen" to "s10-truppen", "Produktion" to "s11-produktion")) { compose.onAllNodes(hasText(t) and isSelectable()).onFirst().let { runCatching { it.performScrollTo() }; it.performClick() }; look(s) }
        compose.onAllNodes(hasText("Lage") and isSelectable()).onFirst().let { runCatching { it.performScrollTo() }; it.performClick() }; tap("manage_council"); look("s13-ausschuss"); back()
        // The pages that 1.1.0 has added or rebuilt.
        tap("manage_council"); tap("council_propose"); look("s13-antrag"); back(); back()
        tap("command_front"); look("s18-front"); back(); tap("command_build"); look("s11-werft"); tap("quick_order_hull.pelta"); look("s11-bestellung"); Host.back(compose); compose.waitForIdle(); back(); tap("command_task"); look("s07-auftrag"); back()
        val ship = world.ships.first { x -> world.canCommand(world.playerId, world.fleet(x.fleetId)) }; tap("fleet_card_${ship.fleetId.value}"); look("s09-verband"); tap("fleet_ship_${ship.id.value}"); look("s09-schiff"); words("Details"); tag("class_standing").performScrollTo(); look("s09-klasse"); back(); back()
        tab("nav_PROFILE"); tap("open_quarters"); look("s14-privat"); for (part in listOf("home_invite", "home_place", "home_plans")) { tap(part); look("s14-$part") }; back(); tap("profile_file"); look("s05-akte"); back()
        for ((file, s) in listOf(DetailPage.CHRONICLE to "s14-chronik")) open(file).also { look(s) }
        repeat(6) { if (!seen("continue_campaign")) { compose.activity.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; idle(); compose.waitForIdle() } }
        tag("continue_campaign"); compose.onNodeWithContentDescription("Einstellungen").performScrollTo().performClick(); compose.waitForIdle(); tag("follow_switch"); look("s16-einstellungen")
    }
    private enum class DetailPage { CHRONICLE }
    private fun vmPage(label: String): Unit? { val m = hasText(label) and hasClickAction(); return if (compose.onAllNodes(m).fetchSemanticsNodes().isEmpty()) null else compose.onAllNodes(m).onFirst().let { runCatching { it.performScrollTo() }; it.performClick(); compose.waitForIdle() } }
    private fun open(page: DetailPage) { tab("nav_PROFILE"); val m = hasText("Chronik", substring = true) and hasClickAction(); runCatching { compose.onNodeWithTag("campaign_list").performScrollToNode(m) }; if (compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()) { compose.onAllNodes(m).onFirst().performClick(); compose.waitForIdle() } }
    private fun done() { println("MESSWERT | AUDIT | $size | $pages Seiten, $touched Berührungsziele, ${found.size} Befunde"); assertEquals(found.distinct().joinToString("\n"), 0, found.size) }

    @Test @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi") fun width360() { walk("360"); done() }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun width412() { walk("412"); done() }
    @Test @Config(sdk = [34], qualifiers = "w430dp-h932dp-xhdpi") fun width430() { walk("430"); done() }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi", fontScale = 2f) fun doubleType() { walk("360-gross"); done() }
}

/** Contrast of the colours that carry words, against every ground they stand on. WCAG 2.1: 4.5 for text, 3 for symbols and very large type. */
class ContrastV100Test {
    private fun ratio(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return maxOf(x, y) / minOf(x, y) }
    @Test fun wordsCanBeRead() {
        val grounds = mapOf("Oled" to Republic.Oled, "Base" to Republic.Base, "Raised" to Republic.Raised)
        val words = mapOf("text" to Os.text, "quiet" to Os.quiet, "faint" to Os.faint, "action" to Os.action, "good" to Os.good, "warning" to Os.warning, "danger" to Os.danger, "locked" to Os.locked, "Muted" to Republic.Muted, "Subtle" to Republic.Subtle, "Metal" to Republic.Metal, "Paper" to Republic.Paper)
        val table = words.flatMap { (n, c) -> grounds.map { (g, b) -> Triple(n, g, ratio(c, b)) } }; println("MESSWERT | KONTRAST | " + table.groupBy { it.first }.map { (n, l) -> "$n " + l.joinToString("/") { "%.1f".format(it.third) } })
        assertEquals("", table.filter { it.third < 4.5f }.joinToString { "${it.first} auf ${it.second} %.2f".format(it.third) })
    }
}
