package ascendancy.simulation

import ascendancy.model.*

/**
 * Voluntary help inside a campaign. A step is done when the world shows it, whichever way the player took. Nothing here is a condition
 * for anything else, and nothing is ordered on behalf of the player.
 */
object GuideDesk {
    enum class Step(val title: String, val text: String) {
        BUILD("Schiff oder Staffel bauen", "Wähle in deiner Werft eine Klasse. Preis, Bauzeit und Rest des Dienstkontos stehen vor der Bestätigung da."),
        TRAIN("Bodentruppen ausbilden", "Die Ausbildungsanlage stellt neue Trupps für dein Regiment auf."),
        COMPLETE("Zeit bis zur Fertigstellung laufen lassen", "Nichts geschieht, solange pausiert ist. „Bis Fertigstellung“ springt zum nächsten fertigen Auftrag."),
        REINFORCE("Verband verstärken", "Neue Schiffe gehen an den Verband vor Ort, Staffeln an freie Hangarplätze. Aus der Reserve teilst du sie selbst zu."),
        ASSIGNMENT("Einsatz annehmen", "Heute stehen mehrere Aufträge zur Wahl. Das Briefing nennt Ziel, Risiko, Dauer und Zuweisung."),
        BATTLE("Zum Gefecht reisen", "Entsende den Verband. Bist du an Bord, führst du das Gefecht selbst. Sonst übernimmt der Stab."),
        REPAIR("Reparieren und versorgen", "Der Gefechtsbericht führt direkt zum Verband. Reparaturen brauchen eine eigene Werft vor Ort."),
        DUTY("Dienst annehmen", "Auf Heute steht, was deine Dienststelle gerade braucht."),
        TIME("Zeit laufen lassen", "Oben rechts stehen Pause und Tempo. Das Spiel hält an, wenn du gebraucht wirst."),
        REPORT("Auftrag abschließen", "Am Ende gibst du den Bericht ab. Dein Ruf ändert sich mit dem Ergebnis."),
        PRACTICE("Fähigkeit trainieren", "Einmal am Tag, unter Person."),
        MEET("Mit jemandem sprechen", "Unter Kontakte stehen die Menschen um dich. Gespräche sind freiwillig."),
    }

    /** [missing] says why a step cannot be done at the moment. */
    data class Entry(val step: Step, val done: Boolean, val missing: String? = null)

    private fun fresh(id: EntityId) = ".run." in id.value
    private fun fleets(w: WorldState) = w.fleets.filter { w.canCommand(w.playerId, it) }
    private fun yards(w: WorldState) = w.shipyards.filter { w.canCommission(w.playerId, it) }
    private fun schools(w: WorldState) = w.facilities.filter { w.canTrainAt(w.playerId, it) }

    fun steps(w: WorldState): List<Step> {
        val yard = yards(w).isNotEmpty()
        if (fleets(w).isEmpty() && !yard) return listOf(Step.DUTY, Step.TIME, Step.REPORT, Step.PRACTICE, Step.MEET)
        return listOfNotNull(Step.BUILD.takeIf { yard }, Step.TRAIN.takeIf { schools(w).isNotEmpty() }, Step.COMPLETE.takeIf { yard }, Step.REINFORCE.takeIf { yard },
            Step.ASSIGNMENT, Step.BATTLE, Step.REPAIR)
    }

    /** What the present state proves. */
    private fun shown(w: WorldState, step: Step): Boolean {
        val own = fleets(w)
        val ids = own.map { it.id }.toSet()
        val ships = own.flatMap { w.shipsByFleet[it.id].orEmpty() }
        val reports = w.battleReports.filter { r -> (r.attackerFleetIds + r.defenderFleetIds).any { it in ids } }
        val built by lazy { w.ships.any { fresh(it.id) && w.fleet(it.fleetId).factionId == w.player.factionId } || w.squadrons.any { fresh(it.id) && it.factionId == w.player.factionId } }
        return when (step) {
            Step.BUILD -> built || w.orders.any { it.repairOf == null && w.yardsById[it.shipyardId]?.let { y -> w.canCommission(w.playerId, y) } == true }
            Step.TRAIN -> w.trainingOrders.any { w.facilitiesById[it.facilityId]?.let { f -> w.canTrainAt(w.playerId, f) } == true } || w.ledger.any { it.reason == LedgerReason.GROUND_TRAINING }
            Step.COMPLETE -> built
            Step.REINFORCE -> own.any { it.tier != FormationTier.RESERVE && w.shipsByFleet[it.id].orEmpty().any { s -> fresh(s.id) } } || ships.map { it.id }.toSet().let { c -> w.squadrons.any { fresh(it.id) && it.carrierShipId in c } }
            Step.ASSIGNMENT, Step.DUTY -> w.service.active != null || w.service.last.isNotBlank()
            Step.BATTLE -> reports.isNotEmpty()
            Step.REPAIR -> reports.isNotEmpty() && (ships.isNotEmpty() && ships.all { it.damage == 0 && it.systems.supply >= 90 } ||
                reports.maxOf { it.endHour }.let { end -> w.ledger.any { it.hour >= end && it.reason in setOf(LedgerReason.REPAIR, LedgerReason.RESUPPLY, LedgerReason.CREW_REPLACEMENT) } })
            Step.TIME -> w.hour >= GalacticCalendar.DAY
            Step.REPORT -> w.service.last.isNotBlank() || w.service.active?.phase?.terminal == true
            Step.PRACTICE -> w.player.lastTrainingHour != null
            Step.MEET -> w.relationshipsByPerson[w.playerId].orEmpty().any { it.lastInteractionHour != null }
        }
    }

    fun entries(w: WorldState): List<Entry> = steps(w).map { step ->
        val done = step.name in w.service.guide.done || shown(w, step)
        Entry(step, done, if (done) null else missing(w, step))
    }

    private fun missing(w: WorldState, step: Step): String? = when (step) {
        Step.BUILD -> yards(w).let { list -> if (list.any { w.ordersListByYard[it.id].orEmpty().size < it.maxQueue }) null else "Alle Werftplätze und Warteplätze sind belegt." }
        Step.COMPLETE -> if (w.orders.none { it.repairOf == null && w.yardsById[it.shipyardId]?.let { y -> w.canCommission(w.playerId, y) } == true }) "Zuerst muss ein Auftrag in der Werft laufen." else null
        Step.REINFORCE -> if (shown(w, Step.COMPLETE)) null else "Noch ist nichts Neues fertig."
        Step.BATTLE -> if (w.service.active?.fleet == null && w.missions.none { it.status == MissionStatus.ACTIVE }) "Dafür braucht ein Verband einen Einsatz mit Feindkontakt." else null
        Step.REPAIR -> if (shown(w, Step.BATTLE)) null else "Erst nach einem Gefecht nötig."
        Step.REPORT -> if (w.service.active == null) "Zuerst einen Dienst annehmen." else null
        else -> null
    }

    fun next(w: WorldState): Entry? = entries(w).firstOrNull { !it.done }

    fun choose(w: WorldState, mode: GuideMode): WorldState = observe(w.copy(service = w.service.copy(guide = w.service.guide.copy(mode = mode))))

    /** Keeps what was really reached, so that a ship lost later does not reopen a step. */
    internal fun observe(w: WorldState): WorldState {
        val guide = w.service.guide
        if (guide.mode == GuideMode.OFF) return w
        val done = guide.done + steps(w).filter { it.name !in guide.done && shown(w, it) }.map { it.name }
        return if (done.size == guide.done.size) w else w.copy(service = w.service.copy(guide = guide.copy(done = done)))
    }
}
