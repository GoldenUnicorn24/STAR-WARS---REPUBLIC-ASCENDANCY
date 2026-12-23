package ascendancy.simulation.ai

import ascendancy.model.*
import ascendancy.simulation.*

/**
 * Short sentences that only make sense after the one before: "Und Ryloth?", "Können wir dort gewinnen?", "Reichen sie denn?", "Warum gerade diese Person?".
 * The question before is read once more with what is new in this one. An order never comes out of this: whoever wants one has to say it.
 */
internal object FollowUp {
    private const val HOURS = 96L
    private val again = Regex("^ (?:und |aber |also |ja )*(?:was ist |wie ist es |wie sieht es |wie steht es )?(?:mit |bei |auf |in |ueber |um |fuer )?(?:der |die |das |dem |den )?[a-z0-9' -]{2,24}(?: aus)? $")
    private val win = Regex("\\b(?:gewinnen|siegen|schaffen|bestehen|durchkommen|durchhalten|ueberlegen|chance|chancen|aussichten?)\\b")
    private val there = Regex("\\b(?:dort|da|das|es|dagegen|sie)\\b")
    private val enough = Regex("^ (?:und |aber |also |denn )*(?:reichen?|genuegen?|langt|langen) (?:sie|das|die|es|der|er)\\b")
    private val stores = Regex("\\b(?:vorrat|vorraete[n]?|treibstoff|munition|nachschub|lager)\\b"); private val strength = Regex("\\b(?:schiffe?|truppen?|kraefte|soldaten|staffeln?|leute)\\b"); private val money = Regex("\\b(?:geld|credits|mittel|guthaben|budget)\\b")
    private val why = Regex("^ (?:und |aber |ja )*(?:warum|wieso|weshalb|wie kommst du|wie kommen sie) (?:gerade|ausgerechnet|genau|denn|eigentlich|auf)?\\b.*\\b(?:dies\\w*|den|der|die|das|ihn|er|sie)\\b")
    private val after = Regex("^ (?:und |aber |ja )*(?:danach|dann|was dann|was danach|was kommt (?:dann|danach)|wie geht es (?:dann|danach) weiter|was wird (?:daraus|dann|danach)(?: werden)?) $")
    private val weight = Regex("^ (?:aber |bitte |und )*(?:es|das) (?:ist|waere) (?:mir |uns |wirklich |sehr |echt )*(?:wichtig|dringend|eilig|ernst) $")

    fun find(w: WorldState, chat: Chat, text: String): Reading? {
        val s = Intents.plain(text); val count = s.trim().split(' ').size
        if (count > 7) return null
        val before = chat.messages.lastOrNull { it.author == w.playerId && w.hour - it.hour <= HOURS }?.text ?: return null
        val context = if (w.hour - chat.context.hour <= HOURS) chat.context else ChatContext(); val asks = text.trimEnd().endsWith('?')
        if (after.containsMatchIn(s)) return Reading(Intent.MORE)
        // The person may have been named by the other side: "Ich würde Captain Tal nehmen."
        if (count >= 3 && asks && why.containsMatchIn(s)) (context.person ?: chat.messages.lastOrNull { it.author != w.playerId && w.hour - it.hour <= HOURS }?.text?.let { t -> w.people.firstOrNull { p -> p.id != w.playerId && p.id !in w.hidden && p.name in t }?.id })?.let { return Reading(Intent.WHY, person = it) }
        val named = Intents.read(w, text, null)
        // "Und Ryloth?" asks for Ryloth what was asked for the world before it.
        if (asks && named.system != null && named.intent == Intent.UNKNOWN && count <= 4 && again.containsMatchIn(s)) FactTalk.find(w, chat, before)?.takeIf { it.system != null && it.system != named.system }?.let { return it.copy(system = named.system) }
        if (asks && win.containsMatchIn(s) && (named.system ?: context.system) != null && (named.system != null || there.containsMatchIn(s)) && !Regex("\\b(?:du|sie|ihr) (?:das|es)\\b").containsMatchIn(s)) return named.copy(intent = Intent.ADVICE, system = named.system ?: context.system, mission = null, theme = null, fact = Fact.CHANCE)
        if (asks && enough.containsMatchIn(s)) Intents.plain(before).let { b -> when { stores.containsMatchIn(b) -> "stores"; strength.containsMatchIn(b) -> "ready"; money.containsMatchIn(b) -> "ships"; else -> null } }?.let { return Reading(Intent.TALK, theme = it) }
        // "Es ist wichtig" stresses what was said. The request before counts once more.
        if (!asks && weight.containsMatchIn(s)) AscendancyIntentEngine.simple(w, before)?.let { return it }
        return null
    }

    /** What the own forces are worth against what is known to be there. Nobody promises a victory. */
    fun chance(w: WorldState, id: EntityId, own: List<Fleet>): String {
        val place = w.system(id)
        if (!MilitaryRules.isHostileFaction(w, w.player.factionId, place.controllerId) && WarDesk.hostiles(w, w.player.factionId, id).isEmpty()) return "Bei ${place.name} steht uns im Moment niemand gegenüber."
        val fleets = own.filter { it.voyage == null && w.warships(it.id).isNotEmpty() }.map { it.id }.toSet(); if (fleets.isEmpty()) return "Im Moment mit gar nichts: Kein Verband ist frei."
        val troops = w.groundFormations.filter { f -> f.totalElements > 0 && !f.garrison && w.canCommandGround(w.playerId, f) && (f.embarkedFleetId in fleets || fleets.any { w.fleet(it).systemId == f.systemId }) }.map { it.id }.toSet()
        val o = OperationDesk.outlook(w, w.playerId, OperationKind.CONQUEST, id, fleets, troops)
        val sky = o.space?.let { "Im Orbit von ${place.name} stehen die Chancen bei ${it.minWinPct} bis ${it.maxWinPct} Prozent." } ?: "Im Orbit von ${place.name} ist kein Gegner gemeldet."
        val soil = when { troops.isEmpty() -> " Für eine Landung fehlen uns Truppen."; o.ground == null -> " Eine Garnison ist nicht bekannt."; else -> " Am Boden haben wir ${o.ground} Prozent der bekannten Garnison." }
        return sky + soil + (o.risks.firstOrNull { "Garnison" !in it && "überlegen" !in it }?.let { " $it" } ?: "")
    }
}
