package ascendancy.model.assignment

import ascendancy.model.*

/** The words of the first day. Who speaks, to whom and in which office is read from the world, only the tone comes from the character. */
object Arrival {
    private fun gender(person: Person) = CharacterGrammar.fromGender(person.gender.ifBlank { person.pronouns })

    /** Rank for the address: the military office first, then the Order. */
    private fun rank(world: WorldState, person: Person): String? {
        val order = listOf(ServiceTrack.COMMAND, ServiceTrack.NAVY, ServiceTrack.ARMY, ServiceTrack.JEDI, ServiceTrack.ENLISTED)
        return world.membershipsByPerson[person.id].orEmpty().mapNotNull { world.ranksById[it.rankId] }.filter { it.track in order }
            .minWithOrNull(compareBy<Rank> { order.indexOf(it.track) }.thenByDescending { it.level })?.let { CharacterGrammar.title(it.name, gender(person)) }
    }

    fun titled(world: WorldState, person: Person): String = listOfNotNull(rank(world, person), person.name).joinToString(" ")

    private fun surname(person: Person) = person.name.trim().substringAfterLast(' ')

    fun padawan(person: Person) = CharacterGrammar.title("Padawan", gender(person))

    /** The decision of the council, addressed to the mentor. This is alternative history of the campaign and says so in the file. */
    fun council(student: Person, institution: String): String {
        val female = gender(student) == CharacterGender.FEMALE
        return "Der $institution hat ${student.name} Eurer Ausbildung anvertraut. Ab heute übernehmt Ihr ${if (female) "ihre" else "seine"} Ausbildung und begleitet ${if (female) "sie" else "ihn"} auf Einsätzen."
    }

    private enum class Tone { WARM, BOLD, DRIVEN, RESERVED, CALM }

    private fun tone(p: CharacterPersonality) = when {
        p.empathy >= 70 -> Tone.WARM
        p.courage >= 78 || p.risk >= 75 -> Tone.BOLD
        p.ambition >= 75 -> Tone.DRIVEN
        p.assertiveness <= 35 -> Tone.RESERVED
        else -> Tone.CALM
    }

    /** The first message of the companion. Everybody reports for duty, but not everybody in the same words. */
    fun report(world: WorldState, person: Person, student: Boolean): String {
        val player = world.player
        val tone = tone(person.personality)
        if (student) {
            val master = "${CharacterGrammar.title("Meister", gender(player))} ${surname(player)}"
            return when (tone) {
                Tone.WARM -> "$master, ich bin angekommen und freue mich sehr auf die Zeit mit Euch. Wann beginnen wir?"
                Tone.BOLD -> "$master, ich bin bereit. Am liebsten sofort und am liebsten draußen. Womit fangen wir an?"
                Tone.DRIVEN -> "$master, ich melde mich zur Ausbildung. Ich habe mir Ziele gesetzt und möchte sie mit Euch durchgehen."
                Tone.RESERVED -> "$master. Der Rat schickt mich. Ich warte, bis Ihr Zeit habt."
                Tone.CALM -> "$master, ich melde mich zur Ausbildung. Sagt mir, wo Ihr mich braucht."
            }
        }
        val address = listOfNotNull(rank(world, player), surname(player)).joinToString(" ")
        val self = listOfNotNull(rank(world, person), surname(person)).joinToString(" ")
        return "$address, $self meldet sich zum Dienst. " + when (tone) {
            Tone.WARM -> "Ich freue mich auf die Zusammenarbeit. Wann passt Ihnen eine erste Besprechung?"
            Tone.BOLD -> "Geben Sie mir etwas zu tun, dann lernen wir uns am schnellsten kennen."
            Tone.DRIVEN -> "Ich habe die Unterlagen gelesen und erste Vorschläge. Haben Sie Zeit?"
            Tone.RESERVED -> "Ich stehe zur Verfügung."
            Tone.CALM -> "Ich habe mir einen Überblick verschafft und bin bereit für ein Briefing."
        }
    }

    /** What the person answers to the way they were received. */
    fun answer(world: WorldState, person: Person, welcome: Welcome): String {
        val student = world.mentorRelationships.any { it.mentorId == world.playerId && it.studentId == person.id && it.status == MentorStatus.ACTIVE }
        return when (welcome) {
            Welcome.WARM -> when (tone(person.personality)) {
                Tone.RESERVED -> "Danke. Das hatte ich nicht erwartet."
                Tone.DRIVEN -> "Das ist freundlich. Und jetzt würde ich gern anfangen."
                else -> "Danke, das bedeutet mir etwas. Dann wird das hier leichter, als ich dachte."
            }
            Welcome.CLEAR -> when (tone(person.personality)) {
                Tone.DRIVEN -> "Gut. Mit klaren Zielen arbeite ich am besten."
                Tone.WARM -> if (student) "Ich gebe mir Mühe. Und wenn ich etwas nicht verstehe, frage ich Euch." else "Verstanden. Wenn mir etwas auffällt, spreche ich es an."
                else -> if (student) "Verstanden. Ich werde Euch daran erinnern, wenn Ihr es vergesst." else "Verstanden. Sie können sich darauf verlassen."
            }
            Welcome.FORMAL -> if (student) "Ich danke Euch. Ich bin bereit." else "Danke. Ich bin bereit für den Dienst."
        }
    }
}
