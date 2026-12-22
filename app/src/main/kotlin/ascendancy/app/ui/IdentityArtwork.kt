package ascendancy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import ascendancy.app.art.Artwork
import ascendancy.app.art.currentArtCatalog
import ascendancy.designsystem.Eyebrow
import ascendancy.designsystem.Glyphs
import ascendancy.designsystem.Republic
import ascendancy.designsystem.StatusBadge
import ascendancy.model.*

/** Distinct authentic color identity for each major organization and faction. */
internal fun organizationAccent(organization: Organization, world: WorldState): Color = when (organization.id.value) {
    "org.republic" -> Republic.Blue
    "org.high-command" -> Republic.HighCommandBrass
    "org.navy", "org.sector-command", "org.first", "org.patrol" -> Republic.Blue
    "org.gar", "org.kamino-training" -> Republic.Crimson
    "org.jedi" -> Republic.Mint
    "org.intelligence" -> Republic.Periwinkle
    "org.kdy" -> Republic.Amber
    "org.confederacy" -> Republic.Red
    "org.techno-union" -> Republic.Violet
    "org.trade" -> Republic.Neutral
    else -> {
        val allegiance = world.factions.find { it.id == organization.factionId }?.allegiance ?: Allegiance.NEUTRAL
        allegianceColor(allegiance)
    }
}

internal fun organizationCategoryLabel(organization: Organization): String = when (organization.id.value) {
    "org.republic" -> "STAATSMACHT"
    "org.high-command" -> "OBERKOMMANDO"
    "org.navy" -> "FLOTTENKOMMANDO"
    "org.sector-command" -> "SEKTORKOMMANDO"
    "org.first", "org.patrol" -> "FLOTTENVERBAND"
    "org.gar" -> "ARMEEKOMMANDO"
    "org.kamino-training" -> "AUSBILDUNGSZENTRUM"
    "org.jedi" -> "JEDI-ORDEN"
    "org.intelligence" -> "GEHEIMDIENST"
    "org.kdy" -> "RÜSTUNGSWERFT"
    "org.confederacy" -> "SEPARATISTEN"
    "org.techno-union" -> "KONZERNVERBAND"
    "org.trade" -> "HANDELSKORRIDOR"
    else -> if (organization.ownerPersonId != null) "EIGENGRÜNDUNG" else "ORGANISATION"
}

internal fun organizationSealIcon(organization: Organization): ImageVector = when (organization.id.value) {
    "org.republic" -> Glyphs.EmblemRepublic
    "org.high-command" -> Glyphs.EmblemHighCommand
    "org.navy", "org.sector-command", "org.first", "org.patrol" -> Glyphs.EmblemNavy
    "org.gar" -> Glyphs.EmblemGar
    "org.kamino-training" -> Glyphs.EmblemKamino
    "org.jedi" -> Glyphs.EmblemJedi
    "org.intelligence" -> Glyphs.EmblemIntelligence
    "org.kdy" -> Glyphs.EmblemKdy
    "org.confederacy" -> Glyphs.EmblemSeparatist
    "org.techno-union" -> Glyphs.EmblemTechnoUnion
    "org.trade" -> Glyphs.EmblemNeutral
    else -> if (organization.ownerPersonId != null) Glyphs.Flag else Glyphs.EmblemNeutral
}

internal fun factionEmblemIcon(allegiance: Allegiance): ImageVector = when (allegiance) {
    Allegiance.REPUBLIC -> Glyphs.EmblemRepublic
    Allegiance.SEPARATIST -> Glyphs.EmblemSeparatist
    Allegiance.NEUTRAL -> Glyphs.EmblemNeutral
}

/**
 * Renders the Clone Wars-era faction emblem (8-spoke Galactic Republic roundel, 6-sided CIS hex,
 * or neutral astrogation compass). Automatically upgrades to locally imported WebP emblems if present.
 */
@Composable
internal fun FactionEmblem(
    allegiance: Allegiance,
    size: Int = 28,
    modifier: Modifier = Modifier,
    showMedallion: Boolean = true,
) {
    val accent = allegianceColor(allegiance)
    val catalog = currentArtCatalog()
    val orgId = when (allegiance) {
        Allegiance.REPUBLIC -> EntityId("org.republic")
        Allegiance.SEPARATIST -> EntityId("org.confederacy")
        Allegiance.NEUTRAL -> EntityId("org.trade")
    }
    val resolved = catalog.resolveOrganization(orgId, variant = "emblem")
    val shape = RoundedCornerShape((size * 0.3f).dp.coerceIn(6.dp, 14.dp))

    if (!showMedallion) {
        if (resolved != null) {
            Artwork(
                id = resolved.id,
                variant = resolved.variant,
                modifier = modifier.size(size.dp),
                description = allegianceLabel(allegiance),
                contentScale = ContentScale.Fit,
                fallback = {
                    Icon(
                        imageVector = factionEmblemIcon(allegiance),
                        contentDescription = allegianceLabel(allegiance),
                        modifier = Modifier.size(size.dp),
                        tint = accent,
                    )
                },
            )
        } else {
            Icon(
                imageVector = factionEmblemIcon(allegiance),
                contentDescription = allegianceLabel(allegiance),
                modifier = modifier.size(size.dp),
                tint = accent,
            )
        }
        return
    }

    Box(
        modifier = modifier
            .size(size.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.22f), Republic.Oled.copy(alpha = 0.92f)),
                ),
            )
            .border(0.85.dp, accent.copy(alpha = 0.55f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (resolved != null) {
            Artwork(
                id = resolved.id,
                variant = resolved.variant,
                modifier = Modifier.fillMaxSize().padding((size * 0.1f).dp),
                description = allegianceLabel(allegiance),
                contentScale = ContentScale.Fit,
            )
        } else {
            Icon(
                imageVector = factionEmblemIcon(allegiance),
                contentDescription = allegianceLabel(allegiance),
                modifier = Modifier.size((size * 0.66f).dp),
                tint = accent,
            )
        }
    }
}

/**
 * Compact faction identity pill combining the Clone Wars faction emblem with label.
 */
@Composable
internal fun FactionBadge(
    allegiance: Allegiance,
    modifier: Modifier = Modifier,
    label: String = allegianceLabel(allegiance),
) {
    val accent = allegianceColor(allegiance)
    Row(
        modifier = modifier
            .clip(Republic.Pill)
            .background(Republic.Oled.copy(alpha = 0.80f))
            .background(accent.copy(alpha = 0.14f))
            .border(0.75.dp, accent.copy(alpha = 0.45f), Republic.Pill)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FactionEmblem(allegiance = allegiance, size = 16, showMedallion = false)
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            maxLines = 1,
            softWrap = false,
        )
    }
}

internal fun trackAccent(track: ServiceTrack?): Color = when (track) {
    ServiceTrack.NAVY -> Republic.Navy
    ServiceTrack.ARMY -> Republic.Crimson
    ServiceTrack.CIVIL -> Republic.Mint
    ServiceTrack.CORPORATE -> Republic.Amber
    ServiceTrack.JEDI -> Republic.JediTeal
    ServiceTrack.COMMAND -> Republic.Metal
    ServiceTrack.ENLISTED -> Republic.Crimson
    ServiceTrack.WORK -> Republic.Mint
    null -> Republic.Muted
}

internal fun trackLabel(track: ServiceTrack): String = when (track) {
    ServiceTrack.NAVY -> "Republic Navy"
    ServiceTrack.ARMY -> "Grand Army"
    ServiceTrack.CIVIL -> "Zivildienst & Senat"
    ServiceTrack.CORPORATE -> "Wirtschaft & Werft"
    ServiceTrack.JEDI -> "Jedi-Orden"
    ServiceTrack.COMMAND -> "Militärisches Mandat"
    ServiceTrack.ENLISTED -> "Mannschaft"
    ServiceTrack.WORK -> "Zivilberuf"
}

internal fun eventKindColor(kind: EventKind): Color = when (kind) {
    EventKind.APPOINTMENT, EventKind.PROMOTION, EventKind.TRANSFER -> Republic.Blue
    EventKind.APPLICATION, EventKind.RECOMMENDATION, EventKind.TRAINING, EventKind.PERSONNEL_RECORD -> Republic.Periwinkle
    EventKind.RESIGNATION, EventKind.DISMISSAL, EventKind.TERM_ENDED -> Republic.Amber
    EventKind.ORGANIZATION, EventKind.MEMBERSHIP, EventKind.DELEGATION -> Republic.Mint
    EventKind.RELATIONSHIP, EventKind.BIRTHDAY -> Republic.Rose
    EventKind.CONFLICT, EventKind.CRISIS, EventKind.SHORTAGE, EventKind.CASUALTY -> Republic.Red
    EventKind.OFFENSIVE, EventKind.BLOCKADE, EventKind.TERRITORY -> Republic.Amber
    EventKind.FLEET_MOVEMENT, EventKind.PRODUCTION, EventKind.READINESS -> Republic.Crimson
    EventKind.CAPTIVITY -> Republic.Amber
    EventKind.REBUILT -> Republic.Mint
    EventKind.COUNCIL, EventKind.TREATY -> Republic.Metal
    EventKind.CONTRACT_ENDED -> Republic.Neutral
}

internal fun WorldState.allegianceOf(person: Person): Allegiance =
    factions.find { it.id == person.factionId }?.allegiance ?: Allegiance.NEUTRAL

internal fun WorldState.primaryRank(personId: EntityId): Rank? =
    membershipsByPerson[personId].orEmpty()
        .mapNotNull { ranksById[it.rankId] }
        .maxByOrNull { it.level }
        // An elected senator has an office and no grade of the administration. The office stands in the file of the person.
        ?.takeUnless { it.track == ServiceTrack.CIVIL && CanonRegister.forPerson(personId) != null }

internal fun WorldState.primaryMembership(personId: EntityId): OrganizationMembership? =
    membershipsByPerson[personId].orEmpty()
        .maxByOrNull { ranksById[it.rankId]?.level ?: 0 }

internal fun WorldState.activeAppointmentsOf(personId: EntityId): List<Appointment> =
    appointmentsByPerson[personId].orEmpty().filter { it.active(hour) }

internal fun WorldState.activePositionsOf(personId: EntityId): List<Position> =
    activeAppointmentsOf(personId).mapNotNull { positionsById[it.positionId] }

internal fun WorldState.partnerOf(personId: EntityId): Person? {
    val rel = relationshipsByPerson[personId].orEmpty().firstOrNull {
        RelationshipType.PARTNER in it.types || RelationshipType.SPOUSE in it.types
    } ?: return null
    return peopleById[rel.to]
}

internal fun permissionLabel(permission: Permission): String = when (permission) {
    Permission.ISSUE_FLIGHT_ORDERS -> "Flottenbefehle"
    Permission.COMMISSION_SHIP -> "Schiffbauaufträge"
    Permission.APPOINT -> "Ernennungen"
    Permission.RECOMMEND -> "Empfehlungen"
    Permission.ADMIT_MEMBER -> "Mitgliederaufnahme"
    Permission.ESTABLISH_ORGANIZATION -> "Organisationsgründung"
    Permission.GRANT_MANDATE -> "Vollmachtsvergabe"
    Permission.COMMAND_GROUND -> "Bodenkommando"
    Permission.TRAIN_TROOPS -> "Truppenausbildung"
}

/**
 * Renders an organization's reviewed emblem artwork if imported via manifest.json,
 * or a precision Clone Wars-inspired RepublicOS 4.0 vector insignia medallion.
 */
@Composable
internal fun OrganizationEmblem(
    organization: Organization,
    world: WorldState,
    size: Int = 44,
    modifier: Modifier = Modifier,
) {
    val accent = organizationAccent(organization, world)
    val catalog = currentArtCatalog()
    val resolved = catalog.resolveOrganization(organization.id, organization.artwork, variant = "emblem")
    val shape = RoundedCornerShape((size * 0.28f).dp.coerceIn(10.dp, 18.dp))

    Box(
        modifier = modifier
            .size(size.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.22f), Republic.Oled.copy(alpha = 0.94f)),
                ),
            )
            .border(1.dp, accent.copy(alpha = 0.58f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (resolved != null) {
            Artwork(
                id = resolved.id,
                variant = resolved.variant,
                modifier = Modifier.fillMaxSize().padding((size * 0.1f).dp),
                description = "Wappen von ${organization.name}",
                contentScale = ContentScale.Fit,
            )
        } else {
            Box(
                Modifier
                    .size((size * 0.80f).dp)
                    .clip(CircleShape)
                    .background(Republic.Oled.copy(alpha = 0.55f))
                    .border(0.75.dp, accent.copy(alpha = 0.34f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = organizationSealIcon(organization),
                    contentDescription = organization.name,
                    modifier = Modifier.size((size * 0.54f).dp),
                    tint = accent,
                )
            }
        }
    }
}

/**
 * Renders an organization hero banner — uses reviewed `hero` WebP when imported,
 * or an atmospheric obsidian command header with emblem, accent aura, and headquarters metadata.
 */
@Composable
internal fun OrganizationBanner(
    organization: Organization,
    world: WorldState,
    openVacancies: Int,
    modifier: Modifier = Modifier,
) {
    val accent = organizationAccent(organization, world)
    val catalog = currentArtCatalog()
    val heroArt = catalog.resolveOrganization(organization.id, organization.artwork, variant = "hero")
    val hq = organization.systemId?.let { world.systemsById[it] }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (heroArt != null) 186.dp else 132.dp)
            .clip(Republic.Corner)
            .background(
                Brush.linearGradient(
                    listOf(accent.copy(alpha = 0.18f), Republic.Base, Republic.Oled),
                ),
            )
            .border(0.75.dp, accent.copy(alpha = 0.35f), Republic.Corner),
    ) {
        if (heroArt != null) {
            Artwork(
                id = heroArt.id,
                variant = heroArt.variant,
                modifier = Modifier.matchParentSize(),
                description = "Banner von ${organization.name}",
                contentScale = ContentScale.Crop,
            )
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(
                        0f to Republic.Oled.copy(alpha = 0.28f),
                        0.45f to Republic.Oled.copy(alpha = 0.65f),
                        1f to Republic.Oled.copy(alpha = 0.96f),
                    ),
                ),
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Eyebrow(organizationCategoryLabel(organization), accent)
                if (openVacancies > 0) {
                    StatusBadge("$openVacancies offen", Republic.Amber)
                } else {
                    StatusBadge("Besetzt", Republic.Mint)
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OrganizationEmblem(organization, world, size = 56)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(organization.name, style = MaterialTheme.typography.headlineSmall, color = Republic.Paper)
                    Text(
                        hq?.let { "Sitz: ${it.name} (${it.region})" } ?: organization.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = Republic.Muted,
                    )
                }
            }
        }
    }
}
