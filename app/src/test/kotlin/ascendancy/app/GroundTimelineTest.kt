package ascendancy.app

import ascendancy.app.battle.GroundCamera
import ascendancy.app.battle.GroundPose
import ascendancy.app.battle.GroundTimeline
import ascendancy.model.*
import ascendancy.simulation.GroundBattle
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/** The picture of the ground battle: touch and drawing use one translation, and nothing is shown that the rules do not know. */
class GroundTimelineTest {
    @Test fun touchAndPictureAgreeForBothSides() {
        for (flip in listOf(false, true)) {
            val camera = GroundCamera.fit(1_236f, 2_745f, 200f, 600f, flip)
            for (x in listOf(50f, 950f, 1_950f)) for (y in listOf(50f, 1_600f, 3_150f)) {
                val (bx, by) = camera.world(camera.screenX(x), camera.screenY(y))
                assertEquals(x, bx, 0.5f); assertEquals(y, by, 0.5f)
                assertTrue(camera.screenX(x) in -1f..1_237f && camera.screenY(y) in 199f..2_146f)
            }
            // The own side always stands at the lower edge.
            assertEquals(!flip, camera.screenY(2_950f) > camera.screenY(250f))
            val zoomed = camera.zoomed(2f, 400f, 900f, camera.scale, camera.scale * 5)
            assertEquals(camera.world(400f, 900f).first, zoomed.world(400f, 900f).first, 1f)
            assertEquals(camera.world(400f, 900f).second, zoomed.world(400f, 900f).second, 1f)
        }
    }

    @Test fun nothingJumpsAndHiddenEnemiesStayHidden() {
        var session = GroundBattle.delegate(TestGround.battle().second)
        val line = GroundTimeline(session)
        var last = line.poses().associateBy { it.squad.id }
        var shots = 0; var hits = 0; var most = 0; var stacked = 0; var stood = 0
        var seats = line.stands().associateBy { it.squad.id }
        while (!session.finished || line.draining) {
            session = GroundBattle.advance(session, 1); line.push(session)
            repeat(4) {
                line.advance(0.25f)
                assertTrue(line.clock <= line.latest.tick + GroundTimeline.HIT_TICKS)
                val poses = line.poses().associateBy { it.squad.id }
                for ((id, pose) in poses) {
                    val squad = pose.squad
                    assertTrue(squad.attacker == session.playerAttacks || id in line.shown.visible)
                    last[id]?.let { assertTrue("$id jumps", abs(it.x - pose.x) < 14 && abs(it.y - pose.y) < 14) }
                }
                // What is drawn steps aside for its neighbours, smoothly and only a little.
                val stands = line.stands().associateBy { it.squad.id }
                assertEquals(poses.keys, stands.keys)
                for ((id, stand) in stands) {
                    val pose = poses.getValue(id)
                    assertTrue(hypot(stand.x - pose.x, stand.y - pose.y) <= GroundTimeline.ASIDE + 1)
                    seats[id]?.let { assertTrue("$id jumps aside", hypot(it.x - stand.x, it.y - stand.y) < 22) }
                }
                fun List<GroundPose>.touching() = indices.sumOf { i -> (i + 1 until size).count { j -> hypot(get(i).x - get(j).x, get(i).y - get(j).y) < 85 } }
                stacked += poses.values.toList().touching(); stood += stands.values.toList().touching()
                seats = stands
                last = poses
                shots = maxOf(shots, line.shots.size); hits += line.hits.size; most = maxOf(most, line.scars.size)
                line.cues.clear()
            }
        }
        assertTrue("$shots $hits $most", shots in 4..GroundTimeline.MAX_SHOTS && hits > 0 && most in 2..GroundTimeline.MAX_SCARS)
        println("MESSWERT | BODENBILD | Paare dichter als 85 von 100 Feldeinheiten: $stacked nach den Regeln, $stood im Bild")
        assertTrue("$stacked $stood", stacked > 0 && stood * 3 <= stacked)
    }
}
