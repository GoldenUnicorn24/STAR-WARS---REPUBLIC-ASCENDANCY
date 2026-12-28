package ascendancy.simulation

import ascendancy.model.*
import kotlin.random.Random

/** The two decisions of a matter: what to do, and what to say afterwards. */
sealed interface AffairOrder : Order {
    data class Choose(override val id: EntityId, override val actor: EntityId, val affair: EntityId, val choice: AffairChoice) : AffairOrder
    data class Review(override val id: EntityId, override val actor: EntityId, val affair: EntityId, val review: AffairReview) : AffairOrder
}

/**
 * Finds what is wrong in the campaign and brings it to the player through somebody it concerns. What follows runs through the systems that exist:
 * tasks of the staff, dates of the service plan, journeys, meetings and the service account. Nothing here pays a reward for asking again.
 */
object AffairDesk {
    private const val UNSAFE = 70
    private const val POOR = 70
    /** How far a world may be from where somebody lives to be their business, in hours of flight. */
    private const val NEAR = 72
    private const val DEAL_CREDITS = 3_200L
    private const val DEAL_ALLOY = 80L
    private const val DAMAGES = 1_500L
    private const val GIFT = 200L
    private const val WORK = 12L
    private const val FIRST_DAY = 4L

    fun waiting(w: WorldState): Affair? = w.affairs.filter { it.step == AffairStep.ASKED || it.step == AffairStep.REVIEW }.minWithOrNull(compareBy({ it.kind.personal }, { it.untilHour }))

    // ---- what the player may do ------------------------------------------------------------------------------------

    /** [reason] says why a choice is closed. Null: it can be taken now. */
    data class Option(val choice: AffairChoice, val reason: String? = null)

    fun options(w: WorldState, a: Affair): List<Option> {
        if (a.step != AffairStep.ASKED) return emptyList()
        fun staff(choice: AffairChoice) = Option(choice, order(w, a, choice).let { o -> if (o == null) "Niemand kann diesen Auftrag gerade führen." else StaffDesk.check(w, o)?.let(ChatDesk::reason) })
        return when (a.kind) {
            AffairKind.GAP -> listOf(staff(AffairChoice.DELEGATE), staff(AffairChoice.LEAD), staff(AffairChoice.PREPARE), Option(AffairChoice.REFUSE))
            AffairKind.GOAL -> listOf(Option(AffairChoice.TOGETHER, if (practice(w, a) == null) "In den nächsten Tagen findet sich kein gemeinsamer Termin." else null),
                Option(AffairChoice.ALONE, if (w.peopleById.getValue(a.personId).condition.stress >= 70) "Dafür ist die Belastung zu hoch." else null), Option(AffairChoice.RECOVER))
            AffairKind.DEAL -> listOf(Option(AffairChoice.BUY, spending(w, DEAL_CREDITS)), Option(AffairChoice.SEIZE, if (!office(w)) "Dazu fehlt dir das Amt." else if (stored(w, a) < 30) "Dort lagert kaum noch etwas." else null),
                staff(AffairChoice.GUARD), Option(AffairChoice.REFUSE))
            AffairKind.AID -> listOf(Option(AffairChoice.TRAVEL, if (w.player.locationId == a.placeId) null else (TravelRules.quote(w, w.playerId, a.placeId) as? Quote.Blocked)?.let { ChatDesk.reason(it.reason) }), Option(AffairChoice.ORGANISE),
                Option(AffairChoice.GIVE, if (purse(w) < GIFT) "Auf deinem Privatkonto liegen nur ${purse(w)} Credits." else null), Option(AffairChoice.REFUSE))
            AffairKind.WORRY -> listOf(meeting(w, a), Option(AffairChoice.WRITE), Option(AffairChoice.LATER))
            AffairKind.DISTANCE -> listOf(meeting(w, a), Option(AffairChoice.HONEST), Option(AffairChoice.LATER))
        }
    }

    fun reviews(w: WorldState, a: Affair): List<Pair<AffairReview, String?>> = if (a.step != AffairStep.REVIEW) emptyList() else when (a.kind) {
        AffairKind.GOAL -> listOf(AffairReview.PRAISE to null, AffairReview.CRITIQUE to null, AffairReview.RECOMMEND to if (a.outcome == StaffOutcome.SUCCESS) null else "Das Ergebnis trägt keine Empfehlung.")
        AffairKind.DEAL -> listOf(AffairReview.COMPENSATE to spending(w, DAMAGES), AffairReview.STAND to null)
        else -> listOf(AffairReview.KEEP to null, AffairReview.LEAVE to null)
    }

    private fun meeting(w: WorldState, a: Affair) = Option(AffairChoice.MEET, if (ChatDesk.agree(w, a.personId, "ein ruhiges Gespräch") != null) null else if (w.rendezvous.any { it.personId == a.personId }) "Ihr habt bereits eine Verabredung." else "Ihr seid gerade nicht am selben Ort.")
    private fun office(w: WorldState) = w.appointmentsByPerson[w.playerId].orEmpty().any { it.active(w.hour) }
    private fun spending(w: WorldState, credits: Long) = when { !office(w) -> "Dazu fehlt dir das Amt."; !w.rules.unlimitedResources && w.account.balance.credits < credits -> "Das Dienstkonto reicht nicht."; else -> null }
    private fun purse(w: WorldState) = w.accounts.firstOrNull { it.id == w.player.accountId }?.balance?.credits ?: 0
    private fun stored(w: WorldState, a: Affair) = w.system(a.placeId).economy?.stock?.alloy ?: 0

    /** The staff order behind a choice. The staff desk checks it like every other one. */
    private fun order(w: WorldState, a: Affair, choice: AffairChoice, id: EntityId = EntityId("cmd.preview")): StaffOrder.Assign? {
        val fleet = a.fleetId?.let { w.fleetsById[it] } ?: return null
        val leader = when (choice) {
            AffairChoice.LEAD -> w.playerId
            // Full holds are possible without a deputy as well.
            AffairChoice.PREPARE -> present(w, fleet)?.id ?: w.playerId
            else -> a.personId.takeIf { p -> StaffDesk.leaders(w, fleet).any { it.id == p } && StaffDesk.duty(w, p).free } ?: present(w, fleet)?.id ?: return null
        }
        return StaffOrder.Assign(id, w.playerId, a.task ?: StaffTaskKind.ESCORT, fleet.id, a.placeId, leader, if (choice == AffairChoice.PREPARE) StaffApproach.SUPPLIED else StaffApproach.SWIFT)
    }

    /** A deputy who may lead this fleet, has nothing else to do and is where it is. */
    private fun present(w: WorldState, fleet: Fleet): Person? = StaffDesk.leaders(w, fleet).firstOrNull { p -> p.id != w.playerId && StaffDesk.duty(w, p.id).free && (p.aboard == fleet.id || fleet.voyage == null && p.locationId == fleet.systemId) && w.servicePlan.open.none { it.personId == p.id } }

    /** Troops on site make the better exercise. Without them it is a lesson about the subject that is behind. */
    private fun practice(w: WorldState, a: Affair): ServiceOrder.Plan? = listOf(ServiceDateKind.INSPECTION, ServiceDateKind.LESSON).firstNotNullOfOrNull { kind ->
        (w.hour + 3..w.hour + 96).firstOrNull { it % 24 in 8..18 && ServiceDesk.check(w, a.personId, kind, it) == null }?.let { ServiceOrder.Plan(EntityId("cmd.preview"), w.playerId, a.personId, kind, it, a.focus.takeIf { kind == ServiceDateKind.LESSON }) }
    }

    // ---- orders ----------------------------------------------------------------------------------------------------

    internal fun handle(w: WorldState, order: AffairOrder): OrderResult {
        fun no(reason: Rejection) = OrderResult.Refused(reason)
        if (order.actor != w.playerId) return no(Rejection.AUTHORITY)
        if (w.playerId in w.captivity) return no(Rejection.CAPTIVE)
        return when (order) {
            is AffairOrder.Choose -> {
                val a = w.affairs.firstOrNull { it.id == order.affair && it.step == AffairStep.ASKED } ?: return no(Rejection.INVALID)
                val option = options(w, a).firstOrNull { it.choice == order.choice } ?: return no(Rejection.INVALID)
                if (option.reason != null) return no(Rejection.QUALIFICATIONS)
                choose(w, a.copy(choice = order.choice).noted(w, "Entscheidung: ${order.choice.label}."), order)
            }
            is AffairOrder.Review -> {
                val a = w.affairs.firstOrNull { it.id == order.affair && it.step == AffairStep.REVIEW } ?: return no(Rejection.INVALID)
                val option = reviews(w, a).firstOrNull { it.first == order.review } ?: return no(Rejection.INVALID)
                if (option.second != null) return no(Rejection.QUALIFICATIONS)
                OrderResult.Applied(review(w, a, order.review))
            }
        }
    }

    private fun choose(w: WorldState, a: Affair, order: AffairOrder.Choose): OrderResult {
        val name = w.system(a.placeId).name
        fun run(next: WorldState, link: EntityId? = null, due: Long? = null) = OrderResult.Applied(next.put(a.copy(step = AffairStep.RUNNING, linkId = link, dueHour = due)))
        val step = EntityId("${order.id.value.take(58)}-do")
        return when (a.choice!!) {
            AffairChoice.LEAD, AffairChoice.DELEGATE, AffairChoice.PREPARE, AffairChoice.GUARD -> {
                val plan = order(w, a, a.choice!!, step) ?: return OrderResult.Refused(Rejection.QUALIFICATIONS)
                when (val result = StaffDesk.handle(w, plan)) { is OrderResult.Applied -> run(result.world, result.world.staffTasks.last().id); else -> result }
            }
            AffairChoice.TOGETHER -> when (val result = ServiceDesk.handle(w, checkNotNull(practice(w, a)).copy(id = step))) { is OrderResult.Applied -> run(result.world, result.world.servicePlan.dates.last().id); else -> result }
            AffairChoice.ALONE -> run(w, due = w.hour + 48)
            AffairChoice.RECOVER -> run(w, due = w.hour + 48)
            AffairChoice.BUY -> run(w.spend(Resources(-DEAL_CREDITS, 0, 0), a.id), due = w.hour + 72)
            AffairChoice.SEIZE -> {
                val taken = minOf(120L, stored(w, a))
                val old = w.system(a.placeId).economy!!
                val next = w.spend(Resources(0, taken, 0), a.id).economy(a.placeId) { it.copy(stock = it.stock - Resources(0, taken, 0), security = (it.security - 8).coerceAtLeast(0), infrastructure = (it.infrastructure - 2).coerceAtLeast(0)) }.assess(2)
                    .copyBond(a.personId, trust = if (w.peopleById.getValue(a.personId).personality.integrity >= 55) -4 else 2)
                OrderResult.Applied(next.put(a.copy(step = AffairStep.RUNNING, dueHour = w.hour + 96).noted(w, "$taken Legierung eingezogen, Sicherheit in $name ${old.security} → ${(old.security - 8).coerceAtLeast(0)} %.")))
            }
            AffairChoice.TRAVEL -> if (w.player.locationId == a.placeId && !w.travelling(w.playerId)) run(w, due = w.hour + WORK) else when (val trip = TravelRules.quote(w, w.playerId, a.placeId)) {
                is Quote.Blocked -> OrderResult.Refused(trip.reason)
                // Whoever has not arrived a day after the planned hour has changed the mind.
                is Quote.Available -> OrderResult.Applied(TravelRules.depart(w, w.playerId, trip.value).let { it.put(a.copy(step = AffairStep.RUNNING, untilHour = w.hour + trip.value.hours + 24)) })
            }
            AffairChoice.ORGANISE -> run(w, due = w.hour + 72)
            AffairChoice.GIVE -> OrderResult.Applied(close(w.copy(accounts = w.accounts.map { if (it.id == w.player.accountId) it.copy(balance = it.balance + Resources(-GIFT, 0, 0)) else it }).better(a.placeId, 1, 0).copyBond(a.personId, trust = 3, sympathy = 2), a,
                StaffOutcome.PARTIAL, "Deine $GIFT Credits überbrücken in $name die nächsten Tage", "Danke. Das hilft über die nächsten Tage."))
            AffairChoice.MEET -> { val (next, date) = ChatDesk.agree(w, a.personId, "ein ruhiges Gespräch") ?: return OrderResult.Refused(Rejection.NOT_PRESENT); run(next, date.id) }
            AffairChoice.WRITE -> OrderResult.Applied(close(w.copyBond(a.personId, trust = 2, sympathy = 1).form(a.personId, stress = -6, morale = 2), a, StaffOutcome.PARTIAL, "Ein paar gute Worte, die Belastung bleibt hoch", "Danke, das hat gutgetan. Den Rest schaffe ich."))
            AffairChoice.HONEST -> OrderResult.Applied(close(w.copyBond(a.personId, trust = 4, sympathy = 2), a, StaffOutcome.SUCCESS, "Ihr wisst wieder, woran ihr miteinander seid", "Gut, dass du es sagst. Dann muss ich mir nichts mehr zusammenreimen."))
            AffairChoice.LATER -> OrderResult.Applied(close(if (a.kind == AffairKind.WORRY) w.copyBond(a.personId, trust = -2, sympathy = -1).form(a.personId, stress = 4) else w.copyBond(a.personId, trust = -4, sympathy = -3), a, StaffOutcome.ABORTED, "Du hattest keine Zeit", "Verstehe. Dann ein andermal."))
            AffairChoice.REFUSE -> OrderResult.Applied(close(declined(w, a, 2), a, StaffOutcome.ABORTED, refused(w, a, "abgelehnt"), if (a.kind == AffairKind.AID) "Schade. Dann suchen wir jemand anderen." else "Verstanden. Ich vermerke es so."))
        }
    }

    /** Nobody took care of it: the place gets a little worse and the person who asked remembers it. */
    private fun declined(w: WorldState, a: Affair, loss: Int): WorldState = when (a.kind) {
        AffairKind.GAP, AffairKind.DEAL -> w.better(a.placeId, 0, -loss).copyBond(a.personId, trust = -1).assess(-1)
        AffairKind.AID -> w.better(a.placeId, -1, 0).copyBond(a.personId, trust = -2, sympathy = -1)
        AffairKind.WORRY -> w.copyBond(a.personId, trust = -3, sympathy = -2).form(a.personId, stress = 4)
        AffairKind.DISTANCE -> w.copyBond(a.personId, trust = -4, sympathy = -3)
        AffairKind.GOAL -> w.form(a.personId, morale = -3)
    }
    private fun refused(w: WorldState, a: Affair, how: String) = w.system(a.placeId).let { s -> s.economy?.security?.let { "Das Anliegen wurde $how. Sicherheit in ${s.name}: ${(it - if (a.kind == AffairKind.GAP || a.kind == AffairKind.DEAL) 2 else 0).coerceAtLeast(0)} %" } ?: "Das Anliegen wurde $how" }

    private fun review(w: WorldState, a: Affair, choice: AffairReview): WorldState {
        val p = a.personId; val b = a.copy(review = choice)
        return when (choice) {
            AffairReview.PRAISE -> close(w.copyBond(p, trust = 3, sympathy = 2).form(p, morale = 4), b, a.outcome!!, a.result, "Danke. Das nehme ich mit.")
            AffairReview.CRITIQUE -> close(w.copyBond(p, trust = 1, respect = 4).form(p, morale = -2, experience = 4), b, a.outcome!!, a.result, "Das war deutlich. Beim nächsten Mal sitzt es.")
            // It raises the assessment that a later procedure looks at. Nobody is promoted by a kind word.
            AffairReview.RECOMMEND -> close(w.copy(memberships = w.memberships.map { if (it.personId == p) it.copy(assessment = (it.assessment + 4).coerceAtMost(100)) else it }).copyBond(p, trust = 4, respect = 2), b, a.outcome!!, a.result, "Eine Empfehlung von {dir|Ihnen} bedeutet mir viel.")
            AffairReview.COMPENSATE -> close(w.spend(Resources(-DAMAGES, 0, 0), a.id).better(a.placeId, 0, 5), b, a.outcome!!, "Material eingezogen und entschädigt, die Lage in ${w.system(a.placeId).name} beruhigt sich", "Die Zahlung ist angekommen. Die Beschwerden lassen nach.")
            AffairReview.STAND -> close(w.better(a.placeId, 0, -3), b, a.outcome!!, "Material eingezogen, in ${w.system(a.placeId).name} wächst der Unmut", "Wie {du meinst|Sie wünschen}. Vergessen wird man es dort nicht.")
            AffairReview.KEEP -> close(w.copyBond(p, trust = 3, sympathy = 4), b, a.outcome!!, a.result, "Das würde mich freuen. Bis bald.")
            AffairReview.LEAVE -> close(w.renown(1), b, a.outcome!!, a.result, "Gut. Und noch einmal: danke.")
        }
    }

    // ---- time passes -----------------------------------------------------------------------------------------------

    internal fun next(w: WorldState): Long? = (w.affairs.filter { it.open }.flatMap { listOfNotNull(it.dueHour, it.untilHour.takeIf { _ -> it.step != AffairStep.RUNNING || it.choice == AffairChoice.TRAVEL }) } +
        (w.hour / 24 * 24 + ChatDesk.hour(w)).let { if (it > w.hour) it else it + 24 }).filter { it > w.hour }.minOrNull()

    /** True in the second value when something new asks for the player. */
    internal fun tick(start: WorldState): Pair<WorldState, Boolean> {
        var w = start; var stop = false
        for (id in start.affairs.filter { it.open }.map { it.id }) {
            val a = w.affairs.first { it.id == id }
            // Who may not write now leaves the result in the file. It stands on Today either way.
            val next = step(w, a).let { if (it === w || ChatDesk.mayWrite(w, a.personId)) it else it.copy(chats = w.chats) }
            if (next !== w) { stop = stop || next.affairs.firstOrNull { it.id == id }?.let { it.step != a.step } == true; w = next }
        }
        return w to stop
    }

    /** Once a day, before anybody else writes: does something give a person a reason to come? */
    internal fun open(w: WorldState): WorldState? {
        if (w.hour % 24 != ChatDesk.hour(w).toLong()) return null
        val (next, affair) = find(w) ?: return null
        return if (ChatDesk.mayWrite(w, affair.personId)) next else next.copy(chats = w.chats)
    }

    private fun step(w: WorldState, a: Affair): WorldState {
        val person = w.peopleById[a.personId]
        // Whoever is gone or captured cannot be answered any more. That is nobody's fault.
        if (person == null || a.personId in w.captivity) return w.put(a.copy(step = AffairStep.CLOSED, choice = a.choice ?: AffairChoice.LATER, outcome = a.outcome ?: StaffOutcome.ABORTED, result = a.result.ifBlank { "Die Person ist nicht mehr erreichbar" }, endHour = w.hour, dueHour = null))
        return when (a.step) {
            AffairStep.ASKED -> if (w.hour < a.untilHour) w else if (w.playerId in w.captivity) w.put(a.copy(untilHour = w.hour + 24))
                else close(declined(w, a, 3), a.copy(choice = if (a.kind.personal) AffairChoice.LATER else AffairChoice.REFUSE), StaffOutcome.ABORTED, "Die Frist ist ohne Antwort verstrichen", if (a.kind.personal) "Schon gut. Ich komme zurecht." else "Da ich nichts gehört habe, schließe ich den Vorgang.")
            AffairStep.REVIEW -> if (w.hour < a.untilHour) w else close(w, a, a.outcome!!, a.result, null)
            AffairStep.RUNNING -> run(w, a, person)
            AffairStep.CLOSED -> w
        }
    }

    private fun run(w: WorldState, a: Affair, p: Person): WorldState {
        val name = w.system(a.placeId).name
        val luck = Random(w.seed xor a.id.value.hashCode() * 15_485_863L).nextInt(-12, 13)
        fun outcome(score: Int) = when { score >= 48 -> StaffOutcome.SUCCESS; score >= 32 -> StaffOutcome.PARTIAL; else -> StaffOutcome.FAILED }
        fun talk(next: WorldState, result: StaffOutcome, text: String, said: String) = tell(next.put(a.copy(step = AffairStep.REVIEW, outcome = result, result = text, dueHour = null, untilHour = w.hour + Affair.REVIEW).noted(w, "$text.")), p.id, said, a.id)
        val due = a.dueHour?.let { w.hour >= it } == true
        return when (a.choice!!) {
            AffairChoice.LEAD, AffairChoice.DELEGATE, AffairChoice.PREPARE, AffairChoice.GUARD -> {
                val task = w.staffTasks.firstOrNull { it.id == a.linkId } ?: return close(w, a, StaffOutcome.ABORTED, "Der Auftrag ist nicht mehr in den Akten", null)
                val report = task.report ?: return w
                // The debriefing belongs to the staff task. Only then the matter is over.
                if (task.open) return w
                val gain = when (report.outcome) { StaffOutcome.SUCCESS -> 3; StaffOutcome.PARTIAL -> 1; StaffOutcome.FAILED -> -2; StaffOutcome.ABORTED -> -1 }
                val paid = if (a.kind == AffairKind.DEAL && report.outcome == StaffOutcome.SUCCESS) w.spend(Resources(0, 40, 0), a.id) else w
                close(paid.assess(gain), a, report.outcome, report.cause + if (paid !== w) ", 40 Legierung kommen wieder durch" else "", if (gain > 0) "Die Meldung aus $name ist angekommen. So war es gedacht." else "Die Meldung aus $name habe ich gelesen. Darüber wird noch zu reden sein.")
            }
            AffairChoice.TOGETHER -> {
                val date = w.servicePlan.dates.firstOrNull { it.id == a.linkId } ?: return close(w, a, StaffOutcome.ABORTED, "Der Termin steht nicht mehr im Plan", null)
                when (date.state) {
                    ServiceDateState.PLANNED, ServiceDateState.DELEGATED -> w
                    ServiceDateState.MISSED, ServiceDateState.CANCELLED -> close(w.form(p.id, morale = -2), a, StaffOutcome.ABORTED, "Die gemeinsame Übung fand nicht statt", "Schade. Dann üben wir ein andermal.")
                    else -> when (date.state) { ServiceDateState.SUCCESS -> StaffOutcome.SUCCESS; ServiceDateState.PARTIAL -> StaffOutcome.PARTIAL; else -> StaffOutcome.FAILED }.let { talk(w, it, date.report.orEmpty().trimEnd('.').take(360), if (it == StaffOutcome.FAILED) "Das war nicht mein Tag. Wie {siehst du|sehen Sie} es?" else "Wie {fandest du|fanden Sie} es? Ich möchte es genau wissen.") }
                }
            }
            AffairChoice.ALONE -> if (!due) w else {
                val focus = a.focus ?: MentoringFocus.DISCIPLINE
                val result = outcome(p.skills[focus.skill] + p.condition.experience.coerceAtMost(40) / 4 + (p.condition.morale - 60) / 5 - p.condition.stress / 4 + luck)
                val (stress, morale, experience) = when (result) { StaffOutcome.SUCCESS -> Triple(4, 4, 7); StaffOutcome.PARTIAL -> Triple(6, 0, 4); else -> Triple(10, -4, 3) }
                talk(w.form(p.id, stress, morale, experience), result, when (result) { StaffOutcome.SUCCESS -> "${p.name} löst die Aufgabe allein (${focus.label})"; StaffOutcome.PARTIAL -> "${p.name} kommt allein nur zum Teil ans Ziel (${focus.label})"; else -> "${p.name} scheitert allein an der Aufgabe (${focus.label})" },
                    when (result) { StaffOutcome.SUCCESS -> "Ich habe es geschafft, ohne nachzufragen. {Hast du|Haben Sie} Zeit, darüber zu sprechen?"; StaffOutcome.PARTIAL -> "Ein Teil ist gelungen, am Rest bin ich hängen geblieben. Was hätte ich anders machen sollen?"; else -> "Es ist schiefgegangen. Ich möchte verstehen, warum." })
            }
            AffairChoice.RECOVER -> if (!due) w else close(w.form(p.id, stress = -20, morale = 3), a, StaffOutcome.PARTIAL, "${p.name} hat zwei Tage geruht, die Aufgabe steht noch aus", "Das war nötig. Jetzt bin ich wieder bei der Sache.")
            AffairChoice.BUY -> if (!due) w else close(w.spend(Resources(0, DEAL_ALLOY, 0), a.id).better(a.placeId, 0, 1).assess(1), a, StaffOutcome.SUCCESS, "$DEAL_ALLOY Legierung aus $name sind eingetroffen", "Die Ladung ist verbucht. Mit einem Vertrag arbeitet man in $name lieber als mit Drohungen.")
            AffairChoice.SEIZE -> if (!due) w else talk(w, StaffOutcome.PARTIAL, "Das Material ist verbucht, aus $name kommen Beschwerden", "In $name redet man über die Beschlagnahme. Eine Entschädigung würde die Lage beruhigen. Wie halten wir es?")
            AffairChoice.TRAVEL -> when {
                due -> talk(w.better(a.placeId, 3, 2).copyBond(p.id, trust = 5, sympathy = 3).renown(1), StaffOutcome.SUCCESS, "Du hast in $name selbst mit angepackt", "{Du bist|Sie sind} wirklich gekommen. Das vergessen sie dort nicht.")
                a.dueHour == null && w.player.locationId == a.placeId && !w.travelling(w.playerId) -> w.put(a.copy(dueHour = w.hour + WORK).noted(w, "Ankunft in $name. Die Arbeit beginnt."))
                a.dueHour == null && w.hour >= a.untilHour -> close(w.copyBond(p.id, trust = -2), a, StaffOutcome.FAILED, "Du bist nie in $name angekommen", "Wir haben auf {dich|Sie} gewartet.")
                a.dueHour != null && w.player.locationId != a.placeId -> close(w.copyBond(p.id, trust = -2), a, StaffOutcome.FAILED, "Du bist aus $name abgereist, bevor etwas getan war", "{Du warst|Sie waren} so schnell wieder weg. Das war keine Hilfe.")
                else -> w
            }
            AffairChoice.ORGANISE -> if (!due) w else {
                val me = w.player; val result = outcome((me.skills[Skill.ADMINISTRATION] + me.skills[Skill.DIPLOMACY]) / 2 + me.condition.reputation / 5 - me.condition.stress / 5 + 6 + luck)
                when (result) {
                    StaffOutcome.SUCCESS -> talk(w.better(a.placeId, 2, 1).copyBond(p.id, trust = 3), result, "Zwei Lieferanten versorgen $name wieder regelmäßig", "Es ist alles da, was gefehlt hat. Wie {hast du|haben Sie} das geschafft?")
                    StaffOutcome.PARTIAL -> talk(w.better(a.placeId, 1, 0).copyBond(p.id, trust = 1), result, "Ein Lieferant hat für $name zugesagt, zwei haben abgelehnt", "Eine Lieferung kam an. Es ist ein Anfang.")
                    else -> close(w.copyBond(p.id, trust = -1), a, result, "Niemand wollte für $name einspringen", "Es ist nichts gekommen. Aber {du hast|Sie haben} es versucht.")
                }
            }
            AffairChoice.MEET -> if (w.rendezvous.any { it.id == a.linkId }) w else {
                val came = w.peopleById.getValue(p.id).memories.any { it.otherId == w.playerId && it.hour >= a.startHour && it.event == EventKind.RELATIONSHIP && it.impact > 0 }
                if (came) close(if (a.kind == AffairKind.WORRY) w.form(p.id, stress = -10, morale = 5) else w.copyBond(p.id, trust = 2, sympathy = 2), a, StaffOutcome.SUCCESS, "Ihr habt euch getroffen und in Ruhe gesprochen", null)
                else close(w, a, StaffOutcome.FAILED, "Das Treffen kam nicht zustande", null)
            }
            else -> w
        }
    }

    // ---- where it comes from ---------------------------------------------------------------------------------------

    /** One look per day. What is most pressing is brought up first, and never two of a kind within its pause. */
    private fun find(w: WorldState): Pair<WorldState, Affair>? {
        if (w.hour < FIRST_DAY * 24 || w.playerId in w.captivity || w.tactical != null || w.ground != null || w.servicePlan.firstDay?.let { it.step != FirstDayStep.CLOSED } == true) return null
        val slow = if (w.holonet.pace == ChatPace.RARE) 2 else 1
        if (w.affairs.any { w.hour - it.startHour < Affair.PAUSE * 24L * slow } || w.affairs.count { it.open } >= Affair.OPEN || w.tales.any { w.hour - it.startHour < Affair.PAUSE * 24L * slow && it.kind.group != TaleGroup.JOURNEY }) return null
        fun rested(kind: AffairKind) = w.affairs.none { it.kind == kind && w.hour - (it.endHour ?: w.hour) < kind.pause * 24L * slow }
        val draft = AffairKind.entries.asSequence().filter { k -> w.affairs.none { it.open && it.kind.personal == k.personal } && w.tales.none { it.open && it.kind.group == (if (k.personal) TaleGroup.PERSONAL else TaleGroup.ARC) } && rested(k) }.firstNotNullOfOrNull { k -> when (k) {
            AffairKind.GAP -> gap(w); AffairKind.GOAL -> goal(w); AffairKind.DEAL -> deal(w); AffairKind.AID -> aid(w); AffairKind.WORRY -> worry(w); AffairKind.DISTANCE -> distance(w) } } ?: return null
        val (made, said) = draft
        val a = made.noted(w, made.reason)
        val kept = w.affairs.filter { it.open } + w.affairs.filter { !it.open }.takeLast(Affair.KEPT - 1)
        val next = w.copy(nextId = w.nextId + 1, affairs = w.affairs.filter { it in kept } + a)
        return tell(next, a.personId, said, a.id) to a
    }

    private fun new(w: WorldState, kind: AffairKind, person: EntityId, place: EntityId, reason: String) = Affair(EntityId("affair.run.${w.nextId}"), kind, person, place, w.hour, w.hour + kind.hours, reason)
    private fun figures(s: StarSystem) = s.economy.let { "${s.name}: Sicherheit ${it?.security ?: 0} %, Infrastruktur ${it?.infrastructure ?: 0} %" + if (it?.shortage == true) ", Engpass gemeldet" else "" }

    /** An officer sees a real gap that one of the own fleets could close. A stalled delivery comes before an unsafe route. */
    private fun gap(w: WorldState): Pair<Affair, String>? {
        if (w.playerFaction.allegiance == Allegiance.SEPARATIST) return null
        if (w.staffTasks.count { it.running } >= StaffTask.RUNNING) return null
        for (fleet in StaffDesk.fleets(w).filter { it.voyage == null && !w.inBattle(it) && w.shipsByFleet[it.id].orEmpty().let { list -> list.sumOf { s -> s.condition } / list.size.coerceAtLeast(1) >= 60 } }.sortedBy { it.id.value }) {
            val officer = present(w, fleet)
            // Without a deputy the captain of the flagship reports it. Then only the player can lead.
            val speaker = officer ?: w.shipsByFleet[fleet.id].orEmpty().mapNotNull { it.commanderId }.firstOrNull { it != w.playerId && it !in w.unmet && it !in w.captivity }?.let { w.peopleById[it] } ?: ChatDesk.supervisors(w).firstOrNull { it.id !in w.captivity } ?: continue
            val leader = officer?.id ?: w.playerId
            fun fits(kind: StaffTaskKind, s: StarSystem) = StaffDesk.check(w, StaffOrder.Assign(EntityId("cmd.preview"), w.playerId, kind, fleet.id, s.id, leader, StaffApproach.SWIFT)) == null &&
                (StaffDesk.outlook(w, kind, fleet.id, s.id, leader, StaffApproach.SWIFT)?.total ?: 999) <= 9 * 24
            fun worst(kind: StaffTaskKind, bad: (LocalEconomy) -> Boolean) = StaffDesk.targets(w, fleet, kind).filter { it.id !in visited(w) && it.economy?.let(bad) == true }.sortedWith(compareBy({ it.economy!!.security + it.economy!!.infrastructure }, { it.id.value })).take(6).firstOrNull { fits(kind, it) }?.let { kind to it }
            val (kind, place) = worst(StaffTaskKind.SUPPLY) { it.shortage } ?: worst(StaffTaskKind.PATROL) { it.security < UNSAFE } ?: worst(StaffTaskKind.SUPPLY) { it.infrastructure < POOR } ?: continue
            return new(w, AffairKind.GAP, speaker.id, place.id, figures(place) + ". ${fleet.name} könnte das übernehmen.").copy(fleetId = fleet.id, task = kind) to
                "Lagebesprechung, wenn {du Zeit hast|Sie Zeit haben}: ${figures(place)}. ${fleet.name} ist frei. " + if (officer != null) "{Führst du|Führen Sie} selbst, oder soll ich?" else "Eine Stellvertretung gibt es nicht. {Übernimmst du|Übernehmen Sie} das selbst?"
        }
        return null
    }

    private fun goal(w: WorldState): Pair<Affair, String>? {
        val bond = w.mentorRelationships.firstOrNull { it.mentorId == w.playerId && it.status == MentorStatus.ACTIVE && it.studentId !in w.captivity && it.studentId in w.peopleById && w.staffTaskLed(it.studentId) == null } ?: return null
        // The first way together comes first. This is what follows between two of them.
        if (PathDesk.of(w, bond.studentId)?.let { it.step != PathStep.DONE } == true) return null
        val p = w.peopleById.getValue(bond.studentId)
        val focus = bond.plan.firstOrNull { !it.completed }?.focus ?: MentoringFocus.entries.minBy { p.skills[it.skill] }
        return new(w, AffairKind.GOAL, p.id, p.locationId, "${focus.label}: Stand ${p.skills[focus.skill]}. Belastung ${p.condition.stress} von 100.").copy(focus = focus) to
            "Ich hänge bei ${focus.label}. Ich möchte es an einer echten Aufgabe versuchen. Was {hältst du|halten Sie} für richtig?"
    }

    private fun deal(w: WorldState): Pair<Affair, String>? {
        if (w.playerFaction.allegiance != Allegiance.SEPARATIST || !office(w)) return null
        val side = w.player.factionId
        val contact = (ChatDesk.supervisors(w) + ChatDesk.staff(w) + ChatDesk.contacts(w)).firstOrNull { it.factionId == side && it.id !in w.captivity } ?: return null
        val fleet = StaffDesk.fleets(w).firstOrNull { it.voyage == null && w.staffTaskOf(it.id) == null }
        val place = w.systems.filter { s -> s.controllerId == side && s.id != fleet?.systemId && s.economy?.let { it.shortage || it.security < UNSAFE } == true && s.id !in visited(w) }.minWithOrNull(compareBy({ it.economy!!.security }, { it.id.value })) ?: return null
        return new(w, AffairKind.DEAL, contact.id, place.id, figures(place) + ". Auf dem Dienstkonto liegen ${w.account.balance.alloy} Legierung.").copy(fleetId = fleet?.id, task = StaffTaskKind.ESCORT) to
            "Die Lieferungen aus ${place.name} stocken: ${figures(place).substringAfter(": ")}. Wir können zahlen, nehmen oder schützen. Die Entscheidung liegt bei {dir|Ihnen}."
    }

    /** Somebody the player knows asks for the world they come from. For people without a command of their own. */
    private fun aid(w: WorldState): Pair<Affair, String>? {
        if (w.responsibilities(w.playerId).any { it.military }) return null
        val known = ChatDesk.contacts(w).filter { it.id !in w.captivity && !ChatDesk.viaDirectory(w, it.id) }
        fun near(p: Person): List<StarSystem> = w.systems.filter { s -> s.economy?.let { it.shortage || it.infrastructure < POOR || it.security < UNSAFE } == true && !MilitaryRules.isHostileFaction(w, w.player.factionId, s.controllerId) && s.id !in visited(w) &&
            (s.id == p.origin || s.id == p.locationId || (Rules.shortestPath(w, p.factionId, p.locationId, s.id)?.hours ?: 999) <= NEAR) }
        // The own home and the own neighbourhood come first, then need. Which of several similar cases it is differs from campaign to campaign.
        fun need(place: StarSystem) = place.economy!!.let { e -> e.infrastructure + e.security }
        val cases = known.take(8).flatMap { p -> near(p).map { p to it } }.sortedWith(compareBy({ need(it.second) }, { it.first.id.value }, { it.second.id.value }))
        val worst = cases.firstOrNull()?.let { need(it.second) } ?: return null
        val (p, place) = cases.filter { need(it.second) <= worst + 25 }.let { close -> close.filter { it.second.id == it.first.origin || it.second.id == it.first.locationId }.ifEmpty { close } }.let { it[Math.floorMod(w.seed xor w.hour * 31, it.size.toLong()).toInt()] }
        return new(w, AffairKind.AID, p.id, place.id, figures(place) + ".") to
            run {
                val tie = if (place.id == p.origin) ", dort komme ich her" else if (place.id == p.locationId) ", hier bei mir" else ""; val seen = figures(place).substringAfter(": ")
                when (Voices.tone(p)) {
                    Tone.WARM -> "Ich schreibe wegen ${place.name}$tie. $seen: Dort fehlt es am Nötigsten. {Kannst du|Können Sie} helfen, auf welche Art auch immer?"
                    Tone.BRISK -> "Kurz und ehrlich: ${place.name}$tie, braucht Hilfe. $seen. {Hast du|Haben Sie} Zeit, Geld oder jemanden, der beides hat?"
                    Tone.CALM -> "Mir geht ${place.name} nicht aus dem Kopf$tie. $seen. Ich will nicht drängen. Aber wenn {du etwas tun kannst|Sie etwas tun können}, wäre jetzt die Zeit."
                }
            }
    }
    private fun visited(w: WorldState) = w.affairs.filter { w.hour - it.startHour < 45 * 24 }.map { it.placeId }.toSet()

    private fun close(w: WorldState): List<Person> = w.relationshipsByPerson[w.playerId].orEmpty().map { it.to }.filter { it !in w.unmet && it !in w.captivity && ChatDesk.friend(w, it) }.mapNotNull { w.peopleById[it] }.sortedBy { it.id.value }
    private fun worry(w: WorldState): Pair<Affair, String>? = close(w).filter { it.condition.stress >= 55 || it.condition.morale <= 40 }.maxByOrNull { it.condition.stress - it.condition.morale }?.let { p ->
        new(w, AffairKind.WORRY, p.id, p.locationId, "Belastung ${p.condition.stress} von 100, Moral ${p.condition.morale}.") to "Ich will dich nicht belasten, aber mir wird es gerade zu viel. Hast du einen Moment für mich?" }
    private fun distance(w: WorldState): Pair<Affair, String>? = close(w).mapNotNull { p -> val last = maxOf(w.relationshipsByPerson[w.playerId].orEmpty().firstOrNull { it.to == p.id }?.lastInteractionHour ?: 0, w.chats.firstOrNull { it.id == Chats.direct(p.id) }?.messages?.lastOrNull { it.author == w.playerId }?.hour ?: 0)
        (w.hour - last).takeIf { hours -> hours >= 21 * 24 && w.affairs.none { it.personId == p.id && it.kind == AffairKind.DISTANCE && w.hour - it.startHour < 60 * 24 } }?.let { p to it } }.maxByOrNull { it.second }?.let { (p, hours) ->
        new(w, AffairKind.DISTANCE, p.id, p.locationId, "Seit ${hours / 24} Tagen habt ihr nicht miteinander gesprochen.") to "${hours / 24} Tage ohne ein Wort von dir. Ich frage mich, ob ich etwas falsch gemacht habe." }

    // ---- small tools -----------------------------------------------------------------------------------------------

    private fun Affair.noted(w: WorldState, text: String) = copy(log = (log + StaffNote(w.hour, text)).takeLast(Affair.LOG))
    private fun WorldState.put(a: Affair) = copy(affairs = affairs.map { if (it.id == a.id) a else it })
    private fun WorldState.economy(place: EntityId, change: (LocalEconomy) -> LocalEconomy) = copy(systems = systems.map { s -> if (s.id == place && s.economy != null) s.copy(economy = change(s.economy!!)) else s })
    private fun WorldState.better(place: EntityId, infrastructure: Int, security: Int) = economy(place) { it.copy(infrastructure = (it.infrastructure + infrastructure).coerceIn(0, 100), security = (it.security + security).coerceIn(0, 100)) }
    private fun WorldState.spend(change: Resources, source: EntityId) = if (rules.unlimitedResources) this else booked(change, LedgerReason.DECISION, source)
    private fun WorldState.assess(change: Int): WorldState { val m = membershipsByPerson[playerId].orEmpty().maxByOrNull { ranksById[it.rankId]?.level ?: 0 } ?: return this
        return copy(memberships = memberships.map { if (it.id == m.id) it.copy(assessment = (it.assessment + change).coerceIn(0, 100)) else it }) }
    private fun WorldState.renown(change: Int) = copy(people = people.map { if (it.id == playerId) it.copy(condition = it.condition.copy(reputation = (it.condition.reputation + change).coerceIn(0, 100))) else it })
    private fun WorldState.form(person: EntityId, stress: Int = 0, morale: Int = 0, experience: Int = 0) = copy(people = people.map { p -> if (p.id != person) p else p.copy(condition = p.condition.let {
        it.copy(stress = (it.stress + stress).coerceIn(0, 100), morale = (it.morale + morale).coerceIn(0, 100), experience = (it.experience + experience).coerceIn(0, 10_000)) }) })
    private fun WorldState.copyBond(person: EntityId, trust: Int = 0, sympathy: Int = 0, respect: Int = 0) = copy(relationships = relationships.map { r -> if (setOf(r.from, r.to) != setOf(playerId, person)) r else
        r.copy(trust = (r.trust + trust).coerceIn(0, 100), sympathy = (r.sympathy + sympathy).coerceIn(0, 100), respect = (r.respect + respect).coerceIn(0, 100), lastInteractionHour = hour) })

    /** Sentences carry both forms, "{du|Sie}". Which one is used depends on how well the two know each other. */
    private fun tell(w: WorldState, person: EntityId, text: String, cause: EntityId) = ChatDesk.reported(w, person,
        Regex("\\{([^|{}]*)\\|([^{}]*)\\}").replace(text) { if (ChatDesk.familiar(w, person)) it.groupValues[1] else it.groupValues[2] }, cause)

    /** Ends a matter: what became of it stands in the file, in the chronicle and in the memory of the person who brought it. */
    private fun close(w: WorldState, a: Affair, outcome: StaffOutcome, result: String, said: String?): WorldState {
        val done = a.copy(step = AffairStep.CLOSED, outcome = outcome, result = result, endHour = w.hour, dueHour = null).noted(w, "${outcome.label}: $result.")
        val impact = when (outcome) { StaffOutcome.SUCCESS -> 5; StaffOutcome.PARTIAL -> 3; StaffOutcome.FAILED -> -2; StaffOutcome.ABORTED -> if (a.kind.personal) -3 else -1 }
        val kept = w.put(done).copy(people = w.people.map { if (it.id == a.personId) it.remembering(CharacterMemory(w.hour, w.playerId, if (a.kind.personal) EventKind.RELATIONSHIP else EventKind.READINESS, impact, a.placeId, "${a.kind.label}: $result")) else it })
        val told = kept.recordEvent(if (a.kind.personal) EventKind.RELATIONSHIP else EventKind.READINESS, a.id, a.kind.label, "$result. Entschieden: ${done.choice?.label ?: "nichts"}", setOf(w.playerId, a.personId), systemId = a.placeId)
        return if (said == null || a.personId in w.captivity || a.personId !in w.peopleById) told else tell(told, a.personId, said, a.id)
    }
}
