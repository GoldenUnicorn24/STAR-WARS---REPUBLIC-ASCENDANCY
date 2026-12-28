package ascendancy.app.ui

import androidx.compose.ui.graphics.Color
import ascendancy.designsystem.Republic
import ascendancy.model.*
import ascendancy.simulation.Rejection
import java.text.NumberFormat
import java.util.Locale

internal fun number(value: Long) = NumberFormat.getIntegerInstance(Locale.GERMANY).format(value)

internal fun signedNumber(value: Long): String = when {
    value > 0L -> "+${number(value)}"
    else -> number(value)
}

internal fun duration(hours: Long): String {
    val safe = hours.coerceAtLeast(0L)
    val days = safe / 24
    val rest = safe % 24
    return when {
        days == 0L -> "$rest Std."
        rest == 0L -> "$days Tg."
        else -> "$days Tg. $rest Std."
    }
}

internal fun timestamp(hour: Long): String {
    val date = GalacticCalendar.date(hour)
    return "${date.day.toString().padStart(2, '0')}.${date.month.toString().padStart(2, '0')}. · ${date.hour.toString().padStart(2, '0')}:00"
}

internal fun galacticDate(hour: Long) = "${GalacticCalendar.date(hour).eraYear} · ${timestamp(hour)}"

internal fun conditionColor(condition: Int): Color = when {
    condition >= 85 -> Republic.Mint
    condition >= 55 -> Republic.Amber
    else -> Republic.Red
}

internal fun rejectionText(reason: Rejection): String = when (reason) {
    Rejection.INVALID -> "Der Auftrag ist in dieser Form nicht mehr verfügbar."
    Rejection.AUTHORITY -> "Für diesen Auftrag fehlt eine gültige Vollmacht."
    Rejection.IN_TRANSIT -> "Der Verband ist im Transit."
    Rejection.NO_ROUTE -> "Keine freigegebene Hyperraumroute."
    Rejection.ALREADY_THERE -> "Der Verband befindet sich bereits in diesem System."
    Rejection.INSUFFICIENT_RESOURCES -> "Budget oder Bestand reichen für den Auftrag nicht aus."
    Rejection.YARD_OCCUPIED -> "Werftplätze und Warteschlange sind voll ausgelastet."
    Rejection.POSITION_OCCUPIED -> "Der Dienstposten ist besetzt."
    Rejection.INCOMPATIBLE_POST -> "Die Person hat bereits einen unvereinbaren Dienstposten."
    Rejection.MEMBERSHIP_REQUIRED -> "Die Person muss Mitglied der zuständigen Organisation sein."
    Rejection.QUALIFICATIONS -> "Voraussetzungen für diese Aktion fehlen. Prüfe Rang, Dienstzeit, Erfahrung und Empfehlungen."
    Rejection.APPLICATION_REQUIRED -> "Die ausgewählte Person muss sich für den Posten bewerben."
    Rejection.COOLDOWN -> "Die Aktion ist erst nach der Wartezeit wieder verfügbar."
    Rejection.NOT_PRESENT -> "Für diese Interaktion ist ein gemeinsamer Aufenthaltsort oder ein bestehender Kontakt erforderlich."
    Rejection.RELATIONSHIP_REQUIRED -> "Zugehörigkeit oder Beziehung reichen für die Zustimmung noch nicht aus."
    Rejection.ALREADY_EXISTS -> "Dieser Eintrag besteht bereits."
    Rejection.IN_BATTLE -> "Während eines aktiven Gefechts ist diese Aktion gesperrt."
    Rejection.SYSTEM_DAMAGED -> "Kritische Sprung- oder Betriebssysteme (Hülle, Antrieb oder Hyperantrieb) unterschreiten das Minimum."
    Rejection.CREW_SHORTAGE -> "Die Besatzung reicht für diesen Einsatz nicht aus. Personal zuerst ergänzen."
    Rejection.HANGAR_FULL -> "Keine ausreichende Hangarkapazität auf diesem Trägerschiff."
    Rejection.ERA_LOCKED -> "Diese Klasse ist im aktuellen Kriegsjahr noch nicht freigegeben."
    Rejection.TRANSPORT_REQUIRED -> "Transport- oder Schwerlastkapazität (LAAT/c oder Angriffstransporter) fehlt."
    Rejection.ORBIT_CONTESTED -> "Feindliche Raumverbände blockieren den Orbit. Zuerst Raumüberlegenheit herstellen."
    Rejection.QUEUE_FULL -> "Die Warteschlange hat ihre maximale Auslastung erreicht."
    Rejection.FACILITY_OCCUPIED -> "Alle Ausbildungs- oder Fertigungsplätze dieser Anlage sind belegt."
    Rejection.MANDATE_LIMIT -> "Der Auftrag übersteigt den Rahmen, den dein Mandat pro Auftrag erlaubt."
    Rejection.SUPPORT_ONLY -> "Dieser Verband besteht nur aus Versorgungsschiffen. Für Kampfaufträge braucht er Kriegsschiffe."
    Rejection.CAPTIVE -> "In Gewahrsam der Gegenseite ist das nicht möglich."
    Rejection.DEPENDENT -> "Zwischen euch besteht ein Dienst-, Ausbildungs- oder Gewahrsamsverhältnis. Eine Partnerschaft ist erst danach möglich."
    Rejection.GARRISON -> "Eine Garnison bleibt auf ihrer Welt."
    Rejection.COMMITTED -> "Die Person ist bereits gebunden."
    Rejection.NOT_ADULT -> "Eine Partnerschaft setzt voraus, dass beide nach Lebensjahren erwachsen sind."
}

internal fun allegianceColor(value: Allegiance): Color = when (value) {
    Allegiance.REPUBLIC -> Republic.Navy
    Allegiance.SEPARATIST -> Republic.Red
    Allegiance.NEUTRAL -> Republic.Neutral
}

internal fun allegianceLabel(value: Allegiance): String = when (value) {
    Allegiance.REPUBLIC -> "Republik"
    Allegiance.SEPARATIST -> "Separatisten"
    Allegiance.NEUTRAL -> "Neutral"
}

internal fun WorldState.allegiance(system: StarSystem) = factions.first { it.id == system.controllerId }.allegiance

internal fun WorldState.location(fleet: Fleet): String = fleet.voyage?.let {
    "Nach ${system(it.legs.last()).name} · ${duration(it.arrivalHour - hour)}"
} ?: system(fleet.systemId).name

internal fun WorldState.flagshipHull(fleet: Fleet): Hull? {
    val fleetShips = shipsByFleet[fleet.id].orEmpty()
    return fleetShips
        .map { hull(it.hullId) }
        .maxByOrNull { it.cost.credits }
}

internal fun WorldState.compositionSummary(fleet: Fleet): String {
    return shipsByFleet[fleet.id].orEmpty()
        .groupBy { hull(it.hullId).name }
        .entries
        .sortedByDescending { (_, list) -> list.size }
        .joinToString(" · ") { (name, list) -> "${list.size}× $name" }
}

internal data class Brief(
    val category: String,
    val channel: String,
    val title: String,
    val body: String,
    val color: Color,
    val senderId: EntityId?,
)

internal fun WorldState.fleetCommander(fleet: Fleet): Person? {
    val organization = fleet.organizationId ?: return null
    val post = positions.singleOrNull { it.organizationId == organization && it.kind == PositionKind.LEAD } ?: return null
    val holder = appointmentsByPosition[post.id] ?: return null
    return peopleById[holder.personId]
}

internal fun WorldState.brief(report: Dispatch): Brief {
    val destination = report.systemId?.let { system(it).name }.orEmpty()
    val fleet = fleets.find { it.id == report.subjectId }
    val fleetName = report.detail ?: fleet?.name.orEmpty()
    val fleetCommanderId = fleet?.let { fleetCommander(it)?.id }
    val yardSupervisor = shipyards.singleOrNull { it.systemId == report.systemId }?.supervisorId
    return when (report.kind) {
        DispatchKind.NAVAL -> Brief(
            "FLOTTENDIENST", "Militär", "Flottendienst · $destination",
            report.detail.orEmpty(), Republic.Blue, fleetCommanderId,
        )
        DispatchKind.BRIEFING -> Brief(
            category = "KOMMANDO",
            channel = "Militär",
            title = "Einsatzverband bereit",
            body = "Der Verband und die Orbitalwerft stehen in Kuat bereit. Beobachte den neutralen Korridor von Vulpter.",
            color = Republic.Blue,
            senderId = EntityId("person.keth"),
        )
        DispatchKind.DEPARTURE -> Brief(
            category = "FLUGLEITUNG",
            channel = "Militär",
            title = "Abflug nach $destination",
            body = "$fleetName ist in den Hyperraum eingetreten. Die Treibstoffkosten wurden gebucht.",
            color = Republic.Blue,
            senderId = fleetCommanderId,
        )
        DispatchKind.ARRIVAL -> Brief(
            category = "FLUGLEITUNG",
            channel = "Militär",
            title = "Ankunft in $destination",
            body = "$fleetName hat das Ziel erreicht und wartet auf weitere Befehle.",
            color = Republic.Mint,
            senderId = fleetCommanderId,
        )
        DispatchKind.ORDER -> Brief(
            category = "WERFT",
            channel = "Werft",
            title = if (report.detail?.startsWith("Storniert") == true) "Bauauftrag storniert" else "Bauauftrag angenommen",
            body = "Die Werft${if (destination.isNotBlank()) " in $destination" else ""} meldet: ${report.detail}.",
            color = Republic.Blue,
            senderId = yardSupervisor,
        )
        DispatchKind.COMMISSIONED -> Brief(
            category = "WERFT",
            channel = "Werft",
            title = "Schiff in Dienst gestellt",
            body = "${ships.find { it.id == report.subjectId }?.name.orEmpty()} wurde dem Verband vor Ort in $destination zugeteilt.",
            color = Republic.Mint,
            senderId = yardSupervisor,
        )
        DispatchKind.DISRUPTION -> Brief(
            category = "DRINGEND",
            channel = "Versorgung",
            title = "Zwischenfall in $destination",
            body = "Separatistische Störsignale unterbrechen die zivile Versorgung. ${report.detail} Treibstoff gingen verloren. Ein Verband vor Ort kann den Korridor sichern.",
            color = Republic.Amber,
            senderId = EntityId("person.bex"),
        )
        DispatchKind.RELIEF -> Brief(
            category = "VERSORGUNG",
            channel = "Versorgung",
            title = "Korridor wieder offen",
            body = "$fleetName sichert Vulpter. Die Versorgung schreibt dem Flottenkonto 900 Credits und 24 Treibstoff gut.",
            color = Republic.Mint,
            senderId = EntityId("person.oss"),
        )
        DispatchKind.COMMERCE -> Brief(
            category = "HANDEL",
            channel = "Zivil",
            title = "Zivile Lieferung verbucht",
            body = "$destination meldet den Abschluss eines Transportauftrags. Dem Flottenkonto wurden ${report.detail} Credits gutgeschrieben.",
            color = Republic.Neutral,
            senderId = EntityId("person.sarn"),
        )
        DispatchKind.BATTLE -> Brief(
            category = "RAUMGEFECHT",
            channel = "Militär",
            title = "Gefechtsmeldung · $destination",
            body = report.detail.orEmpty(),
            color = Republic.Red,
            senderId = fleetCommanderId ?: EntityId("person.keth"),
        )
        DispatchKind.GROUND_OP -> Brief(
            category = "BODENOPERATION",
            channel = "Militär",
            title = "Bodeneinsatz · $destination",
            body = report.detail.orEmpty(),
            color = Republic.Crimson,
            senderId = EntityId("person.gar-general"),
        )
        DispatchKind.SQUADRON -> Brief(
            category = "LUFTGRUPPE",
            channel = "Militär",
            title = "Staffelmeldung · $destination",
            body = report.detail.orEmpty(),
            color = Republic.Blue,
            senderId = yardSupervisor ?: fleetCommanderId,
        )
        DispatchKind.TRAINING -> Brief(
            category = "AUSBILDUNG",
            channel = "Militär",
            title = "Ausbildungsbericht · $destination",
            body = report.detail.orEmpty(),
            color = Republic.Mint,
            senderId = EntityId("person.gar-general"),
        )
        DispatchKind.ENCOUNTER -> Brief(
            category = "PERSÖNLICH", channel = "Privat", title = if (destination.isBlank()) "Persönliche Nachricht" else "Begegnung · $destination",
            body = report.detail.orEmpty(), color = Republic.Rose, senderId = null,
        )
        DispatchKind.OPERATION -> Brief(
            category = "OPERATION", channel = "Militär", title = "Einsatzstab · $destination",
            body = report.detail.orEmpty(), color = Republic.Blue, senderId = null,
        )
        DispatchKind.CUSTODY -> Brief(
            category = "PERSONAL", channel = "Militär", title = "Vermisste und Gefangene",
            body = report.detail.orEmpty(), color = Republic.Amber, senderId = null,
        )
        DispatchKind.ROUTINE -> Brief(
            category = "STELLVERTRETUNG", channel = "Militär", title = "Routinebericht · $destination",
            body = report.detail.orEmpty(), color = Republic.Mint, senderId = report.subjectId,
        )
        DispatchKind.MISSION -> if (report.causeId?.value?.startsWith("duty.") == true) Brief(
            category = "DIENSTJOURNAL", channel = "Dienst", title = "Dienstbericht · $destination",
            body = report.detail.orEmpty(), color = Republic.Blue, senderId = report.subjectId,
        ) else Brief(
            category = "EINSATZBEFEHL",
            channel = "Militär",
            title = "Operativer Befehl · $destination",
            body = report.detail.orEmpty(),
            color = Republic.Blue,
            senderId = fleetCommanderId,
        )
    }
}

internal fun WorldState.sender(report: Dispatch): Person? {
    val id = brief(report).senderId ?: return null
    return people.find { it.id == id }
}

internal fun LedgerReason.label() = when (this) {
    LedgerReason.RESUPPLY -> "Nachversorgung"
    LedgerReason.REPAIR -> "Reparatur"
    LedgerReason.COMMISSION -> "Fertigung"
    LedgerReason.DEPARTURE -> "Flottenabflug"
    LedgerReason.DAILY_ALLOCATION -> "Zuteilung"
    LedgerReason.DISRUPTION -> "Versorgungsstörung"
    LedgerReason.RELIEF -> "Geleitschutz"
    LedgerReason.REFUND -> "Storno-Erstattung"
    LedgerReason.CREW_REPLACEMENT -> "Personalersatz"
    LedgerReason.SQUADRON -> "Staffelfertigung"
    LedgerReason.GROUND_TRAINING -> "Truppenausbildung"
    LedgerReason.BATTLE_UPKEEP -> "Gefechtslogistik"
    LedgerReason.MISSION_GRANT -> "Zuweisung für Auftrag"
    LedgerReason.BUILDUP_GRANT -> "Einmalige Aufbau-Zuweisung"
    LedgerReason.MEDIATION -> "Neutrale Vermittlung"
    LedgerReason.TRADE -> "Wöchentliche Handelsabgabe"
    LedgerReason.WORKS -> "Bau und Unterhalt"
    LedgerReason.EXERCISE -> "Übung"
    LedgerReason.DECISION -> "Deine Entscheidung"
    LedgerReason.SEIZED -> "Übernommene Fracht"
}

internal fun Resources.label() = buildList {
    if (credits != 0L) add("${number(credits)} Credits")
    if (alloy != 0L) add("${number(alloy)} Legierung")
    if (fuel != 0L) add("${number(fuel)} Treibstoff")
}.joinToString(" · ")

internal fun Resources.signedLabel() = buildList {
    if (credits != 0L) add("${signedNumber(credits)} Cr")
    if (alloy != 0L) add("${signedNumber(alloy)} Leg.")
    if (fuel != 0L) add("${signedNumber(fuel)} Trb.")
}.joinToString(" · ")
