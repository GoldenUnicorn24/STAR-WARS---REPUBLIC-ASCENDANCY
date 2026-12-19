package ascendancy.model

import ascendancy.model.assignment.DayOneAssignments

/** Game assumptions for the opening scenario, set in 22 VSY. */
object OpeningScenario {
    const val CONTENT_VERSION = 2
    const val SEED = 220194L

    private val republic = EntityId("faction.republic")
    private val cis = EntityId("faction.cis")
    private val neutral = EntityId("faction.neutral")
    private val firstFleet = EntityId("fleet.first")
    private val commander = EntityId("person.commander")
    private val office = EntityId("role.sector-command")
    private val venator = EntityId("hull.venator")
    private val arquitens = EntityId("hull.arquitens")
    private val pelta = EntityId("hull.pelta")

    private fun system(
        id: String, name: String, region: String, owner: EntityId, x: Int, y: Int, text: String,
    ) = StarSystem(EntityId("system.$id"), name, region, owner, owner, x, y, text)

    private val originalSystems = listOf(
        system("coruscant", "Coruscant", "Kernwelten", republic, 380, 407, "Politisches Zentrum der Republik und Ausgangspunkt der Kernrouten."),
        system("kuat", "Kuat", "Kernwelten", republic, 533, 390, "Die Orbitalwerft versorgt den ersten Einsatzverband mit Schiffen und Material."),
        system("anaxes", "Anaxes", "Kernwelten", republic, 405, 220, "Flottenstützpunkt am nördlichen Zugang zu den Kernwelten."),
        system("corellia", "Corellia", "Kernwelten", republic, 360, 638, "Ziviler Umschlagplatz und Knoten des Corellianischen Handelswegs."),
        system("vulpter", "Vulpter", "Kernwelten", neutral, 615, 567, "Neutraler Transitkorridor. Die Handelsroute steht unter Beobachtung."),
        system("bothawui", "Bothawui", "Mittlerer Rand", neutral, 720, 692, "Neutraler Relaisknoten zwischen Kernrouten und Randgebieten."),
        system("naboo", "Naboo", "Mittlerer Rand", republic, 538, 784, "Republikanische Handelspartnerin südlich der Kernwelten."),
        system("ryloth", "Ryloth", "Äußerer Rand", republic, 800, 816, "Versorgungspunkt im südöstlichen Randgebiet."),
        system("geonosis", "Geonosis", "Äußerer Rand", cis, 861, 636, "Separatistischer Industriestandort mit gesperrtem Zugang."),
        system("muunilinst", "Muunilinst", "Äußerer Rand", cis, 193, 159, "Separatistischer Finanzstandort am nördlichen Rand der Karte."),
    )

    private fun route(from: String, to: String, hours: Int) = Route(
        EntityId("route.$from.$to"), EntityId("system.$from"), EntityId("system.$to"), hours,
    )

    private val routes = listOf(
        route("kuat", "coruscant", 16), route("kuat", "anaxes", 20),
        route("kuat", "vulpter", 28), route("coruscant", "anaxes", 14),
        route("coruscant", "corellia", 22), route("corellia", "naboo", 24),
        route("corellia", "vulpter", 32), route("vulpter", "bothawui", 20),
        route("bothawui", "ryloth", 18), route("bothawui", "geonosis", 16),
        route("naboo", "ryloth", 24), route("anaxes", "muunilinst", 36),
    )

    private fun person(
        id: String, name: String, origin: String, age: Int, pronouns: String, duty: String,
        faction: EntityId = republic,
    ) = Person(EntityId("person.$id"), name, EntityId("system.$origin"), age, pronouns, duty, faction)

    private val roster = listOf(
        person("vey", "Ilyra Vey", "kuat", 42, "sie/ihr", "Kommandantin · Vigilanz"),
        person("sen", "Tavian Sen", "anaxes", 36, "er/ihm", "Kommandant · Lanze"),
        person("mere", "Neris Mere", "corellia", 34, "sie/ihr", "Kommandantin · Meridian"),
        person("tal", "Dara Tal", "kuat", 51, "sie/ihr", "Werftleitung · Kuat"),
        person("rin", "Vel Rin", "coruscant", 39, "er/ihm", "Flottenlogistik"),
        person("oss", "Mira Oss", "naboo", 44, "sie/ihr", "Verbindungsoffizierin"),
        person("keth", "Arun Keth", "anaxes", 57, "er/ihm", "Sektoradmiral"),
        person("sarn", "Sela Sarn", "coruscant", 32, "sie/ihr", "HoloNet-Korrespondentin"),
        person("bex", "Nolan Bex", "vulpter", 47, "er/ihm", "Korridoraufsicht", neutral),
        person("thae", "Levia Thae", "bothawui", 31, "sie/ihr", "Relaisbetrieb", neutral),
        person("orr", "Caro Orr", "muunilinst", 48, "er/ihm", "Handelsdelegierter", cis),
        person("vekk", "Shev Vekk", "geonosis", 46, "er/ihm", "Industrielogistik", cis),
    )

    private val hulls = listOf(venator, arquitens, pelta).map { NavalCatalog.profiles.getValue(it).hull }

    val systems: List<StarSystem> by lazy {
        createLegacy(CommanderDraft("Szenario", originalSystems[0].id, 30, "")).let {
            GalaxyScenario.expand(it, originalSystems).systems
        }
    }

    fun create(draft: CommanderDraft, seed: Long = SEED): WorldState {
        require(draft.rules.valid)
        require(draft.gender.length <= 24 && draft.gender.none(Char::isISOControl))
        val world = createLegacy(draft, seed)
        val prepared = GalaxyScenario.expand(world, originalSystems)
        return SocietyScenario.populate(
            prepared, draft.role, draft.rules, draft.gender.trim(), fresh = true, originOutcome = draft.originOutcome,
        ).let(JointCommand::install)
            .let { if (draft.originOutcome?.story == LifePath.JEDI_GENERAL.key) JointCommand.preparedGeneral(it) else it }
            .let { JointCommand.simpleLife(it, draft.originOutcome?.story) }
            .let { Encounters.prepare(it, draft) }
            .let(PortraitAssignments::initialize).let(NavalCatalog::upgrade)
            .let { Commands.install(it, fresh = true) }.let(Defence::install)
            .let { if (it.people.any { p -> p.portrait == null }) PortraitAssignments.initialize(it) else it }
            .let { LogisticsSetup.open(it, "Gebrauchszustand zu Beginn der Kampagne") }
            .let(CanonicalNpcCatalog::ensureInstalled)
            .let { DayOneAssignments.install(it) }
            // The help is offered once per campaign and never starts by itself.
            .let { it.copy(service = it.service.copy(guide = GuideRecord(GuideMode.OFFERED))) }
    }

    /** Format 1 and 2 shared the same simulation shape. Runtime entities win over scenario defaults. */
    fun migrateLegacy(world: WorldState): WorldState {
        require(world.contentVersion == 1)
        return SocietyScenario.populate(
            GalaxyScenario.expand(world, originalSystems), StartingRole.COMMANDER, RuleProfile(), "", fresh = false,
        )
    }

    internal fun createLegacy(draft: CommanderDraft, seed: Long = SEED): WorldState {
        val name = draft.name.trim()
        require(name.length in 2..40 && name.none(Char::isISOControl))
        val isCloneOrigin = draft.originOutcome?.isClone == true
        require(draft.age in 16..100 || (isCloneOrigin && draft.age in 8..100))
        require(draft.pronouns.length <= 24 && draft.pronouns.none(Char::isISOControl))
        val originOk = if (draft.originOutcome != null) {
            originalSystems.any { it.id == draft.origin } || systems.any { it.id == draft.origin }
        } else {
            (originalSystems.any { it.id == draft.origin && it.ownerId == republic }) ||
                (draft.origin !in originalSystems.map { it.id } && systems.any { it.id == draft.origin && it.ownerId == republic })
        }
        require(originOk)

        val kuat = EntityId("system.kuat")
        val corridor = Corridor(
            EntityId("operation.vulpter"), EntityId("system.vulpter"),
            CorridorStatus.WATCH, 48L + Math.floorMod(seed, 13L),
        )
        return WorldState(
            contentVersion = 1,
            seed = seed,
            hour = 0,
            nextId = 1,
            playerId = commander,
            portrait = draft.portrait,
            factions = listOf(
                Faction(republic, "Galaktische Republik", Allegiance.REPUBLIC),
                Faction(cis, "Separatisten", Allegiance.SEPARATIST),
                Faction(neutral, "Neutrale Systeme", Allegiance.NEUTRAL),
            ),
            roles = listOf(Role(office, "Flottenkommando", setOf(Permission.ISSUE_FLIGHT_ORDERS, Permission.COMMISSION_SHIP))),
            people = roster + Person(commander, name, draft.origin, draft.age, draft.pronouns.trim(), "Flottenkommando", republic),
            appointments = listOf(Appointment(EntityId("office.sector-command"), commander, republic, office)),
            systems = originalSystems,
            routes = routes,
            account = Account(EntityId("account.republic-fleet"), republic, Resources(14_000, 260, 180)),
            ledger = emptyList(),
            hulls = hulls,
            fleets = listOf(Fleet(firstFleet, "1. Einsatzverband", republic, kuat)),
            ships = listOf(
                Ship(EntityId("ship.vigilance"), "RS Vigilanz", venator, firstFleet, EntityId("person.vey"), 98, 0),
                Ship(EntityId("ship.lance"), "RS Lanze", arquitens, firstFleet, EntityId("person.sen"), 100, 0),
                Ship(EntityId("ship.meridian"), "RS Meridian", pelta, firstFleet, EntityId("person.mere"), 94, 0),
            ),
            shipyards = listOf(Shipyard(EntityId("facility.kuat"), "Orbitalwerft Kuat", kuat, republic, EntityId("person.tal"))),
            orders = emptyList(),
            dispatches = listOf(Dispatch(EntityId("dispatch.opening"), 0, DispatchKind.BRIEFING, firstFleet, kuat)),
            corridor = corridor,
        )
    }
}
