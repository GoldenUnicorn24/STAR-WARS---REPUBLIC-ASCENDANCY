package ascendancy.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import ascendancy.app.ui.EmergencyFlightPanel
import ascendancy.app.ui.LivingCompanionSection
import ascendancy.app.ui.MilitaryCommandSection
import ascendancy.designsystem.Republic
import ascendancy.designsystem.RepublicTheme
import ascendancy.model.*
import ascendancy.simulation.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class V0431UiPolishScreenshotTest {

    @get:Rule(order = 0)
    val composeHost = registerComposeHost()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private fun captureIfRequested(name: String) {
        val stage = System.getenv("CAPTURE_V0431_STAGE") ?: return
        compose.waitForIdle()
        val bmp = compose.runOnIdle {
            val root = compose.activity.window.decorView.rootView
            Bitmap.createBitmap(root.width.coerceAtLeast(1), root.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888).also {
                root.draw(Canvas(it))
            }
        }
        val outDir = File("/workspace/republic-ascendancy/docs/qa/v0.4.3.1/$stage")
        outDir.mkdirs()
        File(outDir, "robolectric-$stage-$name.png").outputStream().use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Composable
    private fun Harness(content: @Composable ColumnScope.() -> Unit) {
        RepublicTheme {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Republic.Oled)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }

    @Test
    fun renderEmergencyPanelPersonalFileTaskForceAndFleetFile() {
        val app = compose.activity.application
        val model = CampaignViewModel(app)

        // 1. Emergency panel with damaged ship & auto-repair policy
        val base = OpeningScenario.create(
            LifePath.COMMANDER.draft().copy(name = "Admiral Kaelen", age = 34, circle = CircleMode.NONE).commander(),
        ).let { it.copy(account = it.account.copy(balance = Resources(50_000, 1_000, 1_000))) }
        val fleet = base.fleets.first { it.factionId == base.player.factionId }
        val ship = base.shipsByFleet.getValue(fleet.id).first()
        val emWorld = base.copy(
            fleets = base.fleets.map { if (it.id == fleet.id) it.copy(systemId = EntityId("system.alderaan")) else it },
            ships = base.ships.map {
                if (it.id == ship.id) it.copy(condition = 16, systems = it.systems.copy(engines = 12, hyperdrive = 10, supply = 60)) else it
            },
            autoRepairPolicies = mapOf(
                fleet.id to AutoEmergencyRepairPolicy(enabled = true, maxCreditsPerIncident = 2_000, minCreditReserve = 5_000, priority = RepairPriority.MOBILITY_FIRST),
            ),
        )
        val diagnosis = EmergencyRepairDesk.diagnoseFlight(emWorld, emWorld.playerId, fleet.id, EntityId("system.kuat"))

        // 2. Personal file (Jedi mentor + Day-1 Padawan with active MentorRelationship)
        val jediDraft = LifePath.JEDI_GENERAL.draft().copy(
            name = "Meisterin Sera Lin",
            age = 32,
            circle = CircleMode.PARTNER,
            companion = CompanionDraft(
                name = "Kira Sol",
                age = 17,
                career = CompanionCareer.JEDI,
                rank = "rank.jedi.padawan",
                posting = ServicePosting.SUBORDINATE,
                meeting = MeetingKind.BRIEFING,
                directAssignDayOne = true,
            ),
        )
        val jediWorld = OpeningScenario.create(jediDraft.commander())
        val padawan = jediWorld.peopleById.getValue(Encounters.companion)

        // 3. Fleet file + Task Force file + Station under construction
        var cmdWorld = (Simulation.dispatch(base, MilitaryCommandOrder.InitializeCoreClones(EntityId("cmd.ui-1"), base.playerId)) as OrderResult.Applied).world
        cmdWorld = (Simulation.dispatch(
            cmdWorld,
            MilitaryCommandOrder.CreateTaskForce(
                id = EntityId("cmd.ui-2"),
                actor = cmdWorld.playerId,
                name = "Speerspitze Kuat",
                designation = "TF-01",
                homePortSystemId = EntityId("system.kuat"),
                commanderId = cmdWorld.playerId,
                specialization = TaskForceSpecialization.ASSAULT,
                motto = "Durchbruch ohne Zögern",
                emblem = TaskForceEmblem.STAR_LANCE,
                fleetIds = listOf(fleet.id),
                coreMemberIds = listOf(cmdWorld.clones.first().id),
            ),
        ) as OrderResult.Applied).world
        cmdWorld = (Simulation.dispatch(
            cmdWorld,
            MilitaryCommandOrder.BuildStation(EntityId("cmd.ui-3"), cmdWorld.playerId, EntityId("system.kuat"), StationKind.DEFENSE_PLATFORM, "Kuat Bastion"),
        ) as OrderResult.Applied).world
        val cmdFleet = cmdWorld.fleetsById.getValue(fleet.id)

        val screen = mutableIntStateOf(0)
        compose.setContent {
            Harness {
                when (screen.intValue) {
                    0 -> EmergencyFlightPanel(emWorld, emWorld.fleetsById.getValue(fleet.id), EntityId("system.kuat"), diagnosis, model)
                    1 -> LivingCompanionSection(jediWorld, padawan, model)
                    else -> MilitaryCommandSection(cmdWorld, cmdFleet, model)
                }
            }
        }
        captureIfRequested("01-emergency-panel")
        compose.runOnIdle { screen.intValue = 1 }
        captureIfRequested("02-personal-mentor-file")
        compose.runOnIdle { screen.intValue = 2 }
        captureIfRequested("03-fleet-taskforce-file")
    }
}
