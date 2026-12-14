package ascendancy.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.CareerRules
import ascendancy.simulation.SocietyOrder

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CharacterFile(world: WorldState, person: Person, model: CampaignViewModel, open: (Detail) -> Unit) {
    var tab by rememberSaveable { mutableStateOf("Übersicht") }
    val organizations = world.membershipsByPerson[person.id].orEmpty()
    val appointments = world.appointmentsByPerson[person.id].orEmpty().filter { it.active(world.hour) }
    val faction = world.factions.first { it.id == person.factionId }
    val self = person.id == world.playerId
    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        PersonPortrait(person, world.portrait.takeIf { self }, 68, faction.allegiance)
        androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Eyebrow(faction.name, allegianceColor(faction.allegiance))
            Text(person.name, style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
            Caption(listOf(person.duty, person.gender, person.pronouns).filter(String::isNotBlank).joinToString(" · "))
            Caption("${GalacticCalendar.age(person, world.hour)} Jahre · ${world.system(person.origin).name}")
            if (person.knownCharacter) Caption("Kanonfigur · Stammdaten des Szenarios")
        }
    }
    FilterLine(listOf("Übersicht", "Werte", "Beziehungen", "Laufbahn"), tab) { tab = it }
    when (tab) {
        "Übersicht" -> {
            FileLink("Aufenthalt", world.system(person.locationId).name, Glyphs.Public) { open(Detail(DetailKind.SYSTEM, person.locationId)) }
            val wealth = world.accounts.find { it.id == person.accountId }?.balance?.credits
            if (wealth != null) FileValue("Privatvermögen", "${number(wealth)} Credits")
            SectionTitle("Organisationen und Dienstposten")
            if (organizations.isEmpty()) Caption("Keine Organisationsmitgliedschaften.")
            organizations.forEach { membership ->
                val organization = world.organizationsById.getValue(membership.organizationId)
                val rank = world.ranksById[membership.rankId]
                FileLink(organization.name, rank?.name ?: "Mitglied", Glyphs.Hub) { open(Detail(DetailKind.ORGANIZATION, organization.id)) }
            }
            appointments.forEach { appointment ->
                val position = world.positionsById.getValue(checkNotNull(appointment.positionId))
                FileLink(position.name, "Seit ${galacticDate(appointment.startsHour)}", Glyphs.Badge) { open(Detail(DetailKind.POSITION, position.id)) }
            }
            if (world.rules.mode == GameMode.CREATIVE) {
                var editing by rememberSaveable { mutableStateOf(false) }
                if (!editing) {
                    SecondaryAction("Stammdaten bearbeiten", { editing = true })
                } else {
                    var name by rememberSaveable { mutableStateOf(person.name) }
                    var gender by rememberSaveable { mutableStateOf(person.gender) }
                    var pronouns by rememberSaveable { mutableStateOf(person.pronouns) }
                    OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(gender, { gender = it.take(24) }, Modifier.fillMaxWidth(), label = { Text("Geschlecht") }, singleLine = true)
                    OutlinedTextField(pronouns, { pronouns = it.take(24) }, Modifier.fillMaxWidth(), label = { Text("Pronomen") }, singleLine = true)
                    SecondaryAction("Stammdaten speichern", {
                        model.submit { id, actor -> SocietyOrder.EditPerson(id, actor, person.id, name, pronouns, gender) }
                    }, enabled = !model.busy && name.trim().length >= 2)
                    SecondaryAction("Bearbeitung schließen", { editing = false })
                }
            }
        }
        "Werte" -> {
            SectionTitle("Fähigkeiten")
            Skill.entries.forEach { skill -> FileValue(skill.label, person.skills[skill].toString()) }
            SectionTitle("Persönlichkeit")
            listOf("Ehrgeiz", "Loyalität", "Empathie", "Mut", "Integrität", "Risikobereitschaft", "Durchsetzungsvermögen")
                .zip(person.personality.values()).forEach { (name, value) -> FileValue(name, value.toString()) }
            SectionTitle("Zustand")
            val condition = person.condition
            listOf(
                "Gesundheit" to condition.health, "Moral" to condition.morale, "Stress" to condition.stress,
                "Zufriedenheit" to condition.satisfaction, "Reputation" to condition.reputation, "Erfahrung" to condition.experience,
            ).forEach { (name, value) -> FileValue(name, value.toString()) }
            val goals = person.goals.sortedByDescending { it.weight }.joinToString(" · ") {
                when (it.kind) {
                    GoalKind.ADVANCE -> "Beruflich aufsteigen"
                    GoalKind.TRAIN -> "Fähigkeiten ausbauen"
                    GoalKind.CONNECTION -> "Kontakte pflegen"
                }
            }
            if (goals.isNotEmpty()) Caption(goals)
            if (self) {
                SectionTitle("Dienstentwicklung")
                val wait = person.lastTrainingHour?.let { 24 - (world.hour - it) } ?: 0L
                if (wait > 0) Caption("Nächste Einheit in ${duration(wait)}.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Skill.LEADERSHIP, Skill.DIPLOMACY, Skill.ADMINISTRATION, Skill.DISCIPLINE).forEach { skill ->
                        SecondaryAction(skill.label, {
                            model.submit { id, actor -> SocietyOrder.Train(id, actor, skill) }
                        }, enabled = wait == 0L)
                    }
                }
            }
        }
        "Beziehungen" -> {
            val relationships = world.relationshipsByPerson[person.id].orEmpty()
            if (relationships.isEmpty()) Caption("In dieser Akte sind noch keine Kontakte vermerkt.")
            relationships.sortedByDescending { it.trust }.take(30).forEach { relationship ->
                val contact = world.peopleById.getValue(relationship.to)
                FileLink(contact.name, relationship.types.joinToString(" · ") { it.label() }.ifBlank { "Kontakt" }, Glyphs.Badge) {
                    open(Detail(DetailKind.PERSON, contact.id))
                }
            }
            if (!self) {
                SectionTitle("Interaktionen")
                val own = world.relationshipsByPerson[world.playerId].orEmpty().find { it.to == person.id }
                val theirs = relationships.find { it.to == world.playerId }
                if (theirs != null) {
                    Caption("Vertrauen ${theirs.trust} · Sympathie ${theirs.sympathy} · Respekt ${theirs.respect}")
                    Caption("Loyalität ${theirs.loyalty} · Zuneigung ${theirs.affection} · Rivalität ${theirs.rivalry}")
                }
                val cooldown = maxOf(own?.cooldownUntil ?: 0, theirs?.cooldownUntil ?: 0) - world.hour
                if (cooldown > 0) Caption("Erneuter Kontakt in ${duration(cooldown)}.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Interaction.entries.forEach { interaction ->
                        SecondaryAction(interaction.label, {
                            model.submit { id, actor -> SocietyOrder.Interact(id, actor, person.id, interaction) }
                        }, enabled = cooldown <= 0)
                    }
                }
                world.organizations.filter {
                    world.hasAuthority(world.playerId, it.id, Permission.ADMIT_MEMBER) &&
                        organizations.none { membership -> membership.organizationId == it.id }
                }.forEach { organization ->
                    SecondaryAction("Aufnahme bei ${organization.name} anbieten", {
                        model.submit { id, actor -> SocietyOrder.Admit(id, actor, person.id, organization.id) }
                    })
                }
            }
        }
        "Laufbahn" -> {
            SectionTitle("Dienstverlauf")
            organizations.forEach {
                FileValue(world.organizationsById.getValue(it.organizationId).name,
                    "${duration(world.hour - it.joinedHour)} Dienstzeit · Bewertung ${it.assessment}")
            }
            val history = world.chronicle.searchable().filter { person.id in it.people }
            if (history.isEmpty()) Caption("Noch keine Laufbahnereignisse.")
            history.take(30).forEach { EventLink(it, open) }
            if (person.memories.isNotEmpty()) {
                SectionTitle("Erinnerungen")
                person.memories.asReversed().forEach {
                    val other = world.peopleById[it.otherId]?.name.orEmpty()
                    FileValue(it.event.label, listOf(galacticDate(it.hour), other).filter(String::isNotBlank).joinToString(" · "))
                }
            }
        }
    }
}

@Composable
internal fun OrganizationDirectory(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    ViewHeading("Organisationen", "Hierarchien, Mitglieder und Zuständigkeiten")
    OutlinedTextField(query, { query = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Organisation suchen") }, singleLine = true)
    val selections = world.organizations.filter { it.name.contains(query.trim(), true) }.sortedBy { it.name }
    if (selections.isEmpty()) Caption("Keine Organisation gefunden.")
    selections.forEach { organization ->
        val parent = world.organizationsById[organization.parentId]?.name
        val members = world.memberships.count { it.organizationId == organization.id }
        FileLink(organization.name, listOfNotNull(parent, "$members Mitglieder").joinToString(" · "), Glyphs.Hub) {
            open(Detail(DetailKind.ORGANIZATION, organization.id))
        }
    }
    if (CareerRules.canFound(world, world.playerId)) {
        SectionTitle("Organisation gründen")
        val cost = if (world.rules.unlimitedResources) "Kostenfrei" else "${number(CareerRules.FOUNDING_CREDITS)} Credits aus dem Privatkonto"
        Caption(cost)
        OutlinedTextField(name, { name = it.take(48) }, Modifier.fillMaxWidth(), label = { Text("Organisationsname") }, singleLine = true)
        PrimaryAction("Organisation gründen", {
            model.submit { id, actor -> SocietyOrder.Found(id, actor, name) }
        }, enabled = !model.busy && name.trim().length >= 3)
    }
}

@Composable
internal fun OrganizationFile(world: WorldState, organization: Organization, model: CampaignViewModel, open: (Detail) -> Unit) {
    var tab by rememberSaveable { mutableStateOf("Übersicht") }
    var positionName by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(PositionKind.STAFF) }
    val members = world.memberships.filter { it.organizationId == organization.id }
    val positions = world.positions.filter { it.organizationId == organization.id }
    ViewHeading(organization.name, organization.description)
    FilterLine(listOf("Übersicht", "Dienstposten", "Mitglieder", "Verlauf"), tab) { tab = it }
    when (tab) {
        "Übersicht" -> {
            world.organizationsById[organization.parentId]?.let { parent ->
                FileLink(parent.name, "Übergeordnete Organisation", Glyphs.Hub) { open(Detail(DetailKind.ORGANIZATION, parent.id)) }
            }
            world.peopleById[organization.ownerPersonId]?.let { owner ->
                FileLink(owner.name, "Eigentum", Glyphs.Badge) { open(Detail(DetailKind.PERSON, owner.id)) }
            }
            world.systemsById[organization.systemId]?.let { system ->
                FileLink(system.name, "Standort", Glyphs.Public) { open(Detail(DetailKind.SYSTEM, system.id)) }
            }
            val account = world.accounts.find { it.id == organization.accountId }
            if (account != null) FileValue("Organisationskonto", "${number(account.balance.credits)} Credits")
            SectionTitle("Führung")
            val leadership = positions.filter { it.kind != PositionKind.STAFF }
            if (leadership.isEmpty()) Caption("Keine Leitungs- oder Stellvertretungsposten eingerichtet.")
            leadership.forEach { PositionLink(world, it, open) }
            val children = world.organizations.filter { it.parentId == organization.id }
            if (children.isNotEmpty()) SectionTitle("Unterorganisationen")
            children.forEach { child ->
                FileLink(child.name, "", Glyphs.Hub) { open(Detail(DetailKind.ORGANIZATION, child.id)) }
            }
            if (world.rules.mode == GameMode.CREATIVE && world.hasMandate(world.playerId, organization.id, Permission.APPOINT)) {
                var name by rememberSaveable { mutableStateOf(organization.name) }
                OutlinedTextField(name, { name = it.take(48) }, Modifier.fillMaxWidth(), label = { Text("Organisationsname") }, singleLine = true)
                SecondaryAction("Umbenennen", {
                    model.submit { id, actor -> SocietyOrder.RenameOrganization(id, actor, organization.id, name) }
                }, enabled = !model.busy && name.trim().length >= 3 && name != organization.name)
            }
        }
        "Dienstposten" -> {
            if (positions.isEmpty()) Caption("Keine Dienstposten eingerichtet.")
            positions.forEach { PositionLink(world, it, open) }
            if (organization.ownerPersonId == world.playerId && world.hasMandate(world.playerId, organization.id, Permission.APPOINT)) {
                SectionTitle("Dienstposten einrichten")
                FilterLine(PositionKind.entries.map { it.label() }, kind.label()) { label ->
                    kind = PositionKind.entries.first { it.label() == label }
                }
                OutlinedTextField(positionName, { positionName = it.take(48) }, Modifier.fillMaxWidth(),
                    label = { Text("Bezeichnung") }, singleLine = true)
                SecondaryAction("Dienstposten einrichten", {
                    model.submit { id, actor -> SocietyOrder.CreatePosition(id, actor, organization.id, positionName, kind) }
                }, enabled = !model.busy && positionName.trim().length >= 3)
            }
        }
        "Mitglieder" -> {
            if (members.isEmpty()) Caption("Keine Mitglieder.")
            members.sortedBy { world.peopleById.getValue(it.personId).name }.forEach {
                val person = world.peopleById.getValue(it.personId)
                FileLink(person.name, world.ranksById[it.rankId]?.name ?: person.duty, Glyphs.Badge) {
                    open(Detail(DetailKind.PERSON, person.id))
                }
            }
        }
        "Verlauf" -> {
            val history = world.chronicle.searchable().filter { organization.id in it.organizations }
            if (history.isEmpty()) Caption("Noch keine Ereignisse für diese Organisation.")
            history.take(30).forEach { EventLink(it, open) }
        }
    }
}

@Composable
internal fun PositionFile(world: WorldState, position: Position, model: CampaignViewModel, open: (Detail) -> Unit) {
    val organization = world.organizationsById.getValue(position.organizationId)
    val appointment = world.appointmentsByPosition[position.id]
    val incumbent = world.peopleById[appointment?.personId]
    val canAppoint = world.hasAuthority(world.playerId, organization.id, Permission.APPOINT)
    var query by rememberSaveable { mutableStateOf("") }
    var confirmEnd by rememberSaveable { mutableStateOf(false) }
    ViewHeading(position.name, position.kind.label())
    FileLink(organization.name, "Zuständige Organisation", Glyphs.Hub) { open(Detail(DetailKind.ORGANIZATION, organization.id)) }
    if (appointment != null && incumbent != null) {
        FileLink(incumbent.name, "Im Amt seit ${galacticDate(appointment.startsHour)}", Glyphs.Badge) {
            open(Detail(DetailKind.PERSON, incumbent.id))
        }
        appointment.endsHour?.let { FileValue("Amtszeit endet", galacticDate(it)) }
        if (incumbent.id == world.playerId || canAppoint) {
            val label = if (incumbent.id == world.playerId) "Zurücktreten" else "Abberufen"
            SecondaryAction(if (confirmEnd) "$label bestätigen" else label, {
                if (confirmEnd) model.submit { id, actor -> SocietyOrder.EndAppointment(id, actor, appointment.id) }
                confirmEnd = !confirmEnd
            })
            if (confirmEnd) SecondaryAction("Abbrechen", { confirmEnd = false })
        }
        if (position.kind == PositionKind.DEPUTY && incumbent.id != world.playerId &&
            world.hasMandate(world.playerId, organization.id, Permission.GRANT_MANDATE) &&
            world.hasMandate(world.playerId, organization.id, Permission.ISSUE_FLIGHT_ORDERS)
        ) {
            SecondaryAction("Flugvollmacht für 7 Tage", {
                model.submit { id, actor -> SocietyOrder.Grant(id, actor, incumbent.id, organization.id, Permission.ISSUE_FLIGHT_ORDERS, 168) }
            })
        }
        return
    }

    StatusBadge("Frei", Republic.Mint)
    world.ranksById[position.requiredRankId]?.let { rank ->
        SectionTitle("Voraussetzungen")
        FileValue("Dienstgrad", rank.name)
        Caption("Für den Aufstieg · ${duration(rank.serviceHours)} Dienstzeit · ${rank.experience} Erfahrung · Bewertung ${rank.assessment} · ${rank.recommendations} Empfehlungen")
    }
    val applicants = world.applications.filter { it.positionId == position.id }.mapNotNull { world.peopleById[it.personId] }
    val eligibility = CareerRules.qualifications(world, world.player, position)
    when {
        applicants.any { it.id == world.playerId } -> Caption("Deine Bewerbung liegt der Leitung vor.")
        eligibility != null -> Caption(rejectionText(eligibility))
        else -> SecondaryAction("Bewerben", {
            model.submit { id, actor -> SocietyOrder.Apply(id, actor, position.id) }
        })
    }

    SectionTitle("Bewerbungen")
    if (applicants.isEmpty()) Caption("Es liegen keine Bewerbungen vor.")
    applicants.forEach { applicant ->
        FileLink(applicant.name, "Erfahrung ${applicant.condition.experience}", Glyphs.Badge) { open(Detail(DetailKind.PERSON, applicant.id)) }
        if (canAppoint) AppointmentAction(world, applicant, position, model)
    }
    if (!canAppoint) Caption("Ernennungen liegen bei der zuständigen Organisationsleitung.")

    val recommend = world.hasAuthority(world.playerId, organization.id, Permission.RECOMMEND)
    if (recommend || canAppoint && world.rules.freeAppointments) {
        SectionTitle(if (world.rules.freeAppointments) "Mitglieder auswählen" else "Mitglied empfehlen")
        OutlinedTextField(query, { query = it.take(48) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true)
        if (query.isNotBlank()) {
            world.memberships.asSequence().filter { it.organizationId == organization.id }
                .map { world.peopleById.getValue(it.personId) }.filter { it.name.contains(query.trim(), true) }
                .sortedBy { it.name }.take(10).forEach { candidate ->
                    FileLink(candidate.name, candidate.duty, Glyphs.Badge) { open(Detail(DetailKind.PERSON, candidate.id)) }
                    if (recommend && candidate.id != world.playerId) SecondaryAction("Empfehlen", {
                        model.submit { id, actor -> SocietyOrder.Recommend(id, actor, candidate.id, position.id) }
                    })
                    if (canAppoint && world.rules.freeAppointments && candidate !in applicants) {
                        AppointmentAction(world, candidate, position, model)
                    }
                }
        }
    }
}

@Composable
private fun AppointmentAction(world: WorldState, candidate: Person, position: Position, model: CampaignViewModel) {
    val previous = world.appointmentsByPerson[candidate.id].orEmpty().firstOrNull {
        it.active(world.hour) && position.exclusive && world.positionsById[it.positionId]?.exclusive == true
    }
    val source = world.positionsById[previous?.positionId]
    if (source != null && !world.hasAuthority(world.playerId, source.organizationId, Permission.APPOINT)) {
        Caption("Für eine Versetzung fehlt das Mandat am bisherigen Dienstort.")
        return
    }
    SecondaryAction(if (previous == null) "Ernennen" else "Versetzen", {
        model.submit { id, actor -> SocietyOrder.Appoint(id, actor, candidate.id, position.id, transferFrom = previous?.id) }
    })
}

@Composable
internal fun ChronicleFile(world: WorldState, open: (Detail) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf("Alle") }
    var limit by rememberSaveable { mutableIntStateOf(30) }
    ViewHeading("Chronik", "Ereignisse und Jahresarchiv")
    OutlinedTextField(query, { query = it.take(70); limit = 30 }, Modifier.fillMaxWidth().testTag("chronicle_search"),
        label = { Text("Ereignis, Person oder Ort") }, singleLine = true)
    FilterLine(listOf("Alle", "Personal", "Lage", "Archiv"), selected) { selected = it; limit = 30 }
    if (selected == "Archiv") {
        val records = world.chronicle.archive.filter { it.kind.label.contains(query.trim(), true) }.sortedByDescending { it.year }
        if (records.isEmpty()) Caption("Im Jahresarchiv liegen noch keine Einträge vor.")
        records.take(limit).forEach {
            val year = if (it.year == -1L) "Ältere Jahre" else GalacticCalendar.date(it.year * GalacticCalendar.YEAR).eraYear
            FileValue("$year · ${it.kind.label}", "${number(it.count)} Ereignisse")
        }
        if (records.size > limit) SecondaryAction("Weitere Einträge", { limit += 30 })
    } else {
        val needle = query.trim()
        val events = world.chronicle.searchable().filter { event ->
            val category = if (event.people.isEmpty()) "Lage" else "Personal"
            (selected == "Alle" || selected == category) && (needle.isBlank() ||
                listOf(event.kind.label, event.effect, event.cause, world.systemsById[event.systemId]?.name.orEmpty())
                    .any { it.contains(needle, true) } ||
                event.people.any { world.peopleById[it]?.name?.contains(needle, true) == true } ||
                event.organizations.any { world.organizationsById[it]?.name?.contains(needle, true) == true })
        }
        if (events.isEmpty()) Caption("Keine passenden Ereignisse.")
        events.take(limit).forEach { EventLink(it, open) }
        if (events.size > limit) SecondaryAction("Weitere Einträge", { limit += 30 })
    }
}

@Composable
internal fun EventFile(world: WorldState, event: WorldEvent, open: (Detail) -> Unit) {
    ViewHeading(event.effect, "${event.kind.label} · ${galacticDate(event.hour)}")
    FileValue("Auslöser", event.cause)
    world.systemsById[event.systemId]?.let {
        FileLink(it.name, "System", Glyphs.Public) { open(Detail(DetailKind.SYSTEM, it.id)) }
    }
    event.people.mapNotNull { world.peopleById[it] }.forEach {
        FileLink(it.name, it.duty, Glyphs.Badge) { open(Detail(DetailKind.PERSON, it.id)) }
    }
    event.organizations.mapNotNull { world.organizationsById[it] }.forEach {
        FileLink(it.name, "Organisation", Glyphs.Hub) { open(Detail(DetailKind.ORGANIZATION, it.id)) }
    }
}

@Composable
internal fun BodyFile(world: WorldState, body: CelestialBody, open: (Detail) -> Unit) {
    ViewHeading(body.name, body.kind.label)
    FileLink(world.system(body.systemId).name, "Sternensystem", Glyphs.Public) { open(Detail(DetailKind.SYSTEM, body.systemId)) }
    world.bodies.find { it.id == body.parentId }?.let {
        FileLink(it.name, "Zentralkörper", Glyphs.Public) { open(Detail(DetailKind.BODY, it.id)) }
    }
    if (body.reference != null) Caption("Databank · ${body.reference}") else Caption("Szenarioeintrag")
}

@Composable
internal fun EventLink(event: WorldEvent, open: (Detail) -> Unit) =
    FileLink(event.effect, "${event.kind.label} · ${galacticDate(event.hour)}", Glyphs.Article) { open(Detail(DetailKind.EVENT, event.id)) }

@Composable
private fun PositionLink(world: WorldState, position: Position, open: (Detail) -> Unit) {
    val person = world.peopleById[world.appointmentsByPosition[position.id]?.personId]
    FileLink(position.name, person?.name ?: "Frei", Glyphs.Badge) { open(Detail(DetailKind.POSITION, position.id)) }
}

@Composable
internal fun FileLink(
    title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier, open: () -> Unit,
) {
    RepublicRow(title, subtitle.ifBlank { null }, modifier = modifier, icon = icon, onClick = open, trailing = { RowArrow() })
    RepublicHairline()
}

@Composable
private fun FileValue(label: String, value: String) {
    Eyebrow(label, Republic.Muted)
    Text(value, style = MaterialTheme.typography.bodyMedium, color = Republic.Paper)
}

private fun PositionKind.label() = when (this) {
    PositionKind.LEAD -> "Leitung"
    PositionKind.DEPUTY -> "Stellvertretung"
    PositionKind.STAFF -> "Stab / Fachstelle"
}

private fun RelationshipType.label() = when (this) {
    RelationshipType.ACQUAINTANCE -> "Bekanntschaft"
    RelationshipType.FRIEND -> "Freundschaft"
    RelationshipType.CLOSE_FRIEND -> "Enge Freundschaft"
    RelationshipType.PARTNER -> "Partnerschaft"
    RelationshipType.SPOUSE -> "Ehe"
    RelationshipType.FAMILY -> "Familie"
    RelationshipType.COLLEAGUE -> "Zusammenarbeit"
    RelationshipType.RIVAL -> "Rivalität"
    RelationshipType.SUPERVISOR -> "Dienstaufsicht"
}
