package ascendancy.simulation

import ascendancy.model.*
import ascendancy.simulation.Voices.Lines

/**
 * What people say about their own day when somebody asks how they are. The lines name what [NpcDay] knows: the feeling with its reason, the work or the free hour.
 * Nothing here is made up on the spot, so the same answer can be looked up in the person file.
 */
internal object DayWords {
    val bank: Map<String, Lines> = mapOf(
        "well.feel.HURT" to Lines(listOf("Ehrlich gesagt tut mir noch weh, was zwischen uns war.", "Es geht. Zwischen uns steht noch etwas."), listOf("Dienstlich gut. Der Rest ist noch nicht vergessen.", "Es geht. Mehr möchte ich dazu nicht sagen."), listOf("Ich denke noch über das nach, was war.", "Es braucht noch etwas Zeit, bis es wieder gut ist.")),
        "well.feel.SPENT" to Lines(listOf("Ich bin furchtbar müde, wenn ich ehrlich bin.", "Zu viel Dienst, zu wenig Schlaf. Aber schön, dass {du fragst|Sie fragen}."), listOf("Müde. Einsatzfähig, aber müde.", "Zu viele Schichten hintereinander."), listOf("Erschöpft. Ich müsste einmal richtig ausschlafen.", "Die Tage sind länger als meine Kraft gerade.")),
        "well.feel.SHAKEN" to Lines(listOf("Das letzte Gefecht geht mir nicht aus dem Kopf.", "Nicht gut. Wir haben verloren, und ich sehe die Gesichter noch."), listOf("Wir haben verloren. Das hängt mir nach.", "Das Gefecht war schlecht. Ich gehe es jede Nacht durch."), listOf("Die Niederlage wirkt nach. Darüber spricht man wenig und denkt viel.", "Stiller als sonst. Das letzte Gefecht war schwer.")),
        "well.feel.WORRIED" to Lines(listOf("Ich mache mir Sorgen um zu Hause, um %home%.", "Meine Gedanken sind bei %home%. Dort sieht es nicht gut aus."), listOf("Sorgen wegen %home%. Sonst alles im Griff.", "%home% macht mir Kummer. Daran ändert mein Dienst hier nichts."), listOf("Es ist %home%. Man ist hier, und der Kopf ist dort.", "Ich warte auf Nachrichten aus %home%. Das macht unruhig.")),
        "well.feel.PROUD" to Lines(listOf("Richtig gut! Mir ist etwas gelungen, und ich bin ein bisschen stolz.", "Wunderbar. Es gibt gerade etwas, worüber ich mich freue."), listOf("Sehr gut. Es hat sich gelohnt.", "Bestens. Ich habe erreicht, was ich wollte."), listOf("Zufrieden, das ist wohl das richtige Wort.", "Gut. Ein Stück Arbeit ist gelungen, und das trägt.")),
        "well.feel.HOPEFUL" to Lines(listOf("Gut! Mein eigenes Vorhaben kommt endlich voran.", "Ich habe wieder richtig Lust auf die nächsten Wochen."), listOf("Gut. Es geht vorwärts.", "Zuversichtlich. Das Schwierigste liegt hinter mir."), listOf("Ganz zuversichtlich, wenn ich es genau nehme.", "Gut. Langsam sieht man, wofür die Mühe war.")),
        "well.feel.CLOSE" to Lines(listOf("Gut. Und seit wir uns gesehen haben, noch ein bisschen besser.", "Schön, von {dir|Ihnen} zu hören. Mir geht es gut."), listOf("Gut. Auch wegen {dir|Ihnen}, falls das jemand wissen will.", "Besser als letzte Woche. Das hat Gründe."), listOf("Gut. Ich denke gern an unser letztes Treffen.", "Ruhig und gut. {Du hast|Sie haben} daran einen Anteil.")),
        "well.feel.RESTLESS" to Lines(listOf("Ein wenig ungeduldig. Ich würde gern mehr tun.", "Es geht so. Mir fehlt gerade eine richtige Aufgabe."), listOf("Unruhig. Ich will endlich weiterkommen.", "Ich trete auf der Stelle, und das passt mir nicht."), listOf("Etwas rastlos. Vielleicht verlange ich zu viel auf einmal.", "Es geht. Ich warte, und Warten ist nicht meine Stärke.")),

        "well.free.COOKING" to Lines(all = listOf("Ich stehe gerade in der Küche, es riecht noch essbar.", "Heute koche ich nach einem alten Rezept.")),
        "well.free.MUSIC" to Lines(all = listOf("Ich höre gerade alte Aufnahmen.", "Hier läuft Musik, viel zu laut für die Nachbarn.")),
        "well.free.STARS" to Lines(all = listOf("Ich sitze an einer Sternkarte.", "Ich zeichne gerade eine Route, die niemand fliegen muss.")),
        "well.free.GAMES" to Lines(all = listOf("Ich spiele gegen mich selbst und verliere trotzdem.", "Vor mir steht ein Spielbrett, die Partie ist offen.")),
        "well.free.CRAFT" to Lines(all = listOf("Vor mir liegt ein Gerät in ungefähr vierzig Teilen.", "Ich schraube an etwas herum, das vorher noch lief.")),
        "well.free.SPORT" to Lines(all = listOf("Ich komme gerade vom Laufen.", "Ich war trainieren, die Beine sind schwer.")),
        "well.free.READING" to Lines(all = listOf("Ich lese ein Buch zum dritten Mal.", "Ein Buch, eine Decke, mehr brauche ich heute nicht.")),
        "well.free.GARDEN" to Lines(all = listOf("Meine Pflanzen haben eine neue Blüte.", "Ich topfe gerade um, überall liegt Erde.")),
        "well.free.WALKS" to Lines(all = listOf("Ich bin zu Fuß unterwegs, einfach so.", "Ich gehe spazieren und lasse den Kommunikator fast immer stecken.")),
        "well.free.PEOPLE" to Lines(all = listOf("Ich sitze mit ein paar Bekannten zusammen.", "Hier ist es laut und lustig, wir sind zu sechst.")),

        "well.work.LEADERSHIP" to Lines(all = listOf("Heute sind viele Gespräche mit den eigenen Leuten dran.", "Ich verbringe den Tag damit, zuzuhören und zu entscheiden.")),
        "well.work.STRATEGY" to Lines(all = listOf("Ich sitze seit dem Morgen über Karten.", "Vor mir liegen drei Pläne, und keiner gefällt mir ganz.")),
        "well.work.TACTICS" to Lines(all = listOf("Ich gehe gerade einen Einsatz noch einmal durch.", "Wir üben heute, was beim letzten Mal schiefging.")),
        "well.work.DIPLOMACY" to Lines(all = listOf("Heute führe ich ein Gespräch nach dem anderen.", "Ich habe den halben Tag höflich gelächelt.")),
        "well.work.POLITICS" to Lines(all = listOf("Heute wird viel hinter Türen geredet.", "Ich zähle Stimmen, bevor jemand anderes es tut.")),
        "well.work.ECONOMICS" to Lines(all = listOf("Ich rechne Listen nach, und irgendwo fehlt etwas.", "Zahlen, den ganzen Tag. Wenigstens lügen sie selten.")),
        "well.work.INTELLIGENCE" to Lines(all = listOf("Ich lese Berichte, die Hälfte davon zwischen den Zeilen.", "Vor mir liegen Meldungen, die nicht zusammenpassen.")),
        "well.work.ADMINISTRATION" to Lines(all = listOf("Ich kämpfe gerade mit Formularen, sie gewinnen.", "Der Aktenstapel ist seit heute früh nicht kleiner geworden.")),
        "well.work.DISCIPLINE" to Lines(all = listOf("Heute sind Übungen dran, von früh bis spät.", "Der Dienstplan ist voll, so mag ich es eigentlich.")),
        "well.work.COMBAT" to Lines(all = listOf("Ich komme gerade aus dem Training.", "Wir haben heute früh angefangen, die Arme sind schwer.")),
        "well.work.BRIDGE" to Lines(all = listOf("Auf der Brücke der %place% ist es ruhig.", "Ich bin an Bord der %place%, die Mannschaft hält mich auf Trab.")),
        "well.work.FLIGHT" to Lines(all = listOf("Wir sind unterwegs nach %place%.", "Der Kurs nach %place% liegt an, jetzt heißt es warten.")),
        "well.work.TROOPS" to Lines(all = listOf("Ich bin bei der Truppe: %place%.", "Heute ist Appell beim Verband %place%.")),
        "well.work.YARD" to Lines(all = listOf("In der Werft ist heute viel los.", "Ich gehe zwischen zwei Docks hin und her.")),
        "well.work.LESSON" to Lines(all = listOf("Ich übe, und es wird langsam besser.", "Die Ausbildung verlangt gerade viel.")),
        "well.work.TEMPLE" to Lines(all = listOf("Ich komme aus dem Übungssaal.", "Ich war in den Archiven, dort vergisst man die Zeit.")),
        "well.work.COUNCIL" to Lines(all = listOf("Ich sitze über den Akten des Ausschusses.", "Heute wird im Ausschuss geredet, morgen vielleicht entschieden.")),
        "well.work.ROAD" to Lines(all = listOf("Ich bin auf dem Weg nach %place%.", "Unterwegs nach %place%, mit zu viel Gepäck.")),
        "well.sleep" to Lines(all = listOf("{Du hast|Sie haben} mich geweckt, aber das macht nichts.", "Es ist mitten in meiner Nacht, falls ich verschlafen klinge.")),
        "well.first" to Lines(all = listOf("Ich bereite mich noch auf den ersten Tag vor.", "So kurz vor dem ersten Tag schläft hier niemand.")),
    )

    /** The keys of an answer to "how are you": the feeling first, then what the day is made of. */
    fun keys(w: WorldState, p: Person): List<Pair<String, Map<String, String>>> {
        val c = p.condition; val state = NpcDay.state(w, p.id)
        val mood = when {
            c.health < 70 -> "well.hurt" to emptyMap()
            state != null && state.feeling != NpcDay.Feeling.EVEN -> "well.feel.${state.feeling.name}" to mapOf("home" to (w.systemsById[p.origin]?.name ?: "zu Hause"))
            c.morale < 40 -> "well.low" to emptyMap()
            c.stress >= 50 -> "well.tired" to emptyMap()
            else -> "well.good" to emptyMap()
        }
        return listOfNotNull(mood, day(w, p))
    }

    /** One line about the present hour. Null when nobody would talk about it. */
    fun day(w: WorldState, p: Person): Pair<String, Map<String, String>>? {
        val now = NpcDay.now(w, p.id) ?: return null
        return when (now.part) {
            NpcDay.Part.FREE -> "well.free.${NpcDay.liked(w, p).name}" to emptyMap()
            NpcDay.Part.SLEEP -> "well.sleep" to emptyMap()
            NpcDay.Part.TRAVEL -> w.journeys.find { it.personId == p.id }?.let { "well.work.ROAD" to mapOf("place" to w.system(it.legs.last()).name) }
            NpcDay.Part.DUTY -> work(w, p)
            NpcDay.Part.BATTLE, NpcDay.Part.SICK, NpcDay.Part.HELD -> null
        }
    }

    private fun work(w: WorldState, p: Person): Pair<String, Map<String, String>> {
        val ship = w.ships.find { it.commanderId == p.id }; val fleet = ship?.let { w.fleetsById[it.fleetId] } ?: w.fleetsById[p.aboard]
        fleet?.voyage?.let { return "well.work.FLIGHT" to mapOf("place" to w.system(it.legs.last()).name) }
        if (ship != null) return if (w.inRepair(ship)) "well.work.YARD" to emptyMap() else "well.work.BRIDGE" to mapOf("place" to ship.name)
        w.groundFormations.find { it.commanderId == p.id }?.let { return "well.work.TROOPS" to mapOf("place" to it.name) }
        if (w.shipyards.any { it.supervisorId == p.id }) return "well.work.YARD" to emptyMap()
        if (w.mentorRelationships.any { it.studentId == p.id && it.status == MentorStatus.ACTIVE }) return "well.work.LESSON" to emptyMap()
        if (w.council.members.any { it.personId == p.id }) return "well.work.COUNCIL" to emptyMap()
        if (w.membershipsByPerson[p.id].orEmpty().any { it.organizationId == JointCommand.jediOrder }) return "well.work.TEMPLE" to emptyMap()
        if (w.hour < NpcDay.rhythm(p).wake) return "well.first" to emptyMap()
        return "well.work.${(p.skills.scores.maxWithOrNull(compareBy({ it.value }, { it.key.ordinal }))?.key ?: Skill.ADMINISTRATION).name}" to emptyMap()
    }
}
