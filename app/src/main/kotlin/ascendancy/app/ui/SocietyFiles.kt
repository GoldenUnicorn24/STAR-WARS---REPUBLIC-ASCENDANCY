package ascendancy.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/** What somebody is to the player, in one sentence and without figures. */
private fun bondLine(world: WorldState, person: Person): String { val name = person.name.substringBefore(' '); val mine = world.relationshipsByPerson[world.playerId].orEmpty().find { it.to == person.id }
    val given = world.officialAssignments.lastOrNull { it.companionId == person.id }
    return when {
        world.partnerOf(world.playerId)?.id == person.id -> "Ihr seid ein Paar."
        given?.mentorshipId != null -> if (given.superiorId == world.playerId) "$name lernt bei dir." else "$name ist dir zur Seite gestellt."
        given != null -> if (given.superiorId == world.playerId) "$name ist dir offiziell unterstellt." else "$name ist dir offiziell zugeteilt."
        ChatDesk.supervisors(world).any { it.id == person.id } -> "$name steht in der Befehlskette über dir."
        ChatDesk.staff(world).any { it.id == person.id } -> "$name arbeitet in deinem Stab."
        ChatDesk.familiar(world, person.id) -> "Ihr kennt euch gut."
        mine != null -> "Ihr kennt euch, aber noch nicht gut."
        else -> "Ihr seid euch noch nicht begegnet."
    } }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CharacterFile(world: WorldState, person: Person, model: CampaignViewModel, open: (Detail) -> Unit, part: EntityId? = null) {
    var tab by rememberSaveable(person.id.value) { mutableStateOf(when (part?.value) { "tab.skills" -> "Fähigkeiten"; "tab.career" -> "Laufbahn"; "tab.bonds" -> "Beziehungen"; else -> "Übersicht" }) }
    var compareWithPlayer by rememberSaveable(person.id.value) { mutableStateOf(false) }
    var showInteractionSheet by remember { mutableStateOf(false) }
    var selectedSkill by rememberSaveable(person.id.value) { mutableStateOf(Skill.LEADERSHIP) }
    var showSkillMenu by remember { mutableStateOf(false) }
    var editName by rememberSaveable(person.id.value) { mutableStateOf(person.name) }
    var editGender by rememberSaveable(person.id.value) { mutableStateOf(person.gender) }

    val isPlayer = person.id == world.playerId
    val allegiance = world.allegianceOf(person)
    val accent = allegianceColor(allegiance)
    val memberships = world.membershipsByPerson[person.id].orEmpty()
    val primaryMembership = world.primaryMembership(person.id)
    val primaryRank = world.primaryRank(person.id)
    val primaryOrg = primaryMembership?.let { world.organizationsById[it.organizationId] }
    val activeAppointments = world.activeAppointmentsOf(person.id)
    val activePositions = world.activePositionsOf(person.id)
    val location = world.systemsById[person.locationId].takeIf { Custody.of(world, person.id)?.known(world.hour) != false }
    val age = GalacticCalendar.age(person, world.hour)
    val partner = world.partnerOf(person.id)
    val outgoingToPerson = world.relationshipsByPerson[world.playerId].orEmpty().find { it.to == person.id }
    val incomingFromPerson = world.relationshipsByPerson[person.id].orEmpty().find { it.to == world.playerId }

    val reference = CanonRegister.forPerson(person.id)
    val now = remember(world, person.id) { if (isPlayer || location == null) null else NpcDay.now(world, person.id) }; val feeling = remember(world, person.id) { if (isPlayer || location == null) null else NpcDay.state(world, person.id) }
    val reachable = !isPlayer && ChatDesk.reachable(world, person.id)
    var parting by remember { mutableStateOf(false) }
    var inviting by rememberSaveable(person.id.value) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PersonCover(world, person, listOfNotNull(primaryRank?.name, if (location == null) "Aufenthalt unbekannt" else if (world.travelling(person.id)) "auf Reisen" else location.name).joinToString(" · "),
            activePositions.joinToString(" · ") { it.name }.ifBlank { person.duty }, Modifier.bleed(top = 16.dp), tint = if (allegiance == Allegiance.NEUTRAL) Republic.Metal else accent) {
            if (now != null) Presence(now.doing.replaceFirstChar { it.uppercase() } + (now.freeFrom?.takeIf { now.part != NpcDay.Part.FREE && it > world.hour }?.let { ", frei ab ${ChatDesk.moment(world, it)}" } ?: ""), now.part.tint(), Modifier.padding(top = Os.xs))
        }
        Custody.of(world, person.id)?.takeIf { !isPlayer }?.let { case ->
            FileLink(if (case.known(world.hour)) "In Gewahrsam auf ${world.system(case.systemId).name}" else "Vermisst", "Im Moment nicht erreichbar. Zur Übersicht der Fälle.", Glyphs.WarningAmber, Modifier.testTag("person_custody"), Republic.Amber) { open(Detail(DetailKind.CUSTODY)) }
        }
        if (!isPlayer) {
            Text(bondLine(world, person), Modifier.testTag("person_bond"), style = MaterialTheme.typography.bodyLarge, color = Os.text)
            PrimaryAction("Kontakt aufnehmen", { open(Detail(DetailKind.CHAT, Chats.direct(person.id))) }, Modifier.fillMaxWidth().testTag("person_write"), Glyphs.Article, reachable,
                disabledReason = if (reachable) null else if (person.id in world.captivity) "Nicht zu erreichen. Der Fall steht oben." else "Diese Person kannst du von deiner Stelle aus nicht direkt anschreiben. Lerne sie im Dienst kennen oder frag jemanden aus deinem Stab.")
        }
        // What can be done with this person, side by side. The file below only explains.
        Deeds(if (isPlayer) listOf(Deed("Training", Glyphs.TrendingUp, "own_training") { tab = "Fähigkeiten" }, Deed("Posten", Glyphs.AccountTree, "own_posts") { open(Detail(DetailKind.ORGANIZATIONS)) }, Deed("Privatleben", Glyphs.Home, "own_home") { open(Detail(DetailKind.QUARTERS)) })
        else listOf(
            Deed("Gemeinsam", Glyphs.Calendar, "person_plan", reachable) { open(Detail(DetailKind.PLAN, person.id)) },
            Deed("Interagieren", Glyphs.Handshake, "interact_button", person.id !in world.captivity) { showInteractionSheet = true },
            Deed("Einladen", Glyphs.Home, "person_invite", outgoingToPerson != null && person.id !in world.captivity) { inviting = !inviting },
            Deed(if (compareWithPlayer) "Vergleich an" else "Vergleich", Glyphs.Compare, "person_compare") { compareWithPlayer = !compareWithPlayer; tab = "Fähigkeiten" }))
        if (inviting) InvitePanel(world, model, person.id) { inviting = false }
        if (!isPlayer) Between(world, person, feeling)
    }

    // Single-row horizontally scrollable tabs — ZERO 2-row wrapping!
    ScrollableTabs(
        options = listOf("Übersicht", "Fähigkeiten", "Beziehungen", "Laufbahn"),
        selected = tab,
        onSelect = { tab = it },
        fit = true,
    )

    when (tab) {
        "Übersicht" -> {
            if (!isPlayer) {
                val memories = remember(world, person.id) { ChatDesk.shared(world, person.id).filter { it.note != null }.take(3) }
                val mood = remember(world, person.id) { ChatDesk.mood(world, person.id) }
                Column(Modifier.fillMaxWidth().testTag("person_portrait"), verticalArrangement = Arrangement.spacedBy(Os.s)) {
                    Text(characterWords(person), style = MaterialTheme.typography.bodyLarge, color = Os.text)
                    if (mood != null) Text(mood, style = Os.body, color = Os.quiet)
                    world.home.known[person.id]?.takeIf { it.isNotEmpty() }?.let { Text("Mag ${it.joinToString { i -> i.label }}.", style = Os.body, color = Os.quiet) }
                    memories.forEach { m -> Row(horizontalArrangement = Arrangement.spacedBy(Os.m)) {
                        Text(galacticDate(m.hour), Modifier.width(112.dp), style = Os.note, color = Republic.Metal); Text(m.note.orEmpty().replaceFirstChar { it.uppercase() }, Modifier.weight(1f), style = Os.note, color = Os.text) } }
                }
                HomeDesk.aspiration(world, person.id)?.takeIf { it.open && outgoingToPerson != null }?.let { AimRow(world, it, model) }
            }
            AssignmentRows(world, person.id, open)
            if (!isPlayer) SharedWay(world, person.id, open)

            PostingSection(world, person, model)

            // Dedicated Partnership card if active
            if (partner != null) {
                val pRel = world.relationshipsByPerson[person.id].orEmpty().find { it.to == partner.id }
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Eyebrow("PARTNERSCHAFT", Republic.Rose)
                        Icon(Glyphs.Heart, "Partnerschaft", Modifier.size(16.dp), tint = Republic.Rose)
                    }
                    RepublicRow(
                        title = partner.name,
                        subtitle = buildString {
                            append(partner.duty)
                            if (pRel != null) append(" · Zuneigung ${pRel.affection} · Vertrauen ${pRel.trust}")
                        },
                        leading = {
                            PersonPortrait(world, partner.id, 44)
                        },
                        onClick = { open(Detail(DetailKind.PERSON, partner.id)) },
                        trailing = { RowArrow() },
                    )
                }
            }

            if (!isPlayer) LivingCompanionSection(world, person, model)

            // Active Postings & Mandate
            RepublicSectionHeader("Dienstposten & Mandat", "VERANTWORTUNG")
            if (activePositions.isEmpty()) {
                EmptyStatePanel(
                    Glyphs.Badge,
                    "Kein aktiver Dienstposten",
                    if (isPlayer) "Bewirb dich über Organisationen auf offene Stellen, um Befehlsgewalt zu erlangen."
                    else "Diese Person führt derzeit keinen formellen Dienstposten.",
                )
            } else {
                activePositions.forEach { position ->
                    val org = world.organizationsById.getValue(position.organizationId)
                    val role = world.rolesById[position.roleId]
                    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                        RepublicRow(
                            title = position.name,
                            subtitle = "${org.name} · ${positionKindLabel(position.kind)}" + if (position.coversChildren) " · inkl. untergeordnete Einheiten" else "",
                            leading = { OrganizationEmblem(org, world, size = 40) },
                            onClick = { open(Detail(DetailKind.POSITION, position.id)) },
                            trailing = { RowArrow() },
                        )
                        if (role != null && role.permissions.isNotEmpty()) {
                            Text(
                                "Vollmachten: " + role.permissions.joinToString(" · ", transform = ::permissionLabel),
                                style = MaterialTheme.typography.bodySmall,
                                color = Republic.Muted,
                            )
                        }
                    }
                }
            }

            // Core Strengths preview
            val topSkills = Skill.entries.sortedByDescending { person.skills[it] }.take(3)
            RepublicSectionHeader(
                "Herausragende Kompetenzen",
                "STÄRKENPROFIL",
                trailing = {
                    TextButton(onClick = { tab = "Fähigkeiten" }) { Text("Alle 10") }
                },
            )
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                topSkills.forEachIndexed { idx, skill ->
                    if (idx > 0) RepublicHairline()
                    SkillBarRow(
                        label = skill.label,
                        value = person.skills[skill],
                        detail = skillDescription(skill),
                        accent = accent,
                    )
                }
            }

            Disclosure("Befinden", when { person.condition.health < 45 -> "In Behandlung"; person.condition.stress >= 70 -> "Erschöpft"; person.condition.morale < 40 -> "Niedergeschlagen"; else -> "In guter Verfassung" }, "person_condition") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) { VitalGaugeTile("Gesundheit", person.condition.health, Modifier.weight(1f), suffix = "%"); VitalGaugeTile("Moral", person.condition.morale, Modifier.weight(1f), suffix = "%") }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) { VitalGaugeTile("Stress", person.condition.stress, Modifier.weight(1f), inverted = true, suffix = "%"); VitalGaugeTile("Zufriedenheit", person.condition.satisfaction, Modifier.weight(1f), suffix = "%") }
            }
            if (person.biography.isNotEmpty()) {
                Disclosure("Vorgeschichte", person.biography.last().title, "person_biography", open = isPlayer) {
                    person.biography.forEachIndexed { idx, entry ->
                        TimelineEntryRow(
                            date = "${entry.yearLabel} · ${entry.ageLabel}",
                            category = entry.chapter,
                            categoryColor = accent,
                            title = entry.title,
                            subtitle = entry.summary,
                            isLast = idx == person.biography.lastIndex,
                            onClick = null,
                        )
                    }
                }
            }

            Disclosure("Stammdaten und Ziele", listOfNotNull((if (person.isClone && person.biologicalAge != null) "$age J. chron., ${person.biologicalAge!! + ((age - person.age).coerceAtLeast(0) * 2)} J. biol. (Klon)" else "$age Jahre").takeIf { reference == null }, person.gender.takeIf { it.isNotBlank() },
                (if (reference == null) world.systemsById[person.origin]?.name else reference.confirmedHome)?.let { "aus $it" }, world.factions.find { it.id == person.factionId }?.name, "Kanon".takeIf { person.knownCharacter }).joinToString(" · "), "person_facts") {
                if (primaryOrg != null) FileLink(primaryOrg.name, "Organisation", Glyphs.AccountTree) { open(Detail(DetailKind.ORGANIZATION, primaryOrg.id)) }
                if (reference != null) { Caption(reference.opening); FileLink("Quellenakte", "Kanon und Einordnung für 22 VSY", Glyphs.Article) { open(Detail(DetailKind.CANON_REGISTER, EntityId(reference.key))) } }
                if (person.id == Encounters.companion) world.companionFullBody?.let { FullBodyImage(it, person.name, Modifier.width(144.dp).align(Alignment.CenterHorizontally)) }
                if (location != null) {
                    FileLink(location.name, "Aktueller Standort · ${location.region}", Glyphs.Public, Republic.Blue) {
                        open(Detail(DetailKind.SYSTEM, location.id))
                    }
                    RepublicHairline()
                }
                val originSys = world.systemsById[person.origin]
                if (originSys != null) {
                    FileLink(originSys.name, "Herkunftswelt · ${originSys.region}", Glyphs.Orbit, Republic.Muted) {
                        open(Detail(DetailKind.SYSTEM, originSys.id))
                    }
                }
                val privateAccount = person.accountId?.let { id -> world.accounts.find { it.id == id } }
                if (privateAccount != null) {
                    RepublicHairline()
                    RepublicRow(
                        title = "${number(privateAccount.balance.credits)} Credits",
                        subtitle = "Privatvermögen (getrennt vom Staats- und Organisationsbudget)",
                        icon = Glyphs.Credits,
                        tint = Republic.Mint,
                    )
                }
                if (person.goals.isNotEmpty()) {
                    RepublicHairline()
                    Eyebrow("PERSÖNLICHE ZIELE", Republic.Muted)
                    person.goals.sortedByDescending { it.weight }.forEach { goal ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(goalLabel(goal.kind), style = MaterialTheme.typography.bodyMedium, color = Republic.Paper)
                            Text("Priorität ${goal.weight}", style = MaterialTheme.typography.labelMedium, color = Republic.Blue)
                        }
                    }
                }
            }

            if (world.rules.mode == GameMode.CREATIVE) {
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    Eyebrow("KREATIVMODUS · STAMMDATEN", Republic.Violet)
                    OutlinedTextField(editName, { editName = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Name") }, singleLine = true, shape = Republic.SmallCorner)
                    OutlinedTextField(editGender, { editGender = it.take(24) }, Modifier.fillMaxWidth(), label = { Text("Geschlecht") }, singleLine = true, shape = Republic.SmallCorner)
                    PrimaryAction("Stammdaten sichern", {
                        model.submit { id, actor -> SocietyOrder.EditPerson(id, actor, person.id, editName, person.pronouns, editGender) }
                    }, Modifier.fillMaxWidth(), icon = Glyphs.Save, enabled = !model.busy && editName.trim().length >= 2)
                }
            }
        }

        "Fähigkeiten" -> {
            // The own page is opened to train. That stands first, the figures explain it.
            if (isPlayer) {
                val cooldownLeft = person.lastTrainingHour?.let { (it + 24 - world.hour).coerceAtLeast(0L) } ?: 0L
                val willRest = person.condition.stress > 60 || person.skills[selectedSkill] == 100
                val tooInjured = person.condition.health < 40
                RepublicSectionHeader("Dienstentwicklung", "AUSBILDUNG & ERHOLUNG")
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    Caption(
                        when {
                            tooInjured -> "Gesundheit unter 40 % – Weiterbildung ist derzeit gesperrt."
                            willRest -> "Bei Stress über 60 % oder Maximalwert bewirkt die Einheit automatisch Erholungszeit (-16 Stress)."
                            else -> "Steigert ${selectedSkill.label}, Erfahrung und dienstliche Leistung (+${if (person.skills[Skill.DISCIPLINE] >= 60) 2 else 1}). Abklingzeit: 24 Std."
                        },
                    )
                    Box {
                        SecondaryAction(
                            label = "Schwerpunkt · ${selectedSkill.label} (${person.skills[selectedSkill]})",
                            onClick = { showSkillMenu = true },
                            modifier = Modifier.fillMaxWidth(),
                            icon = Glyphs.TrendingUp,
                        )
                        DropdownMenu(showSkillMenu, { showSkillMenu = false }, containerColor = Republic.Raised) {
                            Skill.entries.forEach { skill ->
                                DropdownMenuItem(
                                    text = { Text("${skill.label} (${person.skills[skill]}/100)", color = Republic.Paper) },
                                    onClick = { selectedSkill = skill; showSkillMenu = false },
                                )
                            }
                        }
                    }
                    PrimaryAction(
                        label = when {
                            cooldownLeft > 0L -> "Wartezeit: ${duration(cooldownLeft)}"
                            willRest -> "Erholungszeit nehmen"
                            else -> "${selectedSkill.label} trainieren"
                        },
                        onClick = { model.submit { id, actor -> SocietyOrder.Train(id, actor, selectedSkill) } },
                        modifier = Modifier.fillMaxWidth().testTag("train_skill"),
                        icon = Glyphs.Check,
                        enabled = !model.busy && cooldownLeft == 0L && !tooInjured,
                    )
                }
            }
            if (!isPlayer) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Caption(if (compareWithPlayer) "Markierung zeigt deine eigenen Werte (${world.player.name})." else "Skala 0–100 · Werte ab 70 sind hervorgehoben.")
                    CompactIconPill(
                        icon = Glyphs.Compare,
                        contentDescription = "Vergleich umschalten",
                        label = if (compareWithPlayer) "Vergleich aktiv" else "Vergleichen",
                        active = compareWithPlayer,
                        onClick = { compareWithPlayer = !compareWithPlayer },
                    )
                }
            } else {
                Caption("Skala 0–100 · Werte ab 70 sind als besondere Stärken markiert.")
            }

            val cmp = if (compareWithPlayer && !isPlayer) world.player.skills else null
            val skillGroups = listOf(
                Triple("Kommando & Gefecht", "MILITÄRISCHE FÜHRUNG", listOf(Skill.LEADERSHIP, Skill.STRATEGY, Skill.TACTICS, Skill.COMBAT)),
                Triple("Politik, Diplomatie & Wirtschaft", "EINFLUSS & RESSOURCEN", listOf(Skill.DIPLOMACY, Skill.POLITICS, Skill.ECONOMICS)),
                Triple("Stab, Analyse & Disziplin", "ORGANISATION & VERLÄSSLICHKEIT", listOf(Skill.ADMINISTRATION, Skill.INTELLIGENCE, Skill.DISCIPLINE)),
            )

            skillGroups.forEach { (title, eyebrow, skills) ->
                RepublicSectionHeader(title, eyebrow)
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    skills.forEachIndexed { index, skill ->
                        if (index > 0) RepublicHairline()
                        SkillBarRow(
                            label = skill.label,
                            value = person.skills[skill],
                            detail = skillDescription(skill),
                            comparisonValue = cmp?.get(skill),
                            accent = accent,
                        )
                    }
                }
            }

            // Personality clearly separated from skills
            RepublicSectionHeader("Persönlichkeitsprofil", "CHARAKTERMERKMALE")
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                val traits = listOf(
                    "Ehrgeiz" to person.personality.ambition,
                    "Loyalität" to person.personality.loyalty,
                    "Empathie" to person.personality.empathy,
                    "Mut" to person.personality.courage,
                    "Integrität" to person.personality.integrity,
                    "Risikobereitschaft" to person.personality.risk,
                    "Durchsetzungsvermögen" to person.personality.assertiveness,
                )
                traits.forEachIndexed { idx, (label, value) ->
                    if (idx > 0) RepublicHairline()
                    SkillBarRow(
                        label = label,
                        value = value,
                        accent = Republic.Amber,
                        highlightThreshold = 75,
                    )
                }
            }

        }

        "Beziehungen" -> {
            if (!isPlayer) {
                val own = outgoingToPerson
                val theirs = incomingFromPerson
                val cooldownLeft = own?.let { (it.cooldownUntil - world.hour).coerceAtLeast(0L) } ?: 0L
                OsSection("Wie es zwischen euch steht")
                if (own == null && theirs == null) Caption("Ihr kennt euch noch nicht. Schreib oder sprich mit ${person.name.substringBefore(' ')}, dann beginnt hier etwas.")
                else Column(Modifier.testTag("bond_words")) {
                    // What the other one feels is what counts. What the player feels nobody has to be told.
                    val t = theirs ?: own!!
                    Word("Vertrauen", bondWord(0, t.trust), bondStep(t.trust)); Word("Zuneigung", bondWord(1, maxOf(t.sympathy, t.affection)), bondStep(maxOf(t.sympathy, t.affection)), tint = Republic.Rose)
                    Word("Achtung", bondWord(2, t.respect), bondStep(t.respect), tint = Republic.Periwinkle); Word("Verlässlichkeit", bondWord(3, t.loyalty), bondStep(t.loyalty), tint = Republic.Mint)
                    if (t.rivalry >= 20) Word("Spannung", bondWord(4, t.rivalry), bondStep(t.rivalry), tint = Republic.Red)
                }
                ChatDesk.mood(world, person.id)?.let { FactLine("Stimmung", it) }
                if (cooldownLeft > 0L) Caption("Nächste Interaktion möglich in ${duration(cooldownLeft)}.", color = Republic.Amber)
                val couple = ChatDesk.partner(world, person.id); val apart = world.home.distance[person.id]?.takeIf { it > world.hour }
                if (couple || own != null) FlowRow {
                    if (apart != null) Caption("Ihr haltet Abstand bis ${galacticDate(apart)}. Niemand meldet sich von sich aus.")
                    else if (own != null) QuietAction("Zwei Wochen Abstand", !model.busy, Modifier.testTag("bond_distance")) { model.submit { id, actor -> HomeOrder.Distance(id, actor, person.id, 2) } }
                    if (couple) QuietAction("Trennung aussprechen", !model.busy, Modifier.testTag("bond_part")) { parting = true }
                }
                if (parting) AlertDialog(onDismissRequest = { parting = false }, title = { Text("Dich von ${person.name.substringBefore(' ')} trennen?") }, text = { Text("Die Partnerschaft endet, ein gemeinsames Zuhause auch. Ihr könnt euch später wieder annähern, aber es braucht Zeit.") }, containerColor = Republic.Raised,
                    confirmButton = { TextButton({ parting = false; model.submit { id, actor -> HomeOrder.Part(id, actor, person.id, true) } }, Modifier.testTag("bond_part_yes")) { Text("Trennen", color = Os.danger) } }, dismissButton = { TextButton({ parting = false }) { Text("Zurück") } })
            }

            val shared = if (isPlayer) emptyList() else ChatDesk.shared(world, person.id)
            if (shared.isNotEmpty()) {
                RepublicSectionHeader("Was ihr erlebt habt", if (shared.size == 1) "1 ERINNERUNG" else "${shared.size} ERINNERUNGEN")
                RepublicPanel(Modifier.fillMaxWidth().testTag("shared_memories"), color = Republic.Base) {
                    shared.take(8).forEachIndexed { index, memory ->
                        if (index > 0) RepublicHairline()
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(memory.note?.replaceFirstChar { it.uppercase() } ?: when { memory.impact < 0 -> "Ein Streit oder eine Enttäuschung"; memory.event == EventKind.RELATIONSHIP -> "Zeit füreinander"; else -> memory.event.label }, style = Os.body, color = Os.text)
                            Text(listOfNotNull(timestamp(memory.hour).substringBefore(" ·"), memory.placeId?.let { world.systemsById[it]?.name }, "Wichtig".takeIf { memory.milestone }).joinToString(" · "), style = Os.note, color = if (memory.impact < 0) Os.warning else Os.quiet)
                        }
                    }
                }
            }

            if (partner != null) {
                val pRel = world.relationshipsByPerson[person.id].orEmpty().find { it.to == partner.id }
                val reverseRel = world.relationshipsByPerson[partner.id].orEmpty().find { it.to == person.id }
                RepublicSectionHeader("Partnerschaft", "PERSÖNLICHE BINDUNG")
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    RepublicRow(
                        title = partner.name,
                        subtitle = "${partner.duty} · ${world.systemsById[partner.locationId]?.name.orEmpty()}",
                        leading = { PersonPortrait(world, partner.id, 48) },
                        onClick = { open(Detail(DetailKind.PERSON, partner.id)) },
                        trailing = { RowArrow() },
                    )
                    if (pRel != null || reverseRel != null) {
                        Caption("Links · ${person.name} → ${partner.name}\nRechts · ${partner.name} → ${person.name}")
                        RelationshipAxisBar("Zuneigung", pRel?.affection ?: 0, reverseRel?.affection ?: 0, Republic.Rose)
                        RelationshipAxisBar("Vertrauen", pRel?.trust ?: 0, reverseRel?.trust ?: 0, Republic.Blue)
                    }
                }
            }

            val contacts = world.relationshipsByPerson[person.id].orEmpty()
                .sortedByDescending { it.trust + it.sympathy + it.respect + it.affection }
            RepublicSectionHeader("Kontakte & Netzwerk", "${contacts.size} VERBINDUNGEN")
            if (contacts.isEmpty()) {
                EmptyStatePanel(
                    Glyphs.Handshake,
                    "Keine eingetragenen Beziehungen",
                    "Öffne Personalakten aus deiner Organisation oder demselben System, um Kontakt aufzunehmen.",
                )
            } else {
                contacts.forEach { rel ->
                    val other = world.peopleById[rel.to] ?: return@forEach
                    val otherOrg = world.primaryMembership(other.id)?.let { world.organizationsById[it.organizationId]?.name }
                    val kind = rel.types.maxByOrNull(::closeness)
                    OsRow(other.name, listOfNotNull(kind?.let(::relationshipTypeLabel), otherOrg ?: other.duty).joinToString(" · "), state = bondWord(0, rel.trust), tint = if (rel.rivalry >= 40) Os.danger else Os.quiet, lead = { PersonPortrait(world, other.id, 44) }) { open(Detail(DetailKind.PERSON, other.id)) }
                }
            }
        }

        "Laufbahn" -> {
            // Career Header & Service Summary
            val serviceDays = primaryMembership?.let { ((world.hour - it.joinedHour) / GalacticCalendar.DAY).coerceAtLeast(0L) } ?: 0L
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Eyebrow("DIENSTGRAD", trackAccent(primaryRank?.track))
                    if (primaryRank != null) {
                        RankPlaque(primaryRank.level, trackAccent(primaryRank.track), primaryRank.name, compact = true)
                    }
                }
                Text(
                    primaryRank?.let { "${trackLabel(it.track)} · Stufe ${it.level}" } ?: "Ohne formellen Dienstgrad",
                    style = MaterialTheme.typography.titleMedium,
                    color = Republic.Paper,
                )
                CompactMetricStrip(
                    listOf(
                        Triple("DIENSTZEIT", "$serviceDays Tg.", Republic.Paper),
                        Triple("ERFAHRUNG", person.condition.experience.toString(), Republic.Blue),
                        Triple("LEISTUNG", primaryMembership?.assessment?.toString() ?: "—", Republic.Mint),
                    ),
                )
            }

            // Rank vs. Position vs. Command Authority distinction
            val directPermissions = activeAppointments.flatMap { world.rolesById[it.roleId]?.permissions.orEmpty() }.toSet()
            val delegated = world.delegations.filter { it.granteeId == person.id && world.hour in it.startsHour until it.endsHour }
            RepublicSectionHeader("Rang, Posten & Befehlsgewalt", "KOMPETENZTRENNUNG")
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                Caption("Dienstgrad bestimmt die Beförderungsreife, der Dienstposten verleiht das Mandat und Vollmachten regeln konkrete Befehle.")
                RepublicHairline()
                Text(
                    "Aktive Befugnisse: " + if (directPermissions.isEmpty()) "Keine operativen Befehlsrechte"
                    else directPermissions.joinToString(" · ", transform = ::permissionLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (directPermissions.isEmpty()) Republic.Muted else Republic.Mint,
                )
                if (delegated.isNotEmpty()) {
                    Text(
                        "Übertragene Vollmachten: " + delegated.joinToString(" · ") {
                            "${permissionLabel(it.permission)} (bis ${timestamp(it.endsHour)})"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Republic.Blue,
                    )
                }
            }

            // Promotion Prerequisites Checklist for Next Rank
            if (primaryRank != null && primaryMembership != null) {
                val nextRank = world.ranks.find { it.track == primaryRank.track && it.level == primaryRank.level + 1 }
                if (nextRank != null) {
                    val heldHours = (world.hour - primaryMembership.joinedHour).coerceAtLeast(0L)
                    val matchingOpenPositions = world.positions.filter { pos ->
                        pos.requiredRankId == nextRank.id && pos.id !in world.appointmentsByPosition
                    }
                    val recCount = world.recommendations.count { rec ->
                        rec.candidateId == person.id && world.positionsById[rec.positionId]?.requiredRankId == nextRank.id
                    }
                    RepublicSectionHeader("Voraussetzungen · ${nextRank.name}", "NÄCHSTER DIENSTGRAD")
                    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                        if (world.rules.freeAppointments) {
                            StatusBadge("Kreativmodus: Freie Ernennungen aktiv", Republic.Violet)
                        }
                        RequirementCheckRow(
                            label = "Dienstzeit",
                            detail = "${duration(heldHours)} von ${duration(nextRank.serviceHours)}",
                            met = world.rules.freeAppointments || heldHours >= nextRank.serviceHours,
                        )
                        RequirementCheckRow(
                            label = "Erfahrung",
                            detail = "${person.condition.experience} von ${nextRank.experience} Punkten",
                            met = world.rules.freeAppointments || person.condition.experience >= nextRank.experience,
                        )
                        RequirementCheckRow(
                            label = "Dienstliche Leistung",
                            detail = "${primaryMembership.assessment} von ${nextRank.assessment} Punkten",
                            met = world.rules.freeAppointments || primaryMembership.assessment >= nextRank.assessment,
                        )
                        if (nextRank.recommendations > 0) {
                            RequirementCheckRow(
                                label = "Empfehlungen",
                                detail = "$recCount von ${nextRank.recommendations} erforderlich",
                                met = world.rules.freeAppointments || recCount >= nextRank.recommendations,
                            )
                        }
                        if (matchingOpenPositions.isNotEmpty()) {
                            RepublicHairline()
                            Eyebrow("OFFENE STELLEN FÜR ${nextRank.name.uppercase()}", Republic.Blue)
                            matchingOpenPositions.take(3).forEach { pos ->
                                val org = world.organizationsById.getValue(pos.organizationId)
                                FileLink(pos.name, org.name, Glyphs.Award, Republic.Blue) {
                                    open(Detail(DetailKind.POSITION, pos.id))
                                }
                            }
                        }
                    }
                }
            }

            // Superiors & Subordinates
            val superiorPeople = activePositions.mapNotNull { pos ->
                world.organizationsById[pos.organizationId]?.parentId
            }.flatMap { parentOrgId ->
                world.positions.filter { it.organizationId == parentOrgId && it.kind == PositionKind.LEAD }
                    .mapNotNull { world.appointmentsByPosition[it.id]?.personId }
            }.distinct().filter { it != person.id }.mapNotNull { world.peopleById[it] }

            val subordinatePeople = activePositions.filter { it.kind == PositionKind.LEAD || it.coversChildren }
                .flatMap { pos ->
                    world.organizations.filter { it.parentId == pos.organizationId || it.id == pos.organizationId }
                        .flatMap { org ->
                            world.positions.filter { it.organizationId == org.id && it.id != pos.id }
                                .mapNotNull { world.appointmentsByPosition[it.id]?.personId }
                        }
                }.distinct().filter { it != person.id }.mapNotNull { world.peopleById[it] }

            if (superiorPeople.isNotEmpty() || subordinatePeople.isNotEmpty()) {
                RepublicSectionHeader("Befehlskette", "VORGESETZTE & UNTERGEBENE")
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    if (superiorPeople.isNotEmpty()) {
                        Eyebrow("VORGESETZTE", Republic.Muted)
                        superiorPeople.take(4).forEach { sup ->
                            PersonCompactLink(world, sup, open)
                        }
                    }
                    if (superiorPeople.isNotEmpty() && subordinatePeople.isNotEmpty()) RepublicHairline()
                    if (subordinatePeople.isNotEmpty()) {
                        Eyebrow("UNTERSTELLTE FÜHRUNGSKRÄFTE (${subordinatePeople.size})", Republic.Muted)
                        subordinatePeople.take(6).forEach { sub ->
                            PersonCompactLink(world, sub, open)
                        }
                    }
                }
            }

            // Open Applications
            val openApps = world.applications.filter { it.personId == person.id }
            if (openApps.isNotEmpty()) {
                RepublicSectionHeader("Laufende Bewerbungen", "${openApps.size} AKTIV")
                openApps.forEach { app ->
                    val pos = world.positionsById[app.positionId] ?: return@forEach
                    val org = world.organizationsById[pos.organizationId]
                    FileLink(pos.name, "${org?.name.orEmpty()} · eingereicht ${timestamp(app.hour)}", Glyphs.Badge, Republic.Amber) {
                        open(Detail(DetailKind.POSITION, pos.id))
                    }
                }
            }

            // Interactive Career Timeline
            val careerEvents = world.chronicle.searchable().filter { person.id in it.people }.take(15)
            RepublicSectionHeader("Karrierechronik", "${careerEvents.size} EINTRÄGE")
            if (careerEvents.isEmpty()) {
                EmptyStatePanel(
                    Glyphs.History,
                    "Noch keine Laufbahneinträge",
                    "Bewerbungen, Ernennungen, Beförderungen und Weiterbildungen erscheinen chronologisch in dieser Zeitleiste.",
                )
            } else {
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    careerEvents.forEachIndexed { idx, event ->
                        TimelineEntryRow(
                            date = galacticDate(event.hour),
                            category = event.kind.label,
                            categoryColor = eventKindColor(event.kind),
                            title = event.effect,
                            subtitle = event.cause,
                            isLast = idx == careerEvents.lastIndex,
                            onClick = { open(Detail(DetailKind.EVENT, event.id)) },
                        )
                    }
                }
            }
        }
    }

    // RepublicOS 4.0 Premium Decision Sheet: Persönliche Interaktion (single-layer, never nested!)
    if (showInteractionSheet && !isPlayer) {
        val own = outgoingToPerson
        val theirs = incomingFromPerson
        val cooldownLeft = own?.let { (it.cooldownUntil - world.hour).coerceAtLeast(0L) } ?: 0L
        val sameLocation = world.together(world.playerId, person.id)
        val hasContact = own != null
        var chosenInteraction by remember { mutableStateOf(Interaction.entries.first()) }
        val chosenLock = interactionLockReason(chosenInteraction, cooldownLeft, sameLocation, hasContact, own, theirs)
        val chosenEnabled = !model.busy && chosenLock == null

        PremiumDecisionSheet(
            eyebrow = "ENTSCHEIDUNG · PERSÖNLICHE INTERAKTION",
            title = person.name,
            eyebrowColor = accent,
            onDismiss = { showInteractionSheet = false },
            confirmLabel = "${chosenInteraction.label} ausführen",
            confirmIcon = Glyphs.Handshake,
            confirmEnabled = chosenEnabled,
            confirmDisabledReason = chosenLock,
            onConfirm = {
                model.submit { id, actor -> SocietyOrder.Interact(id, actor, person.id, chosenInteraction) }
                showInteractionSheet = false
            },
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PersonPortrait(world, person.id, 48)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(activePositions.firstOrNull()?.name ?: person.duty, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
                    Caption(if (sameLocation) "Gemeinsamer Standort: ${location?.name.orEmpty()}" else "Standort: ${location?.name.orEmpty()} (anderes System)")
                }
                FactionEmblem(allegiance, size = 24)
            }
            if (cooldownLeft > 0L) {
                StatusBadge("Abklingzeit aktiv: ${duration(cooldownLeft)}", Republic.Amber)
            }
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                val adults = GalacticCalendar.age(world.player, world.hour) >= 18 && age >= 18
                Interaction.entries.filter { it != Interaction.PARTNERSHIP || world.circle != CircleMode.NONE && adults }.forEach { interaction ->
                    val lockReason = interactionLockReason(interaction, cooldownLeft, sameLocation, hasContact, own, theirs)
                    val selected = interaction == chosenInteraction
                    val available = lockReason == null
                    Surface(
                        onClick = { chosenInteraction = interaction },
                        shape = Republic.SmallCorner,
                        color = when {
                            selected && available -> Republic.Blue.copy(alpha = 0.16f)
                            selected -> Republic.AmberDim.copy(alpha = 0.65f)
                            available -> Republic.Oled.copy(alpha = 0.62f)
                            else -> Republic.Oled.copy(alpha = 0.38f)
                        },
                        border = BorderStroke(
                            width = if (selected) 1.15.dp else 0.75.dp,
                            color = when {
                                selected && available -> Republic.Blue
                                selected -> Republic.Amber
                                else -> Republic.Hairline
                            },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    interaction.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (available) Republic.Paper else Republic.Muted,
                                )
                                Text(
                                    if (available) "Wartezeit ${duration(interaction.cooldown)}" else "Gesperrt",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (available) Republic.Muted else Republic.Amber,
                                )
                            }
                            Text(
                                lockReason ?: interactionDescription(interaction),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (lockReason != null) Republic.Amber else Republic.Muted,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The words for what lies between two people. The figures stay in the simulation. */
internal fun bondStep(v: Int) = when { v >= 80 -> 5; v >= 60 -> 4; v >= 40 -> 3; v >= 20 -> 2; v > 0 -> 1; else -> 0 }
internal fun bondWord(axis: Int, v: Int): String = when (axis) {
    0 -> listOf("keines", "vorsichtig", "beginnt", "verlässlich", "tief", "blind"); 1 -> listOf("keine", "höflich", "freundlich", "herzlich", "sehr nah", "innig"); 2 -> listOf("keine", "gering", "anerkannt", "geachtet", "hoch", "bewundert")
    3 -> listOf("offen", "ungewiss", "auf Probe", "steht zu dir", "treu", "unverbrüchlich"); else -> listOf("keine", "leicht", "spürbar", "deutlich", "stark", "offen feindlich") }[bondStep(v)]

/** What the two are to each other, how the other one is and why, when they last spoke, and what would be the next step. */
@Composable
private fun Between(world: WorldState, person: Person, feeling: NpcDay.State?) {
    val bond = world.relationshipsByPerson[world.playerId].orEmpty().find { it.to == person.id }; val back = world.relationshipsByPerson[person.id].orEmpty().find { it.to == world.playerId }
    val kind = bond?.types?.maxByOrNull(::closeness); val last = listOfNotNull(bond?.lastInteractionHour, world.chats.find { it.id == Chats.direct(person.id) }?.last?.hour).maxOrNull()
    val duty = Bonds.dependence(world, world.playerId, person.id); val apart = world.home.distance[person.id]?.takeIf { it > world.hour }
    val next = when {
        person.id in world.captivity -> "Zurzeit nicht erreichbar."
        apart != null -> "Abstand bis ${galacticDate(apart)}. Das gilt."
        world.rendezvous.any { it.personId == person.id } -> world.rendezvous.first { it.personId == person.id }.let { "Verabredet: ${it.what}, ${ChatDesk.moment(world, it.hour)}." }
        world.servicePlan.open.any { it.personId == person.id } -> world.servicePlan.open.first { it.personId == person.id }.let { "Gemeinsamer Dienst: ${it.kind.label}, ${ChatDesk.moment(world, it.hour)}." }
        bond == null -> if (ChatDesk.reachable(world, person.id)) "Schreib eine erste Nachricht." else "Lernt euch kennen, wenn ihr am selben Ort seid."
        ChatDesk.hurt(world, person) -> "Etwas steht zwischen euch. Sprich es an."
        last == null -> "Ihr habt noch nicht miteinander gesprochen."
        world.hour - last > 10 * 24 -> "Ihr habt lange nicht gesprochen."
        !world.together(world.playerId, person.id) -> "Halte Kontakt, bis ihr euch wiederseht."
        else -> "Ihr seid am selben Ort. Gute Zeit für etwas Gemeinsames."
    }
    Column(Modifier.fillMaxWidth().testTag("between")) {
        Row(Modifier.fillMaxWidth().padding(vertical = Os.xs), horizontalArrangement = Arrangement.spacedBy(Os.l)) {
            Column(Modifier.weight(1f)) { Text("Für dich", style = Os.note, color = Os.quiet); Text(kind?.let { tieLabel(world, person.id, it) } ?: "Noch fremd", style = MaterialTheme.typography.titleMedium, color = if (kind in setOf(RelationshipType.PARTNER, RelationshipType.SPOUSE)) Republic.Rose else Os.text) }
            Column(Modifier.weight(1f)) { Text("Vertrauen", style = Os.note, color = Os.quiet); Text(if (back == null) "–" else bondWord(0, back.trust).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleMedium, color = Os.text) }
            Column(Modifier.weight(1f)) { Text("Zuletzt", style = Os.note, color = Os.quiet); Text(last?.let { ago(world.hour - it) } ?: "Noch nie", style = MaterialTheme.typography.titleMedium, color = Os.text) }
        }
        if (feeling != null && feeling.feeling != NpcDay.Feeling.EVEN && bond != null) Text("${feeling.feeling.label}: ${feeling.why}", Modifier.padding(top = Os.xs), style = Os.body, color = Os.text)
        Text(next, Modifier.padding(top = Os.xs).testTag("between_next"), style = Os.body, color = Republic.Blue)
        if (duty != null && kind != null) Text(duty, Modifier.padding(top = Os.xs), style = Os.note, color = Os.quiet)
    }
}
private fun ago(hours: Long) = when { hours < 1 -> "Gerade eben"; hours < 24 -> "Vor $hours Std."; hours < 48 -> "Gestern"; hours < 60 * 24 -> "Vor ${hours / 24} Tagen"; else -> "Vor ${hours / 24 / 30} Mon." }

@Composable
internal fun OrganizationDirectory(world: WorldState, model: CampaignViewModel, open: (Detail) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var viewMode by rememberSaveable { mutableStateOf("Für dich") }
    var showFoundForm by rememberSaveable { mutableStateOf(false) }
    var newName by rememberSaveable { mutableStateOf("") }
    val own = remember(world) { world.membershipsByPerson[world.playerId].orEmpty().map { it.organizationId } }
    // Open is the way down to the own places. Everything else unfolds by touch.
    val defaultExpanded = remember(world.organizations) { own.flatMap { id -> generateSequence(world.organizationsById[id]) { o -> o.parentId?.let { world.organizationsById[it] } }.map { it.id.value }.toList() }.toSet() }
    var expandedIds by rememberSaveable { mutableStateOf(defaultExpanded.toList()) }
    val expandedSet = expandedIds.toSet()

    fun toggleExpanded(id: EntityId) {
        // Read the state itself. expandedSet belongs to the composition that created this function.
        expandedIds = if (id.value in expandedIds) expandedIds - id.value else expandedIds + id.value
    }

    val openVacanciesTotal = world.positions.count { it.id !in world.appointmentsByPosition }
    val canFound = CareerRules.canFound(world, world.playerId)
    val childrenByParent = remember(world.organizations) { world.organizations.groupBy { it.parentId } }

    CompactMetricStrip(
        listOf(
            Triple("Organisationen", world.organizations.size.toString(), Republic.Paper),
            Triple("Offene Stellen", openVacanciesTotal.toString(), Republic.Paper),
            Triple("Personen", world.people.size.toString(), Republic.Paper),
        ),
    )

    ScrollableTabs(
        options = listOf("Für dich", "Hierarchie", "Alle Organisationen"),
        selected = viewMode,
        onSelect = { viewMode = it },
    )

    OutlinedTextField(
        value = query,
        onValueChange = { query = it.take(48) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("Organisation suchen") },
        leadingIcon = { Icon(Glyphs.Search, null, tint = Republic.Muted) },
        trailingIcon = if (query.isNotEmpty()) {
            { IconButton({ query = "" }) { Icon(Glyphs.Close, "Leeren", Modifier.size(18.dp)) } }
        } else null,
        singleLine = true,
        shape = Republic.SmallCorner,
    )

    if (query.isNotBlank() || viewMode == "Alle Organisationen") {
        val matches = world.organizations.filter {
            query.isBlank() || it.name.contains(query.trim(), true) || it.description.contains(query.trim(), true)
        }
        if (matches.isEmpty()) {
            EmptyStatePanel(Glyphs.AccountTree, "Keine Organisation gefunden", "Passe den Suchbegriff an.")
        } else {
            matches.forEach { org ->
                OrganizationListRow(world, org, depth = 0, hasChildren = false, expanded = false, onToggle = {}, open = open)
            }
        }
    } else if (viewMode == "Für dich") {
        val fitting = remember(world) { CareerRules.openings(world) }
        Column { OsSection("Hier gehörst du dazu")
            if (own.isEmpty()) Caption("Du gehörst noch keiner Organisation an. Unter „Alle Organisationen“ findest du, wer auf deiner Seite Leute aufnimmt.")
            own.mapNotNull { world.organizationsById[it] }.forEach { org -> OrganizationListRow(world, org, depth = 0, hasChildren = false, expanded = false, onToggle = {}, open = open) } }
        Column(Modifier.testTag("fitting_posts")) { OsSection("Offene Stellen für dich", note = if (fitting.isEmpty()) null else "${fitting.size}")
            if (fitting.isEmpty()) Caption("Im Moment wäre keine freie Stelle ein Schritt nach vorn, für den du alles mitbringst. Was dir zur nächsten Beförderung fehlt, steht unter Karriere.")
            fitting.take(8).forEach { post -> OsRow(post.name, world.organizationsById.getValue(post.organizationId).name, state = "Bewerben", tint = Os.good, lead = { SignThumb(Glyphs.Badge) }) { open(Detail(DetailKind.POSITION, post.id)) } } }
    } else {
        // Interactive expandable hierarchical organization tree
        val roots = childrenByParent[null].orEmpty()
        RepublicSectionHeader("Befehls- & Organisationsstruktur", "AUFKLAPPBARE HIERARCHIE")
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
            roots.forEachIndexed { idx, root ->
                if (idx > 0) RepublicHairline(Modifier.padding(vertical = 4.dp))
                OrganizationTreeBranch(
                    world = world,
                    org = root,
                    depth = 0,
                    childrenByParent = childrenByParent,
                    expandedSet = expandedSet,
                    onToggle = ::toggleExpanded,
                    open = open,
                )
            }
        }
    }

    // Found new organization via RepublicOS 4.0 Premium Decision Sheet (ownership & leadership separated)
    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Eyebrow("EIGENGRÜNDUNG", Republic.Blue)
                Text("Eigene Organisation gründen", style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                Caption("Eigentum und operative Führung bleiben getrennt verwaltbar.")
            }
        }
        PremiumSecondaryButton(
            label = "Gründung vorbereiten (${number(CareerRules.FOUNDING_CREDITS)} Cr)",
            onClick = { showFoundForm = true },
            icon = Glyphs.Add,
            enabled = !model.busy && canFound,
            disabledReason = if (!canFound) "Erfordert ein Mandat zur Organisationsgründung oder Kreativmodus-Freigabe." else null,
            modifier = Modifier.fillMaxWidth().testTag("found_organization_open"),
        )
    }

    if (showFoundForm) {
        val creditsAfter = world.account.balance.credits - CareerRules.FOUNDING_CREDITS
        val hasBudget = world.rules.unlimitedResources || creditsAfter >= 0L
        val nameOk = newName.trim().length >= 3
        PremiumDecisionSheet(
            eyebrow = "ENTSCHEIDUNG · EIGENGRÜNDUNG",
            title = "Neue Organisation gründen",
            onDismiss = { showFoundForm = false },
            confirmLabel = "Organisation gründen (${number(CareerRules.FOUNDING_CREDITS)} Cr)",
            confirmIcon = Glyphs.Add,
            confirmEnabled = !model.busy && canFound && hasBudget && nameOk,
            confirmDisabledReason = when {
                !canFound -> "Für eine Gründung fehlt die erforderliche Vollmacht."
                !hasBudget -> "Es fehlen ${number(-creditsAfter)} Credits auf dem Dienstkonto."
                !nameOk -> "Gib einen Namen mit mindestens 3 Zeichen ein."
                else -> null
            },
            onConfirm = {
                model.submit { id, actor -> SocietyOrder.Found(id, actor, newName) }
                newName = ""
                showFoundForm = false
            },
        ) {
            CompactMetricStrip(
                listOf(
                    Triple("KOSTEN", "${number(CareerRules.FOUNDING_CREDITS)} Cr", Republic.Blue),
                    Triple("RESTBUDGET", if (world.rules.unlimitedResources) "Unbegrenzt" else "${number(creditsAfter)} Cr", if (hasBudget) Republic.Mint else Republic.Amber),
                    Triple("RECHTE", "Eigentum & Stab", Republic.Paper),
                ),
            )
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it.take(48) },
                modifier = Modifier.fillMaxWidth().testTag("found_organization_name"),
                label = { Text("Name der neuen Organisation") },
                placeholder = { Text("z. B. Kernsektor-Logistikverband") },
                singleLine = true,
                shape = Republic.SmallCorner,
            )
            Caption("Du wirst als Eigentümer eingetragen. Operative Führungsstellen und Vollmachten lassen sich anschließend eigenständig besetzen.")
        }
    }
}

@Composable
private fun OrganizationTreeBranch(
    world: WorldState,
    org: Organization,
    depth: Int,
    childrenByParent: Map<EntityId?, List<Organization>>,
    expandedSet: Set<String>,
    onToggle: (EntityId) -> Unit,
    open: (Detail) -> Unit,
) {
    val children = childrenByParent[org.id].orEmpty()
    val expanded = org.id.value in expandedSet
    OrganizationListRow(
        world = world,
        org = org,
        depth = depth,
        hasChildren = children.isNotEmpty(),
        expanded = expanded,
        onToggle = { onToggle(org.id) },
        open = open,
    )
    if (expanded && children.isNotEmpty()) {
        children.forEach { child ->
            OrganizationTreeBranch(world, child, depth + 1, childrenByParent, expandedSet, onToggle, open)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun OrganizationListRow(
    world: WorldState,
    org: Organization,
    depth: Int,
    hasChildren: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    open: (Detail) -> Unit,
) {
    val openQuick = LocalQuickActionOpener.current
    val members = world.memberships.count { it.organizationId == org.id }
    val positions = world.positions.filter { it.organizationId == org.id }
    val openPositions = positions.count { it.id !in world.appointmentsByPosition }
    val lead = positions.singleOrNull { it.kind == PositionKind.LEAD }?.let { world.appointmentsByPosition[it.id]?.personId }?.let { world.peopleById[it] }
    val playerCommands = world.hasAuthority(world.playerId, org.id, Permission.APPOINT) ||
        org.ownerPersonId == world.playerId ||
        lead?.id == world.playerId
    val indent = (depth * 10).dp.coerceAtMost(30.dp)
    val accent = organizationAccent(org, world)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indent)
            .clip(Republic.SmallCorner)
            .combinedClickable(
                role = Role.Button,
                onClick = { open(Detail(DetailKind.ORGANIZATION, org.id)) },
                onLongClick = { openQuick(QuickTarget.OrganizationTarget(org.id)) },
            )
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (depth > 0) {
            Box(Modifier.width(2.dp).height(26.dp).background(accent.copy(alpha = 0.45f), Republic.Pill))
        }
        OrganizationEmblem(org, world, size = if (depth == 0) 40 else 34)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                org.name,
                style = if (depth == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                color = Republic.Paper,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (playerCommands) {
                    Text(
                        "KOMMANDO",
                        style = MaterialTheme.typography.labelSmall,
                        color = Republic.Mint,
                        modifier = Modifier
                            .clip(Republic.Pill)
                            .background(Republic.MintDim)
                            .padding(horizontal = 6.dp, vertical = 1.5.dp),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Text(
                    buildString {
                        append("$members Mitgl.")
                        if (openPositions > 0) append(" · $openPositions offen")
                        if (lead != null) append(" · ${lead.name}")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (openPositions > 0) Republic.Amber else Republic.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (hasChildren) {
            IconButton(
                onClick = onToggle,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    if (expanded) Glyphs.ExpandLess else Glyphs.ExpandMore,
                    if (expanded) "Unterorganisationen einklappen" else "Unterorganisationen aufklappen",
                    Modifier.size(18.dp),
                    tint = Republic.Muted,
                )
            }
        } else {
            RowArrow()
        }
    }
}

/** How many rows of one kind stand on a page before the rest waits behind a line. */
private const val SHORT = 4

/** The first thing on the page: what the player is here, or what they could become. */
@Composable
private fun OrganizationPlace(world: WorldState, organization: Organization, positions: List<Position>, open: (Detail) -> Unit, show: (String) -> Unit) {
    val member = world.membershipsByPerson[world.playerId].orEmpty().find { it.organizationId == organization.id }
    val posts = positions.filter { world.appointmentsByPosition[it.id]?.personId == world.playerId }
    val free = remember(world, organization.id) { CareerRules.openings(world, organization.id) }
    Column(Modifier.testTag("organization_place")) {
        OsSection("Du und diese Organisation")
        when {
            posts.isNotEmpty() -> posts.forEach { OsRow(it.name, listOfNotNull(world.ranksById[member?.rankId]?.name, member?.let { m -> "Beurteilung ${m.assessment}" }).joinToString(" · "), state = "Dein Posten", tint = Os.good, lead = { SignThumb(Glyphs.Badge) }) { open(Detail(DetailKind.POSITION, it.id)) } }
            member != null -> Text("Du gehörst dazu" + (world.ranksById[member.rankId]?.name?.let { " als $it" } ?: "") + ", hast hier aber keinen Posten.", style = Os.body, color = Os.text)
            organization.factionId != world.player.factionId -> Text("Diese Organisation gehört zu einer anderen Seite.", style = Os.body, color = Os.quiet)
            else -> Text("Du gehörst nicht dazu. Aufgenommen wirst du von ihrer Leitung.", style = Os.body, color = Os.quiet)
        }
        if (free.isNotEmpty()) OsRow(if (free.size == 1) free[0].name else "${free.size} offene Stellen passen zu dir", "Du erfüllst die Voraussetzungen", Modifier.testTag("organization_free"), state = "Ansehen", tint = Os.action, lead = { SignThumb(Glyphs.TrendingUp) }) { if (free.size == 1) open(Detail(DetailKind.POSITION, free[0].id)) else show("Dienstposten") }
    }
}

@Composable
internal fun OrganizationFile(world: WorldState, organization: Organization, model: CampaignViewModel, open: (Detail) -> Unit) {
    var tab by rememberSaveable(organization.id.value) { mutableStateOf("Übersicht") }
    var memberQuery by rememberSaveable(organization.id.value) { mutableStateOf("") }
    var postName by rememberSaveable(organization.id.value) { mutableStateOf("") }
    var postKind by rememberSaveable(organization.id.value) { mutableStateOf(PositionKind.STAFF) }
    var rename by rememberSaveable(organization.id.value) { mutableStateOf(organization.name) }

    val members = world.memberships.filter { it.organizationId == organization.id }
    val positions = world.positions.filter { it.organizationId == organization.id }
    val openVacancies = positions.count { it.id !in world.appointmentsByPosition }
    val children = world.organizations.filter { it.parentId == organization.id }
    val parent = organization.parentId?.let { world.organizationsById[it] }
    val orgAccount = organization.accountId?.let { id -> world.accounts.find { it.id == id } }
    val orgFleets = world.fleets.filter { it.organizationId == organization.id }
    val orgFacilities = world.facilities.filter { it.organizationId == organization.id }
    val canAppoint = world.hasAuthority(world.playerId, organization.id, Permission.APPOINT)
    val canAdmit = world.hasAuthority(world.playerId, organization.id, Permission.ADMIT_MEMBER)
    val canGrant = world.hasMandate(world.playerId, organization.id, Permission.GRANT_MANDATE)
    val accent = organizationAccent(organization, world)
    // The account of the enemy is nobody's business but theirs.
    val known = organization.factionId == world.player.factionId || world.rules.mode == GameMode.CREATIVE

    OrganizationBanner(organization, world, openVacancies)

    CompactMetricStrip(
        listOf(
            Triple("Mitglieder", members.size.toString(), Republic.Paper),
            Triple("Besetzte Posten", "${positions.size - openVacancies}/${positions.size}", if (openVacancies > 0) Republic.Amber else Republic.Mint),
            Triple(
                if (orgAccount != null && known) "Mittel" else "Einheiten",
                if (orgAccount != null && known) "${number(orgAccount.balance.credits)} Cr" else children.size.toString(),
                accent,
            ),
        ),
    )

    ScrollableTabs(
        options = listOf("Übersicht", "Hierarchie", "Dienstposten", "Mitglieder", "Verlauf"),
        selected = tab,
        onSelect = { tab = it },
    )
    if (tab == "Übersicht") CommandFacts(world, organization, open)

    when (tab) {
        "Übersicht" -> {
            OrganizationPlace(world, organization, positions, open) { tab = it }
            Text(organization.description, style = Os.body, color = Os.quiet)
            // Leadership & Deputies (supports multiple co-leaders!)
            Column {
                OsSection("Führung & Stellvertretung")
                val posts = positions.filter { it.kind == PositionKind.LEAD || it.kind == PositionKind.DEPUTY }.sortedBy { it.id !in world.appointmentsByPosition }
                if (posts.isEmpty()) Caption("Hier ist keine Leitungsstelle eingetragen.")
                posts.take(SHORT).forEach { post -> val holder = world.appointmentsByPosition[post.id]?.let { world.peopleById[it.personId] }
                    if (holder != null) OsRow(holder.name, "${post.name} · ${positionKindLabel(post.kind)}", lead = { PersonPortrait(world, holder.id, 44) }) { open(Detail(DetailKind.PERSON, holder.id)) }
                    else OsRow(post.name, positionKindLabel(post.kind), state = "Frei", tint = Os.warning, lead = { SignThumb(Glyphs.Badge) }) { open(Detail(DetailKind.POSITION, post.id)) } }
                if (posts.size > SHORT) QuietAction("Alle ${posts.size} Leitungsstellen", true) { tab = "Dienstposten" }
            }
            Column {
                OsSection("Einordnung")
                parent?.let { OsRow(it.name, "Übergeordnete Organisation", lead = { OrganizationEmblem(it, world, size = 40) }) { open(Detail(DetailKind.ORGANIZATION, it.id)) } }
                if (children.isNotEmpty()) OsRow(if (children.size == 1) children[0].name else "${children.size} unterstellte Organisationen", "Gliederung ansehen", lead = { SignThumb(Glyphs.AccountTree) }) { if (children.size == 1) open(Detail(DetailKind.ORGANIZATION, children[0].id)) else tab = "Hierarchie" }
                organization.systemId?.let { world.systemsById[it] }?.let { hq -> OsRow(hq.name, "Hauptsitz · ${hq.region}", lead = { SignThumb(Glyphs.Public) }) { open(Detail(DetailKind.SYSTEM, hq.id)) } }
                organization.ownerPersonId?.let { world.peopleById[it] }?.let { owner -> OsRow(owner.name, "Eigentümer, getrennt von der Führung", lead = { PersonPortrait(world, owner.id, 40) }) { open(Detail(DetailKind.PERSON, owner.id)) } }
            }
            if (orgFleets.isNotEmpty() || orgFacilities.isNotEmpty()) Column {
                OsSection("Verbände & Einrichtungen", note = "${orgFleets.size + orgFacilities.size}")
                var all by rememberSaveable(organization.id.value) { mutableStateOf(false) }
                val rows = orgFleets.sortedByDescending { world.shipsByFleet[it.id].orEmpty().size }.map { f -> Triple(f.name, world.shipsByFleet[f.id].orEmpty().size.let { n -> "$n ${if (n == 1) "Schiff" else "Schiffe"} · ${world.location(f)}" }, Detail(DetailKind.FLEET, f.id)) } +
                    orgFacilities.map { f -> Triple(f.name, "${f.kind.label} · ${world.system(f.systemId).name}", Detail(DetailKind.SYSTEM, f.systemId)) }
                rows.take(if (all) rows.size else SHORT).forEach { (title, note, file) -> OsRow(title, note, lead = { SignThumb(if (file.kind == DetailKind.FLEET) Glyphs.Hub else Glyphs.Construction) }) { open(file) } }
                if (rows.size > SHORT && !all) QuietAction("Weitere ${rows.size - SHORT} anzeigen", true) { all = true }
            }

            if (world.rules.mode == GameMode.CREATIVE) {
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    Eyebrow("KREATIVMODUS · ORGANISATION", Republic.Violet)
                    OutlinedTextField(rename, { rename = it.take(48) }, Modifier.fillMaxWidth(), label = { Text("Organisationsname") }, singleLine = true, shape = Republic.SmallCorner)
                    PrimaryAction("Umbenennen", {
                        model.submit { id, actor -> SocietyOrder.RenameOrganization(id, actor, organization.id, rename) }
                    }, Modifier.fillMaxWidth(), icon = Glyphs.Save, enabled = !model.busy && rename.trim().length >= 3)
                }
            }
        }

        "Hierarchie" -> {
            val childrenByParent = remember(world.organizations) { world.organizations.groupBy { it.parentId } }
            var expandedIds by rememberSaveable(organization.id.value) {
                mutableStateOf((listOf(organization.id.value) + children.map { it.id.value }))
            }
            if (parent != null) {
                RepublicSectionHeader("Übergeordnete Ebene", "BEFEHLSWEG")
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    RepublicRow(
                        title = parent.name,
                        subtitle = "Zur übergeordneten Organisation wechseln",
                        leading = { OrganizationEmblem(parent, world, size = 38) },
                        onClick = { open(Detail(DetailKind.ORGANIZATION, parent.id)) },
                        trailing = { RowArrow() },
                    )
                }
            }
            RepublicSectionHeader("Untergeordnete Struktur", "${children.size} DIREKTE EINHEITEN")
            if (children.isEmpty()) {
                EmptyStatePanel(Glyphs.AccountTree, "Keine Unterorganisationen", "${organization.name} bildet eine operative Einheit ohne weitere Unterebenen.")
            } else {
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base, padding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) {
                    OrganizationTreeBranch(
                        world = world,
                        org = organization,
                        depth = 0,
                        childrenByParent = childrenByParent,
                        expandedSet = expandedIds.toSet(),
                        onToggle = { id ->
                            expandedIds = if (id.value in expandedIds) expandedIds - id.value else expandedIds + id.value
                        },
                        open = open,
                    )
                }
            }
        }

        "Dienstposten" -> {
            if (positions.isEmpty()) {
                EmptyStatePanel(Glyphs.Badge, "Keine Dienstposten", "Für diese Organisation sind keine Posten angelegt.")
            } else {
                val suited = remember(world, organization.id) { CareerRules.openings(world, organization.id).map { it.id }.toSet() }
                var only by rememberSaveable(organization.id.value) { mutableStateOf(openVacancies in 1 until positions.size) }
                if (openVacancies in 1 until positions.size) FilterLine(listOf("Offene Stellen ($openVacancies)", "Alle (${positions.size})"), if (only) "Offene Stellen ($openVacancies)" else "Alle (${positions.size})") { only = it.startsWith("Offene") }
                Column { positions.filter { !only || it.id !in world.appointmentsByPosition || world.appointmentsByPosition[it.id]?.personId == world.playerId }.forEach { post ->
                    val holder = world.appointmentsByPosition[post.id]?.let { world.peopleById[it.personId] }
                    val asked = world.applications.count { it.positionId == post.id }
                    OsRow(post.name, listOfNotNull(positionKindLabel(post.kind), world.ranksById[post.requiredRankId]?.name?.let { "ab $it" }).joinToString(" · ") + "\n" + when {
                        holder != null -> "Besetzt: ${holder.name}"; asked == 1 -> "Eine Bewerbung liegt vor"; asked > 1 -> "$asked Bewerbungen liegen vor"; else -> "Offen für Bewerbungen" },
                        state = if (holder != null) null else if (post.id in suited) "Für dich möglich" else "Frei", tint = if (post.id in suited) Os.good else Os.quiet, lines = 3,
                        lead = { if (holder != null) PersonPortrait(world, holder.id, 42) else SignThumb(Glyphs.Badge) }) { open(Detail(DetailKind.POSITION, post.id)) }
                } }
            }
            if (canAppoint) {
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    Eyebrow("NEUEN DIENSTPOSTEN ANLEGEN", Republic.Blue)
                    OutlinedTextField(postName, { postName = it.take(48) }, Modifier.fillMaxWidth(), label = { Text("Bezeichnung") }, singleLine = true, shape = Republic.SmallCorner)
                    ScrollableTabs(
                        options = PositionKind.entries.map(::positionKindLabel),
                        selected = positionKindLabel(postKind),
                        onSelect = { selected -> postKind = PositionKind.entries.first { positionKindLabel(it) == selected } },
                    )
                    PrimaryAction("Dienstposten anlegen", {
                        model.submit { id, actor -> SocietyOrder.CreatePosition(id, actor, organization.id, postName, postKind) }
                        postName = ""
                    }, Modifier.fillMaxWidth(), icon = Glyphs.Add, enabled = !model.busy && postName.trim().length >= 3)
                }
            }
        }

        "Mitglieder" -> {
            OutlinedTextField(
                value = memberQuery,
                onValueChange = { memberQuery = it.take(40) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Personal filtern (${members.size})") },
                leadingIcon = { Icon(Glyphs.Search, null, tint = Republic.Muted) },
                singleLine = true,
                shape = Republic.SmallCorner,
            )
            val filteredMembers = members.mapNotNull { m ->
                val p = world.peopleById[m.personId] ?: return@mapNotNull null
                if (memberQuery.isNotBlank() && !p.name.contains(memberQuery.trim(), true) && !p.duty.contains(memberQuery.trim(), true)) null
                else m to p
            }.sortedByDescending { (m, _) -> world.ranksById[m.rankId]?.level ?: 0 }

            filteredMembers.take(32).forEach { (membership, member) ->
                val rank = world.ranksById[membership.rankId]
                RepublicRow(
                    title = member.name,
                    subtitle = "${rank?.name ?: member.duty} · Leistung ${membership.assessment}",
                    leading = { PersonPortrait(world, member.id, 40) },
                    onClick = { open(Detail(DetailKind.PERSON, member.id)) },
                    trailing = { RowArrow() },
                )
                RepublicHairline()
            }
            if (filteredMembers.size > 32) {
                Caption("32 von ${filteredMembers.size} Mitgliedern angezeigt. Filter nutzen für weitere Einträge.")
            }

            if (canAdmit) {
                val outsiders = world.people.filter { p -> p.id !in world.hidden && p.factionId == organization.factionId && members.none { it.personId == p.id } }.take(4)
                if (outsiders.isNotEmpty()) {
                    RepublicSectionHeader("Mitglieder aufnehmen", "BEITRITT")
                    outsiders.forEach { candidate ->
                        SecondaryAction("${candidate.name} aufnehmen", {
                            model.submit { id, actor -> SocietyOrder.Admit(id, actor, candidate.id, organization.id) }
                        }, Modifier.fillMaxWidth(), icon = Glyphs.Add, enabled = !model.busy)
                    }
                }
            }
            if (canGrant) {
                val deputies = positions.filter { it.kind == PositionKind.DEPUTY }
                    .mapNotNull { world.appointmentsByPosition[it.id]?.personId }
                    .mapNotNull { world.peopleById[it] }
                if (deputies.isNotEmpty()) {
                    RepublicSectionHeader("Vollmachten übertragen", "DELEGATION (30 TAGE)")
                    deputies.forEach { deputy ->
                        SecondaryAction("Empfehlungsrecht an ${deputy.name}", {
                            model.submit { id, actor ->
                                SocietyOrder.Grant(id, actor, deputy.id, organization.id, Permission.RECOMMEND, 30 * GalacticCalendar.DAY)
                            }
                        }, Modifier.fillMaxWidth(), icon = Glyphs.Award, enabled = !model.busy)
                    }
                }
            }
        }

        "Verlauf" -> {
            val orgEvents = world.chronicle.searchable().filter { organization.id in it.organizations }.take(20)
            if (orgEvents.isEmpty()) {
                EmptyStatePanel(Glyphs.History, "Keine Ereignisse verzeichnet", "Ernennungen, Bewerbungen und Umstrukturierungen dieser Organisation erscheinen hier.")
            } else {
                RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                    orgEvents.forEachIndexed { idx, event ->
                        TimelineEntryRow(
                            date = galacticDate(event.hour),
                            category = event.kind.label,
                            categoryColor = eventKindColor(event.kind),
                            title = event.effect,
                            subtitle = event.cause,
                            isLast = idx == orgEvents.lastIndex,
                            onClick = { open(Detail(DetailKind.EVENT, event.id)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PositionFile(world: WorldState, position: Position, model: CampaignViewModel, open: (Detail) -> Unit) {
    val organization = world.organizationsById.getValue(position.organizationId)
    val role = world.rolesById[position.roleId]
    val requiredRank = world.ranksById[position.requiredRankId]
    val active = world.appointmentsByPosition[position.id]
    val incumbent = active?.let { world.peopleById[it.personId] }
    val applications = world.applications.filter { it.positionId == position.id }
    val recommendations = world.recommendations.filter { it.positionId == position.id }
    val playerQualification = CareerRules.qualifications(world, world.player, position)
    val canAppoint = world.hasAuthority(world.playerId, organization.id, Permission.APPOINT)
    val canRecommend = world.hasAuthority(world.playerId, organization.id, Permission.RECOMMEND)
    val playerApplied = applications.any { it.personId == world.playerId }
    val accent = organizationAccent(organization, world)

    // Position Header
    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(positionKindLabel(position.kind).uppercase(), accent)
            StatusBadge(if (incumbent == null) "Vakant" else "Besetzt", if (incumbent == null) Republic.Amber else Republic.Mint)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OrganizationEmblem(organization, world, size = 48)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(position.name, style = MaterialTheme.typography.headlineSmall, color = Republic.Paper)
                Text(organization.name, style = MaterialTheme.typography.bodyMedium, color = Republic.Muted)
            }
        }
        if (requiredRank != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Mindestrang:", style = MaterialTheme.typography.labelMedium, color = Republic.Muted)
                RankPlaque(requiredRank.level, trackAccent(requiredRank.track), requiredRank.name, compact = true)
            }
        }
        if (role != null) {
            RepublicHairline()
            Text(
                "Befehlsgewalt (${role.name}): " + if (role.permissions.isEmpty()) "Stabsdienst ohne Sondervollmacht"
                else role.permissions.joinToString(" · ", transform = ::permissionLabel),
                style = MaterialTheme.typography.bodySmall,
                color = Republic.Paper,
            )
            if (position.coversChildren) {
                Text("Erstreckt sich auch auf untergeordnete Organisationen.", style = MaterialTheme.typography.bodySmall, color = Republic.Blue)
            }
        }
    }

    var pendingAppointee by remember(position.id) { mutableStateOf<EntityId?>(null) }

    // Incumbent Card
    RepublicSectionHeader("Aktuelle Besetzung", "AMTSINHABER")
    if (incumbent != null) {
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
            RepublicRow(
                title = incumbent.name,
                subtitle = "${world.primaryRank(incumbent.id)?.name ?: incumbent.duty} · seit ${galacticDate(active.startsHour)}",
                leading = { PersonPortrait(world, incumbent.id, 48) },
                onClick = { open(Detail(DetailKind.PERSON, incumbent.id)) },
                trailing = { RowArrow() },
            )
            if (incumbent.id == world.playerId || canAppoint) {
                PremiumDestructiveButton(
                    label = if (incumbent.id == world.playerId) "Vom Dienstposten zurücktreten" else "Amtsinhaber entlassen",
                    onClick = { model.submit { id, actor -> SocietyOrder.EndAppointment(id, actor, active.id) } },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !model.busy,
                )
            }
        }
    } else {
        EmptyStatePanel(Glyphs.Badge, "Dienstposten vakant", "Geeignete Mitglieder der Organisation können sich bewerben oder ernannt werden.")
    }

    // Qualification Checklist & Player Application
    if (incumbent == null) {
        val playerMembership = CareerRules.membership(world, world.playerId, organization.id)
        val playerRank = playerMembership?.let { world.ranksById[it.rankId] }
        RepublicSectionHeader("Deine Voraussetzungen", "BEWERBUNGSPRÜFUNG")
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
            RequirementCheckRow(
                label = "Organisationsmitgliedschaft",
                detail = if (playerMembership != null) "Mitglied in ${organization.name}" else "Mitgliedschaft in ${organization.name} erforderlich",
                met = playerMembership != null,
            )
            if (requiredRank != null) {
                val rankOk = world.rules.freeAppointments ||
                    (playerRank?.track == requiredRank.track && playerRank.level >= requiredRank.level) ||
                    (playerRank?.track == requiredRank.track && playerRank.level + 1 == requiredRank.level && playerQualification == null)
                RequirementCheckRow(
                    label = "Rang / Beförderungsreife (${requiredRank.name})",
                    detail = if (playerRank != null) "Aktuell: ${playerRank.name} (Stufe ${playerRank.level})" else "Kein passender Dienstgrad",
                    met = rankOk,
                )
            }
            PremiumPrimaryButton(
                label = if (playerApplied) "Bewerbung eingereicht" else "Auf Dienstposten bewerben",
                onClick = { model.submit { id, actor -> SocietyOrder.Apply(id, actor, position.id) } },
                modifier = Modifier.fillMaxWidth().testTag("apply_position"),
                icon = Glyphs.Check,
                enabled = !model.busy && !playerApplied && playerQualification == null,
                disabledReason = if (!playerApplied) playerQualification?.let(::rejectionText) else null,
            )
        }
    }

    // Applicants & Recommendations
    RepublicSectionHeader("Bewerbungen & Besetzung", "${applications.size} BEWERBER · ${recommendations.size} EMPFEHLUNGEN")
    if (applications.isEmpty()) {
        Caption("Derzeit liegen keine offenen Bewerbungen für diesen Posten vor.")
    } else {
        applications.forEach { app ->
            val candidate = world.peopleById[app.personId] ?: return@forEach
            val recCount = recommendations.count { it.candidateId == candidate.id }
            val alreadyRecommended = recommendations.any { it.authorId == world.playerId && it.candidateId == candidate.id }
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                RepublicRow(
                    title = candidate.name,
                    subtitle = "${world.primaryRank(candidate.id)?.name ?: candidate.duty} · $recCount Empfehlung(en) · ${timestamp(app.hour)}",
                    leading = { PersonPortrait(world, candidate.id, 44) },
                    onClick = { open(Detail(DetailKind.PERSON, candidate.id)) },
                    trailing = { RowArrow() },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canRecommend && candidate.id != world.playerId) {
                        PremiumSecondaryButton(
                            label = if (alreadyRecommended) "Empfohlen" else "Empfehlen",
                            onClick = { model.submit { id, actor -> SocietyOrder.Recommend(id, actor, candidate.id, position.id) } },
                            modifier = Modifier.weight(1f),
                            enabled = !model.busy && !alreadyRecommended,
                        )
                    }
                    if (canAppoint && incumbent == null) {
                        PremiumPrimaryButton(
                            label = "Ernennen",
                            onClick = { pendingAppointee = candidate.id },
                            modifier = Modifier.weight(1f),
                            icon = Glyphs.PersonAdd,
                            enabled = !model.busy,
                        )
                    }
                }
            }
        }
    }

    // RepublicOS 4.0 Premium Decision Sheet: Person ernennen
    val nominee = pendingAppointee?.let { world.peopleById[it] }
    if (nominee != null) {
        val nomineeRank = world.primaryRank(nominee.id)
        val lockReason = when {
            !canAppoint -> "Die Befugnis zur Ernennung fehlt."
            incumbent != null -> "Dieser Dienstposten wurde inzwischen besetzt."
            applications.none { it.personId == nominee.id } -> "Die Bewerbung ist nicht mehr offen."
            world.rules.freeAppointments -> null
            else -> CareerRules.qualifications(world, nominee, position)?.let(::rejectionText)
        }
        PremiumDecisionSheet(
            eyebrow = "ENTSCHEIDUNG · ERNENNUNG",
            title = "${nominee.name} ernennen",
            eyebrowColor = accent,
            onDismiss = { pendingAppointee = null },
            confirmLabel = "Ernennung verbindlich bestätigen",
            confirmIcon = Glyphs.PersonAdd,
            confirmEnabled = !model.busy && lockReason == null,
            confirmDisabledReason = lockReason,
            onConfirm = {
                model.submit { id, actor -> SocietyOrder.Appoint(id, actor, nominee.id, position.id) }
                pendingAppointee = null
            },
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PersonPortrait(world, nominee.id, 52)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(nominee.name, style = MaterialTheme.typography.titleMedium, color = Republic.Paper)
                    if (nomineeRank != null) {
                        RankPlaque(nomineeRank.level, trackAccent(nomineeRank.track), nomineeRank.name, compact = true)
                    }
                    Caption("Aktuell: ${nominee.duty}")
                }
            }
            CompactMetricStrip(
                listOf(
                    Triple("FÜHRUNG", "${nominee.skills[Skill.LEADERSHIP]}", Republic.Blue),
                    Triple("STRATEGIE", "${nominee.skills[Skill.STRATEGY]}", Republic.Mint),
                    Triple("VERWALTUNG", "${nominee.skills[Skill.ADMINISTRATION]}", Republic.Paper),
                ),
            )
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Oled.copy(alpha = 0.52f)) {
                Eyebrow("NEUER DIENSTPOSTEN", accent)
                Text("${position.name} · ${organization.name}", style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
                if (role != null && role.permissions.isNotEmpty()) {
                    Caption("Übertragene Befugnisse: " + role.permissions.joinToString(" · ", transform = ::permissionLabel))
                }
            }
        }
    }
}

@Composable
internal fun ChronicleFile(world: WorldState, open: (Detail) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Alle") }
    var scope by rememberSaveable { mutableStateOf("Alle") }

    val recentAndMilestones = remember(world.chronicle) {
        (world.chronicle.recent.asReversed() + world.chronicle.milestones.asReversed()).distinctBy { it.id }
    }
    // The latest thing that happened to the player or somebody close, with what led to it. The rest of the page is for looking things up.
    val near = remember(world) { world.relationshipsByPerson[world.playerId].orEmpty().filter { it.types.any { t -> t in setOf(RelationshipType.FRIEND, RelationshipType.CLOSE_FRIEND, RelationshipType.PARTNER, RelationshipType.SPOUSE, RelationshipType.FAMILY) } }.map { it.to }.toSet() }
    remember(world) { recentAndMilestones.firstOrNull { world.playerId in it.people } ?: recentAndMilestones.firstOrNull { e -> e.people.any { it in near } } }?.let { last ->
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { open(Detail(DetailKind.EVENT, last.id)) }.testTag("chronicle_last").padding(vertical = Os.s), verticalArrangement = Arrangement.spacedBy(Os.xs)) {
            Overline("Zuletzt · ${galacticDate(last.hour)}", eventKindColor(last.kind)); Text(last.effect, style = MaterialTheme.typography.headlineSmall, color = Os.text)
            if (last.cause.isNotBlank()) Text("Der Grund: ${last.cause}", style = Os.body, color = Os.quiet)
        }
    }

    OutlinedTextField(
        value = query,
        onValueChange = { query = it.take(64) },
        modifier = Modifier.fillMaxWidth().testTag("chronicle_search"),
        label = { Text("Chronik durchsuchen") },
        leadingIcon = { Icon(Glyphs.Search, null, tint = Republic.Muted) },
        trailingIcon = if (query.isNotEmpty()) {
            { IconButton({ query = "" }) { Icon(Glyphs.Close, "Leeren", Modifier.size(18.dp)) } }
        } else null,
        singleLine = true,
        shape = Republic.SmallCorner,
    )

    ScrollableTabs(
        options = listOf("Alle", "Karriere", "Organisation", "Beziehung", "Militär", "Politik", "System"),
        selected = category,
        onSelect = { category = it },
    )

    FilterLine(listOf("Alle", "Ich und meine Leute", "Letzte 30 Tage", "Meilensteine"), scope) { scope = it }

    // Place, side, person and own part. Each list holds only what the chronicle really contains.
    var place by rememberSaveable { mutableStateOf<String?>(null) }; var side by rememberSaveable { mutableStateOf<String?>(null) }; var who by rememberSaveable { mutableStateOf<String?>(null) }; var unit by rememberSaveable { mutableStateOf<String?>(null) }
    val places = remember(recentAndMilestones) { recentAndMilestones.mapNotNull { it.systemId }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(10).mapNotNull { world.systemsById[it.key] } }
    val known = remember(recentAndMilestones) { recentAndMilestones.flatMap { it.people }.filter { it != world.playerId }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(10).mapNotNull { world.peopleById[it.key] } }
    val units = remember(world) { (StaffDesk.fleets(world).map { it.name } + StaffDesk.fleets(world).flatMap { world.shipsByFleet[it.id].orEmpty() }.map { it.name }).take(12) }
    val set = listOfNotNull(place?.let { p -> places.find { it.id.value == p }?.name }, side, who?.let { p -> known.find { it.id.value == p }?.name }, unit)
    Disclosure("Genauer filtern", if (set.isEmpty()) "Ort, Seite, Person, Einheit" else set.joinToString(), "chronicle_filters") {
        @Composable fun pick(title: String, names: List<String>, now: String?, choose: (String?) -> Unit) { if (names.isNotEmpty()) Column(Modifier.padding(vertical = Os.s), verticalArrangement = Arrangement.spacedBy(Os.s)) { Eyebrow(title); FilterLine(listOf("Alle") + names, now ?: "Alle") { n -> choose(n.takeIf { it != "Alle" }) } } }
        pick("ORT", places.map { it.name }, places.find { it.id.value == place }?.name) { n -> place = places.find { it.name == n }?.id?.value }
        pick("SEITE", world.factions.map { it.name }, side) { side = it }
        pick("PERSON", known.map { it.name }, known.find { it.id.value == who }?.name) { n -> who = known.find { it.name == n }?.id?.value }
        pick("EINHEIT", units, unit) { unit = it }
        Caption("Szenario und Vorgeschichte stehen nicht hier. Die Chronik enthält nur, was in dieser Kampagne geschehen ist.") }

    val filtered = recentAndMilestones.filter { ev ->
        if (place != null && ev.systemId?.value != place || who != null && ev.people.none { it.value == who } || unit != null && unit!! !in ev.effect && unit!! !in ev.cause) return@filter false
        if (side != null) { val id = world.factions.find { it.name == side }?.id; if (ev.organizations.none { world.organizationsById[it]?.factionId == id } && ev.people.none { world.peopleById[it]?.factionId == id }) return@filter false }
        val matchesCategory = category == "Alle" || chronicleBucket(ev.kind) == category
        val matchesScope = when (scope) {
            "Ich und meine Leute" -> world.playerId in ev.people || ev.people.any { it in near }
            "Letzte 30 Tage" -> world.hour - ev.hour <= 30 * GalacticCalendar.DAY
            "Meilensteine" -> ev.featured || ev in world.chronicle.milestones
            else -> true
        }
        val q = query.trim()
        val matchesQuery = q.isBlank() ||
            ev.effect.contains(q, true) ||
            ev.cause.contains(q, true) ||
            ev.kind.label.contains(q, true) ||
            ev.people.any { world.peopleById[it]?.name?.contains(q, true) == true } ||
            ev.organizations.any { world.organizationsById[it]?.name?.contains(q, true) == true } ||
            ev.systemId?.let { world.systemsById[it]?.name?.contains(q, true) } == true
        matchesCategory && matchesScope && matchesQuery
    }

    if (filtered.isEmpty()) {
        EmptyStatePanel(Glyphs.History, "Keine passenden Chronikeinträge", "Passe Kategorie, Zeitraum oder Suchbegriff an.")
    } else {
        var shown by rememberSaveable(category, scope, query) { mutableStateOf(40) }
        filtered.take(shown).groupBy { it.hour / GalacticCalendar.DAY }.forEach { (day, events) ->
            OsSection(when (world.hour / GalacticCalendar.DAY - day) { 0L -> "Heute"; 1L -> "Gestern"; else -> galacticDate(day * GalacticCalendar.DAY) }, note = if (events.size == 1) null else "${events.size} Einträge")
            DayLine(events.map { event ->
                val who = event.people.filter { it != world.playerId }.mapNotNull { world.peopleById[it]?.name }.take(2); val place = event.systemId?.let { world.systemsById[it]?.name }
                Slot("${(event.hour % GalacticCalendar.DAY).toString().padStart(2, '0')}:00", event.effect,
                    listOfNotNull(event.cause.takeIf { it.isNotBlank() && it != event.effect }, listOfNotNull(event.kind.label, who.takeIf { it.isNotEmpty() }?.joinToString(), place).joinToString(" · ")).joinToString("\n"),
                    "chronicle_entry", tint = eventKindColor(event.kind)) { open(Detail(DetailKind.EVENT, event.id)) }
            })
        }
        if (filtered.size > shown) SecondaryAction("Weitere ${minOf(40, filtered.size - shown)} zeigen", { shown += 40 }, Modifier.fillMaxWidth().testTag("chronicle_more"))
        val older = remember(world.chronicle) { world.chronicle.archive.sumOf { it.count } }
        if (older > 0) Caption("${number(older)} ältere Ereignisse sind nur noch gezählt, nicht mehr einzeln nachzulesen.")
    }
}

@Composable
internal fun EventFile(world: WorldState, event: WorldEvent, open: (Detail) -> Unit) {
    val color = eventKindColor(event.kind)
    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            StatusBadge(event.kind.label, color)
            Text(galacticDate(event.hour), style = MaterialTheme.typography.labelMedium, color = Republic.Muted)
        }
        Text(event.effect, style = MaterialTheme.typography.headlineSmall, color = Republic.Paper)
        if (event.cause.isNotBlank()) {
            Text("Der Grund: ${event.cause}", style = Os.body, color = Os.text)
        }
    }

    if (event.people.isNotEmpty()) {
        RepublicSectionHeader("Beteiligte Personen", "${event.people.size}")
        event.people.mapNotNull { world.peopleById[it] }.forEach { person ->
            PersonCompactLink(world, person, open)
        }
    }
    if (event.organizations.isNotEmpty()) {
        RepublicSectionHeader("Beteiligte Organisationen", "${event.organizations.size}")
        event.organizations.mapNotNull { world.organizationsById[it] }.forEach { org ->
            RepublicRow(
                title = org.name,
                subtitle = organizationCategoryLabel(org),
                leading = { OrganizationEmblem(org, world, size = 38) },
                onClick = { open(Detail(DetailKind.ORGANIZATION, org.id)) },
                trailing = { RowArrow() },
            )
            RepublicHairline()
        }
    }
    event.systemId?.let { sysId ->
        val sys = world.systemsById[sysId]
        if (sys != null) {
            RepublicSectionHeader("Standort", "STERNENSYSTEM")
            FileLink(sys.name, sys.region, Glyphs.Public, allegianceColor(world.allegiance(sys))) {
                open(Detail(DetailKind.SYSTEM, sys.id))
            }
        }
    }
}

@Composable
internal fun BodyFile(world: WorldState, body: CelestialBody, open: (Detail) -> Unit) {
    val system = world.system(body.systemId)
    val parent = body.parentId?.let { id -> world.bodies.find { it.id == id } }
    val children = world.bodies.filter { it.parentId == body.id }
    val catalog = ascendancy.app.art.currentArtCatalog()
    val resolvedArt = catalog.resolveBody(body, variant = "hero")
    val tint = when (body.kind) {
        BodyKind.STAR -> Republic.Amber
        BodyKind.PLANET -> allegianceColor(world.allegiance(system))
        BodyKind.MOON -> Republic.Blue
        BodyKind.STATION -> Republic.Mint
        BodyKind.ASTEROID_BELT -> Republic.Subtle
    }
    val meta = GalaxyDemographics.forBody(body.id)
    val popCompact = when {
        body.kind == BodyKind.STAR -> "Unbewohnt"
        body.population == null -> "Unbekannt"
        else -> GalaxyDemographics.formatCompact(body.population, known = true)
    }
    val popExact = when {
        body.kind == BodyKind.STAR -> "0"
        body.population == null -> "Unbekannt"
        else -> GalaxyDemographics.formatExact(body.population, known = true)
    }

    if (resolvedArt != null) {
        HeroArtworkBanner(
            assetId = resolvedArt.id,
            eyebrow = "${body.kind.label.uppercase()} · ${system.name.uppercase()}",
            title = body.name,
            subtitle = body.demographicsNote.ifBlank { "Schematischer Himmelskörper im System ${system.name} · ${system.region}" },
            eyebrowColor = tint,
            badge = { StatusBadge(body.kind.label, tint) },
        )
    } else {
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Eyebrow(body.kind.label.uppercase(), tint)
                StatusBadge(system.region, Republic.Muted)
            }
            Text(body.name, style = MaterialTheme.typography.headlineMedium, color = Republic.Paper)
            Caption(
                body.demographicsNote.ifBlank {
                    "Schematischer Himmelskörper innerhalb des Systems ${system.name}. Orbitalpositionen sind spielmechanisch vereinfacht."
                },
            )
        }
    }

    CompactMetricStrip(
        listOf(
            Triple("KLASSE", body.kind.label, tint),
            Triple("EINWOHNER", popCompact, Republic.Paper),
            Triple("STATUS", if (body.inhabited) "Bewohnt" else if (body.population == null && body.kind != BodyKind.STAR) "Unbekannt" else "Unbewohnt", if (body.inhabited) Republic.Mint else Republic.Muted),
        ),
    )

    RepublicSectionHeader("Demografie & Quellenlage", "22 VSY")
    RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
        KeyValueRow("Einwohner (kompakt)", popCompact)
        KeyValueRow("Einwohner (exakt)", popExact)
        if (meta != null) {
            RepublicHairline()
            KeyValueRow("Geltungsbereich", meta.scope)
            KeyValueRow("Kontinuität", meta.continuity.label)
            KeyValueRow("Verlässlichkeit", meta.confidence.label)
            KeyValueRow("Bezugszeitraum", meta.era)
            RepublicHairline()
            Caption("${meta.source} — ${meta.note}")
        } else if (body.kind == BodyKind.STAR) {
            RepublicHairline()
            Caption("Unbewohnter Primärstern des Systems ${system.name} (0 Einwohner).")
        }
    }

    FileLink(system.name, "Zugehöriges Sternensystem · ${system.region}", Glyphs.Public, allegianceColor(world.allegiance(system))) {
        open(Detail(DetailKind.SYSTEM, system.id))
    }
    if (parent != null) {
        FileLink(parent.name, "Umkreist · ${parent.kind.label}", Glyphs.Orbit, Republic.Amber) {
            open(Detail(DetailKind.BODY, parent.id))
        }
    }
    if (children.isNotEmpty()) {
        RepublicSectionHeader("Satelliten & Monde", "${children.size}")
        children.forEach { child ->
            val childArt = catalog.resolveBody(child, variant = "thumbnail")
            val childPop = if (child.kind == BodyKind.STAR) "Unbewohnt" else GalaxyDemographics.formatCompact(child.population, known = child.population != null)
            RepublicRow(
                title = child.name,
                subtitle = "${child.kind.label} · $childPop",
                leading = if (childArt != null) {
                    {
                        Box(
                            Modifier
                                .size(48.dp, 32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(0.75.dp, Republic.Line, RoundedCornerShape(8.dp)),
                        ) {
                            ascendancy.app.art.Artwork(childArt.id, Modifier.fillMaxSize(), variant = childArt.variant, description = child.name)
                        }
                    }
                } else null,
                icon = if (childArt == null) Glyphs.Orbit else null,
                tint = Republic.Muted,
                onClick = { open(Detail(DetailKind.BODY, child.id)) },
                trailing = { RowArrow() },
            )
            RepublicHairline()
        }
    }
}

@Composable
internal fun EventLink(event: WorldEvent, open: (Detail) -> Unit) =
    FileLink(event.effect, "${event.kind.label} · ${galacticDate(event.hour)}", Glyphs.Article, eventKindColor(event.kind)) {
        open(Detail(DetailKind.EVENT, event.id))
    }

@Composable
internal fun FileLink(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) = FileLink(title, subtitle, icon, Modifier, tint, onClick)

@Composable
internal fun FileLink(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = Republic.Blue,
    onClick: () -> Unit,
) {
    RepublicRow(
        title = title,
        subtitle = subtitle,
        modifier = modifier,
        icon = icon,
        tint = tint,
        onClick = onClick,
        trailing = { RowArrow() },
    )
    RepublicHairline()
}

@Composable
private fun PersonCompactLink(world: WorldState, person: Person, open: (Detail) -> Unit) {
    val rank = world.primaryRank(person.id)
    RepublicRow(
        title = person.name,
        subtitle = listOfNotNull(rank?.name, person.duty).distinct().joinToString(" · "),
        leading = { PersonPortrait(world, person.id, 38) },
        onClick = { open(Detail(DetailKind.PERSON, person.id)) },
        trailing = { RowArrow() },
    )
    RepublicHairline()
}

private fun positionKindLabel(kind: PositionKind): String = when (kind) {
    PositionKind.LEAD -> "Leitung"
    PositionKind.DEPUTY -> "Stellvertretung"
    PositionKind.STAFF -> "Stab & Dienstposten"
}

private fun goalLabel(kind: GoalKind): String = when (kind) {
    GoalKind.ADVANCE -> "Karriereaufstieg & höhere Verantwortung"
    GoalKind.TRAIN -> "Fachliche Weiterbildung & Einsatzreife"
    GoalKind.CONNECTION -> "Netzwerk & persönliche Bindungen stärken"
}

private fun skillDescription(skill: Skill): String = when (skill) {
    Skill.LEADERSHIP -> "Befehlsführung, Personalmoral und Eignung für Leitungsstellen"
    Skill.STRATEGY -> "Feldzugsplanung, Korridorsteuerung und Großverbände"
    Skill.TACTICS -> "Gefechtsführung, Flottenmanöver und Einsatzreaktion"
    Skill.DIPLOMACY -> "Verhandlungen, Bündnispflege und persönliche Überzeugungskraft"
    Skill.POLITICS -> "Senatsarbeit, Koalitionen und institutioneller Einfluss"
    Skill.ECONOMICS -> "Budgetführung, Werftplanung und Versorgungslogistik"
    Skill.INTELLIGENCE -> "Aufklärung, Lagebewertung und Risikoerkennung"
    Skill.ADMINISTRATION -> "Organisationsführung, Personalakten und Abläufe"
    Skill.DISCIPLINE -> "Zuverlässigkeit und erhöhter Lernerfolg bei Weiterbildung (ab 60)"
    Skill.COMBAT -> "Praxiserfahrung im aktiven Gefechts- und Fronteinsatz"
}

internal fun relationshipTypeLabel(type: RelationshipType): String = when (type) {
    RelationshipType.ACQUAINTANCE -> "Bekanntschaft"
    RelationshipType.FRIEND -> "Freundschaft"
    RelationshipType.CLOSE_FRIEND -> "Enge Freundschaft"
    RelationshipType.PARTNER -> "Partnerschaft"
    RelationshipType.SPOUSE -> "Ehepartner"
    RelationshipType.FAMILY -> "Familie"
    RelationshipType.COLLEAGUE -> "Kollege"
    RelationshipType.RIVAL -> "Rivalität"
    RelationshipType.SUPERVISOR -> "Vorgesetzt"
}

private fun interactionDescription(interaction: Interaction): String = when (interaction) {
    Interaction.CONTACT -> "Stellt ersten Kontakt her und eröffnet weitere Gespräche."
    Interaction.TALK -> "Stärkt Sympathie und gegenseitigen Respekt im persönlichen Austausch."
    Interaction.FRIENDSHIP -> "Vertieft eine bestehende Bekanntschaft zu einer Freundschaft."
    Interaction.TIME_TOGETHER -> "Fördert Vertrauen, Sympathie und persönliche Bindung am gemeinsamen Standort."
    Interaction.SUPPORT -> "Bietet fachliche oder persönliche Unterstützung an – stärkt Loyalität."
    Interaction.PARTNERSHIP -> "Schlägt eine persönliche Partnerschaft vor (NPC prüft Zuneigung & Vertrauen)."
    Interaction.COOPERATE -> "Vereinbart dienstliche Zusammenarbeit und stärkt professionellen Respekt."
    Interaction.TRAIN -> "Fünf Stunden Training am selben Ort. Fördert Respekt und etwas Kampferfahrung bei beiden."
}

private fun interactionLockReason(
    interaction: Interaction,
    cooldownLeft: Long,
    sameLocation: Boolean,
    hasContact: Boolean,
    own: Relationship?,
    theirs: Relationship?,
): String? {
    if (cooldownLeft > 0L) return "Wartezeit noch ${duration(cooldownLeft)}."
    if (interaction != Interaction.CONTACT && !hasContact) return "Erfordert zuerst eine Kontaktaufnahme."
    if (interaction in setOf(Interaction.TIME_TOGETHER, Interaction.PARTNERSHIP, Interaction.TRAIN) && !sameLocation) {
        return "Erfordert denselben Aufenthaltsort im selben Sternensystem."
    }
    if (interaction == Interaction.PARTNERSHIP) {
        if (own != null && (RelationshipType.PARTNER in own.types || RelationshipType.SPOUSE in own.types)) {
            return "Partnerschaft besteht bereits."
        }
        val trust = minOf(own?.trust ?: 0, theirs?.trust ?: 0)
        val sympathy = minOf(own?.sympathy ?: 0, theirs?.sympathy ?: 0)
        if (trust < 40 || sympathy < 40) {
            return "Erfordert mindestens 40 Vertrauen und 40 Sympathie auf beiden Seiten."
        }
    }
    return null
}

private fun chronicleBucket(kind: EventKind): String = when (kind) {
    EventKind.APPLICATION, EventKind.RECOMMENDATION, EventKind.APPOINTMENT, EventKind.PROMOTION,
    EventKind.TRANSFER, EventKind.RESIGNATION, EventKind.DISMISSAL, EventKind.TERM_ENDED,
    EventKind.TRAINING, EventKind.PERSONNEL_RECORD -> "Karriere"
    EventKind.ORGANIZATION, EventKind.MEMBERSHIP, EventKind.DELEGATION, EventKind.CONTRACT_ENDED -> "Organisation"
    EventKind.RELATIONSHIP, EventKind.BIRTHDAY -> "Beziehung"
    EventKind.FLEET_MOVEMENT, EventKind.PRODUCTION, EventKind.READINESS, EventKind.CONFLICT,
    EventKind.OFFENSIVE, EventKind.BLOCKADE, EventKind.TERRITORY, EventKind.CASUALTY, EventKind.CAPTIVITY -> "Militär"
    EventKind.SHORTAGE, EventKind.CRISIS, EventKind.REBUILT -> "System"
    EventKind.COUNCIL, EventKind.TREATY -> "Politik"
}

/** The two strongest traits and the weakest one as words. They follow from the same values that decide how somebody acts and writes. */
private fun characterWords(person: Person): String = with(person.personality) {
    val high = listOf("ehrgeizig" to ambition, "loyal" to loyalty, "einfühlsam" to empathy, "mutig" to courage, "aufrichtig" to integrity, "risikofreudig" to risk, "durchsetzungsstark" to assertiveness)
    val low = listOf("ohne großen Ehrgeiz" to ambition, "sich selbst am nächsten" to loyalty, "eher kühl" to empathy, "vorsichtig" to courage, "nicht immer offen" to integrity, "auf Sicherheit bedacht" to risk, "zurückhaltend" to assertiveness)
    val strong = high.sortedByDescending { it.second }.take(2).map { it.first }
    val weak = low.minBy { it.second }.takeIf { it.second < 45 }?.first
    (strong.joinToString(" und ") + (weak?.let { ", $it" } ?: "")).replaceFirstChar { it.uppercase() } + "."
}
