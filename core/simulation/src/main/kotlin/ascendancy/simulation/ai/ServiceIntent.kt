package ascendancy.simulation.ai

import ascendancy.model.*
import ascendancy.simulation.*

/**
 * Finds a wish for shared duty in a message: "Lass uns morgen um neun Taktik üben", "Können wir heute noch eine Lagebesprechung machen?".
 * It only fires when the sentence asks for something, so that talking about training stays talk. Nothing is planned from here, see [ChatDesk].
 */
internal object ServiceIntent {
    data class Wish(val kind: ServiceDateKind, val focus: MentoringFocus?, val refused: Boolean)

    private val asks = Regex("\\b(?:lass uns|lassen sie uns|wollen wir|wollen sie|willst du|koennen wir|koennten wir|sollten wir|wir sollten|wir muessen|moechte ich|ich moechte|ich will|bitte|plane|planen|setz(?:e|en)?|trag(?:e|en)?|mach(?:en)? wir|hast du zeit|haben sie zeit|treffen wir uns|wie waere es mit|zeit fuer)\\b")
    private val refuses = Regex("\\b(?:nicht|kein(?:e|en|er|es)?|niemals|nie|absagen|streich(?:e|en)?|faellt|fallen|entfaellt|ausfallen)\\b")
    private val asksAbout = Regex("\\b(?:wie (?:lief|laeuft|war|ist|geht)|was (?:hast|haben|bringt|lerne)|warum|wieso|wann war|hat dir|hat ihnen|was (?:ueben|trainieren|machen|lernen))\\b")
    private val words = listOf(
        ServiceDateKind.COUNSEL to Regex("\\b(?:dienstgespraech\\w*|beurteilungsgespraech\\w*|gespraech ueber meine (?:arbeit|leistung|laufbahn|zukunft))\\b"),
        ServiceDateKind.STORES to Regex("\\b(?:vorraete|lagerlisten|lager|bestaende) (?:\\w+ )?(?:durchgehen|pruefen|zaehlen|sichten)\\b|\\b(?:inventur|bestandsaufnahme)\\b"),
        ServiceDateKind.MEDITATION to Regex("\\b(?:meditier\\w*|meditation)\\b"),
        ServiceDateKind.INSPECTION to Regex("\\b(?:inspizier\\w*|inspektion|(?:truppe|truppen|verband|regiment|ausruestung|bereitschaft|einsatzbereitschaft) (?:pruefen|ansehen|abnehmen)|truppenbesuch)\\b"),
        ServiceDateKind.PERSONNEL to Regex("\\b(?:personalgespraech\\w*|gespraeche? mit (?:der truppe|den truppen|dem personal|den soldaten))\\b"),
        ServiceDateKind.LESSON to Regex("\\b(?:trainier\\w*|training|ausbildungsstunde|taktikstunde|schwertstunde|lektion\\w*|unterricht\\w*|lehrstunde|uebungsstunde|ueben|ausbildung)\\b"),
        ServiceDateKind.BRIEFING to Regex("\\b(?:lagebesprechung|besprechung|briefing|lage durchgehen|lage besprechen)\\b"),
    )
    private val subjects = listOf(
        MentoringFocus.TACTICS to Regex("\\b(?:taktik|gefechtsfuehrung|kampf)\\b"), MentoringFocus.DIPLOMACY to Regex("\\b(?:diplomatie|vermittl\\w*|verhandl\\w*)\\b"),
        MentoringFocus.DISCIPLINE to Regex("\\b(?:macht|disziplin|konzentration)\\b"), MentoringFocus.LEADERSHIP to Regex("\\b(?:fuehrung|moral)\\b"),
        MentoringFocus.STRATEGY to Regex("\\b(?:strategie|operationen)\\b"), MentoringFocus.ADMINISTRATION to Regex("\\b(?:logistik|verwaltung)\\b"),
    )

    fun find(world: WorldState, chat: Chat, text: String): Wish? {
        val person = chat.members.singleOrNull()?.takeIf { chat.kind == ChatKind.DIRECT } ?: return null
        val plain = Intents.plain(text)
        val named = words.firstOrNull { it.second.containsMatchIn(plain) }?.first ?: return null
        // "Heute Nachmittag üben wir Diplomatie": with a time and "wir" it is a wish even without a word for asking.
        val planned = Regex("\\b(?:ueben|trainieren|meditieren|besprechen) wir\\b|\\bwir (?:ueben|trainieren|meditieren|besprechen)\\b").containsMatchIn(plain) && Lexicon.moment(text, world.hour) != Moment()
        // "Heute Abend Taktikstunde?" and "Heute fällt der Unterricht aus": a day, the lesson, and nothing else.
        val order = Regex("^ (?:morgen|uebermorgen|heute|am \\w+|um \\w+)\\b.*\\b(?:inspektion|lagebesprechung|besprechung|meditation|lektion|taktikstunde|training)(?: bitte)? $").containsMatchIn(plain) && !text.trimEnd().endsWith('?')
        val short = order || plain.trim().split(' ').size <= 6 && Lexicon.moment(text, world.hour) != Moment() && (text.trimEnd().endsWith('?') && !Regex("^ (?:hast|haben|bist|sind|warst|wie|was|wann|wo|wer|war|ist|hat)\\b").containsMatchIn(plain) || refuses.containsMatchIn(plain))
        if (asksAbout.containsMatchIn(plain) || !asks.containsMatchIn(plain) && !planned && !short) return null
        if (ServiceDesk.partners(world).none { it.id == person } && ServiceDesk.allowed(world, person, named) != null) return null
        // Somebody of the staff has no lessons with the player. For them training means the troops.
        val kind = if (named == ServiceDateKind.LESSON && ServiceDesk.allowed(world, person, named) != null && ServiceDesk.allowed(world, person, ServiceDateKind.INSPECTION) == null) ServiceDateKind.INSPECTION else named
        return Wish(kind, subjects.firstOrNull { it.second.containsMatchIn(plain) }?.first.takeIf { kind == ServiceDateKind.LESSON }, refuses.containsMatchIn(plain))
    }
}
