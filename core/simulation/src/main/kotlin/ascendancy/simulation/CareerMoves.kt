package ascendancy.simulation

import ascendancy.model.*

/** What taking a post would mean, seen from the post the player holds now. */
enum class PostMove(val label: String) { UP("Aufstieg"), SIDE("Seitwärtswechsel"), OTHER("Andere Laufbahn"), DOWN("Rückstufung") }

/** Free posts on the own side, told apart by what they are for the own career. Nothing here decides about an application. */
object CareerMoves {
    data class Way(val post: Position, val move: PostMove, val rank: Rank?, val problem: Rejection?) { val open get() = problem == null }

    /** The highest rank the present posts ask for in one career, or the own rank in it. */
    private fun standing(w: WorldState, person: EntityId, track: ServiceTrack): Int? {
        val posts = w.appointmentsByPerson[person].orEmpty().filter { it.active(w.hour) }.mapNotNull { w.positionsById[it.positionId]?.requiredRankId?.let(w.ranksById::get) }.filter { it.track == track }.maxOfOrNull { it.level }
        val held = w.membershipsByPerson[person].orEmpty().mapNotNull { w.ranksById[it.rankId] }.filter { it.track == track }.maxOfOrNull { it.level }
        return posts ?: held
    }

    fun move(w: WorldState, person: EntityId, post: Position): PostMove {
        val rank = w.ranksById[post.requiredRankId]
        // A post without a rank belongs to an organization. Inside the own one it changes the duty, not the grade.
        if (rank == null) return if (w.membershipsByPerson[person].orEmpty().any { it.organizationId == post.organizationId }) PostMove.SIDE else PostMove.OTHER
        val now = standing(w, person, rank.track) ?: return PostMove.OTHER
        return when { rank.level > now -> PostMove.UP; rank.level == now -> PostMove.SIDE; else -> PostMove.DOWN }
    }

    /** Real progress first, whoever can apply at once before the rest. A step down never hides a step up. */
    fun ways(w: WorldState, limit: Int = 4): List<Way> = w.positions
        .filter { it.id !in w.appointmentsByPosition && w.organizationsById[it.organizationId]?.factionId == w.player.factionId }
        .map { Way(it, move(w, w.playerId, it), w.ranksById[it.requiredRankId], CareerRules.qualifications(w, w.player, it)) }
        .sortedWith(compareBy({ it.move.ordinal }, { !it.open }, { if (it.move == PostMove.OTHER) -(it.rank?.level ?: 0) else it.rank?.level ?: 0 }, { it.post.id.value }))
        .let { all -> val other = all.filter { it.move == PostMove.OTHER }.take(2); all.filter { it.move != PostMove.DOWN && (it.move != PostMove.OTHER || it in other) }.take(limit).ifEmpty { all.take(limit) } }
}
