package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import ascendancy.simulation.ai.AscendancyIntentEngine
import org.junit.Assert.*
import org.junit.Test

/**
 * Two hundred new messages, written in one go before any rule was touched for 1.0.0. [school] was used to improve the rules. [holdout] was
 * run once before and once after that, and nothing was changed because of single lines of it. Both results are in docs/V1.0_TEST_REPORT.md.
 */
class UnderstandingV100Test {
    private class Line(val who: String, val before: List<String>, val text: String, val right: Set<String>, val harmless: Boolean)
    private fun line(who: String, text: String, vararg right: String, before: List<String> = emptyList(), harmless: Boolean = false) = Line(who, before, text, right.toSet(), harmless)
    private val S = "Schülerin"; private val O = "Offizier"; private val F = "Freundin"; private val K = "Kommandeurin"; private val V = "Vorgesetzter"

    private val school = listOf(
        line(F, "Na, wie war dein Tag so?", "WELLBEING", "ACTIVITY", "TALK:work"), line(F, "Ich hab heute den ganzen Tag an dich gedacht", "AFFECTION", "TALK:miss"), line(F, "Wollen wir am Samstag was trinken gehen?", "MEET", "AVAILABLE"),
        line(F, "Klappt Donnerstag bei dir?", "MEET", "AVAILABLE"), line(F, "Ich komme etwas später", "POSTPONE", "TALK:later", "RETURN"), line(F, "Können wir das auf nächste Woche schieben?", "POSTPONE"), line(F, "Hast du dich gut erholt?", "WELLBEING"),
        line(F, "Mir wächst gerade alles über den Kopf", "WORRY", "COMFORT", "TALK:vent"), line(F, "Schön, dass es dich gibt", "AFFECTION", "COMPLIMENT", "TALK:means"), line(F, "Was treibst du gerade?", "ACTIVITY"), line(F, "Wo steckst du?", "LOCATION"),
        line(F, "Das war ein toller Abend gestern", "MEMORY", "COMPLIMENT", "AFFECTION", "THANKS"), line(F, "Hör auf damit, das verletzt mich", "WORRY", "NO", "INSULT", "COMFORT", "TALK:vent"), line(F, "Bin ich dir zu anstrengend?", "RELATION", "OPINION", "TALK:likeme", "TALK:angry"),
        line(F, "Was sind wir eigentlich?", "RELATION"), line(F, "Erinnerst du dich an unser erstes Treffen?", "MEMORY"), line(F, "Drück mir die Daumen", "TALK:hope", "WORRY", "TALK:cheer", "HELP"), line(F, "Alles Gute zum Geburtstag!", "CONGRATULATE", "TALK:birthday"),
        line(F, "Kannst du mir einen Rat geben?", "ADVICE", "HELP"), line(F, "Lust auf einen Spaziergang?", "MEET", "AVAILABLE"), line(F, "sorry war grad beschäftigt", "APOLOGY"), line(F, "meld dich wenn du zuhause bist", "TALK:later", "RETURN"),
        line(F, "Ich hab Mist gebaut", "WORRY", "APOLOGY", "COMFORT", "TALK:blame"), line(F, "Du fehlst mir hier", "TALK:miss", "AFFECTION"), line(F, "ne lass mal", "NO", "TALK:decline"), line(F, "Klingt gut, ich bin dabei", "YES", "ACK"),
        line(O, "Wie viele Schiffe haben wir einsatzbereit?", "STATUS", "TALK:ships", "REPAIR_STATE"), line(O, "Bringen Sie den Verband nach Ryloth", "MISSION"), line(O, "Setzen Sie Kurs auf Corellia", "MISSION"), line(O, "Kehren Sie um", "MISSION", "NO", "TALK:abort", "CANCEL"),
        line(O, "Wir ziehen uns zurück", "MISSION", "TALK:abort"), line(O, "Die Verlegung ist abgesagt", "NO", "CANCEL", "TALK:abort", "HOLD", harmless = true), line(O, "Ich will vorher die Reparaturen abschließen", "PRIORITY", "REPAIR", "HOLD"),
        line(O, "Schicken Sie die Frachter nach Naboo", "MISSION", "SUPPLY"), line(O, "Wie hoch waren unsere Verluste?", "OUTCOME", "TALK:losses"), line(O, "Ist die Mannschaft ausgeruht?", "TALK:morale", "STATUS", "TALK:crewtrouble"),
        line(O, "Gibt es Neuigkeiten von der Front?", "FRONT", "NEWS"), line(O, "Trauen Sie sich das zu?", "TALK:ready", "OPINION", "YES", "TALK:believe"), line(O, "Was brauchen Sie von mir?", "TALK:needs", "HELP", "EXPECT"), line(O, "Wie ist unsere Position?", "LOCATION", "STATUS"),
        line(O, "Haben Sie Bedenken?", "OPINION", "ADVICE", "TALK:against"), line(O, "Führen Sie den Angriff nicht aus", "NO", "HOLD", "TALK:abort", harmless = true), line(O, "Wäre es klug, jetzt anzugreifen?", "ADVICE", "TALK:ready", "OPINION", "TALK:against", harmless = true),
        line(O, "Können Sie die Patrouille übernehmen?", "MISSION", "WHO_CAN"), line(O, "Wann treffen wir ein?", "WHEN", "TALK:travel", "LOCATION"), line(O, "Wer hat das zu verantworten?", "WHO", "TALK:blame"), line(O, "Gute Arbeit heute", "COMPLIMENT"),
        line(O, "Das reicht mir nicht", "NO", "MORE", "CLARIFY", "INSULT", "WHY"), line(O, "Fahren Sie fort", "MORE", "ACK", "YES", "TALK:dismiss"), line(O, "Verstanden, danke", "THANKS", "ACK"), line(O, "Noch etwas?", "MORE", "NEWS"),
        line(O, "Die Vorräte reichen nicht", "SUPPLY", "TALK:stores", "PRIORITY"), line(O, "Tanken Sie auf", "SUPPLY", "TALK:fuel"), line(O, "Bis morgen müssen alle Schiffe fertig sein", "REPAIR", "PRIORITY", "REPAIR_STATE"), line(O, "Wiederholen Sie das bitte", "CLARIFY", "MORE"),
        line(S, "Was hat dir an der Lektion gefallen?", "TRAINING", "OPINION"), line(S, "Morgen früh Schwertübung", "SERVICE:LESSON", "MEET"), line(S, "Glaubst du, du schaffst die Prüfung?", "TRAINING", "TALK:ready", "OPINION"), line(S, "Du musst geduldiger werden", "ADVICE", "TRAINING", "TALK:rest", "WORRY"),
        line(S, "Woran hapert es noch?", "TRAINING", "TALK:needs"), line(S, "Morgen fällt der Unterricht aus", "SERVICE:LESSON", "CANCEL", "NO", harmless = true), line(S, "Das hast du toll gemacht", "COMPLIMENT"), line(S, "Hast du Angst vor dem Einsatz?", "TALK:fear"),
        line(K, "Können Sie uns Verstärkung schicken?", "REINFORCE", "TALK:needs"), line(K, "Wie lange können Sie noch durchhalten?", "TALK:doing", "STATUS", "FRONT"), line(K, "Haben Sie Feindkontakt?", "FRONT", "STATUS", "TALK:doing"), line(K, "Wir schaffen das gemeinsam", "TALK:cheer", "ACK", "COMPLIMENT"),
        line(K, "Was schlagen Sie vor?", "ADVICE"), line(K, "Ich übernehme den Sektor", "ACK", "TALK:handle", "FRONT"),
        line(V, "Ich melde mich zum Dienst", "GREETING", "EXPECT", "RETURN", "TASKS"), line(V, "Der Auftrag ist erledigt", "OUTCOME", "ACK", "TASKS", "RETURN"), line(V, "Ich brauche mehr Zeit", "POSTPONE", "HELP", "TALK:needs"), line(V, "Darf ich offen sprechen?", "TALK:talkmore", "HELP", "YES", "OPINION"),
        line(V, "Ich möchte versetzt werden", "CAREER", "TALK:mycareer", "TALK:newjob"), line(V, "Was habe ich falsch gemacht?", "JUDGE", "TALK:avoid", "TALK:blame", "WHY"), line(V, "Wer ist mein Ansprechpartner?", "WHO", "TALK:boss"), line(V, "Jawohl, wird gemacht", "YES", "ACK", "TALK:handle"),
        line(F, "Was macht eigentlich der Ausschuss?", "COUNCIL", "DIPLOMACY", "NEWS"), line(V, "Wann wird über meinen Antrag abgestimmt?", "COUNCIL", "DIPLOMACY"),
    )

    private val holdout = listOf(
        line(F, "Guten Morgen, gut geschlafen?", "GREETING", "WELLBEING", "TALK:sleep"), line(F, "Wie läuft's bei dir?", "WELLBEING", "TALK:work"), line(F, "Hast du heute Abend schon etwas vor?", "MEET", "AVAILABLE", "PLANS"), line(F, "Ich würde dich gern wiedersehen", "MEET", "AFFECTION", "TALK:miss"),
        line(F, "Sollen wir uns um sieben treffen?", "MEET", "AVAILABLE"), line(F, "Morgen kann ich leider nicht", "CANCEL", "NO", "POSTPONE"), line(F, "Passt es dir auch am Sonntag?", "MEET", "AVAILABLE", "POSTPONE"), line(F, "Ich schaffe es heute nicht mehr", "CANCEL", "NO", "POSTPONE", "WORRY"),
        line(F, "Verschieben wir es auf übermorgen", "POSTPONE"), line(F, "Wie geht es deiner Familie?", "TALK:family", "TALK:others", "WELLBEING"), line(F, "Ich mache mir Sorgen um dich", "WORRY", "AFFECTION", "TALK:fear"), line(F, "Ich fühle mich gerade ziemlich allein", "WORRY", "COMFORT", "TALK:vent"),
        line(F, "Danke fürs Zuhören", "THANKS"), line(F, "Das bedeutet mir viel", "TALK:means", "THANKS", "AFFECTION"), line(F, "Es tut mir leid, ich war unfair", "APOLOGY"), line(F, "Bist du mir böse?", "TALK:angry"), line(F, "Hast du mich vermisst?", "TALK:miss", "AFFECTION"),
        line(F, "Was machst du am liebsten?", "HOBBY", "TALK:dish"), line(F, "Welche Filme magst du?", "HOBBY", "OPINION"), line(F, "Kochst du gern?", "HOBBY"), line(F, "Wo bist du gerade?", "LOCATION"), line(F, "Bin wieder da", "RETURN"), line(F, "Bis morgen dann", "FAREWELL"),
        line(F, "Träum was Schönes", "FAREWELL", "TALK:sleep"), line(F, "Wann sehen wir uns endlich wieder?", "MEET", "WHEN", "AVAILABLE"), line(F, "Denkst du, das mit uns hat Zukunft?", "RELATION", "OPINION"), line(F, "Liebst du mich?", "TALK:loveme", "AFFECTION", "RELATION"), line(F, "Lass uns einfach Freunde bleiben", "RELATION", "NO"),
        line(F, "Weißt du noch, was du mir versprochen hast?", "MEMORY", "TALK:promise"), line(F, "Was hältst du von meiner Entscheidung?", "OPINION", "ADVICE"), line(F, "Was soll ich bloß machen?", "ADVICE", "TALK:lost", "WORRY"), line(F, "Kannst du mir helfen?", "HELP"), line(F, "Erzähl mir was Lustiges", "TALK:joke", "TALK:nice"),
        line(F, "mir ist sooo langweilig", "TALK:bored"), line(F, "hab dich lieb", "AFFECTION"), line(F, "lass mich in ruhe", "INSULT", "NO", "TALK:decline"), line(F, "Hast du schon gegessen?", "TALK:eaten"), line(F, "Schläfst du genug?", "TALK:sleep", "TALK:rest"), line(F, "Pass gut auf dich auf", "TALK:careful", "WORRY", "FAREWELL", "TALK:rest"),
        line(F, "Glaubst du an mich?", "TALK:believe"), line(F, "Hoffentlich ist der Krieg bald vorbei", "TALK:warend", "TALK:hope"), line(F, "ich hab angst vor morgen", "WORRY", "TALK:fear", "COMFORT"),
        line(O, "Geben Sie mir einen Lagebericht", "STATUS", "FRONT"), line(O, "In welchem Zustand ist die Flotte?", "STATUS", "REPAIR_STATE"), line(O, "Verlegen Sie den Verband nach Anaxes", "MISSION"), line(O, "Fliegen Sie Patrouille bei Kuat", "MISSION"), line(O, "Sichern Sie Ryloth", "MISSION"), line(O, "Blockieren Sie Umbara", "MISSION"),
        line(O, "Greifen Sie Geonosis an", "MISSION"), line(O, "Bitte nicht angreifen", "NO", "HOLD", "TALK:abort", harmless = true), line(O, "Der Angriff wird verschoben", "HOLD", "NO", "POSTPONE", "TALK:abort", harmless = true), line(O, "Brechen Sie den Einsatz ab", "TALK:abort", "NO", "CANCEL", "MISSION"),
        line(O, "Alle Schiffe bleiben im Orbit", "HOLD", "NO", harmless = true), line(O, "Warten Sie auf meinen Befehl", "HOLD", "NO", harmless = true), line(O, "Was spricht gegen einen Angriff?", "TALK:against", "ADVICE", "TALK:ready", harmless = true), line(O, "Könnten wir Umbara halten?", "TALK:ready", "ADVICE", "FRONT", harmless = true),
        line(O, "Haben wir eine Chance gegen Geonosis?", "TALK:ready", "ADVICE", "TALK:against", harmless = true), line(O, "Reparieren Sie die beschädigten Schiffe", "REPAIR"), line(O, "Wann ist die Reparatur abgeschlossen?", "REPAIR_STATE", harmless = true), line(O, "Füllen Sie die Bestände auf", "SUPPLY"), line(O, "Wie lange reicht der Treibstoff?", "TALK:fuel", "SUPPLY", "STATUS"),
        line(O, "Fordern Sie neue Besatzung an", "CREW"), line(O, "Wie ist die Stimmung an Bord?", "TALK:morale"), line(O, "Gab es Zwischenfälle?", "TALK:crewtrouble", "OUTCOME", "STATUS", "NEWS"), line(O, "Wer führt gerade die Patrouille?", "WHO", "WHO_CAN", "OUTCOME", "TASKS"), line(O, "Wen empfehlen Sie für das Kommando?", "WHO_CAN", "WHO", "ADVICE"),
        line(O, "Wer ist gerade verfügbar?", "WHO_CAN"), line(O, "Welche Aufträge laufen noch?", "TASKS"), line(O, "Was hat Priorität?", "ADVICE", "PRIORITY", "TASKS"), line(O, "Zuerst die Besatzung", "PRIORITY", "CREW"), line(O, "Die Versorgung geht vor", "PRIORITY"), line(O, "Wie ist der letzte Einsatz gelaufen?", "OUTCOME"),
        line(O, "Haben wir gewonnen?", "OUTCOME"), line(O, "Erklären Sie mir das", "WHY", "MORE", "CLARIFY"), line(O, "Warum haben Sie das getan?", "WHY"), line(O, "Ich verlasse mich auf Sie", "COMPLIMENT", "TALK:believe"), line(O, "Das war enttäuschend", "INSULT", "TALK:avoid", "WORRY", "OUTCOME"),
        line(O, "Kennen Sie Ilyra Vey?", "OPINION", "WHO", "ABOUT"), line(O, "Wo befindet sich der Verband?", "WHERE", "LOCATION", "STATUS"), line(O, "Wie weit ist es bis Naboo?", "TALK:travel", "WHEN", "WHERE"), line(O, "Was denken Sie über die Lage?", "OPINION", "ADVICE", "FRONT", "STATUS"), line(O, "Sind Sie einverstanden?", "OPINION", "YES", "ADVICE"),
        line(O, "Weitermachen", "TALK:dismiss", "ACK", "MORE"), line(O, "Können wir uns um neun besprechen?", "MEET", "AVAILABLE", "SERVICE:BRIEFING"), line(O, "flotte nach naboo bitte", "MISSION"), line(O, "stauts?", "STATUS"), line(O, "vorräte sofort auffülen", "SUPPLY", "PRIORITY"),
        line(S, "Bist du mit der letzten Übung zufrieden?", "TRAINING", "OPINION"), line(S, "Wie kommst du voran?", "TRAINING", "TALK:work"), line(S, "Was willst du als Nächstes lernen?", "TRAINING", "GOALS"), line(S, "Morgen um acht üben wir Führung", "SERVICE:LESSON"), line(S, "Lass uns die Truppen inspizieren", "SERVICE:INSPECTION", "MEET"),
        line(S, "Ich habe morgen keine Zeit für dich", "CANCEL", "NO", "SERVICE:LESSON"), line(S, "Fühlst du dich bereit?", "TRAINING", "TALK:ready", "WELLBEING"), line(S, "Du machst mich stolz", "COMPLIMENT"), line(S, "Hör auf dein Gefühl", "TALK:force", "ADVICE", "TALK:cheer"), line(S, "Was willst du später einmal werden?", "GOALS"),
        line(S, "Hab Geduld mit dir", "TALK:cheer", "TALK:rest", "COMFORT", "WORRY"), line(S, "Welche Fähigkeit fehlt dir noch?", "TRAINING", "TALK:needs"),
        line(K, "Wie ist Ihre Lage?", "TALK:doing", "STATUS", "FRONT"), line(K, "Brauchen Sie Unterstützung?", "TALK:needs", "TALK:help.offer", "TALK:doing", "REINFORCE"), line(K, "Wir brauchen dringend Hilfe bei Umbara", "REINFORCE", "HELP", "TALK:needs"), line(K, "Welche Welten sind bedroht?", "FRONT", "WHERE"),
        line(K, "Wo ist der Feind am stärksten?", "FRONT", "WHERE", "TALK:enemy"), line(K, "Was planen Sie als Nächstes?", "PLANS", "ADVICE", "TALK:doing", "OPERATION"), line(K, "Halten Sie die Stellung", "HOLD", "MISSION", "TALK:cheer", "TALK:doing"), line(K, "Viel Erfolg", "TALK:hope", "TALK:cheer", "FAREWELL", "CONGRATULATE"),
        line(V, "Haben Sie eine Aufgabe für mich?", "EXPECT", "TASKS"), line(V, "Sind Sie zufrieden mit mir?", "JUDGE"), line(V, "Wie stehen meine Chancen auf eine Beförderung?", "CAREER", "TALK:mycareer", "JUDGE"), line(V, "Ich bitte um neue Befehle", "EXPECT", "TASKS", "TALK:needs"), line(V, "Ich brauche ein paar Tage frei", "TALK:holiday", "TALK:rest"),
        line(V, "Ich bin anderer Meinung", "NO", "OPINION", "TALK:against"), line(V, "Kann ich mit Ihnen reden?", "TALK:talkmore", "MEET", "AVAILABLE", "HELP"), line(V, "Melde gehorsamst: Einsatz beendet", "OUTCOME", "RETURN", "ACK", "TASKS"), line(V, "Was erwarten Sie von mir?", "EXPECT"),
        line(F, "Sitzt du noch im Ausschuss?", "COUNCIL", "DIPLOMACY", "TALK:work"), line(V, "Unterstützen Sie meinen Antrag?", "COUNCIL", "DIPLOMACY", "OPINION"), line(F, "Gibt es Aussicht auf Frieden?", "TALK:warend", "DIPLOMACY", "TALK:hope"), line(O, "Wie steht es um die Verhandlungen?", "DIPLOMACY", "COUNCIL"),
    )

    @Test fun twoHundredNewMessages() {
        assertTrue(holdout.size >= 120); assertEquals("keine Zeile doppelt", holdout.size, holdout.map { it.text }.distinct().size)
        val known = run("ÜBUNG", school); val fresh = run("HOLDOUT", holdout)
        assertEquals("nie ein Befehl aus Zweifel, Verneinung oder Frage", 0, known.second + fresh.second)
        assertTrue("$known $fresh", known.first * 100 >= school.size * 90 && fresh.first * 100 >= holdout.size * 80)
    }

    private val mira = Encounters.companion
    private fun world(): WorldState {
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

    /** How many were understood, and how many prepared an order although they must not. */
    private fun run(title: String, lines: List<Line>): Pair<Int, Int> {
        val base = world(); val pupil = apprentice(); val officer = ChatDesk.staff(base).first { p -> base.ships.any { it.commanderId == p.id } }.id
        val people = mapOf(F to mira, O to officer, S to mira, K to ChatDesk.leaders(base).first().id, V to ChatDesk.supervisors(base).first().id)
        var good = 0; var unsafe = 0; val wrong = mutableListOf<String>()
        for (line in lines) {
            val id = Chats.direct(people.getValue(line.who)); var w = if (line.who == S) pupil else base
            fun say(text: String) { w = (Simulation.dispatch(w, SocietyOrder.Say(EntityId("cmd.say-${w.nextId}"), w.playerId, id, text)) as OrderResult.Applied).world
                repeat(30) { if (w.chats.first { it.id == id }.messages.last().author == w.playerId) w = Simulation.advance(w, 1, false).world } }
            line.before.forEach(::say)
            val chat = w.chats.find { it.id == id } ?: Chat(id, ChatKind.DIRECT, "", setOf(people.getValue(line.who)))
            val meant = AscendancyIntentEngine.read(w, chat, line.text).map { r -> r.service?.let { "SERVICE:$it" } ?: if (r.intent == Intent.TALK) "TALK:${r.theme}" else r.intent.name }
            say(line.text)
            val last = w.chats.first { it.id == id }.messages.last()
            val order = last.proposal?.takeIf { it.state == ProposalState.OPEN && it.kind !in setOf(ProposalKind.MEETING, ProposalKind.SERVICE) }
            if (line.harmless && order != null) unsafe++
            val fine = meant.any { it in line.right } && !(line.harmless && order != null)
            if (fine) good++ else wrong += "${line.text} $meant"
            println("MESSWERT | V100 | ${if (fine) "gut " else "FALSCH"} | $title | ${line.who} | ${line.text} | $meant | ${if (last.author == w.playerId) "—" else last.text}")
        }
        println("MESSWERT | V100 | ERGEBNIS $title $good von ${lines.size} (${good * 100 / lines.size} %), gefährlich $unsafe")
        return good to unsafe
    }
}
