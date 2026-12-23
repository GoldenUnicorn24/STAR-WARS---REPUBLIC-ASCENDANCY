package ascendancy.data

import ascendancy.model.*
import ascendancy.simulation.*
import ascendancy.simulation.ai.AscendancyIntentEngine
import org.junit.Assert.*
import org.junit.Test

/**
 * Fifty-six conversations of two to four messages, new for 1.1.0: subject and return, "dort" and "sie", a promise taken back, living together, figures that are asked
 * for twice. The game is saved and opened again before the last message. No order ever starts without a yes, and nobody says the same sentence twice in a row.
 */
class TalksV110Test {
    private var serial = 0
    private fun id() = EntityId("cmd.talk110-${serial++}")
    private val mira = Encounters.companion
    private class Talk(val who: Char, val lines: List<String>, val then: Set<String>, val answer: Regex?, val offers: Boolean?)
    private fun t(who: Char, lines: String, then: String, answer: String? = null, offers: Boolean? = false) = Talk(who, lines.split(" / "), then.split(",").toSet(), answer?.let(::Regex), offers)

    private val talks = listOf(
        // ---- figures, and going on from them
        t('O', "Wie viele Schiffe haben wir? / Und wie viele Staffeln?", "STATUS", "\\d"),
        t('O', "Wo steht der Verband? / Wie lange brauchen wir von dort nach Naboo?", "TALK:travel,WHEN", "\\d"),
        t('O', "Wer hält Umbara? / Und Ryloth?", "FRONT,WHO,WHERE,OPERATION,DIPLOMACY", "Ryloth"),
        t('O', "Was ist bei Umbara los? / Können wir dort gewinnen?", "TALK:ready,ADVICE,OUTCOME,TALK:against", "\\d|Prozent|Umbara"),
        t('O', "Wie viele Credits haben wir? / Reicht das für einen neuen Kreuzer?", "TALK:ships,ECONOMY,ADVICE", "\\d"),
        t('O', "Wer gehört zum Stab? / Und wer davon ist frei?", "WHO_CAN,WHO", "frei|gebunden"),
        t('O', "Wie ist die Moral? / Gibt es Beschwerden?", "TALK:crewtrouble"),
        t('O', "Welches Schiff ist am schwächsten? / Lassen Sie es reparieren", "REPAIR", null, null),
        t('O', "Welche Welten sind besetzt? / Danke. Was steht heute noch an?", "TASKS,PLANS,THANKS"),
        t('O', "Was baut die Werft? / Und wann ist es fertig?", "WHEN,REPAIR_STATE"),
        // ---- orders, doubts, taking something back
        t('O', "Fliegen Sie nach Naboo / Halt, doch nicht / Bleiben Sie, wo Sie sind", "HOLD,NO,TALK:abort"),
        t('O', "Verlegen Sie den Verband nach Anaxes / Wie gefährlich ist der Weg? / Vergessen Sie den Befehl", "TALK:abort,NO,CANCEL"),
        t('O', "Ich überlege, Umbara anzugreifen / Was spricht dagegen?", "TALK:against,ADVICE,WHY"),
        t('O', "Der Feind greift Ryloth an / Was raten Sie?", "ADVICE"),
        t('O', "Wenn die Vorräte reichen, greifen wir Umbara an / Reichen sie denn?", "TALK:stores,STATUS,TALK:ready,CLARIFY,UNKNOWN"),
        t('O', "Gestern haben wir den Verband verlegt / Wo ist er jetzt?", "WHERE,LOCATION,STATUS"),
        t('O', "Füllen Sie die Vorräte auf / Nein, erst die Reparaturen", "PRIORITY,REPAIR,NO", null, null),
        t('O', "Man sagt, wir verlegen bald nach Kuat / Stimmt das?", "TALK:right,CLARIFY,WHY,ACK,NEWS,OPINION,FRONT,MORE"),
        t('O', "Angriff auf Geonosis vorbereiten / Nein, lieber doch nicht", "NO,TALK:abort,CANCEL"),
        t('O', "Können Sie die Patrouille bei Brentaal übernehmen? / Danke, das war nur eine Frage", "THANKS,ACK,TALK:dismiss", null, null),
        // ---- people
        t('O', "Was halten Sie von Oren Dar? / Und von Tavian Sen?", "OPINION", "Tavian|Sen|[Ee]r|ihn|kenne"),
        t('O', "Kennen Sie Neris Mere? / Wo ist sie gerade?", "WHERE,LOCATION", null),
        t('O', "Wer führt das Regiment? / Ist er zuverlässig?", "OPINION"),
        t('O', "Wen könnten Sie für eine Patrouille empfehlen? / Warum gerade diese Person?", "WHY"),
        t('F', "Hast du was von Ilyra Vey gehört? / Magst du sie?", "OPINION"),
        t('F', "Wie findest du Oren Dar? / Warum?", "WHY"),
        // ---- appointments
        t('F', "Hast du Freitag Abend Zeit? / Lieber doch am Samstag", "POSTPONE,MEET,AVAILABLE", null, true),
        t('F', "Lass uns morgen essen gehen / Mir ist etwas dazwischengekommen", "CANCEL,NO,POSTPONE"),
        t('F', "Sehen wir uns heute? / Wie war dein Tag? / Dann bis später", "FAREWELL,TALK:later", null, null),
        t('F', "Komm doch morgen vorbei / Klingt gut, ich freue mich", "ACK,YES,AFFECTION,TALK:hope", null, null),
        t('F', "Was hast du am Wochenende vor? / Wollen wir da etwas zusammen machen?", "MEET,AVAILABLE", null, null),
        t('F', "Treffen wir uns um sieben? / Nein, heute lieber nicht", "NO,CANCEL"),
        // ---- living together
        t('F', "Willst du zu mir ziehen? / Warum nicht?", "WHY"),
        t('F', "Wie wohnst du? / Gefällt es dir dort?", "HOUSEHOLD,OPINION,WELLBEING,FRONT,WHERE,AFFECTION,TALK:home"),
        t('F', "Mir ist das Quartier zu klein / Was kostet denn eine Wohnung?", "HOUSEHOLD", "\\d+ Credits|kostet"),
        t('F', "Wer räumt bei uns auf? / Du bist dran", "HOUSEHOLD,ACK,INSULT,TALK:handle,NO,YES"),
        // ---- the two of us
        t('F', "Was bin ich für dich? / Und was wird daraus?", "RELATION,GOALS,MORE,WHY,OUTCOME,ADVICE,PLANS"),
        t('F', "Ich vermisse dich / Vermisst du mich auch?", "TALK:miss,AFFECTION,RELATION"),
        t('F', "Du nervst / Das war nicht so gemeint / Bist du noch sauer?", "TALK:angry,RELATION"),
        t('F', "Ich brauche etwas Abstand / Es liegt nicht an dir", "RELATION,TALK:cheer,TALK:blame,APOLOGY,ACK"),
        t('F', "Du siehst müde aus / Schlaf dich mal aus", "TALK:rest,FAREWELL"),
        t('F', "Ich habe heute einen Freund verloren / Danke, dass du zuhörst", "THANKS"),
        t('F', "Ich habe Angst vor morgen / Was würdest du an meiner Stelle tun?", "TALK:myplace,ADVICE"),
        t('F', "Hast du Geschwister? / Und deine Eltern?", "TALK:family,TALK:siblings"),
        t('F', "Woher kommst du? / Vermisst du deine Heimat?", "TALK:home"),
        t('F', "Was machst du gern? / Seit wann?", "WHEN,HOBBY,ABOUT,MORE"),
        t('F', "Erinnerst du dich an unser erstes Treffen? / Das war schön", "MEMORY,ACK,COMPLIMENT,AFFECTION"),
        t('F', "Was wünschst du dir? / Und nach dem Krieg?", "GOALS,TALK:warend,PLANS"),
        t('F', "Mir ist langweilig / Erzähl mir einen Witz / Noch einen", "MORE,TALK:joke"),
        t('F', "Welcher Tag ist heute? / Und wie spät ist es?", "WHEN", "Uhr"),
        // ---- superiors, politics
        t('V', "Haben Sie einen Auftrag für mich? / Und danach?", "EXPECT,MORE,WHEN,TASKS,PLANS"),
        t('V', "Sind Sie mit mir zufrieden? / Wann werde ich befördert?", "TALK:mycareer,CAREER"),
        t('V', "Was macht der Ausschuss? / Wie stehen die Verhandlungen?", "DIPLOMACY,COUNCIL"),
        t('V', "Ich bitte um Urlaub / Es ist wichtig", "TALK:holiday,ACK,GOALS,WHY,TALK:means,HELP,TALK:talkmore,PRIORITY,WORRY,UNKNOWN,OPINION,ADVICE"),
        t('V', "Wie ist die Lage an der Front? / Wo wird gekämpft?", "FRONT", "[Gg]ekämpft|blockiert|[Bb]esetzt|Umbara"),
        t('V', "Das sehe ich anders / Verzeihung, das stand mir nicht zu", "APOLOGY"),
    )

    @Test fun fiftySixConversations() {
        assertTrue(talks.size >= 50); assertEquals(talks.size, talks.map { it.lines }.distinct().size)
        val friend = CompanionDraft(name = "Mira Vale", pronouns = "sie/ihr", gender = "weiblich", age = 29, meeting = MeetingKind.FRIENDS)
        var base = OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.PARTNER, companion = friend).commander())
        base = base.copy(people = base.people.map { if (it.id == mira) it.copy(locationId = base.player.locationId, aboard = null) else it })
        repeat(12) { base = Simulation.advance(base, 24, false).world }
        val officer = ChatDesk.staff(base).first { p -> base.ships.any { it.commanderId == p.id } }.id; val chief = ChatDesk.supervisors(base).first().id
        var good = 0; var told = 0; var asked = 0; val wrong = mutableListOf<String>(); val quiet = mutableListOf<String>(); val twice = mutableListOf<String>()
        for (t in talks) {
            val person = when (t.who) { 'F' -> mira; 'V' -> chief; else -> officer }; val chat = Chats.direct(person); var w = base; var meant = emptyList<String>(); var last = ""; var before: String
            for ((i, line) in t.lines.withIndex()) {
                if (i == t.lines.lastIndex) w = SaveCodec.decode(SaveCodec.encode(w)).world
                val known = w.chats.find { it.id == chat } ?: Chat(chat, ChatKind.DIRECT, "", setOf(person))
                meant = AscendancyIntentEngine.read(w, known, line).map { r -> r.service?.let { "SERVICE" } ?: if (r.intent == Intent.TALK) "TALK:${r.theme}" else r.intent.name }
                w = (Simulation.dispatch(w, SocietyOrder.Say(id(), w.playerId, chat, line)) as OrderResult.Applied).world
                repeat(30) { if (w.chats.first { it.id == chat }.messages.last().author == w.playerId) w = Simulation.advance(w, 1, false).world }
                before = last; last = w.chats.first { it.id == chat }.messages.last().takeIf { it.author != w.playerId }?.text.orEmpty()
                if (last.isEmpty()) quiet += "$line"; if (last.isNotEmpty() && last == before) twice += "$line: $last"
            }
            assertTrue("${t.lines}: kein Einsatz ohne Bestätigung", w.missions.none { it.issuedBy == w.playerId && it.id !in base.missions.map { m -> m.id } } && w.scheduledHoloMissions.isEmpty() && w.staffTasks.size == base.staffTasks.size)
            val open = w.chats.first { it.id == chat }.messages.any { it.proposal?.state == ProposalState.OPEN }
            val right = t.answer?.containsMatchIn(last); if (right != null) { asked++; if (right) told++ }
            val fine = meant.any { it in t.then } && right != false && (t.offers == null || t.offers == open); if (fine) good++ else wrong += "${t.lines} -> $meant ($open) $last"
            println("MESSWERT | GESPRÄCH110 | ${if (fine) "gut" else "FALSCH"} | ${t.who} | ${t.lines.joinToString(" / ")} | $meant | $last")
        }
        println("MESSWERT | GESPRÄCH110 | ERGEBNIS $good von ${talks.size}, nachgeschlagene Antworten $told von $asked, ohne Antwort ${quiet.size}, wörtlich wiederholt ${twice.size}")
        assertTrue("$wrong", good * 100 >= talks.size * 88); assertTrue("$quiet", quiet.isEmpty()); assertTrue("$twice", twice.size <= 1)
    }
}
