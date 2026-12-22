package ascendancy.app.audio

import ascendancy.model.WorldState
import ascendancy.simulation.PersonalQuarters

/** Which room the player hears, decided by where the own character really is. No room at all is the usual answer for menus and civil places. */
object AudioScenes {
    fun of(world: WorldState?, inCampaign: Boolean, inBattle: Boolean = false, onGround: Boolean = false, inQuarters: Boolean = false): Scene? {
        if (world == null || !inCampaign) return null
        // In orbit the drives of the fleet sound instead, and only while the clock of the battle is running.
        if (inBattle) return if (onGround) Scene.FIELD else null
        val room = PersonalQuarters.current(world, world.playerId) ?: return null
        if (inQuarters) return Scene.QUARTERS
        if (world.player.aboard != null) return Scene.BRIDGE
        return when (room.kind) {
            PersonalQuarters.Kind.JEDI -> Scene.TEMPLE
            PersonalQuarters.Kind.COMMAND, PersonalQuarters.Kind.BARRACKS -> Scene.STATION
            PersonalQuarters.Kind.CABIN -> Scene.BRIDGE
            PersonalQuarters.Kind.CIVIL -> null
        }
    }
}
