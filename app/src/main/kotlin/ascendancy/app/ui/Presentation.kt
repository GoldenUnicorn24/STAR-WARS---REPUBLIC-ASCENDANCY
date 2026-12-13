package ascendancy.app.ui

import androidx.compose.ui.graphics.Color
import ascendancy.designsystem.Republic
import ascendancy.model.*
import ascendancy.simulation.Rejection
import java.text.NumberFormat
import java.util.Locale

internal fun number(value: Long) = NumberFormat.getIntegerInstance(Locale.GERMANY).format(value)
internal fun duration(hours: Long): String {
    val days = hours / 24
    val rest = hours % 24
    return when {
        days == 0L -> "$rest Std."
        rest == 0L -> "$days Tg."
        else -> "$days Tg. $rest Std."
    }
}

internal fun timestamp(hour: Long) = "Tag ${hour / 24 + 1} · ${(hour % 24).toString().padStart(2, '0')}:00"

internal fun rejectionText(reason: Rejection): String = when (reason) {
    Rejection.INVALID -> "Der Auftrag ist in dieser Form nicht mehr verfügbar."
    Rejection.AUTHORITY -> "Für diesen Auftrag fehlt eine gültige Vollmacht."
    Rejection.IN_TRANSIT -> "Der Verband ist im Transit."
    Rejection.NO_ROUTE -> "Keine freigegebene Hyperraumroute."
    Rejection.ALREADY_THERE -> "Der Verband befindet sich bereits in diesem System."
    Rejection.INSUFFICIENT_RESOURCES -> "Budget oder Bestand reichen für den Auftrag nicht aus."
    Rejection.YARD_OCCUPIED -> "Der Werftplatz ist belegt."
}

internal fun allegianceColor(value: Allegiance): Color = when (value) {
    Allegiance.REPUBLIC -> Republic.Blue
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

internal data class Brief(val category: String, val title: String, val body: String, val color: Color)

internal fun WorldState.brief(report: Dispatch): Brief {
    val destination = report.systemId?.let { system(it).name }.orEmpty()
    val fleet = fleets.find { it.id == report.subjectId }?.name.orEmpty()
    return when (report.kind) {
        DispatchKind.BRIEFING -> Brief("KOMMANDO", "Einsatzverband bereit", "Der Verband und die Orbitalwerft stehen in Kuat bereit. Beobachte den neutralen Korridor von Vulpter.", Republic.Blue)
        DispatchKind.DEPARTURE -> Brief("FLUGLEITUNG", "Abflug nach $destination", "$fleet ist in den Hyperraum eingetreten. Die Treibstoffkosten wurden gebucht.", Republic.Blue)
        DispatchKind.ARRIVAL -> Brief("FLUGLEITUNG", "Ankunft in $destination", "$fleet hat das Ziel erreicht und wartet auf weitere Befehle.", Republic.Mint)
        DispatchKind.ORDER -> Brief("WERFT", "Bauauftrag angenommen", "Die Orbitalwerft Kuat hat die Fertigung der Klasse ${report.detail} begonnen. Budget und Legierung sind gebucht.", Republic.Blue)
        DispatchKind.COMMISSIONED -> Brief(
            "WERFT", "Schiff in Dienst gestellt",
            "${ships.find { it.id == report.subjectId }?.name.orEmpty()} wurde dem Verband vor Ort in $destination zugeteilt.", Republic.Mint,
        )
        DispatchKind.DISRUPTION -> Brief("DRINGEND", "Zwischenfall in $destination", "Separatistische Störsignale unterbrechen die zivile Versorgung. ${report.detail} Treibstoff gingen verloren. Ein Verband vor Ort kann den Korridor sichern.", Republic.Amber)
        DispatchKind.RELIEF -> Brief("VERSORGUNG", "Korridor wieder offen", "$fleet sichert Vulpter. Die Versorgung schreibt dem Flottenkonto 900 Credits und 24 Treibstoff gut.", Republic.Mint)
        DispatchKind.COMMERCE -> Brief("HANDEL", "Zivile Lieferung verbucht", "$destination meldet den Abschluss eines Transportauftrags. Dem Flottenkonto wurden ${report.detail} Credits gutgeschrieben.", Republic.Neutral)
    }
}

internal fun LedgerReason.label() = when (this) {
    LedgerReason.COMMISSION -> "Fertigung"
    LedgerReason.DEPARTURE -> "Flottenabflug"
    LedgerReason.DAILY_ALLOCATION -> "Zuteilung"
    LedgerReason.DISRUPTION -> "Versorgungsstörung"
    LedgerReason.RELIEF -> "Geleitschutz"
}

internal fun Resources.label() = buildList {
    if (credits != 0L) add("${number(credits)} Credits")
    if (alloy != 0L) add("${number(alloy)} Legierung")
    if (fuel != 0L) add("${number(fuel)} Treibstoff")
}.joinToString(" · ")
