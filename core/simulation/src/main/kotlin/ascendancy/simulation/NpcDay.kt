package ascendancy.simulation

import ascendancy.model.*

/**
 * What somebody is doing right now. Nothing of it is stored: it follows from the hour, their post, their ship, their character and what has really happened.
 * The same campaign always gives the same day, and a person nobody looks at costs nothing.
 */
object NpcDay {
    enum class Part(val label: String) { DUTY("Im Dienst"), FREE("Hat frei"), SLEEP("Schläft"), TRAVEL("Unterwegs"), BATTLE("Im Einsatz"), SICK("In Behandlung"), HELD("In Gefangenschaft") }

    /** [doing] continues the sentence "Mira ...". [freeFrom] is the next hour without duty, null when nobody can say. */
    data class Now(val part: Part, val doing: String, val until: Long?, val freeFrom: Long?)

    /** [off] is the day of the week without duty. */
    data class Rhythm(val wake: Int, val from: Int, val to: Int, val sleep: Int, val off: Int)

    private fun hash(p: Person, salt: Int = 0) = Math.floorMod(p.id.value.hashCode() * 31 + salt * 7_919, 1_000_003)

    fun rhythm(p: Person): Rhythm {
        val early = if (p.skills[Skill.DISCIPLINE] >= 60) 0 else if (hash(p, 1) % 3 == 0) 2 else 1
        val from = 7 + early; val length = 9 + (if (p.personality.ambition >= 65) 2 else if (p.personality.ambition <= 35) -1 else 0)
        return Rhythm(from - 1, from, from + length, if (early == 0) 22 else 23, hash(p, 2) % 7)
    }

    /** Three things a person likes. The first follows from the character, the others are simply so. */
    fun interests(p: Person): List<Interest> {
        val first = when (Voices.tone(p)) {
            Tone.WARM -> listOf(Interest.COOKING, Interest.PEOPLE, Interest.MUSIC); Tone.BRISK -> listOf(Interest.SPORT, Interest.GAMES, Interest.CRAFT); Tone.CALM -> listOf(Interest.READING, Interest.STARS, Interest.GARDEN)
        }.let { it[hash(p, 3) % it.size] }
        val rest = Interest.entries.filter { it != first }; val second = rest[hash(p, 4) % rest.size]; val last = (rest - second).let { it[hash(p, 5) % it.size] }
        return listOf(first, second, last)
    }

    /** What a free hour of this day is spent with. */
    internal fun liked(w: WorldState, p: Person) = interests(p)[hash(p, (w.hour / 24).toInt()) % 3]

    private fun fleet(w: WorldState, p: Person) = w.ships.find { it.commanderId == p.id }?.let { w.fleetsById[it.fleetId] } ?: w.fleetsById[p.aboard]

    /** True when nothing they know of today speaks against this hour. */
    fun free(w: WorldState, p: Person, hour: Long): Boolean {
        if (p.id in w.captivity) return false
        val away = listOfNotNull(fleet(w, p)?.voyage?.arrivalHour, w.journeys.find { it.personId == p.id }?.arrivalHour).maxOrNull()
        if (away != null && away > hour || fleet(w, p)?.let(w::inBattle) == true) return false
        if (w.servicePlan.open.any { it.personId == p.id && hour < it.end && hour + 2 > it.hour } || w.rendezvous.any { it.personId == p.id && kotlin.math.abs(it.hour - hour) < 3 }) return false
        val r = rhythm(p); val h = (hour % 24).toInt()
        return h in r.wake until r.sleep && (day(hour) == r.off || h >= r.to || h < r.from)
    }
    private fun day(hour: Long) = Math.floorMod(hour / 24, 7L).toInt()
    /** The next free hour from [from] on, evenings first if the day allows it. */
    fun nextFree(w: WorldState, p: Person, from: Long): Long? {
        var first: Long? = null
        for (hour in from..from + 7 * 24) {
            if (hour - from >= 48 && first != null) return first
            if (!free(w, p, hour)) continue
            if (hour % 24 in 17..20 && hour - from < 48) return hour
            if (first == null) first = hour
        }
        return first
    }

    fun now(w: WorldState, id: EntityId): Now? {
        val p = w.peopleById[id] ?: return null
        val fleet = fleet(w, p); val free = if (id in w.captivity) null else nextFree(w, p, w.hour + 1)
        if (id in w.captivity) return Now(Part.HELD, "sitzt in Gefangenschaft", null, null)
        if (fleet != null && w.inBattle(fleet)) return Now(Part.BATTLE, "ist im Gefecht bei ${w.system(fleet.systemId).name}", null, null)
        if (p.condition.health < 45) return Now(Part.SICK, "liegt auf der Krankenstation", null, free)
        w.journeys.find { it.personId == id }?.let { return Now(Part.TRAVEL, "ist auf dem Weg nach ${w.system(it.legs.last()).name}", it.arrivalHour, free) }
        val r = rhythm(p); val h = (w.hour % 24).toInt(); val today = w.hour - h
        // The campaign begins at midnight, with the change of the watch. Nobody sleeps through that.
        if (w.hour < r.wake) return Now(Part.DUTY, "bereitet den ersten Tag vor", today + r.to, free)
        if (h < r.wake || h >= r.sleep) return Now(Part.SLEEP, "schläft", if (h >= r.sleep) today + 24 + r.wake else today + r.wake, free)
        if (free(w, p, w.hour)) {
            return Now(Part.FREE, liked(w, p).alone, if (day(w.hour) == r.off || h >= r.to) today + r.sleep else today + r.from, w.hour)
        }
        return Now(Part.DUTY, work(w, p, fleet), if (day(w.hour) == r.off || h >= r.to) null else today + r.to, free)
    }

    /** The work itself, from the post and what is going on there. */
    private fun work(w: WorldState, p: Person, fleet: Fleet?): String {
        w.servicePlan.open.firstOrNull { it.personId == p.id && w.hour in it.hour until it.end }?.let { return "ist mit dir verabredet: ${it.kind.label}" }
        w.staffTasks.firstOrNull { it.running && it.leaderId == p.id }?.let { return "führt den Auftrag ${it.kind.label} bei ${w.system(it.targetId).name}" }
        w.ships.find { it.commanderId == p.id }?.let { s -> return when { w.inRepair(s) -> "steht in der Werft neben der ${s.name}"; fleet?.voyage != null -> "führt die ${s.name} nach ${w.system(fleet.voyage!!.legs.last()).name}"; else -> "ist auf der Brücke der ${s.name}" } }
        w.groundFormations.find { it.commanderId == p.id }?.let { f -> return if (w.trainingOrders.any { it.targetFormationId == f.id }) "weist neue Leute im ${f.name} ein" else "ist beim ${f.name}" }
        w.shipyards.find { it.supervisorId == p.id }?.let { y -> return w.activeOrdersAt(y.id).firstOrNull()?.let { "überwacht einen Bau: ${w.hull(it.hullId).name}, ${y.name}" } ?: "geht die Listen der Werft durch, ${y.name}" }
        w.mentorRelationships.firstOrNull { it.studentId == p.id && it.status == MentorStatus.ACTIVE }?.let { m -> return "übt: ${m.plan.firstOrNull { !it.completed }?.focus?.label ?: "Wiederholung"}" }
        w.council.motions.firstOrNull { it.open && it.sponsorId == p.id }?.let { return "wirbt für einen Antrag: ${it.kind.label} ${w.system(it.placeId).name}" }
        if (w.council.members.any { it.personId == p.id }) return "sitzt über Akten des Ausschusses"
        fleet?.let { return if (it.voyage != null) "ist mit dem ${it.name} nach ${w.system(it.voyage!!.legs.last()).name} unterwegs" else "hat Dienst beim ${it.name}" }
        if (w.membershipsByPerson[p.id].orEmpty().any { it.organizationId == JointCommand.jediOrder }) return if (hash(p, (w.hour / 24).toInt()) % 2 == 0) "ist im Übungssaal" else "ist in den Archiven"
        return when (p.skills.scores.maxWithOrNull(compareBy({ it.value }, { it.key.ordinal }))?.key) {
            Skill.LEADERSHIP -> "spricht mit den eigenen Leuten"; Skill.STRATEGY -> "sitzt über Karten"; Skill.TACTICS -> "geht einen Einsatz noch einmal durch"; Skill.DIPLOMACY -> "führt Gespräche"
            Skill.POLITICS -> "berät sich hinter verschlossenen Türen"; Skill.ECONOMICS -> "rechnet Listen nach"; Skill.INTELLIGENCE -> "liest Berichte"; Skill.ADMINISTRATION -> "kämpft mit Formularen"
            Skill.DISCIPLINE -> "ist bei den Übungen"; Skill.COMBAT -> "trainiert"; null -> "ist an der Arbeit"
        }
    }

    // ---- how somebody feels, and why ---------------------------------------------------------------------------------

    enum class Feeling(val label: String) { HURT("Verletzt"), SPENT("Erschöpft"), WORRIED("Besorgt"), PROUD("Stolz"), SHAKEN("Mitgenommen"), HOPEFUL("Zuversichtlich"), CLOSE("Dir nah"), RESTLESS("Unruhig"), EVEN("Ausgeglichen") }
    data class State(val feeling: Feeling, val why: String)

    /** The strongest reason counts. Every one of them can be looked up somewhere else in the campaign. */
    fun state(w: WorldState, id: EntityId): State? {
        val p = w.peopleById[id] ?: return null
        fun recent(kind: EventKind, days: Int) = w.chronicle.recent.lastOrNull { it.kind == kind && id in it.people && w.hour - it.hour <= days * 24 }
        val bad = p.memories.lastOrNull { it.otherId == w.playerId && it.impact < 0 && w.hour - it.hour < 14 * 24 }
        val good = p.memories.lastOrNull { it.otherId == w.playerId && it.impact >= 5 && w.hour - it.hour < 10 * 24 }
        val home = w.systemsById[p.origin]; val aim = w.home.aspirations.lastOrNull { it.personId == id }
        val lost = w.battleReports.lastOrNull { r -> w.hour - r.endHour <= 10 * 24 && r.victorFactionId != null && r.victorFactionId != p.factionId && fleet(w, p)?.id.let { it != null && it in r.attackerFleetIds + r.defenderFleetIds } }
        return when {
            bad != null -> State(Feeling.HURT, "seit dem ${ChatDesk.date(bad.hour)}" + (bad.note?.let { " Es ging um: $it" } ?: " Zwischen euch ist etwas vorgefallen."))
            p.condition.stress >= 70 -> State(Feeling.SPENT, "zu viel Dienst, zu wenig Schlaf.")
            lost != null -> State(Feeling.SHAKEN, "das verlorene Gefecht bei ${w.system(lost.systemId).name} wirkt nach.")
            home != null && home.controllerId != p.factionId && home.ownerId == p.factionId -> State(Feeling.WORRIED, "${home.name}, die eigene Heimat, ist besetzt.")
            home != null && (home.id in w.blockades || home.economy?.shortage == true) -> State(Feeling.WORRIED, "in der Heimat ${home.name} fehlt es an vielem.")
            recent(EventKind.PROMOTION, 14) != null -> State(Feeling.PROUD, "gerade befördert.")
            aim?.endHour?.let { !aim.given && w.hour - it < 14 * 24 } == true -> State(Feeling.PROUD, "hat ${aim.kind.done}.")
            good != null && ChatDesk.friend(w, id) -> State(Feeling.CLOSE, good.note?.let { "$it." } ?: "ihr hattet gute Tage.")
            aim != null && aim.open && aim.stalled >= 2 -> State(Feeling.RESTLESS, "kommt mit dem eigenen Vorhaben nicht weiter: ${aim.kind.label}.")
            aim != null && aim.open && aim.progress >= 60 -> State(Feeling.HOPEFUL, "das eigene Vorhaben kommt voran: ${aim.kind.label}.")
            p.personality.ambition >= 70 && w.appointmentsByPerson[id].orEmpty().none { it.active(w.hour) } -> State(Feeling.RESTLESS, "wartet auf einen eigenen Posten.")
            else -> State(Feeling.EVEN, "nichts Besonderes.")
        }
    }
}
