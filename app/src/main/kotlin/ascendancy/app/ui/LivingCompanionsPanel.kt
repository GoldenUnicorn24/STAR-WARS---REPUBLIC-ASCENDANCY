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
 * RepublicOS 7 section inside CharacterFile (for non-player NPCs, including canonical NPCs Obi-Wan, Rex, Ahsoka, Yularen, Padmé, Anakin):
 * - Training & Mentoring (CompanionCommand.RunMentoring) with 24h cooldown and same-system check
 * - Voluntary off-duty personal interactions (CompanionCommand.PersonalInteraction), strictly separated from military rank/service
 */
@Composable
internal fun LivingCompanionSection(world: WorldState, person: Person, model: CampaignViewModel) {
    if (person.id == world.playerId) return
    val player = world.player
    val sameSystem = player.locationId == person.locationId
    val inCustody = person.id in world.captivity || player.id in world.captivity
    val unmet = person.id in world.unmet
    val playerAge = GalacticCalendar.age(player, world.hour)
    val partnerAge = GalacticCalendar.age(person, world.hour)

    var selectedFocus by remember(person.id) { mutableStateOf(MentoringFocus.TACTICS) }
    var actorIsMentor by remember(person.id) { mutableStateOf(false) }

    val recentMentoring = world.mentoringLog.filter {
        (it.mentorId == player.id && it.studentId == person.id) || (it.mentorId == person.id && it.studentId == player.id)
    }
    val lastSession = recentMentoring.maxByOrNull { it.hour }
    val cooldownRemaining = lastSession?.let { (LivingCompanionsDesk.MENTORING_COOLDOWN_HOURS - (world.hour - it.hour)).coerceAtLeast(0L) } ?: 0L

    val mentoringBlocked = when {
        unmet -> "Noch nicht begegnet."
        inCustody -> "Während Gewahrsam nicht verfügbar."
        !sameSystem -> "Nur im selben System möglich (Standort: ${world.systemsById[person.locationId]?.name ?: "Unbekannt"})."
        cooldownRemaining > 0L -> "Abklingzeit aktiv: noch $cooldownRemaining h."
        else -> null
    }

    val currentPost = ServicePosts.current(world, person.id)
    val matchingWish = world.wish?.takeIf { it.personId == person.id }
    val mentorRel = world.mentorRelationships.firstOrNull {
        (it.mentorId == player.id && it.studentId == person.id) || (it.mentorId == person.id && it.studentId == player.id)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().testTag("living_companion_section")) {
        RepublicSectionHeader("Dienst und Ausbildung")
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val postSummary = when {
                    currentPost != null -> "Direkt zugeteilt · " + currentPost.name
                    matchingWish != null -> "Versetzungswunsch (wartet auf Mandat): " + matchingWish.posting.label
                    else -> "Eigenständiger Dienst · " + (world.systemsById[person.locationId]?.name ?: person.locationId.value)
                }
                KeyValueRow("Zuteilung", postSummary)
                if (mentorRel != null) {
                    RepublicHairline()
                    Eyebrow("AUSBILDUNG · " + mentorRel.responsibility.uppercase(), if (mentorRel.status == MentorStatus.ACTIVE) Republic.Mint else Republic.Amber)
                    KeyValueRow("Status", mentorRel.status.label)
                    KeyValueRow("Aktuelles Ziel", mentorRel.currentGoal)
                    mentorRel.plan.forEach { step ->
                        KeyValueRow(step.focus.label, "${step.completedSessions}/${step.requiredSessions} Einheiten (Ziel ${step.targetSkill})")
                    }
                    mentorRel.history.takeLast(2).forEach { entry -> Caption("• " + entry.replace(" -> ", " → ")) }
                    if (mentorRel.mentorId == player.id && mentorRel.status in setOf(MentorStatus.ACTIVE, MentorStatus.PAUSED)) {
                        val nextStatus = if (mentorRel.status == MentorStatus.ACTIVE) MentorStatus.PAUSED else MentorStatus.ACTIVE
                        PremiumSecondaryButton(
                            label = if (nextStatus == MentorStatus.PAUSED) "Ausbildung pausieren" else "Ausbildung fortsetzen",
                            onClick = {
                                model.submit { id, actor ->
                                    CompanionCommand.UpdateMentorPlan(id, actor, mentorRel.id, status = nextStatus)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("toggle_mentor_status"),
                            enabled = !model.busy,
                        )
                    }
                } else if (sameSystem && !unmet && !inCustody && person.factionId == player.factionId) {
                    PremiumSecondaryButton(
                        label = "Ausbildung beginnen",
                        onClick = {
                            model.submit { id, actor ->
                                CompanionCommand.StartMentorship(
                                    id = id,
                                    actor = actor,
                                    studentId = person.id,
                                    responsibility = "Offiziers- & Einsatzmentoring",
                                    currentGoal = "Gefechts- und Führungsreife",
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("start_mentorship"),
                        enabled = !model.busy,
                    )
                }
            }
        }

        RepublicSectionHeader("Gemeinsam üben")
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceLine(
                    options = listOf(false to "Von ${person.name} lernen", true to "${person.name} anleiten"),
                    selected = actorIsMentor,
                    onSelect = { actorIsMentor = it },
                )
                ChoiceLine(
                    options = MentoringFocus.entries.map { it to it.label },
                    selected = selectedFocus,
                    onSelect = { selectedFocus = it },
                )
                PremiumSecondaryButton(
                    label = "Übung beginnen · ${selectedFocus.label}",
                    onClick = {
                        model.submit { id, actor ->
                            CompanionCommand.RunMentoring(id, actor, person.id, selectedFocus, actorIsMentor)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("run_mentoring"),
                    enabled = !model.busy && mentoringBlocked == null,
                    disabledReason = mentoringBlocked,
                )
                if (recentMentoring.isNotEmpty()) {
                    Caption("Letzte Sitzungen (${recentMentoring.size}):")
                    for (session in recentMentoring.takeLast(3).asReversed()) {
                        Text(
                            text = "${timestamp(session.hour)} · ${session.focus.label} (+${session.skillGain})",
                            style = MaterialTheme.typography.bodySmall,
                            color = Republic.Paper,
                        )
                    }
                }
            }
        }

        RepublicSectionHeader("Abseits des Dienstes")
        RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val barrier = when { unmet -> "Noch nicht begegnet."; inCustody -> "Während Gewahrsam nicht verfügbar."; !sameSystem -> "Dafür müsst ihr im selben System sein. ${person.name.substringBefore(' ')} ist auf ${world.systemsById[person.locationId]?.name ?: "unbekanntem Kurs"}."; else -> null }
                Caption(barrier ?: "Freiwillig und ohne Folgen für Rang oder Befehlsgewalt.")
                if (barrier == null) for (kind in PersonalInteractionKind.entries) {
                    val blocked = when {
                        unmet -> "Noch nicht begegnet."
                        inCustody -> "Während Gewahrsam nicht verfügbar."
                        !sameSystem -> "Nur im selben System möglich."
                        kind.romantic && world.circle == CircleMode.NONE -> "Persönliches Umfeld in den Regeln deaktiviert."
                        kind.romantic && (playerAge < 18 || partnerAge < 18) -> "Romantische Vertiefung erst ab 18 Jahren."
                        else -> null
                    }
                    PremiumSecondaryButton(
                        label = kind.label,
                        onClick = {
                            model.submit { id, actor ->
                                CompanionCommand.PersonalInteraction(id, actor, person.id, kind)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("personal_interaction_${kind.name}"),
                        enabled = !model.busy && blocked == null,
                        disabledReason = blocked,
                    )
                }
            }
        }
    }
}

/**
 * RepublicOS 7 HoloNet Broadcasts panel inside HoloNet -> Nachrichten:
 * Displays published HoloBroadcasts and provides a composer for CompanionCommand.PublishHoloBroadcast.
 */
@Composable
internal fun HoloBroadcastsSection(world: WorldState, model: CampaignViewModel) {
    var showComposer by remember { mutableStateOf(false) }
    var channel by remember { mutableStateOf(HoloChannel.FRONT_DISPATCH) }
    var headline by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }

    val validationError = when {
        headline.trim().length !in 3..120 -> "Schlagzeile benötigt 3–120 Zeichen."
        body.trim().length !in 3..600 -> "Meldungstext benötigt 3–600 Zeichen."
        else -> null
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().testTag("holo_broadcasts_section")) {
        RepublicSectionHeader("HoloNet-Sendungen", world.holoBroadcasts.size.let { if (it == 1) "1 AUSSTRAHLUNG" else "$it AUSSTRAHLUNGEN" })
        PremiumSecondaryButton(
            label = if (showComposer) "Sendung schließen" else "Eigene HoloNet-Sendung veröffentlichen",
            onClick = { showComposer = !showComposer },
            modifier = Modifier.fillMaxWidth().testTag("toggle_holo_broadcast"),
        )
        if (showComposer) {
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("holo_broadcast_composer")) {
                    ChoiceLine(
                        options = HoloChannel.entries.map { it to it.label },
                        selected = channel,
                        onSelect = { channel = it },
                    )
                    PremiumTextField(headline, { headline = it.take(120) }, "Schlagzeile (3–120 Zeichen)", modifier = Modifier.testTag("holo_headline"))
                    PremiumTextField(body, { body = it.take(600) }, "Meldungstext (3–600 Zeichen)", modifier = Modifier.testTag("holo_body"))
                    PremiumPrimaryButton(
                        label = "Über ${channel.label} ausstrahlen",
                        onClick = {
                            model.submit { id, actor ->
                                CompanionCommand.PublishHoloBroadcast(
                                    id, actor, channel, headline.trim(), body.trim(), world.player.locationId,
                                )
                            }
                            headline = ""
                            body = ""
                            showComposer = false
                        },
                        modifier = Modifier.fillMaxWidth().testTag("confirm_holo_broadcast"),
                        enabled = !model.busy && validationError == null,
                        disabledReason = validationError,
                    )
                }
            }
        }
        for (entry in world.holoBroadcasts.takeLast(6).asReversed()) {
            RepublicPanel(Modifier.fillMaxWidth(), color = Republic.Base) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val place = entry.systemId?.let { world.systemsById[it]?.name }
                    Overline(listOfNotNull(entry.channel.label.uppercase(), place, timestamp(entry.hour)).joinToString(" · "), Republic.Blue)
                    Text(entry.headline, style = MaterialTheme.typography.titleSmall, color = Republic.Paper)
                    Text(entry.body, style = MaterialTheme.typography.bodySmall, color = Republic.Muted)
                }
            }
        }
    }
}
