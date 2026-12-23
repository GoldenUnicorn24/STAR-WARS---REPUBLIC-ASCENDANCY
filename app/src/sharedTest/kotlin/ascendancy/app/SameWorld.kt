package ascendancy.app

import ascendancy.data.SaveCodec
import ascendancy.model.*
import ascendancy.simulation.*

/** Short marks of a running campaign, day by day, and of the way to Umbara. Two systems that print the same marks have the same galaxy. */
internal object SameWorld {
    private fun mark(w: WorldState) = java.security.MessageDigest.getInstance("SHA-256").digest(SaveCodec.encode(w).toString().toByteArray()).take(5).joinToString("") { "%02x".format(it) }
    fun marks(): List<String> = buildList {
        for (path in listOf(LifePath.JEDI_GENERAL, LifePath.CITIZEN)) { var w = CouncilDesk.convene(OpeningScenario.create(path.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander())); val out = mutableListOf(mark(w))
            repeat(12) { w = Simulation.advance(w, 24, false).world; out += mark(w) }; add("$path $out") }
        for ((own, foes) in listOf(2 to 1, 4 to 4, 5 to 14)) { val base = CouncilDesk.convene(OpeningScenario.create(LifePath.JEDI_GENERAL.draft().copy(name = "Ari Sol", circle = CircleMode.NONE).commander()))
            val w = runCatching { TestSpace.contact(base, own, foes) }; add("kontakt $own/$foes ${w.map { "${it.hour} ${mark(it)} ${it.battles.size}" }.getOrElse { e -> e.message ?: "$e" }}") }
    }
}
