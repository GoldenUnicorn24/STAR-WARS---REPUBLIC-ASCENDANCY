package ascendancy.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.app.CampaignViewModel
import ascendancy.designsystem.*
import ascendancy.model.*
import ascendancy.simulation.*

/**
 * RepublicOS 7 Einsatzverbände (Auftrag 5.2): own task force file with wish name, optional designation,
 * motto and emblem. Create, rename, reassign (core personnel and ground formations) and merge all go
 * through the mandate-checked engine orders; a refusal stays visible in the section.
 */
private class TaskForceDraft(name: String = "", designation: String = "", motto: String = "") {
    var name by mutableStateOf(name)
    var designation by mutableStateOf(designation)
    var motto by mutableStateOf(motto)
}

/** One submitted order: the success line, and the world and notice as they were before it. */
private class PendingTf(val success: String, val before: List<TaskForce>, val noticeBefore: String?)

private fun nameProblem(value: String): String? {
    val clean = value.trim()
    return when {
        clean.length < 2 -> "Wunschname: mindestens 2 Zeichen."
        clean.length > 40 -> "Wunschname: höchstens 40 Zeichen."
        clean.any(Char::isISOControl) -> "Wunschname enthält ungültige Zeichen."
        else -> null
    }
}

private fun designationProblem(value: String): String? =
    if (value.trim().length > 16) "Kennung: höchstens 16 Zeichen." else null

private fun mottoProblem(value: String): String? =
    if (value.trim().length > 80) "Motto: höchstens 80 Zeichen." else null

private fun memberLabel(world: WorldState, id: EntityId): String =
    world.clones.singleOrNull { it.id == id }?.let { "${it.ctNumber} „${it.callsign}“ · ${it.role.label}" }
        ?: world.peopleById[id]?.let { person ->
            val formation = world.groundFormations.firstOrNull { it.commanderId == id }
            if (formation != null) "${person.name} · Kommandeur ${formation.name}" else person.name
        }
        ?: id.value

@Composable
private fun ToggleLine(label: String, selected: Boolean, tag: String, onToggle: () -> Unit) {
    PremiumSecondaryButton(
        label = (if (selected) "✓ " else "○ ") + label,
        onClick = onToggle,
        modifier = Modifier.fillMaxWidth().testTag(tag),
        accent = if (selected) Republic.Mint else Republic.Blue,
    )
}

@Composable
private fun Problem(text: String?, tag: String) {
    if (text != null) Text(text, style = MaterialTheme.typography.bodySmall, color = Republic.Red, modifier = Modifier.testTag(tag))
}

@Composable
private fun IdentityFields(draft: TaskForceDraft, prefix: String) {
    PremiumTextField(
        value = draft.name,
        onValueChange = { draft.name = it.take(60) },
        placeholder = "Wunschname (2–40 Zeichen)",
        modifier = Modifier.testTag("${prefix}_name"),
    )
    Problem(if (draft.name.isEmpty()) null else nameProblem(draft.name), "${prefix}_name_problem")
    PremiumTextField(
        value = draft.designation,
        onValueChange = { draft.designation = it.take(24) },
        placeholder = "Kennung (optional, bis 16 Zeichen)",
        modifier = Modifier.testTag("${prefix}_designation"),
    )
    Problem(designationProblem(draft.designation), "${prefix}_designation_problem")
    PremiumTextField(
        value = draft.motto,
        onValueChange = { draft.motto = it.take(100) },
        placeholder = "Motto (optional, bis 80 Zeichen)",
        modifier = Modifier.testTag("${prefix}_motto"),
    )
    Problem(mottoProblem(draft.motto), "${prefix}_motto_problem")
}

@Composable
private fun EmblemChoice(selected: TaskForceEmblem, onSelect: (TaskForceEmblem) -> Unit) {
    Caption("Wappen")
    ChoiceLine(TaskForceEmblem.entries.map { it to it.label }, selected, onSelect)
}

private fun activeTaskForces(world: WorldState) = world.taskForces.filter { it.status != TaskForceStatus.DISSOLVED }

@Composable
internal fun TaskForceBlock(world: WorldState, fleet: Fleet, model: CampaignViewModel) {
    val system = world.system(fleet.systemId)
    val faction = fleet.factionId
    val factionTaskForces = world.taskForces.filter { it.factionId == faction && it.status != TaskForceStatus.DISSOLVED }
    val hasMandate = world.responsibilities(world.playerId).any { it.military }
    val portControlled = system.controllerId == faction
    val busy = model.busy
    var refusal by remember(fleet.id) { mutableStateOf<String?>(null) }
    var outcome by remember(fleet.id) { mutableStateOf<String?>(null) }
    var pending by remember(fleet.id) { mutableStateOf<PendingTf?>(null) }

    fun issue(success: String, create: (EntityId, EntityId) -> Order) {
        refusal = null
        outcome = null
        pending = PendingTf(success, world.taskForces, model.notice)
        model.submitNaval(done = {}) { id, actor -> create(id, actor) }
    }

    // submit reports a refusal only through the notice; decide applied/refused once the order has settled.
    LaunchedEffect(busy, pending, world.taskForces, model.notice) {
        val p = pending ?: return@LaunchedEffect
        if (busy) return@LaunchedEffect
        if (world.taskForces != p.before) {
            outcome = p.success
            pending = null
        } else if (model.notice != null && model.notice != p.noticeBefore) {
            refusal = model.notice
            pending = null
        }
    }

    // A military order refused elsewhere while this file is open (for example a stale assignment) is shown here too.
    val rejectionTexts = remember { Rejection.entries.map(::rejectionText).toSet() }
    var seenNotice by remember(fleet.id) { mutableStateOf(model.notice) }
    LaunchedEffect(model.notice) {
        val n = model.notice
        if (n != null && n != seenNotice && n in rejectionTexts && pending == null) refusal = n
        seenNotice = n
    }

    RepublicHairline()
    Eyebrow("EINSATZVERBÄNDE · TASKFORCES (${factionTaskForces.size})", Republic.Blue)
    if (!hasMandate) Caption("Ohne militärisches Mandat sind Änderungen an Einsatzverbänden gesperrt.")

    refusal?.let {
        Text("Abgelehnt: $it", style = MaterialTheme.typography.bodyMedium, color = Republic.Red, modifier = Modifier.testTag("taskforce_refusal"))
    }
    outcome?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = Republic.Mint, modifier = Modifier.testTag("taskforce_outcome"))
    }

    if (factionTaskForces.isEmpty()) {
        Caption("Noch kein persistenter Einsatzverband aufgestellt.")
    }
    for (tf in factionTaskForces) {
        TaskForceFile(world, tf, factionTaskForces, hasMandate, busy, ::issue)
    }

    CreateTaskForceForm(world, fleet, system, factionTaskForces.size, hasMandate, portControlled, busy, fleet.id in factionTaskForces.flatMap { it.fleetIds }, ::issue)
}

@Composable
private fun CreateTaskForceForm(
    world: WorldState,
    fleet: Fleet,
    system: StarSystem,
    existing: Int,
    hasMandate: Boolean,
    portControlled: Boolean,
    busy: Boolean,
    fleetTaken: Boolean,
    issue: (String, (EntityId, EntityId) -> Order) -> Unit,
) {
    var open by remember(fleet.id) { mutableStateOf(false) }
    if (!open) {
        PremiumSecondaryButton(
            label = if (fleetTaken) "Weiteren Einsatzverband aufstellen" else "Neuen Einsatzverband mit ${fleet.name} aufstellen",
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth().testTag("create_taskforce"),
            enabled = !busy && hasMandate && portControlled,
            disabledReason = when {
                !hasMandate -> "Für Einsatzverbände fehlt ein militärisches Mandat."
                !portControlled -> "Heimathafen muss unter eigener Kontrolle stehen."
                else -> null
            },
        )
        return
    }
    val draft = remember(fleet.id) { TaskForceDraft(designation = "TF-${existing + 1}") }
    var emblem by remember(fleet.id) { mutableStateOf(TaskForceEmblem.REPUBLIC_CREST) }
    var specialization by remember(fleet.id) { mutableStateOf(TaskForceSpecialization.ASSAULT) }
    val members = remember(fleet.id) { mutableStateListOf<EntityId>() }
    val formations = remember(fleet.id) { mutableStateListOf<EntityId>() }
    var includeFleet by remember(fleet.id) { mutableStateOf(!fleetTaken) }
    val active = activeTaskForces(world)
    val takenMembers = active.flatMap { it.coreMemberIds }.toSet()
    val takenFormations = active.flatMap { it.formationIds }.toSet()
    val eligible = MilitaryCommandDesk.eligibleCoreMembers(world, fleet.factionId).filter { it !in takenMembers }
    val ownFormations = world.groundFormations.filter { it.factionId == fleet.factionId && it.id !in takenFormations }

    RepublicPanel(Modifier.fillMaxWidth().testTag("taskforce_create_form"), color = Republic.Base) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Eyebrow("EINSATZVERBAND AUFSTELLEN · HEIMATHAFEN ${system.name.uppercase()}", Republic.Blue)
            IdentityFields(draft, "tf_create")
            EmblemChoice(emblem) { emblem = it }
            Caption("Spezialisierung")
            ChoiceLine(TaskForceSpecialization.entries.map { it to it.label }, specialization) { specialization = it }
            Caption("Kernpersonal aus vorhandenem Klonkader und Kommandeuren eigener Bodenverbände")
            if (eligible.isEmpty()) Caption("Kein freies Kernpersonal vorhanden. Klone entstehen nur durch legale Ausbildung, nicht kostenlos.")
            for (id in eligible) {
                ToggleLine(memberLabel(world, id), id in members, "tf_create_member_${id.value}") {
                    if (id in members) members.remove(id) else members.add(id)
                }
            }
            if (fleetTaken) {
                Caption("${fleet.name} gehört bereits zu einem Einsatzverband und wird nicht erneut unterstellt.")
            } else {
                ToggleLine("${fleet.name} unterstellen", includeFleet, "tf_create_include_fleet") { includeFleet = !includeFleet }
            }
            Caption("Bodenverbände")
            if (ownFormations.isEmpty()) Caption("Kein freier eigener Bodenverband vorhanden.")
            for (g in ownFormations) {
                ToggleLine("${g.name} · ${g.totalElements} Elemente", g.id in formations, "tf_create_formation_${g.id.value}") {
                    if (g.id in formations) formations.remove(g.id) else formations.add(g.id)
                }
            }
            val problem = nameProblem(draft.name) ?: designationProblem(draft.designation) ?: mottoProblem(draft.motto)
            PremiumPrimaryButton(
                label = "Einsatzverband aufstellen",
                onClick = {
                    issue("Einsatzverband ${draft.name.trim()} aufgestellt") { id, actor ->
                        MilitaryCommandOrder.CreateTaskForce(
                            id = id,
                            actor = actor,
                            name = draft.name,
                            designation = draft.designation.trim().ifEmpty { null },
                            homePortSystemId = system.id,
                            commanderId = world.playerId,
                            specialization = specialization,
                            motto = draft.motto.trim().ifEmpty { null },
                            emblem = emblem,
                            fleetIds = if (includeFleet && !fleetTaken) listOf(fleet.id) else emptyList(),
                            formationIds = formations.toList(),
                            coreMemberIds = members.toList(),
                        )
                    }
                    open = false
                },
                modifier = Modifier.fillMaxWidth().testTag("tf_create_submit"),
                enabled = !busy && problem == null && hasMandate,
            )
            Problem(if (draft.name.isEmpty()) "Wunschname eingeben." else problem, "tf_create_problem")
            PremiumSecondaryButton(
                label = "Abbrechen",
                onClick = { open = false },
                modifier = Modifier.fillMaxWidth().testTag("tf_create_cancel"),
            )
        }
    }
}

private enum class FileEditor { NONE, RENAME, ASSIGN, MERGE }

@Composable
private fun TaskForceFile(
    world: WorldState,
    tf: TaskForce,
    factionTaskForces: List<TaskForce>,
    hasMandate: Boolean,
    busy: Boolean,
    issue: (String, (EntityId, EntityId) -> Order) -> Unit,
) {
    val cmdName = world.peopleById[tf.commanderId]?.name ?: tf.commanderId.value
    val depName = tf.deputyId?.let { world.peopleById[it]?.name } ?: "–"
    val portName = world.systemsById[tf.homePortSystemId]?.name ?: tf.homePortSystemId.value
    val memberNames = tf.coreMemberIds.map { memberLabel(world, it) }
    val formationNames = tf.formationIds.map { world.formationsById[it]?.name ?: it.value }
    val key = tf.id.value
    var editor by remember(tf.id) { mutableStateOf(FileEditor.NONE) }
    val mandateReason = if (!hasMandate) "Für Einsatzverbände fehlt ein militärisches Mandat." else null

    RepublicPanel(Modifier.fillMaxWidth().testTag("taskforce_card_$key"), color = Republic.Base) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "${tf.name}${tf.designation?.let { " ($it)" } ?: ""} · ${tf.status.label}",
                style = MaterialTheme.typography.titleMedium,
                color = Republic.Paper,
                modifier = Modifier.testTag("taskforce_title_$key"),
            )
            Caption("Wappen: ${tf.emblem.label} · ${tf.specialization.label}${tf.motto?.let { " · „$it“" } ?: ""}")
            RepublicHairline()
            KeyValueRow("Heimathafen", portName)
            KeyValueRow("Führung", "$cmdName · Stv.: $depName")
            KeyValueRow("Einheiten", "${tf.fleetIds.size} Flotten · ${tf.formationIds.size} Bodenverbände")
            if (formationNames.isNotEmpty()) KeyValueRow("Bodenverbände", formationNames.joinToString(", "))
            KeyValueRow("Kernpersonal", memberNames.ifEmpty { listOf("Noch kein Kernpersonal zugeteilt") }.joinToString(", "))
            RepublicHairline()

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PremiumSecondaryButton(
                    label = "Umbenennen",
                    onClick = { editor = if (editor == FileEditor.RENAME) FileEditor.NONE else FileEditor.RENAME },
                    modifier = Modifier.weight(1f).testTag("tf_rename_open_$key"),
                    enabled = !busy && hasMandate,
                    disabledReason = mandateReason,
                )
                PremiumSecondaryButton(
                    label = "Unterstellen",
                    onClick = { editor = if (editor == FileEditor.ASSIGN) FileEditor.NONE else FileEditor.ASSIGN },
                    modifier = Modifier.weight(1f).testTag("tf_assign_open_$key"),
                    enabled = !busy && hasMandate,
                    disabledReason = mandateReason,
                )
            }
            // Full width each: next to the lock icon, "Zusammenführen" broke after "Zusammenführe" in a half-width button.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                val others = factionTaskForces.filter { it.id != tf.id }
                PremiumSecondaryButton(
                    label = "Zusammenführen",
                    onClick = { editor = if (editor == FileEditor.MERGE) FileEditor.NONE else FileEditor.MERGE },
                    modifier = Modifier.fillMaxWidth().testTag("tf_merge_open_$key"),
                    enabled = !busy && hasMandate && others.isNotEmpty(),
                    disabledReason = mandateReason ?: if (others.isEmpty()) "Kein zweiter Einsatzverband zum Zusammenführen." else null,
                )
                PremiumDestructiveButton(
                    label = "Auflösen",
                    onClick = {
                        issue("Einsatzverband ${tf.name} aufgelöst") { id, actor -> MilitaryCommandOrder.DissolveTaskForce(id, actor, tf.id) }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("dissolve_tf_$key"),
                    icon = null,
                    enabled = !busy && hasMandate,
                    disabledReason = mandateReason,
                )
            }

            when (editor) {
                FileEditor.RENAME -> RenameEditor(tf, busy) { editor = FileEditor.NONE; issue(it.first, it.second) }
                FileEditor.ASSIGN -> AssignEditor(world, tf, busy) { editor = FileEditor.NONE; issue(it.first, it.second) }
                FileEditor.MERGE -> MergeEditor(tf, factionTaskForces.filter { it.id != tf.id }, busy) { editor = FileEditor.NONE; issue(it.first, it.second) }
                FileEditor.NONE -> Unit
            }
        }
    }
}

private typealias Submission = Pair<String, (EntityId, EntityId) -> Order>

@Composable
private fun RenameEditor(tf: TaskForce, busy: Boolean, submit: (Submission) -> Unit) {
    val draft = remember(tf.id, tf.name, tf.designation, tf.motto) { TaskForceDraft(tf.name, tf.designation.orEmpty(), tf.motto.orEmpty()) }
    var emblem by remember(tf.id, tf.emblem) { mutableStateOf(tf.emblem) }
    val key = tf.id.value
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().testTag("tf_rename_editor_$key")) {
        Eyebrow("UMBENENNEN · KENNUNG · MOTTO · WAPPEN", Republic.Blue)
        IdentityFields(draft, "tf_rename_$key")
        EmblemChoice(emblem) { emblem = it }
        val problem = nameProblem(draft.name) ?: designationProblem(draft.designation) ?: mottoProblem(draft.motto)
        PremiumPrimaryButton(
            label = "Änderung speichern",
            onClick = {
                submit("Einsatzverband ${draft.name.trim()} gespeichert" to { id, actor ->
                    MilitaryCommandOrder.RenameTaskForce(
                        id = id,
                        actor = actor,
                        taskForceId = tf.id,
                        name = draft.name,
                        designation = draft.designation.trim().ifEmpty { null },
                        motto = draft.motto.trim().ifEmpty { null },
                        emblem = emblem,
                    )
                })
            },
            modifier = Modifier.fillMaxWidth().testTag("tf_rename_submit_$key"),
            enabled = !busy && problem == null,
        )
        Problem(problem, "tf_rename_problem_$key")
    }
}

@Composable
private fun AssignEditor(world: WorldState, tf: TaskForce, busy: Boolean, submit: (Submission) -> Unit) {
    val key = tf.id.value
    val members = remember(tf.id, tf.coreMemberIds) { mutableStateListOf<EntityId>().apply { addAll(tf.coreMemberIds) } }
    val formations = remember(tf.id, tf.formationIds) { mutableStateListOf<EntityId>().apply { addAll(tf.formationIds) } }
    val active = activeTaskForces(world)
    val takenMembers = active.filter { it.id != tf.id }.flatMap { it.coreMemberIds }.toSet()
    val takenFormations = active.filter { it.id != tf.id }.flatMap { it.formationIds }.toSet()
    // Current members stay listed even if they would no longer qualify, so they can be released.
    val eligible = (MilitaryCommandDesk.eligibleCoreMembers(world, tf.factionId).filter { it !in takenMembers } + tf.coreMemberIds).distinct()
    val ownFormations = world.groundFormations.filter { it.factionId == tf.factionId && it.id !in takenFormations }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().testTag("tf_assign_editor_$key")) {
        Eyebrow("UNTERSTELLEN · KERNPERSONAL UND BODENVERBÄNDE", Republic.Blue)
        Caption("Kernpersonal (vorhandener Klonkader und Kommandeure eigener Bodenverbände)")
        if (eligible.isEmpty()) Caption("Kein freies Kernpersonal vorhanden.")
        for (id in eligible) {
            ToggleLine(memberLabel(world, id), id in members, "tf_assign_member_${key}_${id.value}") {
                if (id in members) members.remove(id) else members.add(id)
            }
        }
        Caption("Bodenverbände")
        if (ownFormations.isEmpty()) Caption("Kein freier eigener Bodenverband vorhanden.")
        for (g in ownFormations) {
            ToggleLine("${g.name} · ${g.totalElements} Elemente", g.id in formations, "tf_assign_formation_${key}_${g.id.value}") {
                if (g.id in formations) formations.remove(g.id) else formations.add(g.id)
            }
        }
        PremiumPrimaryButton(
            label = "Zuordnung speichern",
            onClick = {
                submit("Zuordnung für ${tf.name} gespeichert" to { id, actor ->
                    MilitaryCommandOrder.ReassignTaskForce(
                        id = id,
                        actor = actor,
                        taskForceId = tf.id,
                        formationIds = formations.toList(),
                        coreMemberIds = members.toList(),
                    )
                })
            },
            modifier = Modifier.fillMaxWidth().testTag("tf_assign_submit_$key"),
            enabled = !busy,
        )
    }
}

@Composable
private fun MergeEditor(tf: TaskForce, others: List<TaskForce>, busy: Boolean, submit: (Submission) -> Unit) {
    val key = tf.id.value
    var target by remember(tf.id) { mutableStateOf(others.firstOrNull()?.id) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().testTag("tf_merge_editor_$key")) {
        Eyebrow("ZUSAMMENFÜHREN · ${tf.name.uppercase()} GEHT AUF IN", Republic.Blue)
        for (other in others) {
            ToggleLine("${other.name}${other.designation?.let { " ($it)" } ?: ""}", other.id == target, "tf_merge_target_${key}_${other.id.value}") {
                target = other.id
            }
        }
        Caption("Flotten, Bodenverbände und Kernpersonal gehen an den Zielverband; ${tf.name} wird aufgelöst.")
        PremiumPrimaryButton(
            label = "Zusammenführen bestätigen",
            onClick = {
                val dst = target ?: return@PremiumPrimaryButton
                submit("${tf.name} eingegliedert" to { id, actor ->
                    MilitaryCommandOrder.MergeTaskForces(id, actor, sourceTaskForceId = tf.id, targetTaskForceId = dst)
                })
            },
            modifier = Modifier.fillMaxWidth().testTag("tf_merge_submit_$key"),
            enabled = !busy && target != null,
        )
    }
}
