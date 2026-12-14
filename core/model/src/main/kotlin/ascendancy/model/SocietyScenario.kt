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
        Organization(org("jedi"), "Jedi-Orden", "Eigenständiger Orden mit Sitz auf Coruscant.", republic, systemId = system("coruscant")),
        Organization(org("intelligence"), "Republikanischer Nachrichtendienst", "Zivile Informationsauswertung.", republic, republicGovernment, system("coruscant")),
        Organization(org("kamino-training"), "Ausbildungskommando Kamino", "Ausbildung und Einsatzvorbereitung in Tipoca City.", republic, army, system("kamino")),
        Organization(org("kdy"), "Kuat Drive Yards", "Industrieunternehmen am Orbitalring von Kuat.", republic, systemId = system("kuat")),
        Organization(org("confederacy"), "Konföderation unabhängiger Systeme", "Separatistische Koalition.", cis, systemId = system("geonosis")),
        Organization(org("techno-union"), "Techno-Union", "Industrieverbund mit separatistischer Zugehörigkeit.", cis, org("confederacy"), system("geonosis")),
        Organization(org("trade"), "Korridoraufsicht Vulpter", "Koordiniert den örtlichen zivilen Transit.", neutral, systemId = system("vulpter")),
    ).map { organization ->
        organization.copy(accountId = EntityId("account.${organization.id.value}"))
    }

    fun populate(world: WorldState, role: StartingRole, rules: RuleProfile, gender: String, fresh: Boolean): WorldState {
        val organizations = organizations()
        val primary = postings.first { it.key == startKeys.getValue(role) }
        val fallbackRank = mapOf(
            taskForce to ranks[0], sectorCommand to ranks[0], patrol to ranks[0], navy to ranks[0],
            army to ranks[4], org("kamino-training") to ranks[4], org("kdy") to ranks[6], org("techno-union") to ranks[6],
        )
        val additional = listOf(
            Person(person("supreme"), "Selan Voss", system("coruscant"), 55, "they/them", "Oberbefehl", republic),
            Person(person("patrol"), "Jessa Neral", system("corellia"), 41, "sie/ihr", "Patrouillenkommando", republic),
            Person(person("reserve"), "Oren Dar", system("kuat"), 43, "er/ihm", "Flottenstab", republic),
            Person(person("mon-mothma"), "Mon Mothma", system("chandrila"), 26, "sie/ihr", "Senatorin für Chandrila", republic,
                locationId = system("coruscant"), knownCharacter = true),
        )
        val generated = generatedPersonnel(world.seed, organizations)
        val seeds = world.people + additional.filterNot { it.id in world.peopleById } + generated.map { it.first }
        val assignments = postings.mapNotNull { posting ->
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
                add(membership(occupant, posting.organization, posting.rank, world.hour, established = true))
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
        val postingLocation = organizations.first { it.id == primary.organization }.systemId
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
            individual.copy(
                duty = if (player) role.label else individual.duty,
                locationId = if (fresh && player) postingLocation ?: individual.locationId
                    else shipStations[individual.id] ?: individual.locationId,
                gender = if (player) gender else individual.gender.ifBlank {
                    when (individual.pronouns) { "sie/ihr" -> "weiblich"; "er/ihm" -> "männlich"; else -> "" }
                },
                birthHour = world.hour - age * GalacticCalendar.YEAR - birthdayOffset,
                important = active || individual in world.people || individual.knownCharacter,
                portrait = if (individual.id in setOf(person("vey"), person("tal"))) AssetId("portrait.${individual.id.value.substringAfter('.')}") else individual.portrait,
                skills = CharacterSkills(Skill.entries.associateWith { trait() }),
                personality = CharacterPersonality(trait(), trait(), trait(), trait(), trait(), trait(), trait()),
                condition = individual.condition.copy(experience = if (active) 70 else random.nextInt(4, 24)),
                goals = listOf(CharacterGoal(GoalKind.TRAIN, trait()), CharacterGoal(GoalKind.ADVANCE, trait()), CharacterGoal(GoalKind.CONNECTION, trait())),
                accountId = EntityId("account.${individual.id.value}"),
            )
        }
        val accounts = people.map {
            Account(checkNotNull(it.accountId), it.factionId, Resources(if (it.id == world.playerId) 3_500 else 900, 0, 0), it.id)
        } + organizations.map {
            Account(checkNotNull(it.accountId), it.factionId, Resources(1_200, 0, 0), it.id)
        }
        val fleets = world.fleets.map { it.copy(organizationId = taskForce) }.toMutableList()
        val ships = world.ships.toMutableList()
        val yards = world.shipyards.map { it.copy(organizationId = taskForce) }.toMutableList()
        if (fresh) {
            val corellia = system("corellia")
            val patrolFleet = Fleet(EntityId("fleet.patrol"), "Corellianische Kernpatrouille", republic, corellia, organizationId = patrol)
            fleets += patrolFleet
            ships += Ship(EntityId("ship.watch"), "RS Wacht", EntityId("hull.arquitens"), patrolFleet.id, person("patrol"), 90, 0)
            yards += Shipyard(EntityId("facility.corellia-yard"), "Marinewerft Corellia", corellia, republic, person("patrol"), patrol)
        }
        val facilities = listOf(
            Facility(EntityId("facility.anaxes-base"), "Flottenstützpunkt Anaxes", FacilityKind.BASE, sectorCommand, system("anaxes")),
            Facility(EntityId("facility.tipoca"), "Ausbildungszentrum Tipoca City", FacilityKind.ACADEMY, org("kamino-training"), system("kamino")),
            Facility(EntityId("facility.bothawui-relay"), "Relais Bothawui", FacilityKind.RELAY, org("trade"), system("bothawui")),
        )
        return world.copy(
            contentVersion = OpeningScenario.CONTENT_VERSION, rules = rules, organizations = organizations,
            memberships = memberships, positions = postings.map(Posting::position), appointments = appointments,
            roles = listOf(fleetRole, sectorRole, staffRole, directorRole), ranks = ranks, people = people,
            accounts = accounts,
            account = world.account.copy(
                ownerId = navy,
                balance = if (rules.reserveBudget) world.account.balance + Resources(10_000, 120, 80) else world.account.balance,
            ), fleets = fleets, ships = ships,
            shipyards = yards, facilities = facilities,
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

    private fun generatedPersonnel(seed: Long, organizations: List<Organization>): List<Pair<Person, EntityId>> =
        (0 until 120).map { index ->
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
                id, "${givenNames[index % givenNames.size]} ${surnames[index / givenNames.size]}",
                station, random.nextInt(21, 57), if (gender) "sie/ihr" else "er/ihm", assignment, organization.factionId,
            ) to organization.id
        }
}
