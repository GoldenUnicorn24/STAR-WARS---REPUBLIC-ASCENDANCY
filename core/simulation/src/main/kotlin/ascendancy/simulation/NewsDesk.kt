package ascendancy.simulation

import ascendancy.model.*

/**
 * What a report of the news page means for the place it is about, read from the state of this hour. The words of the report come from the chronicle.
 * Every side has its own service. It chooses what it calls things, but the figures below a report are the same for everybody.
 */
object NewsDesk {
    data class Impact(val label: String, val value: String, val bad: Boolean = false)

    fun service(w: WorldState): String = when (w.factions.find { it.id == w.player.factionId }?.allegiance) {
        Allegiance.REPUBLIC -> "Dienst der Republik"; Allegiance.SEPARATIST -> "Dienst der Konföderation"; else -> "Freier HoloNet-Dienst"
    }

    fun impact(w: WorldState, item: HoloItem): List<Impact> {
        val system = item.systemId?.let { w.systemsById[it] } ?: return emptyList()
        val control = SystemControl.of(w, system.id)
        fun side(id: EntityId) = w.factions.find { it.id == id }?.name.orEmpty()
        return listOfNotNull(
            Impact("Kontrolle heute", side(control.ground) + if (control.occupied) " (besetzt)" else "", control.occupied),
            Impact("Orbit", if (control.blockedSince != null) "gesperrt seit ${days(w.hour - control.blockedSince)}" else if (control.orbit == SystemControl.Orbit.CONTESTED) "umkämpft" else "frei", control.blockedSince != null),
            system.economy?.let { Impact("Infrastruktur", "${it.infrastructure} %", it.infrastructure < 50) },
            Recovery.outlook(w, system)?.let { plan -> Impact("Wiederaufbau", plan.days?.let { if (it <= 1) "noch etwa ein Tag" else "noch etwa $it Tage" } ?: "ruht", plan.days == null) },
            "Werft betroffen".takeIf { control.blockedSince != null && w.shipyards.any { it.systemId == system.id } }?.let { Impact("Produktion", "Werft steht still", true) },
        )
    }
    private fun days(hours: Long) = if (hours < 48) "$hours Stunden" else "${hours / 24} Tagen"
}
