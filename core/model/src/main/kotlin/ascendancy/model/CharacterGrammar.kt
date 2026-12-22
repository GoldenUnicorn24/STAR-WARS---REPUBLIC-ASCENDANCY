package ascendancy.model

import kotlinx.serialization.Serializable

@Serializable
enum class CharacterGender(val label: String, val pronouns: String) {
    MALE("Männlich", "er/ihm"),
    FEMALE("Weiblich", "sie/ihr"),
}

/**
 * Automatic German grammatical inflection derived strictly from CharacterGender (Männlich / Weiblich).
 * No separate pronoun selection is required in character creation; legacy saves containing pronouns remain fully readable.
 */
object CharacterGrammar {
    fun fromGender(raw: String?): CharacterGender {
        val normalized = raw?.trim()?.lowercase().orEmpty()
        return when {
            normalized.startsWith("w") || normalized.startsWith("f") || normalized.contains("sie") -> CharacterGender.FEMALE
            else -> CharacterGender.MALE
        }
    }

    fun subject(gender: CharacterGender): String = if (gender == CharacterGender.FEMALE) "sie" else "er"
    fun objectAcc(gender: CharacterGender): String = if (gender == CharacterGender.FEMALE) "sie" else "ihn"
    fun objectDat(gender: CharacterGender): String = if (gender == CharacterGender.FEMALE) "ihr" else "ihm"
    fun possessive(gender: CharacterGender): String = if (gender == CharacterGender.FEMALE) "ihr" else "sein"
    fun articleNom(gender: CharacterGender): String = if (gender == CharacterGender.FEMALE) "die" else "der"
    fun articleDat(gender: CharacterGender): String = if (gender == CharacterGender.FEMALE) "der" else "dem"

    fun title(role: String, gender: CharacterGender): String = when {
        gender == CharacterGender.MALE -> role
        role.endsWith("in") -> role
        role.equals("Padawan", true) -> "Padawanin"
        role.equals("Jedi-Ritter", true) -> "Jedi-Ritterin"
        role.equals("Jedi-Meister", true) -> "Jedi-Meisterin"
        role.equals("Meister", true) -> "Meisterin"
        role.equals("Admiral", true) -> "Admiralin"
        role.equals("Offizier", true) -> "Offizierin"
        role.equals("Kommandant", true) -> "Kommandantin"
        role.equals("Kamerad", true) -> "Kameradin"
        role.equals("Partner", true) -> "Partnerin"
        role.equals("Begleiter", true) -> "Begleiterin"
        role.equals("General", true) -> "Generalin"
        else -> role
    }
}
