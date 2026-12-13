package ascendancy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.app.art.ArtCatalog
import ascendancy.app.art.Artwork
import ascendancy.designsystem.*
import ascendancy.model.*

@Composable
internal fun Today(world: WorldState, wide: Boolean, open: (Detail) -> Unit) {
    val operation = world.corridor
    val phase = operation.status
    val current = world.fleets.first()
    val destination = Detail(DetailKind.SYSTEM, operation.systemId)
    val flagship = Detail(DetailKind.FLEET, current.id)
    CampaignList {
        item {
            ViewHeading("Heute", "Lagebesprechung · ${world.player.name}")
        }
        item {
            Box(
                Modifier.fillMaxWidth().clip(Republic.Corner).background(Republic.Base),
            ) {
                Artwork(ArtCatalog.Opening, Modifier.matchParentSize(), alignment = Alignment.TopEnd)
                Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                    0f to Color(0xF5101620), .54f to Color(0xE0101620), 1f to Color(0x40101620),
                )))
                Column(
                    Modifier.padding(18.dp).widthIn(max = if (wide) 470.dp else 400.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Eyebrow("KORRIDOR VULPTER", if (phase == CorridorStatus.DISRUPTED) Republic.Amber else Republic.Blue)
                    Text(
                        when (phase) {
                            CorridorStatus.WATCH -> "Bereit für den Einsatz"
                            CorridorStatus.DISRUPTED -> "Versorgung unterbrochen"
                            CorridorStatus.SECURED -> "Korridor gesichert"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Caption(
                        when (phase) {
                            CorridorStatus.WATCH -> "Kuat meldet Einsatzbereitschaft. Die zivile Route durch Vulpter steht unter Beobachtung."
                            CorridorStatus.DISRUPTED -> "Ein Verband vor Ort kann den zivilen Transit wieder freigeben."
                            CorridorStatus.SECURED -> "Der Transit ist wieder offen. Die Werft kann die Flotte weiter verstärken."
                        },
                    )
                    TextButton(
                        onClick = { open(if (phase == CorridorStatus.WATCH) flagship else destination) },
                        contentPadding = PaddingValues(end = 14.dp),
                    ) {
                        Text(if (phase == CorridorStatus.WATCH) "Einsatzverband öffnen" else "Vulpter öffnen")
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(16.dp))
                    }
                }
            }
        }
        item { BalanceStrip(world.account.balance) }
        item {
            SectionTitle("Im Einsatz")
            RepublicRow(
                current.name, "${world.ships.count { it.fleetId == current.id }} Schiffe · ${world.location(current)}",
                icon = Glyphs.Hub, onClick = { open(flagship) },
                trailing = { RowArrow() },
            )
            val yard = world.shipyards.first()
            val order = world.orders.find { it.shipyardId == yard.id }
            HorizontalDivider()
            RepublicRow(
                yard.name,
                order?.let { "${world.hull(it.hullId).name} · ${duration(it.readyHour - world.hour)} bis Indienststellung" }
                    ?: "Werftplatz frei",
                icon = Glyphs.Construction, onClick = { open(Detail(DetailKind.YARD, yard.id)) },
                trailing = { RowArrow() },
            )
        }
        item { SectionTitle("Letzte Meldung") }
        item {
            val dispatch = world.dispatches.last()
            ReportRow(world, dispatch) { open(Detail(DetailKind.REPORT, dispatch.id)) }
        }
    }
}

@Composable
internal fun Manage(world: WorldState, open: (Detail) -> Unit) {
    CampaignList {
        item { ViewHeading("Verwalten", "Flotten, Fertigung und Dienstkonto") }
        item { BalanceStrip(world.account.balance) { open(Detail(DetailKind.LEDGER)) } }
        item { Eyebrow("RAUMFLOTTE") }
        items(world.fleets, key = { it.id.value }) { fleet ->
            RepublicRow(
                fleet.name, "${world.ships.count { it.fleetId == fleet.id }} Schiffe · ${world.location(fleet)}",
                icon = Glyphs.Hub,
                onClick = { open(Detail(DetailKind.FLEET, fleet.id)) },
                trailing = { RowArrow() },
            )
            HorizontalDivider()
        }
        item { Eyebrow("FERTIGUNG") }
        items(world.shipyards, key = { it.id.value }) { yard ->
            val order = world.orders.find { it.shipyardId == yard.id }
            RepublicRow(
                yard.name,
                order?.let { "${world.hull(it.hullId).name} · ${duration(it.readyHour - world.hour)} verbleibend" }
                    ?: "1 freier Werftplatz",
                icon = Glyphs.Construction,
                onClick = { open(Detail(DetailKind.YARD, yard.id)) },
                trailing = { RowArrow() },
            )
        }
    }
}

@Composable
internal fun HoloNet(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    val reports = world.dispatches.asReversed().filter {
        when (model.reportFilter) {
            "Flotte" -> it.kind in setOf(DispatchKind.ARRIVAL, DispatchKind.DEPARTURE, DispatchKind.BRIEFING)
            "Werft" -> it.kind in setOf(DispatchKind.ORDER, DispatchKind.COMMISSIONED)
            "Versorgung" -> it.kind in setOf(DispatchKind.DISRUPTION, DispatchKind.RELIEF, DispatchKind.COMMERCE)
            else -> true
        }
    }
    CampaignList {
        item { ViewHeading("HoloNet", "Lageberichte und Einsatzchronik") }
        item {
            FilterLine(listOf("Alle", "Flotte", "Werft", "Versorgung"), model.reportFilter, model::filterReports)
        }
        if (reports.isEmpty()) item {
            RepublicPanel(Modifier.fillMaxWidth()) {
                SectionTitle("Keine Meldungen")
                Caption("Zu diesem Filter liegen noch keine Einsatzberichte vor.")
            }
        }
        items(reports, key = { it.id.value }) { report ->
            ReportRow(world, report) { open(Detail(DetailKind.REPORT, report.id)) }
            HorizontalDivider()
        }
    }
}

@Composable
internal fun ReportRow(world: WorldState, report: Dispatch, onClick: () -> Unit) {
    val brief = world.brief(report)
    RepublicRow(
        brief.title,
        "${brief.category} · ${timestamp(report.hour)}",
        icon = if (report.kind == DispatchKind.DISRUPTION) Glyphs.WarningAmber else Glyphs.Article,
        tint = brief.color, onClick = onClick, trailing = { RowArrow() },
    )
}

@Composable
internal fun Profile(
    world: WorldState,
    open: (Detail) -> Unit,
    saves: () -> Unit,
    settings: () -> Unit,
    menu: () -> Unit,
) {
    val person = world.player
    CampaignList {
        item { ViewHeading("Profil", "Dienstakte") }
        item {
            RepublicPanel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PersonPortrait(person, world.portrait, 58)
                    Column(Modifier.weight(1f)) {
                        Text(person.name, style = MaterialTheme.typography.headlineMedium)
                        Caption("${person.duty} · ${world.system(person.origin).name}")
                    }
                }
                StatusText(world.playerFaction.name)
            }
        }
        item {
            SectionTitle("Vollmachten")
            val permissions = buildList {
                if (world.hasPermission(person.id, person.factionId, Permission.ISSUE_FLIGHT_ORDERS)) add("Flottenbefehle")
                if (world.hasPermission(person.id, person.factionId, Permission.COMMISSION_SHIP)) add("Werftaufträge")
            }
            Caption(if (permissions.isEmpty()) "Keine dienstlichen Vollmachten." else permissions.joinToString(" · "))
            RepublicRow("Dienstkonto", "${number(world.account.balance.credits)} Credits", icon = Glyphs.AccountBalance,
                onClick = { open(Detail(DetailKind.LEDGER)) }, trailing = { RowArrow() })
        }
        item {
            SectionTitle("Kampagne")
            RepublicRow("Speicherstände", "Manuell sichern oder laden", icon = Glyphs.Save, onClick = saves)
            HorizontalDivider()
            RepublicRow("Einstellungen", null, icon = Glyphs.Tune, onClick = settings)
            HorizontalDivider()
            RepublicRow("Hauptmenü", "Der letzte Simulationsstand ist automatisch gesichert.",
                icon = Glyphs.Home, onClick = menu)
        }
        item { SectionTitle("Personalverzeichnis") }
        items(world.people.filter { it.id != person.id }, key = { it.id.value }) { npc ->
            RepublicRow(npc.name, npc.duty, onClick = { open(Detail(DetailKind.PERSON, npc.id)) },
                trailing = { RowArrow() })
            HorizontalDivider()
        }
    }
}

@Composable
internal fun CampaignList(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Republic.Inset, vertical = 17.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

@Composable
internal fun ViewHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.displayMedium)
        Caption(subtitle)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilterLine(labels: List<String>, selected: String, choose: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        labels.forEach { label ->
            FilterChip(selected == label, { choose(label) }, { Text(label) }, modifier = Modifier.heightIn(min = 48.dp))
        }
    }
}

@Composable
internal fun BalanceStrip(resources: Resources, onClick: (() -> Unit)? = null) {
    Surface(Modifier.fillMaxWidth(), color = Republic.Base, shape = Republic.Corner) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onClick != null) {
                TextButton(onClick, contentPadding = PaddingValues(end = 10.dp)) {
                    Text("Dienstkonto")
                    Spacer(Modifier.width(8.dp))
                    RowArrow()
                }
            } else Eyebrow("DIENSTKONTO", Republic.Muted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ResourceMetric(number(resources.credits), "Credits", Modifier.weight(1f))
                ResourceMetric(number(resources.alloy), "Legierung", Modifier.weight(.86f))
                ResourceMetric(number(resources.fuel), "Treibstoff", Modifier.weight(.86f))
            }
        }
    }
}

@Composable
internal fun ResourceMetric(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
    }
}

@Composable
internal fun RowArrow() {
    Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(17.dp), tint = Republic.Muted)
}
