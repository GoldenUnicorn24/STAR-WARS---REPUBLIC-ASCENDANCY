package ascendancy.simulation

import ascendancy.model.*
import kotlin.random.Random

/**
 * A civil office with a field, a region and money of its own. It is given by the council to people without a military command, pays for projects that change real
 * worlds and is judged every four weeks by the same figures everybody can see on the map.
 */
object PortfolioDesk {
    const val GRANT = 1_400L
    private const val WEEK = 7 * 24L

    fun regions(w: WorldState): List<String> = w.systems.filter { own(w, it) }.map { it.region }.distinct().sorted()
    private fun own(w: WorldState, s: StarSystem) = s.controllerId == w.player.factionId && (s.economy?.population?.total ?: 0) > 0
    fun places(w: WorldState, p: Portfolio): List<StarSystem> = w.systems.filter { own(w, it) && it.region == p.region }.sortedWith(compareBy({ it.economy!!.infrastructure + it.economy!!.security }, { it.id.value }))

    /** Why no portfolio is given. Whoever commands ships or troops has another job. */
    fun block(w: WorldState): String? = when {
        w.legacy.portfolio != null -> "Du hast bereits ein Ressort."
        w.responsibilities(w.playerId).any { it.military } -> "Ein Ressort ist ein ziviles Amt. Mit einem militärischen Kommando geht das nicht zusammen."
        (GalacticCalendar.age(w.player, w.hour) ?: w.player.age) < 18 -> "Ein öffentliches Amt gibt es erst mit 18 Jahren."
        w.council.seat < CouncilSeat.ADVISER && w.service.successes < 2 && w.council.influence < 10 -> "Der Ausschuss kennt dich noch nicht. Schließe zwei Aufträge ab oder werde beratend tätig."
        else -> null
    }
    /** True for people for whom this can ever become a way: the page is not shown to a fleet captain. */
    fun open(w: WorldState) = w.legacy.portfolio != null || w.responsibilities(w.playerId).none { it.military }

    fun kinds(p: Portfolio): List<ProjectKind> = when (p.ressort) {
        Ressort.CARE -> listOf(ProjectKind.RELIEF, ProjectKind.CLINIC, ProjectKind.HEARING, ProjectKind.REPAIR)
        Ressort.TRADE -> listOf(ProjectKind.ACCESS, ProjectKind.HARBOUR, ProjectKind.PATROLS, ProjectKind.HEARING)
        Ressort.BUILDING -> listOf(ProjectKind.REPAIR, ProjectKind.HARBOUR, ProjectKind.CLINIC, ProjectKind.HEARING)
        Ressort.ACCORD -> listOf(ProjectKind.ARBITRATION, ProjectKind.HEARING, ProjectKind.PATROLS, ProjectKind.ACCESS)
    }

    /** Projects that can fail are the ones that depend on other people. The figure is shown before. */
    fun chance(w: WorldState, kind: ProjectKind): Int? = when (kind) {
        ProjectKind.ARBITRATION, ProjectKind.ACCESS -> { val p = w.legacy.portfolio; val skill = if (kind == ProjectKind.ACCESS) Skill.ECONOMICS else Skill.DIPLOMACY
            (38 + w.player.skills[skill] / 2 + (p?.standing ?: 40) / 8 + if (p?.ressort?.skill == skill) 8 else 0).coerceIn(20, 95) }
        else -> null
    }

    fun partners(w: WorldState, place: EntityId): List<StarSystem> = w.systems.filter { own(w, it) && it.id != place && it.id !in w.blockades && w.legacy.portfolio?.accords.orEmpty().none { a -> setOf(a.from, a.to) == setOf(place, it.id) } && it.economy!!.stock.alloy > it.economy!!.demand.alloy * 3 }.sortedByDescending { it.economy!!.stock.alloy }.take(6)

    fun block(w: WorldState, kind: ProjectKind, place: EntityId, other: EntityId?): String? { val p = w.legacy.portfolio ?: return "Dafür brauchst du ein Ressort."
        val s = w.systemsById[place] ?: return "Diesen Ort gibt es nicht."
        return when {
            kind !in kinds(p) -> "Das gehört nicht zu deinem Ressort."
            places(w, p).none { it.id == place } -> "Der Ort liegt außerhalb deiner Region."
            place in w.blockades -> "Der Orbit ist gesperrt."
            p.projects.count { it.good == null } >= Portfolio.RUNNING -> "Mehr als ${Portfolio.RUNNING} Vorhaben zugleich kann dein Büro nicht betreuen."
            p.projects.any { it.good == null && it.kind == kind && it.placeId == place } -> "Das läuft dort bereits."
            p.projects.any { it.kind == kind && it.placeId == place && w.hour - it.startHour < 21 * 24 } -> "Dort habt ihr das erst vor Kurzem gemacht. Nach drei Wochen geht es wieder."
            p.budget < kind.cost -> "Dein Ressort hat ${p.budget} von ${kind.cost} Credits."
            kind == ProjectKind.ACCESS && (other == null || partners(w, place).none { it.id == other }) -> "Wähle eine Welt, die etwas abgeben kann."
            kind == ProjectKind.RELIEF && s.economy!!.let { !it.shortage && it.stock.alloy > it.demand.alloy * 6 } -> "Die Lager dort sind gut gefüllt."
            else -> null
        } }

    internal fun take(w: WorldState, ressort: Ressort, region: String): WorldState { val fresh = Portfolio(ressort, region, w.hour, GRANT * 2); val (a, b) = figures(w, fresh)
        return w.legacy { copy(portfolio = fresh.copy(infrastructure = a, security = b)) }.recordEvent(EventKind.APPOINTMENT, w.playerId, CouncilDesk.title(w), "${w.player.name} übernimmt das Ressort „${ressort.label}“ für $region", setOf(w.playerId)) }
    internal fun leave(w: WorldState): WorldState { val p = w.legacy.portfolio!!
        return w.legacy { copy(portfolio = null) }.recordEvent(EventKind.RESIGNATION, w.playerId, CouncilDesk.title(w), "${w.player.name} gibt das Ressort „${p.ressort.label}“ zurück", setOf(w.playerId)) }

    fun figures(w: WorldState, p: Portfolio): Pair<Int, Int> { val l = places(w, p).mapNotNull { it.economy }; return if (l.isEmpty()) 0 to 0 else l.sumOf { it.infrastructure } / l.size to l.sumOf { it.security } / l.size }
    fun shortages(w: WorldState, p: Portfolio) = places(w, p).count { it.economy!!.shortage }

    internal fun start(w: WorldState, kind: ProjectKind, place: EntityId, other: EntityId?): WorldState { val p = w.legacy.portfolio!!
        val project = Project(EntityId("project.run.${w.nextId}"), kind, place, other, w.hour, w.hour + kind.days * 24L, kind.cost)
        return w.copy(nextId = w.nextId + 1).legacy { copy(portfolio = p.copy(budget = p.budget - kind.cost, projects = (p.projects.filter { it.good != null }.takeLast(Portfolio.KEPT) + p.projects.filter { it.good == null } + project))) } }

    internal fun next(w: WorldState): Long? = w.legacy.portfolio?.let { p -> (p.projects.filter { it.good == null }.map { it.readyHour } + p.nextGrant + p.nextReview).minOrNull() }

    internal fun tick(start: WorldState): WorldState {
        var w = start; if (w.legacy.portfolio == null) return w
        // A military command ends the civil office, in all openness.
        if (w.hour % 24 == 0L && w.responsibilities(w.playerId).any { it.military }) return leave(w)
        for (project in w.legacy.portfolio!!.projects.filter { it.good == null && it.readyHour <= w.hour }) w = finish(w, project)
        var p = w.legacy.portfolio!!
        if (p.nextGrant <= w.hour) {
            // Deliveries under contract come with the weekly money. A contract sleeps while one side is cut off.
            for (a in p.accords.filter { it.untilHour > w.hour }) { val from = w.systemsById[a.from]; val to = w.systemsById[a.to]
                if (from == null || to == null || !own(w, from) || !own(w, to) || a.from in w.blockades || a.to in w.blockades) continue
                val alloy = minOf(a.alloy, from.economy!!.stock.alloy); val fuel = minOf(a.fuel, from.economy!!.stock.fuel); w = w.stocked(a.from, -alloy, -fuel).stocked(a.to, alloy, fuel) }
            p = p.copy(budget = (p.budget + GRANT * (60 + p.standing) / 100).coerceAtMost(GRANT * 12), nextGrant = p.nextGrant + WEEK, accords = p.accords.filter { it.untilHour > w.hour }); w = w.legacy { copy(portfolio = p) }
        }
        if (p.nextReview <= w.hour) w = review(w, p)
        return w
    }

    private fun finish(start: WorldState, project: Project): WorldState { val place = start.system(project.placeId); val name = place.name; val dice = Random(start.seed xor project.id.value.hashCode().toLong() * 31)
        if (!own(start, place) || place.id in start.blockades) return close(start, project, false, "$name ist nicht erreichbar. Das Vorhaben ist abgebrochen, die Mittel sind verloren.", -3)
        val good = chance(start, project.kind)?.let { dice.nextInt(100) < it } ?: true; val region = start.legacy.portfolio!!.region
        return when (project.kind) {
            ProjectKind.RELIEF -> close(start.stocked(place.id, 140, 100).better(place.id, security = 2), project, true, "140 Legierung und 100 Treibstoff liegen in den Lagern von $name.", 2)
            ProjectKind.CLINIC -> close(start.better(place.id, 2, 3), project, true, "Die Klinik hat in $name zwei Wochen lang niemanden abgewiesen.", 3)
            ProjectKind.HARBOUR -> close(start.better(place.id, 6, 0), project, true, "Der Hafen von $name fertigt jetzt doppelt so schnell ab.", 3)
            ProjectKind.REPAIR -> close(start.better(place.id, 4, 1), project, true, "In $name läuft das Wasser wieder in jedem Viertel.", 2)
            ProjectKind.PATROLS -> close(start.better(place.id, 0, 5), project, true, "Die Hafenwache von $name fährt feste Runden.", 2)
            ProjectKind.HEARING -> close(start.better(place.id, 0, 1).renowned(1), project, true, "Drei lange Abende in $name. Du kennst jetzt die Sorgen, die in keinem Bericht stehen.", 3)
            ProjectKind.ARBITRATION -> if (good) close(start.better(place.id, 1, 6).heard(1).renowned(1), project, true, "Beide Seiten in $name haben unterschrieben.", 5) else close(start.better(place.id, 0, 1), project, false, "In $name ist man auseinandergegangen, ohne sich zu einigen.", -2)
            ProjectKind.ACCESS -> { val other = start.systemsById[project.otherId]
                if (good && other != null) { val accord = SupplyAccord(EntityId("accord.run.${start.nextId}"), other.id, place.id, 45, 35, start.hour + 84 * 24L)
                    close(start.copy(nextId = start.nextId + 1).let { x -> x.legacy { copy(portfolio = portfolio!!.copy(accords = portfolio!!.accords + accord)) } }.heard(1), project, true, "${other.name} liefert zwölf Wochen lang an $name. Dafür repariert $name dessen Frachter.", 4) }
                else close(start, project, false, "Die Gespräche zwischen ${other?.name ?: region} und $name sind am Preis gescheitert.", -2) }
        }
    }

    private fun close(w: WorldState, project: Project, good: Boolean, text: String, standing: Int): WorldState = w.legacy { copy(portfolio = portfolio!!.let { p -> p.copy(standing = (p.standing + standing).coerceIn(0, 100), projects = p.projects.map { if (it.id == project.id) it.copy(good = good, text = text) else it }) }) }
        .formed(w.playerId, experience = 3).let { if (good && it.player.skills[it.legacy.portfolio!!.ressort.skill] < 70) it.skilled(w.playerId, it.legacy.portfolio!!.ressort.skill, 1) else it }
        .recordEvent(if (good) EventKind.REBUILT else EventKind.CRISIS, project.id, project.kind.label, text, setOf(w.playerId), systemId = project.placeId)

    /** Every four weeks the council compares the region with the last time. */
    private fun review(w: WorldState, p: Portfolio): WorldState { val (infra, sec) = figures(w, p); val lack = shortages(w, p); val done = p.projects.count { it.good == true && it.readyHour > w.hour - Portfolio.REVIEW }
        // Work counts, but only up to a point. What the region looks like decides.
        val score = (infra - p.infrastructure) * 3 + (sec - p.security) * 3 + minOf(done, 3) * 2 - lack * 2; val grade = when { score >= 11 -> 1; score >= 5 -> 2; score >= 0 -> 3; else -> 4 }
        val words = "Ausbau ${p.infrastructure} → $infra %, Sicherheit ${p.security} → $sec %, $done Vorhaben gelungen, $lack ${if (lack == 1) "Welt" else "Welten"} mit Engpass."
        val verdict = when (grade) { 1 -> "Hervorragend. "; 2 -> "Gut. "; 3 -> "Ausreichend. "; else -> "Der Ausschuss erwartet mehr. " } + words
        val shift = when (grade) { 1 -> 12; 2 -> 6; 3 -> 1; else -> -8 }
        return w.legacy { copy(portfolio = p.copy(standing = (p.standing + shift).coerceIn(0, 100), infrastructure = infra, security = sec, nextReview = p.nextReview + Portfolio.REVIEW, reviews = (p.reviews + PortfolioReview(w.hour, grade, verdict, infra, sec, lack)).takeLast(13))) }
            .let { if (grade <= 2) it.renowned(3 - grade).heard(3 - grade).assessed(2) else it }
            .recordEvent(EventKind.COUNCIL, w.playerId, CouncilDesk.title(w), "Bericht zu „${p.ressort.label}“ in ${p.region}: $verdict", setOf(w.playerId)) }
}

/**
 * What happens between other people without the player: friendships, rivalries, courses, a late retirement. Few steps a week, each with a reason that can be read,
 * and never anything about the person at the player's side or about those who lead a command.
 */
object NpcLifeDesk {
    fun of(w: WorldState, person: EntityId) = w.legacy.careers.filter { it.personId == person || it.otherId == person }

    internal fun day(start: WorldState): WorldState { val day = start.hour / 24
        return when { day < 7 -> start; day % 7 == 3L -> bonds(start); day % 14 == 6L -> course(start); day % 28 == 20L -> retire(start); day % 7 == 5L -> contact(start); else -> start } }

    private fun WorldState.noted(turn: CareerTurn, person: EntityId, other: EntityId?, text: String, kind: EventKind) = legacy { copy(careers = (careers + CareerNote(hour, turn, person, other, text)).takeLast(CareerNote.KEPT)) }
        .recordEvent(kind, person, turn.label, text, setOfNotNull(person, other), systemId = peopleById[person]?.locationId)

    /** Two people who work together grow closer or get in each other's way. Their nature decides, not chance. */
    private fun bonds(start: WorldState): WorldState { var w = start; val me = w.playerId
        val pairs = w.relationships.filter { r -> r.from.value < r.to.value && r.from != me && r.to != me && r.from in w.peopleById && r.to in w.peopleById && r.from !in w.captivity && r.to !in w.captivity && RelationshipType.FAMILY !in r.types && RelationshipType.SPOUSE !in r.types }
        if (pairs.isEmpty()) return w
        val slots = (pairs.size + 7) / 8; var told = 0
        for (r in pairs.sortedBy { it.id.value }.filterIndexed { i, _ -> i % slots == ((w.hour / 168) % slots).toInt() }) {
            val a = w.peopleById.getValue(r.from); val b = w.peopleById.getValue(r.to)
            val clash = (a.personality.ambition + b.personality.ambition - 100) / 6 + kotlin.math.abs(a.personality.integrity - b.personality.integrity) / 8; val warm = (a.personality.empathy + b.personality.empathy - 60) / 8 + if (a.locationId == b.locationId) 2 else 0
            w = w.bound(a.id, b.id, trust = if (warm > clash) 2 else -1, sympathy = (warm - clash).coerceIn(-4, 5), rivalry = (clash - warm).coerceIn(-4, 5))
            val now = w.relationships.first { it.id == r.id }; val known = a.important || b.important
            fun types(change: (Set<RelationshipType>) -> Set<RelationshipType>) = w.copy(relationships = w.relationships.map { if (setOf(it.from, it.to) == setOf(a.id, b.id)) it.copy(types = change(it.types)) else it })
            // One story a week at most. The rest shows in the files of the people.
            when {
                told == 0 && known && now.sympathy >= 55 && now.trust >= 40 && RelationshipType.FRIEND !in now.types && RelationshipType.CLOSE_FRIEND !in now.types && RelationshipType.RIVAL !in now.types -> { w = types { it + RelationshipType.FRIEND }.noted(CareerTurn.FRIENDSHIP, a.id, b.id, "${a.name} und ${b.name} sind Freunde geworden", EventKind.RELATIONSHIP); told++ }
                told == 0 && known && now.rivalry >= 45 && RelationshipType.RIVAL !in now.types && RelationshipType.FRIEND !in now.types -> { w = types { it + RelationshipType.RIVAL }.noted(CareerTurn.RIVALRY, a.id, b.id, "${a.name} und ${b.name} gehen sich aus dem Weg. Beide wollen dasselbe Amt", EventKind.RELATIONSHIP); told++ }
                told == 0 && RelationshipType.RIVAL in now.types && now.rivalry <= 20 -> { w = types { it - RelationshipType.RIVAL }.noted(CareerTurn.RECONCILED, a.id, b.id, "${a.name} und ${b.name} haben sich ausgesprochen", EventKind.RELATIONSHIP); told++ }
            }
        }
        return w }

    private val COURSES = listOf(Skill.TACTICS, Skill.ADMINISTRATION, Skill.LEADERSHIP, Skill.DIPLOMACY, Skill.DISCIPLINE, Skill.ECONOMICS)
    private fun course(w: WorldState): WorldState { val led = w.ships.mapNotNull { it.commanderId }.toSet()
        val able = w.people.filter { it.id != w.playerId && it.id !in w.captivity && it.id !in w.unmet && !it.knownCharacter && (it.important || it.id in led) && it.condition.health >= 60 && it.condition.stress < 60 && !w.travelling(it.id) }.sortedBy { it.id.value }; if (able.isEmpty()) return w
        val p = able[Math.floorMod(w.hour / 24 / 14 * 7 + w.seed, able.size.toLong()).toInt()]; val skill = COURSES.filter { p.skills[it] < 80 }.minByOrNull { p.skills[it] } ?: return w
        return w.skilled(p.id, skill, 2).formed(p.id, morale = 3, experience = 2).noted(CareerTurn.COURSE, p.id, null, "${p.name} hat einen Lehrgang bestanden: ${skill.label}", EventKind.TRAINING) }

    /** Long-serving people without a command of their own stop, or go on as teachers where there is a school. */
    private fun retire(w: WorldState): WorldState { val busy = w.ships.mapNotNull { it.commanderId }.toSet() + w.commands.mapNotNull { w.leaderOf(it)?.id } + w.legacy.office.map { it.personId } + w.council.members.map { it.personId } + w.shipyards.map { it.supervisorId } + w.taskForces.flatMap { listOfNotNull(it.commanderId, it.deputyId) } + w.standingOrders.map { it.deputyId } + w.mentorRelationships.flatMap { listOf(it.mentorId, it.studentId) } + w.officialAssignments.map { it.companionId }
        val p = w.people.filter { it.id != w.playerId && it.id != Encounters.companion && it.id !in busy && !it.knownCharacter && it.id !in w.captivity && it.id !in w.unmet && w.appointmentsByPerson[it.id].isNullOrEmpty() && !w.travelling(it.id) && it.aboard == null && (GalacticCalendar.age(it, w.hour) ?: it.age) >= 58 && w.legacy.careers.none { n -> n.personId == it.id && (n.turn == CareerTurn.RETIRED || n.turn == CareerTurn.SWITCHED) } }.minByOrNull { it.id.value } ?: return w
        val school = w.facilities.filter { it.kind == FacilityKind.ACADEMY && w.system(it.systemId).controllerId == p.factionId }.minByOrNull { it.id.value }; val teach = school != null && p.skills[Skill.LEADERSHIP] >= 45
        val duty = if (teach) "Ausbildung · ${school!!.name}" else "Im Ruhestand"
        val text = if (teach) "${p.name} gibt den Dienst ab und bildet jetzt aus: ${school!!.name}" else "${p.name} geht in den Ruhestand"
        return w.copy(people = w.people.map { if (it.id == p.id) it.copy(duty = duty, locationId = if (teach) school!!.systemId else it.origin) else it }).noted(if (teach) CareerTurn.SWITCHED else CareerTurn.RETIRED, p.id, null, text, EventKind.RESIGNATION) }

    /** An agreement with the other side opens a way to talk. The envoy becomes somebody the player knows and stays loyal to their own people. */
    private fun contact(w: WorldState): WorldState { if (w.council.seat < CouncilSeat.ADVISER) return w
        val envoy = w.council.treaties.filter { it.step == TreatyStep.ACTIVE }.mapNotNull { w.peopleById[it.envoyId] }.firstOrNull { e -> e.id !in w.captivity && w.bondWith(e.id) == null } ?: return w
        return w.acquainted(envoy.id, 24).noted(CareerTurn.CONTACT, envoy.id, w.playerId, "Seit dem Abkommen gibt es einen offenen Kanal zu ${envoy.name}", EventKind.RELATIONSHIP) }
}
