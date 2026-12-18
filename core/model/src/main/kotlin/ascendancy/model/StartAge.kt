package ascendancy.model

import kotlin.math.roundToInt

/**
 * The age at the start of the campaign, 22 VSY. [OriginDraft.age] is the only place it is written.
 * Null means the story's own suggestion, so drafts from before 0.3.4.1 keep the age they had.
 * An unusual age is never corrected silently: it is either playable, or the form says why it is not.
 */
object StartAge {
    const val YOUNGEST = 16
    const val OLDEST = 80

    data class Limits(val career: IntRange, val free: IntRange, val clone: Boolean)

    fun limits(draft: OriginDraft): Limits {
        val path = path(draft)
        if (draft.track.isClone) return Limits(9..10, 9..13, true)
        val career = when (path) {
            LifePath.COMMANDER, LifePath.JEDI_GENERAL -> 21..75
            LifePath.SECTOR -> 32..75
            LifePath.SUPREME -> 38..OLDEST
            LifePath.WATCH -> 20..65
            LifePath.PADAWAN -> 16..30
            null -> when (draft.track) {
                OriginTrack.JEDI -> 16..30
                OriginTrack.NAVY -> 20..65
                else -> 16..OLDEST
            }
            else -> 16..OLDEST
        }
        return Limits(career, 16..OLDEST, false)
    }

    fun path(draft: OriginDraft) = LifePath.entries.find { it.key == draft.template }

    fun suggested(draft: OriginDraft) = draft.copy(age = null).startFile().chronologicalAge

    fun of(draft: OriginDraft) = draft.age ?: suggested(draft)

    /** Why this age cannot start the campaign. Null if it can. */
    fun problem(draft: OriginDraft): String? {
        val age = draft.age ?: return null
        val limits = limits(draft)
        val range = if (draft.mode == GameMode.CAREER) limits.career else limits.free
        if (age in range) return null
        val alternative = "Möglich sind ${range.first} bis ${range.last} Jahre."
        return when {
            limits.clone && age > limits.free.last -> "Gezählt werden die Lebensjahre. Die ersten Klone auf Kamino sind 22 VSY etwa zehn Jahre alt und körperlich rund zwanzig. $alternative"
            limits.clone && age < limits.free.first -> "Jüngere Klone sind 22 VSY noch in der Ausbildung auf Kamino und nicht im Dienst. $alternative"
            limits.clone -> "Älter als zehn Jahre wäre ein Klon nur aus einer Erprobungsreihe vor dem offiziellen Auftrag. Diese abweichende Geschichte gibt es in Sandbox und Kreativmodus. $alternative"
            age !in limits.free -> "Das Alter gilt beim Dienstantritt 22 VSY. $alternative"
            age > limits.career.last && path(draft).let { it == LifePath.PADAWAN || it == null && draft.track == OriginTrack.JEDI } ->
                "So lange bleibt im Orden niemand Padawan. Wähle den Jedi-General oder spiele die Abweichung in der Sandbox. $alternative"
            age > limits.career.last -> "In diesem Alter beginnt dieser Dienst in der Karriere nicht mehr. In der Sandbox ist es erlaubt. $alternative"
            else -> "Für diesen Posten fehlen mit $age Jahren noch Ausbildung und Dienstzeit. In der Sandbox ist es als abweichende Geschichte erlaubt. $alternative"
        }
    }

    /** A playable but remarkable age. The same sentence stands in the form and in the biography. */
    fun remark(draft: OriginDraft): String? {
        val age = draft.age ?: return null
        if (problem(draft) != null) return null
        return when (path(draft)) {
            LifePath.JEDI_GENERAL -> if (age < 28) "Mit $age Jahren eine Ausnahme: Nach den Verlusten von Geonosis fehlen dem Orden erfahrene Ritter, und der Rat stimmt der Ernennung nur auf Widerruf zu." else null
            LifePath.COMMANDER -> if (age < 30) "Mit $age Jahren eine Ausnahme: Die Flotte wächst schneller als ihre Führung. Das Sektorkommando vergibt den Posten nach einer Bewährung im Einsatz." else null
            LifePath.SECTOR, LifePath.SUPREME -> if (age < 42) "Mit $age Jahren eine Ausnahme. Im Führungsstab ist die Ernennung umstritten." else null
            else -> if (draft.track.isClone && age > 10) "Erprobungsreihe vor dem offiziellen Auftrag. Diese Geschichte weicht bewusst ab." else null
        }
    }

    /** Places an adult station between 18 and the chosen age. Training is never moved to a later year than usual. */
    internal fun station(nominal: Int, nominalEnd: Int, age: Int, training: Boolean = false): Int {
        if (nominal <= 17) return minOf(nominal, age)
        if (nominal >= nominalEnd) return age
        val moved = 18 + ((nominal - 18) * (age - 18).coerceAtLeast(0) / (nominalEnd - 18).toFloat()).roundToInt()
        return minOf(if (training) minOf(moved, nominal) else moved, age)
    }
}

/** Re-dates a prologue. Childhood stays where it was, the service begins in 22 VSY at the chosen age. */
internal fun List<OriginScene>.startingAt(age: Int): List<OriginScene> = map {
    val years = if (it.chapter == OriginChapter.COMMISSION) age else minOf(it.chronologicalAge, age)
    it.copy(chronologicalAge = years, biologicalAge = it.biologicalAge?.let { _ -> years * 2 }, yearBby = 22 + age - years)
}

/** The years a long career spent between training and 22 VSY. They explain the age and carry no bonus. */
internal fun quietYears(track: OriginTrack, from: Int, age: Int): BiographyEntry? {
    if (age - from < 3) return null
    val middle = (from + age + 1) / 2
    val text = when (track) {
        OriginTrack.MILITIA -> "Jahre zwischen Beruf und Bereitschaft. Die Übungen werden Routine, der große Einsatz bleibt aus."
        OriginTrack.NAVY -> "Wechselnde Wachen und Stabsstellen in Friedenszeiten. Beförderungen sind selten, solange keine Flotte gebaut wird."
        OriginTrack.CLONE -> "Wiederholte Übungszyklen auf Kamino."
        OriginTrack.JEDI -> "Lange Lehrjahre an der Seite des Meisters. Die Prüfung muss warten, bis beide sie für richtig halten."
        OriginTrack.CIS_CIVIL -> "Jahre im Transit- und Werftgeschäft. Verträge kommen und gehen, der Posten bleibt."
    }
    return BiographyEntry("${22 + age - middle} VSY", "$middle Jahre", QUIET_CHAPTER, "Die Jahre dazwischen", text)
}

internal const val QUIET_CHAPTER = "Dienstjahre"
