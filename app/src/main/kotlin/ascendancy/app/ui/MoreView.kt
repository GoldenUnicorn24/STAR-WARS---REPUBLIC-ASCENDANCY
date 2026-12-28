package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** Everything that is not needed every day, in three groups. Nothing here exists twice: each line opens the one page of its theme. */
@Composable
internal fun More(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit, go: (Destination) -> Unit, search: () -> Unit, saves: () -> Unit, settings: () -> Unit, menu: () -> Unit) = CampaignList {
    item(key = "help") { Column {
        OsSection("Hilfe")
        FileLink("Spielweise und Tagesziele", if (FirstSteps.guided(world)) "Geführtes Spiel" else "Freies Spiel", Glyphs.Star, Modifier.testTag("more_guide")) { open(Detail(DetailKind.GUIDE)) }
        FileLink("Suche", "Personen, Schiffe, Orte und Befehle", Glyphs.Search, Modifier.testTag("more_search")) { search() }
        FileLink("Begriffe", "Kurz erklärt: Verband, Ruf, Beurteilung, Bereitschaft …", Glyphs.Article, Modifier.testTag("more_glossary")) { open(Detail(DetailKind.GLOSSARY)) }
    } }
    item(key = "world") { Column {
        OsSection("Welt")
        FileLink("Politik und Diplomatie", world.council.seat.label + " · Anträge, Abstimmungen, Abkommen", Glyphs.AccountBalance, Modifier.testTag("more_council")) { open(Detail(DetailKind.COUNCIL)) }
        FileLink("Ereignisse der Region", world.legacy.chains.size.let { if (it == 0) "Noch keine" else "$it bisher" }, Glyphs.WarningAmber, Modifier.testTag("more_chains")) { open(Detail(DetailKind.CHAINS)) }
        FileLink("Gefechtslabor", "Zwei Seiten frei wählen, ohne Folgen", Glyphs.Adjust, Modifier.testTag("more_laboratory")) { open(Detail(DetailKind.LABORATORY)) }
        FileLink("Lage an der Front", "${FrontDesk.of(world).size} Brennpunkte", Glyphs.Flag, Modifier.testTag("more_front")) { open(Detail(DetailKind.FRONT)) }
        FileLink("Organisationen und offene Stellen", "${world.organizations.size} Organisationen", Glyphs.AccountTree, Modifier.testTag("more_organizations")) { open(Detail(DetailKind.ORGANIZATIONS)) }
        FileLink("Wirtschaft und Buchungen", "Dienstkonto ${number(world.account.balance.credits)} Credits", Glyphs.ReceiptLong, Modifier.testTag("more_ledger")) { open(Detail(DetailKind.LEDGER)) }
        FileLink("Chronik", "Was in der Galaxis geschehen ist", Glyphs.History, Modifier.testTag("more_chronicle")) { open(Detail(DetailKind.CHRONICLE)) }
        FileLink("Kanon-Archiv", "${CanonRegister.records.size} Quellenakten", Glyphs.Folder, Modifier.testTag("more_canon")) { open(Detail(DetailKind.CANON_REGISTER)) }
    } }
    item(key = "game") { Column {
        OsSection("Spiel")
        FileLink("Speicherstände", "Sichern, laden, importieren, exportieren", Glyphs.Save, Modifier.testTag("to_saves")) { saves() }
        FileLink("Einstellungen", "Ton, Anzeige, Pausen", Glyphs.Tune, Modifier.testTag("to_settings")) { settings() }
        FileLink("Hauptmenü", "Dein Stand ist automatisch gesichert", Glyphs.Home, Modifier.testTag("to_menu")) { menu() }
    } }
}

private val pageHints = mapOf(
    "GALAXY" to "Tippe ein System an, dann siehst du, wem es gehört und was dort los ist. Mit zwei Fingern kommst du näher heran.",
    "MANAGE" to "Hier steht, wofür du zuständig bist. Oben wartet, was eine Entscheidung braucht.",
    "PROFILE" to "Das bist du: Rang, Fähigkeiten und was dir zur nächsten Beförderung fehlt.",
    "MORE" to "Hier liegt alles, was du nicht jeden Tag brauchst. Unter „Begriffe“ ist jedes Fachwort kurz erklärt.",
    "HOLONET" to "Hier schreiben dir Menschen, und hier landen Meldungen. Was eine Antwort braucht, steht auch auf der Zentrale.",
)

/** One sentence at the first visit of a page in guided play. It goes when it is closed, and by itself at the next visit. */
@Composable
internal fun PageHint(world: WorldState, model: CampaignViewModel, page: String) {
    val fresh = rememberSaveable { FirstSteps.needsHint(world, page) }; var closed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(page) { if (fresh) model.desk { FirstSteps.seen(it, FirstSteps.hint(page)) } }
    if (!fresh || closed) return
    Row(Modifier.fillMaxWidth().plate().padding(start = 16.dp, end = 4.dp).testTag("hint_$page"), verticalAlignment = Alignment.CenterVertically) {
        Text(pageHints.getValue(page), Modifier.weight(1f).padding(vertical = Os.m), style = Os.body, color = Os.text)
        IconButton({ closed = true }, Modifier.testTag("hint_close")) { Icon(Glyphs.Close, "Hinweis schließen", Modifier.size(20.dp), tint = Os.quiet) }
    }
}

/** How the game is played, what the first days are for, and the longer round for those who lead a command. */
@Composable
internal fun GuideFile(world: WorldState, model: CampaignViewModel, go: (Destination) -> Unit, open: (Detail) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Os.l)) {
    val guided = FirstSteps.guided(world)
    Column { OsSection("Spielweise")
        OsRow("Geführtes Spiel", "Tagesziele, Hinweise beim ersten Besuch, morgens eine Zusammenfassung", Modifier.testTag("guide_on"), chosen = guided) { if (!guided) model.guide(GuideMode.ON) }
        OsRow("Freies Spiel", "Keine Ziele und keine Hinweise. Alle Funktionen sind dieselben.", Modifier.testTag("guide_hide"), chosen = !guided) { if (guided || world.service.guide.mode == GuideMode.OFFERED) model.guide(GuideMode.OFF) }
    }
    Column { OsSection("Schwierigkeit"); Difficulty.entries.forEach { d -> OsRow(d.label, d.text, Modifier.testTag("difficulty_${d.name}"), chosen = world.rules.difficulty == d, lines = 5) { if (world.rules.difficulty != d) model.submit { id, actor -> LegacyOrder.SetDifficulty(id, actor, d) } } } }
    if (guided) Column(Modifier.testTag("aims")) { OsSection("Die ersten drei Tage")
        FirstSteps.entries(world).groupBy { it.aim.day }.forEach { (day, list) -> Eyebrow("TAG $day", Os.quiet); list.forEach { e ->
            Row(Modifier.fillMaxWidth().padding(vertical = Os.s), horizontalArrangement = Arrangement.spacedBy(Os.m)) { Icon(if (e.done) Glyphs.Check else Glyphs.ChevronRight, if (e.done) "Erledigt" else "Offen", Modifier.size(20.dp), tint = if (e.done) Os.good else Os.quiet)
                Column(Modifier.weight(1f)) { Text(e.aim.title, style = MaterialTheme.typography.titleSmall, color = if (e.done) Os.quiet else Os.text); if (!e.done) Caption(e.aim.text) } } } }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Os.s)) { OsSection("So läuft ein Tag")
        listOf("Die Zeit steht, bis du sie laufen lässt. Oben rechts wählst du das Tempo, große Tasten mit zwei Pfeilen springen zum nächsten Ereignis.",
            "Auf der Zentrale steht immer eine Sache oben. Das ist das Wichtigste, das du gerade tun kannst.",
            "Nach jedem Schritt siehst du, was sich geändert hat: Zeit, Erfahrung, Vertrauen.",
            "Du darfst alles liegen lassen. Nur Fristen und Gefechte warten nicht ewig.").forEach { Text("· $it", style = Os.body, color = Os.text) } }
    if (guided) { OsSection("Der große Kreislauf"); GuideCard(world, model, go, open) }
}

/** The people who matter, in groups that say what they are to the player. The register with everybody is one touch further. */
@Composable
internal fun CircleFile(world: WorldState, model: CampaignViewModel, all: () -> Unit, open: (Detail) -> Unit) = Column(Modifier.testTag("circle"), verticalArrangement = Arrangement.spacedBy(Os.l)) {
    val beside = remember(world) { (listOfNotNull(world.relationshipsByPerson[world.playerId].orEmpty().firstOrNull { RelationshipType.PARTNER in it.types }?.to, Encounters.companion.takeIf { it in world.peopleById }) + world.officialAssignments.map { it.companionId }).distinct().filter { it !in world.unmet && it !in world.hidden }.mapNotNull { world.peopleById[it] }.take(3) }
    val taken = beside.map { it.id }.toSet(); val above = remember(world) { ChatDesk.supervisors(world).filter { it.id !in taken }.take(2) }; val staff = remember(world) { ChatDesk.staff(world).filter { it.id !in taken && above.none { a -> a.id == it.id } } }
    val seen = taken + above.map { it.id } + staff.map { it.id }
    val friends = remember(world) { world.relationshipsByPerson[world.playerId].orEmpty().filter { it.to !in seen && it.to !in world.hidden && it.to !in world.unmet }.sortedByDescending { it.trust + it.sympathy + it.affection }.mapNotNull { world.peopleById[it.to] }.take(4) }
    if (beside.isNotEmpty()) Column { OsSection("An deiner Seite"); beside.forEach { person -> SideRow(world, person, open); PathCard(world, person, model, open) } }
    @Composable fun group(title: String, people: List<Person>, note: String? = null) { if (people.isNotEmpty()) Column { OsSection(title, note = note); people.forEach { ContactRow(world, it, open) } } }
    group("Vorgesetzte", above); group("Dein Stab", staff.take(5), if (staff.size > 5) "${staff.size}" else null); group(if (seen.isEmpty()) "Menschen um dich" else "Bekannte und Freunde", friends)
    if (beside.isEmpty() && seen.isEmpty() && friends.isEmpty()) Caption("Du kennst hier noch niemanden. Im Verzeichnis findest du die Leute aus deiner Dienststelle.")
    FileLink("Alle Personen", "Verzeichnis mit Suche und Filtern", Glyphs.Search, Modifier.testTag("circle_all")) { all() }
}

/** Name, what they do in words, whether they can answer. The row opens the file, the button the conversation. */
@Composable
private fun ContactRow(world: WorldState, person: Person, open: (Detail) -> Unit) { val now = remember(world, person.id) { NpcDay.now(world, person.id) }; val reach = ChatDesk.reachable(world, person.id); val bond = world.relationshipsByPerson[world.playerId].orEmpty().find { it.to == person.id }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { OsRow(person.name, listOfNotNull(person.duty.substringBefore(" · "), bond?.let { "Vertrauen: ${bondWord(0, it.trust)}" }).joinToString(" · ") + "\n" + if (!reach) "Zurzeit nicht erreichbar" else if (world.together(world.playerId, person.id)) "Bei dir" else (now?.doing ?: world.system(person.locationId).name).replaceFirstChar(Char::uppercase),
            Modifier.testTag("circle_${person.id.value}"), lead = { PersonPortrait(world, person.id, 48) }) { open(Detail(DetailKind.PERSON, person.id)) } }
        if (reach) IconButton({ open(Detail(DetailKind.CHAT, Chats.direct(person.id))) }, Modifier.size(48.dp).testTag("circle_write_${person.id.value}")) { Icon(Glyphs.Article, "${person.name} schreiben", Modifier.size(22.dp), tint = Os.action) } }
}

private val glossary = listOf(
    "Dienst und Alltag" to listOf("Auftrag" to "Eine Aufgabe deiner Dienststelle mit Schritten und Frist. Du nimmst ihn an oder lehnst ab.", "Dienst" to "Ein paar gemeinsame Stunden mit einer Person: Besprechung, Lektion, Inspektion. Er steht im Dienstplan.", "Termin" to "Alles, was eine feste Uhrzeit hat, dienstlich oder privat.",
        "Anliegen" to "Jemand braucht eine Entscheidung von dir. Meist gibt es mehrere vertretbare Wege.", "Anspannung" to "Wie sehr dir oder anderen der Dienst zusetzt. Ruhe und gemeinsame Zeit senken sie."),
    "Laufbahn" to listOf("Rang" to "Deine Stufe in der Ordnung, etwa Leutnant. Er kommt mit der Beförderung.", "Posten" to "Die Stelle, die du gerade besetzt. Sie bestimmt, was du befehlen darfst.", "Amt" to "Ein Posten mit eigener Zuständigkeit, etwa das Kommando über einen Verband.", "Erfahrung" to "Wächst mit jedem gelungenen Auftrag und Dienst.",
        "Beurteilung" to "Was deine Vorgesetzten von dir halten, von 0 bis 100. Wichtig für die Beförderung.", "Ruf" to "Was man über dich hört. Abgebrochene Aufträge kosten Ruf."),
    "Flotte und Truppe" to listOf("Schiff" to "Ein einzelnes Kriegsschiff mit Besatzung, Hülle und Vorrat.", "Verband" to "Mehrere Schiffe unter einem Befehl. Verbände fliegen und kämpfen gemeinsam.", "Staffel" to "Zwölf Jäger oder Bomber. Sie brauchen ein Schiff mit Hangar.", "Bereitschaft" to "Wie einsatzfähig eine Einheit ist. Unter 50 Prozent sollte sie nirgendwohin.",
        "Vorrat" to "Treibstoff und Munition an Bord. In einem eigenen Hafen wird aufgefüllt.", "Moral" to "Wie fest eine Truppe steht. Sie sinkt durch Verluste und falschen Ton.", "Dienstkonto" to "Das Geld deines Kommandos für Schiffe und Reparaturen. Dein eigenes Geld ist getrennt davon.", "Zuteilung" to "Was dein Kommando jeden Tag an Geld und Material bekommt."),
    "Galaxis" to listOf("System" to "Ein Stern mit seinen Welten. Jedes gehört jemandem.", "Orbit" to "Der Raum über einer Welt. Wer ihn hält, bestimmt, wer landen darf.", "Blockade" to "Der Gegner hält den Orbit. Niemand kommt hinein oder heraus, bis er vertrieben ist.", "Front" to "Die Grenze zwischen Republik und Konföderation. Rote Zacken auf der Karte.", "KUS" to "Konföderation unabhängiger Systeme, die Separatisten."),
    "Menschen" to listOf("Vertrauen" to "Ob jemand sich auf dich verlässt. Wächst durch gehaltene Zusagen.", "Sympathie" to "Ob jemand dich mag. Dienstlich geht es auch ohne.", "Zuteilung einer Person" to "Ein dienstliches Verhältnis. Es sagt nichts darüber, ob ihr euch privat nahe seid.", "Stab" to "Die Offiziere, die für dich arbeiten. Du kannst ihnen Aufträge geben."),
    "Politik" to listOf("Ausschuss" to "Die Runde, die über Geld, Hilfe und Abkommen entscheidet.", "Antrag" to "Ein Vorschlag an den Ausschuss. Er braucht eine Mehrheit.", "Petition" to "Eine Bitte, die jemand mit Stimme für dich einbringt.", "Abkommen" to "Eine Vereinbarung mit einer anderen Seite, mit Laufzeit und Preis."),
)

@Composable
internal fun GlossaryFile() { var query by rememberSaveable { mutableStateOf("") }; val q = query.trim()
    Column(Modifier.testTag("glossary"), verticalArrangement = Arrangement.spacedBy(Os.m)) {
        PremiumTextField(query, { query = it.take(40) }, "Begriff suchen", leadingIcon = Glyphs.Search)
        val shown = glossary.map { (group, list) -> group to list.filter { q.isEmpty() || it.first.contains(q, true) || it.second.contains(q, true) } }.filter { it.second.isNotEmpty() }
        if (shown.isEmpty()) Caption("Dazu steht hier nichts. Versuche ein kürzeres Wort.")
        shown.forEach { (group, list) -> OsSection(group); list.forEach { (word, text) -> Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) { Text(word, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = Os.text); Text(text, style = Os.body, color = Os.quiet) } } }
    }
}
