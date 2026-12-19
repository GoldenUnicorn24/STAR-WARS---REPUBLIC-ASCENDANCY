package ascendancy.simulation.ai

import ascendancy.model.Person
import ascendancy.model.Skill
import ascendancy.simulation.Tone

internal object PersonalityEngine {
    fun tone(person: Person): Tone = when {
        person.personality.empathy >= 60 -> Tone.WARM
        person.personality.assertiveness >= 60 ||
            person.skills[Skill.DISCIPLINE] >= 62 && person.personality.empathy < 45 -> Tone.BRISK
        else -> Tone.CALM
    }

    /** Available time has the greatest weight. Discipline and training goals decide how it is used. */
    fun restUtility(person: Person) =
        person.condition.stress * 2 + person.personality.integrity / 5 - person.personality.ambition / 5
}
