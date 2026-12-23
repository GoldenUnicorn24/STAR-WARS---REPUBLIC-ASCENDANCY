package ascendancy.model

/**
 * How the story of the player's own companion begins. A role sets faction, career, rank, post and first meeting together,
 * so that the campaign begins exactly as the card has promised. Nothing of it is stored: the role is read from the draft itself.
 */
enum class CompanionRole(val label: String, val text: String) {
    PADAWAN("Padawan in deiner Ausbildung", "Der Jedi-Rat vertraut dir die Ausbildung an. Vom ersten Tag an."),
    COMMANDER("Commander in deinem Stab", "Offiziell unterstellt, als Stellvertretung in deinem Verband. Vom ersten Tag an."),
    COLLEAGUE("Gemeinsamer Dienst", "Ihr dient in derselben Einheit. Niemand ist dem anderen unterstellt."),
    FRIEND("Persönliche Bekanntschaft", "Ihr seid befreundet und führt eigene Leben. Alles Weitere ist offen."),
    INDEPENDENT("Spätere Begegnung", "Die Person lebt unabhängig in der Galaxis. Vielleicht kreuzen sich eure Wege."),
    ENEMY("Auf der Gegenseite", "Führt ein Schiff der Separatisten. Kontakt gibt es nur nach einem Gefecht, das beide überstehen."),
    CAPTIVE("In deinem Gewahrsam", "Offizier der Separatisten, nach einem Gefecht aufgenommen. Du trägst die Verantwortung und entscheidest, wie es weitergeht."),
    NONE("Ohne Begleitfigur", "Du beginnst allein. Bekanntschaften entstehen im Dienst und auf Reisen.");

    /** Roles that come with an official assignment on the first day. */
    val official get() = this == PADAWAN || this == COMMANDER || this == COLLEAGUE
}

object CompanionRoles {
    sealed interface Fit {
        /** Works from the first hour. */
        data object Yes : Fit
        /** Can only be noted as a wish. The player has to choose that knowingly. */
        data class Later(val reason: String) : Fit
        data class No(val reason: String, val instead: CompanionRole) : Fit
    }

    private fun republic(draft: OriginDraft) = draft.startFile().factionId.value == "faction.republic"

    /** Whether the player may train a Padawan: knight or master in the Order, whatever other office comes with it. */
    fun mentor(draft: OriginDraft): Boolean = draft.startFile().let { it.organizationId.value == "org.jedi" && it.rankId.value in setOf("rank.jedi.knight", "rank.jedi.master") }

    fun fit(draft: OriginDraft, role: CompanionRole): Fit = when (role) {
        CompanionRole.NONE, CompanionRole.INDEPENDENT, CompanionRole.FRIEND -> Fit.Yes
        CompanionRole.PADAWAN -> if (mentor(draft)) Fit.Yes else Fit.No(
            "Ausbilden dürfen im Orden nur Ritter und Meister. Als Jedi-General kannst du sofort beginnen.",
            if (service(draft) != null) CompanionRole.COLLEAGUE else CompanionRole.FRIEND)
        CompanionRole.COMMANDER -> when (val answer = Encounters.posting(shaped(draft, role), ServicePosting.DEPUTY)) {
            Encounters.Availability.Yes -> Fit.Yes
            is Encounters.Availability.Later -> Fit.Later("Du führst zu Beginn keinen Verband. Vorgemerkt wird ein Wunsch, eine Zuteilung am ersten Tag gibt es nicht. Sobald du ein Kommando hast, kannst du sie anordnen.")
            is Encounters.Availability.No -> Fit.No("Deine Startfigur hat kein Kommando der Republik, dem jemand unterstellt werden könnte.",
                if (service(draft) != null) CompanionRole.COLLEAGUE else CompanionRole.FRIEND)
        }
        CompanionRole.COLLEAGUE -> if (service(draft) != null) Fit.Yes else Fit.No("An deiner Dienststelle ist kein passender Posten vorgesehen.", CompanionRole.FRIEND)
        CompanionRole.ENEMY -> if (republic(draft)) Fit.Yes else Fit.No("Diese Begegnung gibt es für Figuren der Republik.", CompanionRole.INDEPENDENT)
        CompanionRole.CAPTIVE -> if (republic(draft) && Encounters.keeps(draft)) Fit.Yes else Fit.No("Für Gefangene ist nur zuständig, wer in der Republik ein Kommando führt.", if (republic(draft)) CompanionRole.ENEMY else CompanionRole.INDEPENDENT)
    }

    /** The career that serves in the same unit as the player. The own organization comes first. */
    private fun service(draft: OriginDraft): CompanionCareer? {
        val file = draft.startFile()
        return CompanionCareer.entries.filter { it.faction == file.factionId.value }.sortedByDescending { it.organization == file.organizationId.value }
            .firstOrNull { Encounters.posting(draft.copy(circle = CircleMode.PARTNER, companion = draft.companion.copy(career = it, rank = null)), ServicePosting.SAME_UNIT) is Encounters.Availability.Yes }
    }

    private fun home(draft: OriginDraft): CompanionCareer = when (draft.startFile().factionId.value) {
        "faction.cis" -> CompanionCareer.SEPARATIST
        "faction.neutral" -> CompanionCareer.TRANSIT
        else -> CompanionCareer.CIVIL
    }

    private fun usualAge(role: CompanionRole) = when (role) { CompanionRole.PADAWAN -> 19; CompanionRole.COMMANDER -> 29; else -> 26 }

    /** Name, age, looks, character and notes belong to the player and stay. The rest follows the role. */
    private fun shaped(draft: OriginDraft, role: CompanionRole): OriginDraft {
        val old = draft.companion
        val path = StartAge.path(draft)
        val file = when (role) {
            CompanionRole.PADAWAN -> old.copy(career = CompanionCareer.JEDI, rank = "rank.jedi.padawan", posting = ServicePosting.SUBORDINATE, meeting = MeetingKind.BRIEFING)
            // A fleet has a naval officer as deputy, a joint command of the Order a Commander of the Grand Army. Neither outranks the player.
            CompanionRole.COMMANDER -> if (path == LifePath.COMMANDER || path == LifePath.SECTOR || path == LifePath.SUPREME || path == LifePath.WATCH)
                old.copy(career = CompanionCareer.NAVY, rank = "rank.navy.lieutenant", posting = ServicePosting.DEPUTY, meeting = MeetingKind.BRIEFING)
                else old.copy(career = CompanionCareer.GAR, rank = "rank.army.commander", posting = ServicePosting.DEPUTY, meeting = MeetingKind.BRIEFING)
            CompanionRole.COLLEAGUE -> old.copy(career = service(draft) ?: home(draft), rank = null, posting = ServicePosting.SAME_UNIT, meeting = MeetingKind.BRIEFING)
            CompanionRole.FRIEND -> old.copy(career = home(draft), rank = null, posting = ServicePosting.INDEPENDENT, meeting = MeetingKind.FRIENDS)
            CompanionRole.INDEPENDENT -> old.copy(career = home(draft), rank = null, posting = ServicePosting.INDEPENDENT, meeting = MeetingKind.CHANCE)
            CompanionRole.ENEMY -> old.copy(career = CompanionCareer.SEPARATIST, rank = "rank.navy.captain", posting = ServicePosting.INDEPENDENT, meeting = MeetingKind.ENEMY)
            CompanionRole.CAPTIVE -> old.copy(career = CompanionCareer.SEPARATIST, rank = "rank.navy.captain", posting = ServicePosting.INDEPENDENT, meeting = MeetingKind.CAPTIVE)
            CompanionRole.NONE -> old
        }
        return draft.copy(circle = CircleMode.PARTNER, companion = file)
    }

    /** Applies a card. An age nobody has chosen follows the role, a chosen one stays. */
    fun choose(draft: OriginDraft, role: CompanionRole): OriginDraft {
        if (role == CompanionRole.NONE) return draft.copy(circle = if (draft.circle == CircleMode.PARTNER) CircleMode.DYNAMIC else draft.circle)
        val untouched = draft.companion.age == usualAge(of(draft))
        return settle(shaped(draft, role).let { if (untouched) it.copy(companion = it.companion.copy(age = usualAge(role))) else it })
    }

    /**
     * Brings the details together after any change: a rank the career does not know, a post the rank does not allow, a meeting that does not fit.
     * The assignment on day one is no separate switch. It follows from a post that can really be filled.
     */
    fun settle(draft: OriginDraft): OriginDraft {
        if (draft.circle != CircleMode.PARTNER) return draft
        var c = draft.companion
        if (c.rank != null && c.career.grades.none { it.rank == c.rank }) c = c.copy(rank = null)
        fun answer(posting: ServicePosting) = Encounters.posting(draft.copy(companion = c), posting)
        if (answer(c.posting) is Encounters.Availability.No)
            c = c.copy(posting = if (c.posting !in setOf(ServicePosting.INDEPENDENT, ServicePosting.OWN_FORCE) && answer(ServicePosting.SUBORDINATE) !is Encounters.Availability.No) ServicePosting.SUBORDINATE else ServicePosting.INDEPENDENT)
        val direct = answer(c.posting) is Encounters.Availability.Yes && c.posting !in setOf(ServicePosting.INDEPENDENT, ServicePosting.OWN_FORCE)
        val meeting = when {
            c.meeting == MeetingKind.BRIEFING && !direct -> if (answer(c.posting) is Encounters.Availability.Later) MeetingKind.PROFESSIONAL else MeetingKind.CHANCE
            c.meeting in setOf(MeetingKind.ENEMY, MeetingKind.CAPTIVE) && c.career != CompanionCareer.SEPARATIST -> if (direct) MeetingKind.BRIEFING else MeetingKind.CHANCE
            else -> c.meeting
        }
        return draft.copy(companion = c.copy(meeting = meeting, directAssignDayOne = direct))
    }

    /** Name and text of a card for this player. In the navy the deputy is a lieutenant commander, and the card says so instead of promising a Commander. */
    fun card(draft: OriginDraft, role: CompanionRole): Pair<String, String> {
        val female = CharacterGrammar.fromGender(draft.companion.gender) == CharacterGender.FEMALE
        return when {
            role == CompanionRole.PADAWAN && female -> "Padawanin in deiner Ausbildung" to role.text
            role == CompanionRole.COMMANDER && StartAge.path(draft) in setOf(LifePath.COMMANDER, LifePath.SECTOR, LifePath.SUPREME, LifePath.WATCH) ->
                "Stellvertretung in deinem Stab" to "${if (female) "Offizierin" else "Offizier"} der Flotte im Rang Kapitänleutnant, dir offiziell unterstellt. Vom ersten Tag an."
            else -> role.label to role.text
        }
    }

    /** The role the draft describes at the moment, also for drafts of older versions. */
    fun of(draft: OriginDraft): CompanionRole {
        if (draft.circle != CircleMode.PARTNER) return CompanionRole.NONE
        val c = draft.companion
        return when {
            c.meeting == MeetingKind.ENEMY -> CompanionRole.ENEMY
            c.meeting == MeetingKind.CAPTIVE -> CompanionRole.CAPTIVE
            // A Padawan stays a Padawan when the own career changes afterwards. The page then says why it is not possible, and never makes a Commander out of them.
            c.career == CompanionCareer.JEDI && c.rank == "rank.jedi.padawan" && c.posting == ServicePosting.SUBORDINATE -> CompanionRole.PADAWAN
            c.career == CompanionCareer.JEDI && c.grade.level <= 2 && c.posting in setOf(ServicePosting.SUBORDINATE, ServicePosting.SAME_UNIT, ServicePosting.DEPUTY) && mentor(draft) -> CompanionRole.PADAWAN
            c.posting in setOf(ServicePosting.DEPUTY, ServicePosting.SUBORDINATE, ServicePosting.SHIP, ServicePosting.FORMATION) -> CompanionRole.COMMANDER
            c.posting == ServicePosting.SAME_UNIT -> CompanionRole.COLLEAGUE
            c.meeting in setOf(MeetingKind.FRIENDS, MeetingKind.CHILDHOOD, MeetingKind.EXISTING, MeetingKind.PROFESSIONAL) -> CompanionRole.FRIEND
            else -> CompanionRole.INDEPENDENT
        }
    }
}
