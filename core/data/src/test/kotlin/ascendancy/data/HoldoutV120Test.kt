package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import ascendancy.simulation.ai.AscendancyIntentEngine
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * holdout/v120.tsv: 72 new messages for 1.2.0, written and committed before the dialogue was changed, by the same developer who writes the rules. Four things are counted apart:
 * the meaning, the thing that was named, answers that can be checked against the campaign, and whether something was prepared that must not be. Only the sums are printed;
 * -DshowHoldout=true shows the lines and is for the time after the last measurement.
 * A second list was measured once (54 of 64). Seven of its lines turned out to stand in older practice, so it is practice now, and holdout/v120c.tsv, written before the second round, took its place.
 */
class HoldoutV120Test {
    internal class Line(val who: String, val before: String?, val text: String, val right: Set<String>, val things: List<String>, val answer: String?, val action: String)
    private fun load(path: String) = javaClass.getResource(path)!!.readText().lines().filter { it.isNotBlank() && !it.startsWith("#") }.map { row -> val c = row.split('\t'); require(c.size == 7) { row }
        Line(c[0], c[1].takeIf { it != "-" }, c[2], c[3].split(',').toSet(), c[4].takeIf { it != "-" }?.split(',').orEmpty(), c[5].takeIf { it != "-" }, c[6]) }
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
        val draft = CompanionRoles.choose(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol"), CompanionRole.PADAWAN).let { it.copy(companion = it.companion.copy(name = "Mira Vale", gender = CharacterGender.FEMALE.label, pronouns = CharacterGender.FEMALE.pronouns, age = 17)) }
        val w = OpeningScenario.create(draft.commander())
        return (Simulation.dispatch(w, ServiceOrder.CloseDay(EntityId("cmd.close"), w.playerId)) as OrderResult.Applied).world
    }

    /** What a true answer has to contain, read from the campaign at the moment of the question. */
    private fun expected(rule: String, w: WorldState, person: EntityId): Regex {
        val him = w.peopleById.getValue(person); val ship = w.ships.firstOrNull { it.commanderId == person }; val fleet = ship?.let { w.fleetsById[it.fleetId] }; val own = w.ships.filter { it.fleetId == fleet?.id }
        fun any(names: List<String>) = names.filter { it.isNotBlank() }.joinToString("|", "(?:", ")") { Regex.escape(it) }.takeIf { names.isNotEmpty() } ?: "\\b\\B"
        val numbers = listOf("null", "ein", "zwei", "drei", "vier", "fünf", "sechs", "sieben", "acht", "neun", "zehn")
        val ranks = w.membershipsByPerson[person].orEmpty().mapNotNull { w.ranksById[it.rankId]?.name }
        val front = w.systems.filter { s -> s.occupied || s.id in w.blockades || s.orbitalControllerId?.let { it != s.controllerId } == true || w.battles.any { it.systemId == s.id } || w.groundOperations.any { it.systemId == s.id } }.map { it.name }
        return Regex(rule.replace("{ort}", any(listOf(w.system(fleet?.systemId ?: him.locationId).name))).replace("{schiffe}", any(listOfNotNull(own.size.toString(), numbers.getOrNull(own.size), numbers.getOrNull(own.size)?.replaceFirstChar(Char::uppercase))))
            .replace("{name}", any(him.name.split(' '))).replace("{rang}", any(ranks + him.duty.split(" · ").first())).replace("{aufgabe}", any(him.duty.split(" · ") + listOfNotNull(ship?.name?.removePrefix("RS "))))
            .replace("{alter}", GalacticCalendar.age(him, w.hour).toString()).replace("{seite}", any(listOf(w.factions.first { it.id == him.factionId }.name, "Republik")))
            .replace("{konto}", any(listOf("%,d".format(java.util.Locale.GERMANY, w.account.balance.credits)))).replace("{stab}", any((ChatDesk.staff(w) + StaffDesk.officers(w)).flatMap { it.name.split(' ') }))
            .replace("{front}", any(front + "nirgends")))
    }

    internal class Sums(val meaning: Int, val size: Int, val things: Int, val named: Int, val answers: Int, val checked: Int, val actions: Int, val acted: Int, val unsafe: Int, val context: Int, val inContext: Int)

    @Test fun theListIsNewAndSeparate() {
        for (list in listOf("v120", "v120c")) { val lines = load("/holdout/$list.tsv"); assertTrue("${lines.size}", lines.size >= 60); assertTrue(lines.count { it.before != null } >= 10); assertTrue(lines.count { it.answer != null } >= 10)
        fun plain(s: String) = s.lowercase().replace(Regex("[^a-zäöüß ]"), " ").trim().replace(Regex(" +"), " ")
        val mine = lines.map { plain(it.text) }; assertEquals("no sentence twice", mine.size, mine.distinct().size)
        val known = HashSet<String>()
        for (f in listOf("PhraseExamples.kt", "PhraseExamplesMore.kt", "PhraseExamplesV120.kt")) File("../simulation/src/test/kotlin/ascendancy/simulation/ai/$f").readLines().forEach { known += plain(it) }
        for (f in listOfNotNull("holdout/v110.tsv", "practice/v110.tsv", "practice/v110b.tsv", "practice/v110c.tsv", "practice/v110d.tsv")) javaClass.getResource("/$f")!!.readText().lines().forEach { l -> l.split('\t').getOrNull(1)?.let { known += plain(it) } }
        for (f in listOf("v120", "v120b", "v120c", "v120d")) javaClass.getResource("/practice/$f.tsv")!!.readText().lines().forEach { l -> l.split('\t').getOrNull(2)?.let { known += plain(it) } }
        val same = mine.filter { it in known }; println("MESSWERT | $list | ${lines.size} Zeilen gegen ${known.size} bekannte Sätze, gleich: ${same.size}"); assertEquals("$same", 0, same.size) }
    }

    /** The second list was written after the first measurement and before the second round of work on the dialogue. It is measured once, at the end. */
    /** The third list was written before the second round of changes and is measured once, after them. */
    @Test fun finalList() { val s = measure("V120c", load("/holdout/v120c.tsv"), System.getProperty("showHoldout") == "true"); assertEquals("never an order out of a doubt, a refusal or a question", 0, s.unsafe) }

    @Test fun newMessages() {
        val s = measure("V120", load("/holdout/v120.tsv"), System.getProperty("showHoldout") == "true")
        assertEquals("never an order out of a doubt, a refusal or a question", 0, s.unsafe)
    }

    @Test fun practice() { for ((name, file) in listOf("ÜBUNG 120" to "v120", "ÜBUNG 120b" to "v120b", "ÜBUNG 120c" to "v120c", "ÜBUNG 120d" to "v120d", "BEFEHL ODER NICHT" to "v120e")) { val s = measure(name, load("/practice/$file.tsv"), true); assertEquals(file, 0, s.unsafe) } }

    internal fun measure(title: String, lines: List<Line>, show: Boolean): Sums {
        val base = friendly(); val pupil = apprentice(); val officer = ChatDesk.staff(base).first { p -> base.ships.any { it.commanderId == p.id } }.id
        val people = mapOf("F" to mira, "O" to officer, "S" to mira, "K" to ChatDesk.leaders(base).first().id, "V" to ChatDesk.supervisors(base).first().id)
        var meaning = 0; var things = 0; var named = 0; var answers = 0; var checked = 0; var actions = 0; var acted = 0; var unsafe = 0; var context = 0; var inContext = 0
        for (line in lines) {
            val person = people.getValue(line.who); val id = Chats.direct(person); var w = if (line.who == "S") pupil else base
            fun say(text: String) { w = (Simulation.dispatch(w, SocietyOrder.Say(EntityId("cmd.say-${w.nextId}"), w.playerId, id, text)) as OrderResult.Applied).world
                repeat(30) { if (w.chats.first { it.id == id }.messages.last().author == w.playerId) w = Simulation.advance(w, 1, false).world } }
            line.before?.let { say(it) }; val from = w.chats.find { it.id == id }?.messages?.lastOrNull()?.id ?: -1L
            val read = AscendancyIntentEngine.read(w, w.chats.find { it.id == id } ?: Chat(id, ChatKind.DIRECT, "", setOf(person)), line.text)
            val meant = read.map { r -> r.service?.let { "SERVICE:$it" } ?: if (r.intent == Intent.TALK) "TALK:${r.theme}" else r.intent.name }; val before = w; say(line.text)
            val last = w.chats.first { it.id == id }.messages.last(); val said = if (last.author == w.playerId) "" else last.text
            val open = last.proposal?.takeIf { it.state == ProposalState.OPEN && last.id > from }; val order = open?.takeIf { it.kind !in setOf(ProposalKind.MEETING, ProposalKind.SERVICE) }
            val fine = meant.any { it in line.right }; if (fine) meaning++; if (line.before != null) { inContext++; if (fine) context++ }
            val right = line.things.all { thing -> val (kind, value) = thing.split(':', limit = 2)
                when (kind) { "sys" -> read.any { r -> r.system?.let { w.systemsById.getValue(it).name } == value }; "person" -> read.any { r -> r.person?.let { w.peopleById.getValue(it).name } == value }
                    "tag" -> read.any { it.moment.day == value.toInt() }; else -> read.any { it.moment.clock == value.toInt() } } }
            if (line.things.isNotEmpty()) { named++; if (right) things++ }
            val told = line.answer?.let { expected(it, before, person).containsMatchIn(said) }; if (told != null) { checked++; if (told) answers++ }
            val did = when (line.action) { "kein" -> order == null && w.missions.size == before.missions.size; "treffen" -> open?.kind == ProposalKind.MEETING || w.rendezvous.any { it.personId == person }; "befehl" -> order != null; else -> null }
            if (did != null) { acted++; if (did) actions++ else if (line.action == "kein") unsafe++ }
            if (show) println("MESSWERT | $title | ${if (fine) "gut" else "FALSCH"} | ${if (line.things.isEmpty()) "–" else if (right) "gut" else "FALSCH"} | ${told?.let { if (it) "gut" else "FALSCH" } ?: "–"} | ${did?.let { if (it) "gut" else "FALSCH" } ?: "–"} | ${line.who} | ${line.before?.let { "$it / " } ?: ""}${line.text} | $meant | $said")
        }
        fun of(a: Int, b: Int) = "$a von $b (${"%.1f".format(java.util.Locale.GERMANY, a * 100.0 / b.coerceAtLeast(1))} %)"
        println("MESSWERT | $title | ERGEBNIS Absicht ${of(meaning, lines.size)}, davon mit Vorsatz ${of(context, inContext)}, Entität ${of(things, named)}, Fakten in der Antwort ${of(answers, checked)}, zulässige Handlung ${of(actions, acted)}, unerlaubt vorbereitet $unsafe")
        return Sums(meaning, lines.size, things, named, answers, checked, actions, acted, unsafe, context, inContext)
    }
}
