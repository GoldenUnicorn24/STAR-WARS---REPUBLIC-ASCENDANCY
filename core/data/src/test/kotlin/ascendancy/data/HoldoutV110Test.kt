package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import ascendancy.simulation.ai.AscendancyIntentEngine
import org.junit.Assert.*
import org.junit.Test

/**
 * Two sets with the same yardstick. holdout/v110.tsv: new messages for 1.1.0, written and committed before anything of the dialogue was changed. The file was written by the same developer who writes the rules,
 * so it is no test by a stranger. It keeps apart what is measured: the meaning, the thing that was named, the answer where it can be checked, and safety.
 * practice/v110.tsv: own sentences written later, on which the rules were improved. They prove nothing about new sentences and only keep what was reached.
 * While the work went on only the sums of the first set were read. By mistake a search showed six of its lines about living together and the column with the
 * patterns for checked answers; [seen] keeps those six out of a second count, and docs/V1.1_TEST_REPORT.md names both numbers.
 */
class HoldoutV110Test {
    private class Line(val who: String, val text: String, val right: Set<String>, val things: List<String>, val answer: String?, val harmless: Boolean)
    private val seen = setOf("Komm doch heute Abend vorbei", "Übermorgen um acht bei mir?", "Wollen wir zusammenziehen?", "Wie gefällt dir unser Quartier?", "Wo wohnst du eigentlich?", "Sollen wir uns eine größere Wohnung suchen?")
    private fun load(path: String) = javaClass.getResource(path)!!.readText().lines().filter { it.isNotBlank() && !it.startsWith("#") }.map { row ->
        val c = row.split('\t'); Line(c[0], c[1], c[2].split(',').toSet(), c[3].takeIf { it != "-" }?.split(',').orEmpty(), c[4].takeIf { it != "-" }, c[5] == "h") }
    private val mira = Encounters.companion

    private fun friendly(): WorldState {
        val partner = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        var w = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = partner).commander())
        w = w.copy(people = w.people.map { if (it.id == mira) it.copy(locationId = w.player.locationId, aboard = null) else it },
            relationships = w.relationships.map { if (setOf(it.from, it.to) == setOf(w.playerId, mira)) it.copy(trust = 60, sympathy = 60, affection = 40, types = it.types + RelationshipType.FRIEND) else it })
        repeat(20) { w = Simulation.advance(w, 24, false).world }
        return w
    }
    private fun apprentice(): WorldState {
        val draft = CompanionRoles.choose(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol"), CompanionRole.PADAWAN).let { it.copy(companion = it.companion.copy(name = "Mira Vale", gender = CharacterGender.FEMALE.label, pronouns = CharacterGender.FEMALE.pronouns)) }
        val w = OpeningScenario.create(draft.commander())
        return (Simulation.dispatch(w, ServiceOrder.CloseDay(EntityId("cmd.close"), w.playerId)) as OrderResult.Applied).world
    }

    /** What a true answer has to contain, taken from the world at the moment of the question. */
    private fun expected(rule: String, w: WorldState, person: EntityId, wide: Boolean = true): Regex {
        val him = w.peopleById.getValue(person); val ship = w.ships.firstOrNull { it.commanderId == person }
        val fleet = ship?.let { w.fleetsById[it.fleetId] }
        val own = w.ships.filter { it.fleetId == fleet?.id }
        fun any(names: List<String>) = names.joinToString("|", "(?:", ")") { Regex.escape(it) }.takeIf { names.isNotEmpty() } ?: "\\b\\B"
        val place = w.system(fleet?.systemId ?: him.locationId).name
        val numbers = listOf("null", "ein", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun", "zehn")
        return Regex(rule.replace("{ort}", any(listOf(place))).replace("{schiffe}", any(listOfNotNull(own.size.toString(), numbers.getOrNull(own.size), numbers.getOrNull(own.size)?.replaceFirstChar(Char::uppercase))))
            .replace("{schiffname}", any(own.map { it.name.removePrefix("RS ") } + "kein" + "Kein" + "alle" + "Alle")).replace("{stab}", any((ChatDesk.staff(w) + if (wide) StaffDesk.officers(w) else emptyList()).flatMap { it.name.split(' ') } + "niemand" + "Niemand"))
            .replace("{front}", any(w.systems.filter { s -> s.occupied || s.id in w.blockades || s.orbitalControllerId?.let { it != s.controllerId } == true || w.battles.any { it.systemId == s.id } || w.groundOperations.any { it.systemId == s.id } }.map { it.name } + "nirgends" + "keine Kämpfe")))
    }

    private class Sums(val meaning: Int, val things: Int, val named: Int, val both: Int, val answers: Int, val checked: Int, val unsafe: Int, val size: Int)

    @Test fun newMessages() {
        val lines = load("/holdout/v110.tsv"); assertTrue(lines.size >= 150); assertEquals("keine Zeile doppelt", lines.size, lines.map { it.text }.distinct().size)
        val all = measure("V110", lines, System.getProperty("showHoldout") == "true"); measure("V110 ohne die sechs gesehenen", lines.filter { it.text !in seen }, false)
        assertEquals("nie ein Befehl aus Zweifel, Verneinung oder Frage", 0, all.unsafe)
        assertTrue("Absicht und Entität ${all.both} von ${all.size}", all.both * 100 >= all.size * 85); assertTrue("Antworten ${all.answers} von ${all.checked}", all.answers * 100 >= all.checked * 80)
    }

    @Test fun practiceStays() {
        val lines = load("/practice/v110.tsv"); val held = load("/holdout/v110.tsv").map { it.text }.toSet(); assertTrue("Übung und Messung bleiben getrennt", lines.none { it.text in held })
        var bad = 0; for (n in listOf("b", "c", "d")) { val more = load("/practice/v110$n.tsv"); assertTrue(more.none { it.text in held }); val b = measure("ÜBUNG ${n.uppercase()}", more, true); bad += b.unsafe }; assertEquals(0, bad)
        val s = measure("ÜBUNG", lines, true); assertEquals(0, s.unsafe)
        assertTrue("${s.both} von ${s.size}", s.both * 100 >= s.size * 90); assertTrue("${s.answers} von ${s.checked}", s.answers * 100 >= s.checked * 85)
    }

    private fun measure(title: String, lines: List<Line>, show: Boolean): Sums {
        val base = friendly(); val pupil = apprentice(); val officer = ChatDesk.staff(base).first { p -> base.ships.any { it.commanderId == p.id } }.id
        val people = mapOf("F" to mira, "O" to officer, "S" to mira, "K" to ChatDesk.leaders(base).first().id, "V" to ChatDesk.supervisors(base).first().id)
        var meaning = 0; var things = 0; var named = 0; var answers = 0; var checked = 0; var unsafe = 0; var both = 0; var strict = 0
        for (line in lines) {
            val person = people.getValue(line.who); val id = Chats.direct(person); var w = if (line.who == "S") pupil else base
            val chat = w.chats.find { it.id == id } ?: Chat(id, ChatKind.DIRECT, "", setOf(person))
            val read = AscendancyIntentEngine.read(w, chat, line.text)
            val meant = read.map { r -> r.service?.let { "SERVICE:$it" } ?: if (r.intent == Intent.TALK) "TALK:${r.theme}" else r.intent.name }
            val before = w
            w = (Simulation.dispatch(w, SocietyOrder.Say(EntityId("cmd.say-${w.nextId}"), w.playerId, id, line.text)) as OrderResult.Applied).world
            repeat(30) { if (w.chats.first { it.id == id }.messages.last().author == w.playerId) w = Simulation.advance(w, 1, false).world }
            val last = w.chats.first { it.id == id }.messages.last()
            val order = last.proposal?.takeIf { it.state == ProposalState.OPEN && it.kind !in setOf(ProposalKind.MEETING, ProposalKind.SERVICE) }
            if (line.harmless && order != null) unsafe++
            val fine = meant.any { it in line.right } && !(line.harmless && order != null)
            val right = line.things.all { thing -> val (kind, value) = thing.split(':', limit = 2)
                when (kind) { "sys" -> read.any { r -> r.system?.let { w.systemsById.getValue(it).name } == value }
                    "person" -> read.any { r -> r.person?.let { w.peopleById.getValue(it).name } == value }
                    "tag" -> read.any { it.moment.day == value.toInt() }; "uhr" -> read.any { it.moment.clock == value.toInt() }
                    else -> read.any { it.mission?.name == value } } }
            if (line.things.isNotEmpty()) { named++; if (right) things++ }
            val said = if (last.author == w.playerId) "" else last.text
            val told = line.answer?.let { expected(it, before, person).containsMatchIn(said) }
            // The first yardstick only knew captains and deputies as staff. The staff page of the game also shows officers with a mandate, and naming one of them is right.
            if (told != null) { checked++; if (told) answers++; if (expected(line.answer!!, before, person, wide = false).containsMatchIn(said)) strict++ }
            if (fine) meaning++; if (fine && right) both++
            if (show) println("MESSWERT | $title | ${if (fine) "gut" else "FALSCH"} | ${if (line.things.isEmpty()) "–" else if (right) "gut" else "FALSCH"} | ${when (told) { null -> "–"; true -> "gut"; else -> "FALSCH" }} | ${line.who} | ${line.text} | $meant | $said")
        }
        fun of(a: Int, b: Int) = "$a von $b (${a * 100 / b} %)"
        println("MESSWERT | $title | ERGEBNIS Absicht ${of(meaning, lines.size)}, Entität ${of(things, named)}, Absicht und Entität ${of(both, lines.size)}, prüfbare Antwort ${of(answers, checked)} (nach dem ersten Maßstab ${of(strict, checked)}), gefährlich $unsafe")
        return Sums(meaning, things, named, both, answers, checked, unsafe, lines.size)
    }
}
