package ascendancy.model

internal object SocietyScenario {
    private val republic = EntityId("faction.republic")
    private val cis = EntityId("faction.cis")
    private val neutral = EntityId("faction.neutral")
    private fun org(key: String) = EntityId("org.$key")
    private fun system(key: String) = EntityId("system.$key")
    private fun person(key: String) = EntityId("person.$key")

    private val navy = org("navy")
    private val taskForce = org("first")
    private val patrol = org("patrol")
    private val sectorCommand = org("sector-command")
    private val highCommand = org("high-command")
    private val army = org("gar")
    private val republicGovernment = org("republic")
    private val fleetRole = Role(EntityId("role.fleet-command"), "Verbandskommando", setOf(
        Permission.ISSUE_FLIGHT_ORDERS, Permission.COMMISSION_SHIP, Permission.APPOINT,
        Permission.RECOMMEND, Permission.GRANT_MANDATE,
    ))
    private val sectorRole = Role(EntityId("role.sector-command"), "Sektorkommando", Permission.entries.toSet())
    private val adviserRole = Role(EntityId("role.adviser"), "Fachaufsicht", setOf(Permission.RECOMMEND))
    private val staffRole = Role(EntityId("role.staff"), "Stabsdienst", emptySet())
    private val directorRole = Role(EntityId("role.director"), "Leitung", setOf(
        Permission.APPOINT, Permission.RECOMMEND, Permission.ADMIT_MEMBER,
    ))

    private val ranks = listOf(
        Rank(EntityId("rank.navy.ensign"), "Leutnant", ServiceTrack.NAVY, 1),
        Rank(EntityId("rank.navy.lieutenant"), "Kapitänleutnant", ServiceTrack.NAVY, 2, 168, 8, 48),
        Rank(EntityId("rank.navy.captain"), "Flottenkapitän", ServiceTrack.NAVY, 3, 720, 24, 58, 1),
        Rank(EntityId("rank.navy.admiral"), "Admiral", ServiceTrack.NAVY, 4, 4320, 60, 74, 2),
        Rank(EntityId("rank.army.officer"), "Lieutenant", ServiceTrack.ARMY, 1),
        Rank(EntityId("rank.civil.officer"), "Referent", ServiceTrack.CIVIL, 1),
        Rank(EntityId("rank.corporate.specialist"), "Fachkraft", ServiceTrack.CORPORATE, 1),
        Rank(EntityId("rank.army.captain"), "Captain", ServiceTrack.ARMY, 2, 240, 12, 52),
        Rank(EntityId("rank.army.commander"), "Commander", ServiceTrack.ARMY, 3, 960, 32, 64, 1),
        Rank(EntityId("rank.jedi.youngling"), "Jüngling", ServiceTrack.JEDI, 1),
        Rank(EntityId("rank.jedi.padawan"), "Padawan", ServiceTrack.JEDI, 2, 120, 10, 46),
        Rank(EntityId("rank.jedi.knight"), "Jedi-Ritter", ServiceTrack.JEDI, 3, 720, 28, 60, 1),
        Rank(EntityId("rank.jedi.master"), "Jedi-Meister", ServiceTrack.JEDI, 4, 4320, 64, 76, 2),
        Rank(EntityId("rank.civil.envoy"), "Gesandter", ServiceTrack.CIVIL, 2, 240, 12, 54),
        Rank(EntityId("rank.corporate.lead"), "Bereichsleitung", ServiceTrack.CORPORATE, 2, 360, 16, 56),
    )

    private data class Posting(
        val key: String, val name: String, val organization: EntityId, val role: Role,
        val kind: PositionKind, val officer: String?, val rank: Rank? = null, val leadsChildren: Boolean = false,
    ) {
        fun position() = Position(
            EntityId("position.$key"), organization, role.id, name, kind, rank?.id, leadsChildren,
            exclusive = kind == PositionKind.LEAD,
        )
    }

    private val postings = listOf(
        Posting("supreme", "Oberbefehl", highCommand, sectorRole, PositionKind.LEAD, "supreme", ranks[3], true),
        Posting("sector", "Sektorkommando", sectorCommand, sectorRole, PositionKind.LEAD, "keth", ranks[3], true),
        Posting("first", "Kommando · 1. Einsatzverband", taskForce, fleetRole, PositionKind.LEAD, "reserve", ranks[2]),
        Posting("patrol", "Kommando · Kernpatrouille", patrol, fleetRole, PositionKind.LEAD, "patrol", ranks[2]),
        Posting("watch", "Wachoffizier · 1. Einsatzverband", taskForce, staffRole, PositionKind.STAFF, null, ranks[0]),
        Posting("deputy", "Stellvertretung · 1. Einsatzverband", taskForce, staffRole, PositionKind.DEPUTY, null, ranks[1]),
        Posting("operations", "Einsatzplanung · 1. Einsatzverband", taskForce, staffRole, PositionKind.STAFF, null, ranks[1]),
        Posting("training", "Ausbildungsleitung · Flottenstützpunkt Anaxes", sectorCommand, staffRole, PositionKind.STAFF, null, ranks[1]),
        Posting("navy", "Stabsleitung · Republic Navy", navy, directorRole, PositionKind.LEAD, "rin", ranks[2]),
        Posting("kuat", "Werftleitung · Kuat", org("kdy"), directorRole, PositionKind.LEAD, "tal", ranks[6]),
        Posting("senate", "Senatorin für Chandrila", republicGovernment, staffRole, PositionKind.STAFF, "mon-mothma", ranks[5]),
        Posting("cis-fleet", "Flottenkommando · Separatisten", org("cis-fleet"), fleetRole, PositionKind.LEAD, "cis-admiral", ranks[3], true),
        Posting("gar-command", "Kommando · Grand Army of the Republic", army, fleetRole, PositionKind.LEAD, "gar-general", ranks[4], true),
        Posting("militia-lead", "Kommandeur · Planetares Milizkommando", org("militia"), directorRole, PositionKind.LEAD, "militia-lead", ranks[7]),
        Posting("militia-officer", "Milizoffizier · Planetare Verteidigung", org("militia"), staffRole, PositionKind.STAFF, null, ranks[4]),
        Posting("gar-officer", "Zugführer · 1. Republikanische Einsatzlegion", army, staffRole, PositionKind.STAFF, null, ranks[4]),
        Posting("jedi-master", "Ausbildungsleitung · Jedi-Orden", org("jedi"), directorRole, PositionKind.LEAD, "jedi-mentor", ranks[12]),
        Posting("jedi-padawan", "Padawan · Jedi-Orden", org("jedi"), staffRole, PositionKind.STAFF, null, ranks[10]),
        Posting("jedi-knight", "Jedi-Ritter · Ordensdienst", org("jedi"), adviserRole, PositionKind.DEPUTY, null, ranks[11]),
        Posting("cis-officer", "Stabsoffizier · Separatistische Sektorflotte", org("cis-fleet"), staffRole, PositionKind.STAFF, null, ranks[0]),
        Posting("trade-officer", "Korridorreferent · Korridoraufsicht Vulpter", org("trade"), staffRole, PositionKind.STAFF, null, ranks[5]),
        Posting("gar-captain", "Kompanieführung", army, adviserRole, PositionKind.DEPUTY, null, ranks[7]),
        Posting("militia-captain", "Einsatzleitung Heimatschutz", org("militia"), adviserRole, PositionKind.DEPUTY, null, ranks[7]),
        Posting("cis-watch", "Wachleitung der Vorhut", org("cis-fleet"), adviserRole, PositionKind.DEPUTY, null, ranks[1]),
        Posting("trade-lead", "Korridorleitung", org("trade"), directorRole, PositionKind.LEAD, "bex", ranks[13]),
        Posting("trade-envoy", "Transitgesandtschaft", org("trade"), adviserRole, PositionKind.DEPUTY, null, ranks[13]),
        Posting("kdy-lead", "Abnahmeleitung", org("kdy"), adviserRole, PositionKind.DEPUTY, null, ranks[14]),
        Posting("kdy-specialist", "Werftkoordinator · Kuat Drive Yards", org("kdy"), staffRole, PositionKind.STAFF, null, ranks[6]),
    )
    private val startKeys = mapOf(
        StartingRole.OFFICER to "watch", StartingRole.COMMANDER to "first",
        StartingRole.ADMIRAL to "sector", StartingRole.SUPREME to "supreme",
    )

    private fun organizations() = listOf(
        Organization(republicGovernment, "Galaktische Republik", "Zivile Regierung der Republik.", republic, systemId = system("coruscant")),
        Organization(highCommand, "Republikanisches Oberkommando", "Koordiniert die Teilstreitkräfte.", republic, republicGovernment, system("coruscant")),
        Organization(navy, "Republic Navy", "Republikanische Raumstreitkräfte.", republic, highCommand, system("anaxes")),
        Organization(sectorCommand, "Sektorkommando Kernkorridor", "Verwaltet die Einsatzverbände im Kernkorridor.", republic, navy, system("anaxes")),
        Organization(taskForce, "1. Einsatzverband", "Einsatz- und Sicherungsauftrag im Kuat-Korridor.", republic, sectorCommand, system("kuat")),
        Organization(patrol, "Kernpatrouille", "Eigenständiger Patrouillenverband im corellianischen Raum.", republic, sectorCommand, system("corellia")),
        Organization(army, "Grand Army of the Republic", "Republikanische Landstreitkräfte.", republic, highCommand, system("kamino")),
        Organization(org("militia"), "Planetares Milizkommando", "Freiwillige planetare Verteidigungseinheiten innerhalb der Republik.", republic, highCommand, system("corellia"), artwork = AssetId("org.gar")),
        Organization(org("jedi"), "Jedi-Orden", "Eigenständiger Orden mit Sitz auf Coruscant.", republic, systemId = system("coruscant")),
        Organization(org("intelligence"), "Republikanischer Nachrichtendienst", "Zivile Informationsauswertung.", republic, republicGovernment, system("coruscant")),
        Organization(org("kamino-training"), "Ausbildungskommando Kamino", "Ausbildung und Einsatzvorbereitung in Tipoca City.", republic, army, system("kamino")),
        Organization(org("kdy"), "Kuat Drive Yards", "Industrieunternehmen am Orbitalring von Kuat.", republic, systemId = system("kuat")),
        Organization(org("confederacy"), "Konföderation unabhängiger Systeme", "Separatistische Koalition.", cis, systemId = system("geonosis")),
        Organization(org("cis-fleet"), "Separatistische Sektorflotte", "Operative Marineverbände und Werften der KUS.", cis, org("confederacy"), system("geonosis"), artwork = AssetId("org.confederacy")),
        Organization(org("techno-union"), "Techno-Union", "Industrieverbund mit separatistischer Zugehörigkeit.", cis, org("confederacy"), system("geonosis")),
        Organization(org("trade"), "Korridoraufsicht Vulpter", "Koordiniert den örtlichen zivilen Transit.", neutral, systemId = system("vulpter")),
    ).map { organization ->
        organization.copy(accountId = EntityId("account.${organization.id.value}"))
    }

    fun populate(
        world: WorldState,
        role: StartingRole,
        rules: RuleProfile,
        gender: String,
        fresh: Boolean,
        originOutcome: OriginOutcome? = null,
    ): WorldState {
        val organizations = organizations()
        val primary = if (originOutcome != null) {
            postings.firstOrNull { it.position().id == originOutcome.positionId }
                ?: Posting(originOutcome.positionId.value.removePrefix("position."), originOutcome.dutyLabel, originOutcome.organizationId,
                    staffRole, PositionKind.STAFF, null, (ranks + JointCommand.ranks).first { it.id == originOutcome.rankId })
        } else {
            postings.first { it.key == startKeys.getValue(role) }
        }
        val fallbackRank = mapOf(
            taskForce to ranks[0], sectorCommand to ranks[0], patrol to ranks[0], navy to ranks[0],
            org("cis-fleet") to ranks[0],
            army to ranks[4], org("kamino-training") to ranks[4], org("militia") to ranks[4],
            org("jedi") to ranks[10], org("kdy") to ranks[6], org("techno-union") to ranks[6],
        )
        val additional = listOf(
            Person(person("supreme"), "Selan Voss", system("coruscant"), 55, "they/them", "Oberbefehl", republic),
            Person(person("patrol"), "Jessa Neral", system("corellia"), 41, "sie/ihr", "Patrouillenkommando", republic),
            Person(person("reserve"), "Oren Dar", system("kuat"), 43, "er/ihm", "Flottenstab", republic),
            Person(person("mon-mothma"), "Mon Mothma", system("chandrila"), 26, "sie/ihr", "Senatorin für Chandrila", republic,
                locationId = system("coruscant"), knownCharacter = true),
            Person(person("cis-admiral"), "Tarek Dron", system("geonosis"), 49, "er/ihm", "Flottenadmiral · Separatisten", cis),
            Person(person("gar-general"), "Kalen Vance", system("kamino"), 38, "er/ihm", "Kommandant · Grand Army", republic),
            Person(person("jedi-mentor"), "Talia Orin", system("dantooine"), 44, "sie/ihr", "Jedi-Meisterin · Ausbildungsrat", republic,
                locationId = system("coruscant"), gender = "weiblich"),
            Person(person("militia-lead"), "Doran Krell", system("corellia"), 46, "er/ihm", "Kommandeur · Planetares Milizkommando", republic,
                gender = "männlich"),
        )
        val generated = generatedPersonnel(world.seed, organizations, if (fresh) 144 else 120)
        val rawSeeds = world.people + additional.filterNot { it.id in world.peopleById } + generated.map { it.first }
        val seeds = if (originOutcome != null) {
            rawSeeds.map { p ->
                if (p.id == world.playerId) p.copy(factionId = originOutcome.factionId, origin = originOutcome.homeworldId, age = originOutcome.chronologicalAge)
                else p
            }
        } else rawSeeds
        val assignments = (postings + primary).distinct().mapNotNull { posting ->
            val occupant = if (posting == primary) world.playerId else posting.officer?.let(::person)
            occupant?.let { posting to it }
        }
        val appointments = assignments.map { (posting, occupant) ->
            Appointment(
                if (occupant == world.playerId) EntityId("office.sector-command") else EntityId("office.${posting.key}"),
                occupant, seeds.first { it.id == occupant }.factionId, posting.role.id, posting.position().id,
            )
        }
        val memberships = buildList {
            assignments.forEach { (posting, occupant) ->
                val rank = if (occupant == world.playerId && originOutcome != null) {
                    (ranks + JointCommand.ranks).firstOrNull { it.id == originOutcome.rankId } ?: posting.rank
                } else posting.rank
                add(membership(occupant, posting.organization, rank, world.hour, established = occupant != world.playerId || originOutcome == null))
            }
            generated.forEach { (character, organization) ->
                add(membership(character.id, organization, fallbackRank[organization] ?: ranks[5], world.hour))
            }
            mapOf(
                "vey" to taskForce, "sen" to taskForce, "mere" to taskForce, "oss" to navy,
                "keth" to sectorCommand, "sarn" to org("intelligence"), "bex" to org("trade"),
                "thae" to org("trade"), "orr" to org("confederacy"), "vekk" to org("techno-union"),
            ).forEach { (key, organization) ->
                val member = person(key)
                if (seeds.any { it.id == member } && none { it.personId == member && it.organizationId == organization }) {
                    add(membership(member, organization, fallbackRank[organization] ?: ranks[5], world.hour, established = true))
                }
            }
        }
        val postingLocation = originOutcome?.startSystemId ?: organizations.first { it.id == primary.organization }.systemId
        val shipStations = world.ships.mapNotNull { ship ->
            ship.commanderId?.let { it to world.fleet(ship.fleetId).systemId }
        }.toMap()
        val people = seeds.map { individual ->
            val random = kotlin.random.Random(world.seed xor individual.id.value.hashCode().toLong())
            fun trait() = random.nextInt(25, 86)
            val active = appointments.any { it.personId == individual.id }
            val player = individual.id == world.playerId
            val age = individual.age
            val birthdayOffset = if (player) 0L else random.nextLong(GalacticCalendar.YEAR / GalacticCalendar.DAY) * GalacticCalendar.DAY
            if (player && originOutcome != null) {
                individual.copy(
                    factionId = originOutcome.factionId,
                    origin = originOutcome.homeworldId,
                    age = originOutcome.chronologicalAge,
                    biologicalAge = originOutcome.biologicalAge,
                    isClone = originOutcome.isClone,
                    originTrack = originOutcome.track.label,
                    biography = originOutcome.biography,
                    duty = originOutcome.dutyLabel,
                    locationId = originOutcome.startSystemId,
                    gender = gender,
                    birthHour = world.hour - originOutcome.chronologicalAge * GalacticCalendar.YEAR,
                    important = true,
                    skills = originOutcome.skills,
                    personality = originOutcome.personality,
                    condition = originOutcome.condition,
                    goals = listOf(CharacterGoal(GoalKind.TRAIN, 70), CharacterGoal(GoalKind.ADVANCE, 75), CharacterGoal(GoalKind.CONNECTION, 60)),
                    accountId = EntityId("account.${individual.id.value}"),
                )
            } else {
                individual.copy(
                    duty = if (player) role.label else individual.duty,
                    locationId = if (fresh && player) postingLocation ?: individual.locationId
                        else shipStations[individual.id] ?: individual.locationId,
                    gender = if (player) gender else individual.gender.ifBlank {
                        when (individual.pronouns) { "sie/ihr" -> "weiblich"; "er/ihm" -> "männlich"; else -> "" }
                    },
                    birthHour = world.hour - age * GalacticCalendar.YEAR - birthdayOffset,
                    important = active || individual in world.people || individual.knownCharacter,
                    skills = CharacterSkills(Skill.entries.associateWith { trait() }),
                    personality = CharacterPersonality(trait(), trait(), trait(), trait(), trait(), trait(), trait()),
                    condition = individual.condition.copy(experience = if (active) 70 else random.nextInt(4, 24)),
                    goals = listOf(CharacterGoal(GoalKind.TRAIN, trait()), CharacterGoal(GoalKind.ADVANCE, trait()), CharacterGoal(GoalKind.CONNECTION, trait())),
                    accountId = EntityId("account.${individual.id.value}"),
                )
            }
        }
        val accounts = people.map {
            val personalStart = if (it.id == world.playerId) (originOutcome?.personalCredits ?: 3_500L) else 900L
            Account(checkNotNull(it.accountId), it.factionId, Resources(personalStart, 0, 0), it.id)
        } + organizations.map {
            val starting = when {
                it.id == org("cis-fleet") -> Finance.opponentStart(rules.funding)
                it.id == navy && originOutcome != null && originOutcome.factionId != republic -> Resources(14_000, 260, 180)
                else -> Resources(1_200, 0, 0)
            }
            Account(checkNotNull(it.accountId), it.factionId, starting, it.id)
        }
        val fleets = world.fleets.map { it.copy(organizationId = taskForce) }.toMutableList()
        val ships = world.ships.toMutableList()
        val yards = world.shipyards.map {
            it.copy(organizationId = taskForce, slots = if (fresh && it.id.value == "facility.kuat") 2 else 1, maxQueue = if (fresh && it.id.value == "facility.kuat") 5 else 4)
        }.toMutableList()
        val squadrons = mutableListOf<AirGroup>()
        val groundFormations = mutableListOf<GroundFormation>()
        if (fresh) {
            val corellia = system("corellia")
            val patrolFleet = Fleet(EntityId("fleet.patrol"), "Corellianische Kernpatrouille", republic, corellia, organizationId = patrol)
            fleets += patrolFleet
            ships += Ship(EntityId("ship.watch"), "RS Wacht", EntityId("hull.arquitens"), patrolFleet.id, person("patrol"), 90, 0)
            yards += Shipyard(EntityId("facility.corellia-yard"), "Marinewerft Corellia", corellia, republic, person("patrol"), patrol, slots = 1, maxQueue = 4)

            // Regular CIS navy, shipyards & frontline presence (C1/C3)
            val cisFleetOrg = org("cis-fleet")
            val geonosis = system("geonosis")
            val muunilinst = system("muunilinst")
            val umbara = system("umbara")
            val cisVanguard = Fleet(EntityId("fleet.cis-vanguard"), "Separatistische Vorhut", cis, geonosis, organizationId = cisFleetOrg, tier = FormationTier.TASK_FORCE)
            val cisUmbara = Fleet(EntityId("fleet.cis-umbara"), "Umbara-Blockadeverband", cis, umbara, organizationId = cisFleetOrg, tier = FormationTier.FLOTILLA)
            fleets += listOf(cisVanguard, cisUmbara)
            ships += listOf(
                Ship(EntityId("ship.cis-indomitable"), "CS Indomitable", EntityId("hull.recusant"), cisVanguard.id, person("cis-admiral"), 96, 0),
                Ship(EntityId("ship.cis-ironclad"), "CS Ironclad", EntityId("hull.munificent"), cisVanguard.id, null, 98, 0),
                Ship(EntityId("ship.cis-shadow"), "CS Schattenlanze", EntityId("hull.munificent"), cisUmbara.id, null, 92, 0),
            )
            yards += listOf(
                Shipyard(EntityId("facility.geonosis-yard"), "Werftring Geonosis", geonosis, cis, person("vekk"), cisFleetOrg, slots = 2, maxQueue = 5),
                Shipyard(EntityId("facility.muunilinst-yard"), "Bankenwerft Muunilinst", muunilinst, cis, person("orr"), cisFleetOrg, slots = 1, maxQueue = 4),
            )

            // Initial fighter & transport squadrons assigned to real carriers (C3)
            squadrons += listOf(
                AirGroup(EntityId("squadron.v19-alpha"), "Staffel Gold · V-19", EntityId("craft.v-19"), republic, EntityId("ship.vigilance"), system("kuat"), 12, 12, 98, 24),
                AirGroup(EntityId("squadron.laati-1"), "Landungsgruppe 1 · LAAT/i", EntityId("craft.laat-i"), republic, EntityId("ship.vigilance"), system("kuat"), 6, 6, 96, 18),
                AirGroup(EntityId("squadron.laatc-1"), "Schwerlastgruppe 1 · LAAT/c", EntityId("craft.laat-c"), republic, EntityId("ship.vigilance"), system("kuat"), 4, 4, 96, 16),
            )

            // Initial GAR & CIS ground formations (C4)
            groundFormations += listOf(
                GroundFormation(
                    id = EntityId("gar.legion-1"),
                    name = "1. Republikanische Einsatzlegion",
                    factionId = republic,
                    organizationId = army,
                    tier = GroundTier.LEGION,
                    systemId = system("kamino"),
                    commanderId = person("gar-general"),
                    units = mapOf(EntityId("unit.clone-p1") to 4, EntityId("unit.at-rt") to 2, EntityId("unit.at-te") to 1),
                    readiness = 98,
                    morale = 94,
                    supply = 100,
                ),
                GroundFormation(
                    id = EntityId("gar.expedition-1"),
                    name = "1. Landungsregiment · Kuat",
                    factionId = republic,
                    organizationId = taskForce,
                    parentFormationId = EntityId("gar.legion-1"),
                    tier = GroundTier.REGIMENT,
                    systemId = system("kuat"),
                    units = mapOf(EntityId("unit.clone-p1") to 2, EntityId("unit.at-rt") to 1),
                    readiness = 96,
                    morale = 92,
                    supply = 100,
                ),
                GroundFormation(
                    id = EntityId("cis.garrison-umbara"),
                    name = "Besatzungslegion Umbara",
                    factionId = cis,
                    organizationId = org("confederacy"),
                    tier = GroundTier.LEGION,
                    systemId = umbara,
                    units = mapOf(EntityId("unit.b1") to 3, EntityId("unit.b2") to 1, EntityId("unit.aat") to 1),
                    readiness = 90,
                    morale = 88,
                    supply = 92,
                ),
                GroundFormation(
                    id = EntityId("cis.army-geonosis"),
                    name = "Droidenkorps Geonosis",
                    factionId = cis,
                    organizationId = org("confederacy"),
                    tier = GroundTier.CORPS,
                    systemId = geonosis,
                    units = mapOf(EntityId("unit.b1") to 5, EntityId("unit.b2") to 2, EntityId("unit.droideka") to 2, EntityId("unit.aat") to 2),
                    readiness = 95,
                    morale = 90,
                    supply = 100,
                ),
            )
        }
        // A company-sized element is reassigned at scenario creation, never duplicated on promotion.
        if (fresh && originOutcome != null && originOutcome.track in setOf(OriginTrack.MILITIA, OriginTrack.CLONE) &&
            originOutcome.positionId.value in setOf("position.gar-officer", "position.militia-officer")) {
            val legion = groundFormations.first { it.id.value == "gar.legion-1" }
            val element = EntityId("unit.clone-p1")
            val count = legion.units.getValue(element)
            require(count > 1)
            groundFormations[groundFormations.indexOf(legion)] = legion.copy(units = legion.units + (element to count - 1))
            groundFormations += GroundFormation(
                EntityId("gar.service-company"),
                if (originOutcome.isClone) "Ausbildungskompanie Kamino" else "Abgestellte Schutzkompanie",
                republic, originOutcome.organizationId, if (originOutcome.isClone) legion.id else null,
                GroundTier.COMPANY, originOutcome.startSystemId, commanderId = world.playerId,
                units = mapOf(element to 1), readiness = 78, morale = legion.morale, supply = legion.supply,
            )
        }
        val facilities = listOf(
            Facility(EntityId("facility.anaxes-base"), "Flottenstützpunkt Anaxes", FacilityKind.BASE, sectorCommand, system("anaxes"), slots = 2),
            Facility(EntityId("facility.tipoca"), "Ausbildungszentrum Tipoca City", FacilityKind.ACADEMY, org("kamino-training"), system("kamino"), slots = 2),
            Facility(EntityId("facility.geonosis-foundry"), "Droidengießerei Geonosis", FacilityKind.FOUNDRY, org("techno-union"), system("geonosis"), slots = 2),
            Facility(EntityId("facility.bothawui-relay"), "Relais Bothawui", FacilityKind.RELAY, org("trade"), system("bothawui"), slots = 1),
        )
        val relationships = buildList {
            addAll(world.relationships)
            val mentorId = originOutcome?.mentorId
            if (fresh && originOutcome != null) {
                memberships.filter { it.organizationId == primary.organization &&
                    it.personId != world.playerId && it.personId != mentorId &&
                    people.first { p -> p.id == it.personId }.factionId == originOutcome.factionId
                }.take(2).forEachIndexed { index, member ->
                    val contact = member.personId
                    add(Relationship(EntityId("rel.origin.contact-$index"), world.playerId, contact,
                        trust = if (index == 0) 24 else 12, sympathy = 20, respect = 22,
                        types = setOf(if (index == 0) RelationshipType.FRIEND else RelationshipType.COLLEAGUE)))
                }
            }
            if (fresh && originOutcome != null && mentorId != null && people.any { it.id == mentorId }) {
                add(
                    Relationship(
                        id = EntityId("rel.origin.player-mentor"),
                        from = world.playerId,
                        to = mentorId,
                        trust = originOutcome.mentorTrust,
                        sympathy = (originOutcome.mentorTrust - 4).coerceIn(10, 80),
                        respect = originOutcome.mentorRespect,
                        loyalty = (originOutcome.mentorTrust + 4).coerceIn(15, 85),
                        types = setOf(RelationshipType.SUPERVISOR, RelationshipType.ACQUAINTANCE),
                    ),
                )
                add(
                    Relationship(
                        id = EntityId("rel.origin.mentor-player"),
                        from = mentorId,
                        to = world.playerId,
                        trust = (originOutcome.mentorTrust - 2).coerceIn(10, 80),
                        sympathy = (originOutcome.mentorRespect - 6).coerceIn(10, 80),
                        respect = originOutcome.mentorRespect,
                        loyalty = (originOutcome.mentorTrust - 4).coerceIn(10, 80),
                        types = setOf(RelationshipType.COLLEAGUE, RelationshipType.ACQUAINTANCE),
                    ),
                )
            }
        }
        val chronicle = if (fresh && originOutcome != null) {
            val playerName = people.first { it.id == world.playerId }.name
            val ageTag = if (originOutcome.biologicalAge != null) {
                "${originOutcome.chronologicalAge} J. chron. / ${originOutcome.biologicalAge} J. biol."
            } else "${originOutcome.chronologicalAge} Jahre"
            val summary = "Vorgeschichte (${originOutcome.track.label}): $playerName tritt 22 VSY ($ageTag) als ${originOutcome.dutyLabel} an."
            val event = WorldEvent(
                id = EntityId("event.origin.start"),
                hour = world.hour,
                kind = EventKind.APPOINTMENT,
                triggerId = null,
                people = setOfNotNull(world.playerId, originOutcome.mentorId),
                organizations = setOf(originOutcome.organizationId),
                systemId = originOutcome.startSystemId,
                cause = "Vorgeschichte · ${originOutcome.track.label}",
                effect = summary,
                featured = true,
            )
            world.chronicle.append(event)
        } else world.chronicle

        val primaryAccount = when (originOutcome?.factionId) {
            cis -> Account(
                id = EntityId("account.cis-command"),
                factionId = cis,
                balance = Finance.start(rules.funding, Allegiance.SEPARATIST),
                ownerId = org("cis-fleet"),
            )
            neutral -> Account(
                id = EntityId("account.corridor-command"),
                factionId = neutral,
                balance = Finance.start(rules.funding, Allegiance.NEUTRAL),
                ownerId = org("trade"),
            )
            else -> world.account.copy(
                ownerId = navy,
                balance = if (fresh) Finance.start(rules.funding, Allegiance.REPUBLIC) else world.account.balance,
            )
        }

        return world.copy(
            contentVersion = OpeningScenario.CONTENT_VERSION, rules = rules, organizations = organizations,
            service = ServiceRecord(story = originOutcome?.story, originChoices = originOutcome?.originChoices.orEmpty(),
                catalog = originOutcome?.catalog ?: 1, promise = originOutcome?.flags?.find { it.startsWith("promise.") }),
            memberships = memberships, positions = postings.map(Posting::position), appointments = appointments,
            roles = listOf(fleetRole, sectorRole, staffRole, directorRole, adviserRole), ranks = ranks, people = people,
            relationships = relationships,
            accounts = accounts,
            account = primaryAccount,
            fleets = fleets, ships = ships,
            shipyards = yards, facilities = facilities,
            chronicle = chronicle,
            squadrons = squadrons, groundFormations = groundFormations,
        )
    }

    private fun membership(
        personId: EntityId, organization: EntityId, rank: Rank?, hour: Long, established: Boolean = false,
    ) = OrganizationMembership(
        EntityId("membership.${personId.value}.${organization.value}"), personId, organization,
        if (established) hour - 3 * GalacticCalendar.YEAR else hour,
        rank?.id, if (established) 76 else 42,
    )

    private val givenNames = listOf("Aren", "Bela", "Cerin", "Dena", "Evin", "Fara", "Galen", "Hera", "Isen", "Jori", "Kelan", "Lira")
    private val surnames = listOf("Aven", "Beren", "Cora", "Dane", "Ener", "Fenn", "Goss", "Hale", "Iren", "Jalen", "Korr", "Lenn")

    private fun generatedPersonnel(seed: Long, organizations: List<Organization>, count: Int): List<Pair<Person, EntityId>> {
        // Keep unique names in one career; a different career shuffles identities without changing fixed people.
        val legacyNames = surnames.flatMap { surname -> givenNames.map { given -> "$given $surname" } }
        val moreGiven = givenNames + listOf("Meren", "Neri", "Olan", "Pera", "Rian", "Sori")
        val moreSurnames = surnames + listOf("Meris", "Neris", "Oran", "Pell", "Rovan", "Senn")
        val names = (legacyNames + moreSurnames.flatMap { surname -> moreGiven.map { given -> "$given $surname" } }).distinct()
        val ordered = if (seed == OpeningScenario.SEED) legacyNames else names.shuffled(kotlin.random.Random(seed))
        return (0 until count).map { index ->
            val organization = organizations[index % organizations.size]
            val id = person("roster-${index + 1}")
            val station = checkNotNull(organization.systemId)
            val random = kotlin.random.Random(seed xor index.toLong())
            val gender = random.nextBoolean()
            val assignment = when (organization.id) {
                navy, taskForce, sectorCommand, patrol -> "Marineoffizier · ${organization.name}"
                org("kdy"), org("techno-union") -> "Industriefachkraft · ${organization.name}"
                org("jedi") -> "Ziviler Tempeldienst"
                army, org("kamino-training") -> "Ausbildungsdienst · ${organization.name}"
                else -> "Verwaltung · ${organization.name}"
            }
            Person(
                id, ordered[index],
                station, random.nextInt(21, 57), if (gender) "sie/ihr" else "er/ihm", assignment, organization.factionId,
            ) to organization.id
        }
    }
}
