package ascendancy.app

import androidx.compose.ui.semantics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/** Temporary: repeats the way into a new campaign until a lost tap shows itself. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class StartLoopTest(private val round: Int) {
    companion object { @JvmStatic @ParameterizedRobolectricTestRunner.Parameters fun rounds() = (1..300).map { arrayOf<Any>(it) } }
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(FreshAppRule()).around(compose)
    private fun look(): String {
        val vm = ViewModelProvider(compose.activity)[CampaignViewModel::class.java]
        val nodes = compose.onAllNodes(SemanticsMatcher("all") { true }).fetchSemanticsNodes().mapNotNull { n ->
            val tag = n.config.getOrNull(SemanticsProperties.TestTag); val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
            if (tag == null && text == null) null else "$tag/$text@${n.boundsInRoot}" }
        return "busy=${vm.busy} draft=${vm.originDraft} notice=${vm.notice} world=${vm.world.value != null}\n" + nodes.joinToString("\n")
    }
    private fun wait(step: String, matcher: SemanticsMatcher) = try { compose.waitUntil(8_000) { ShadowLooper.idleMainLooper(20, TimeUnit.MILLISECONDS); compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() } }
        catch (error: Throwable) { throw AssertionError("ROUND $round lost at $step: " + look() + "\nTRACE\n" + ascendancy.designsystem.Trace.lines.takeLast(60).joinToString("\n"), error) }
    private fun call(target: Any, prefix: String, vararg args: Any?): Any? = runCatching {
        var type: Class<*>? = target.javaClass
        while (type != null) { type.declaredMethods.firstOrNull { it.name.startsWith(prefix) && it.parameterCount == args.size }?.let { it.isAccessible = true; return@runCatching it.invoke(target, *args) }; type = type.superclass }
        "no $prefix"
    }.getOrElse { "error " + (it.cause ?: it) }
    private fun dump(root: androidx.compose.ui.node.RootForTest, at: androidx.compose.ui.geometry.Offset) = compose.runOnIdle {
        fun mark(s: String) = ascendancy.designsystem.Trace.add("DUMP $s")
        val node = call(root, "getRoot")!!
        fun name(n: Any): String { val config = call(n, "getCollapsedSemantics"); return "${n.javaClass.simpleName}@${System.identityHashCode(n)} placed=${call(n, "isPlaced")} size=${call(n, "getWidth")}x${call(n, "getHeight")} z=${call(n, "getZIndex")} deact=${call(n, "isDeactivated")} sem=${config.toString().take(90).replace('\n', ' ')}" }
        fun walk(n: Any, depth: Int) {
            val outer = call(n, "getOuterCoordinator")!!
            val inner = call(n, "getInnerCoordinator")!!
            mark("  ".repeat(depth) + name(n) + " pos=${call(outer, "getPosition")} layer=${call(outer, "getLayer")?.javaClass?.simpleName}/${call(outer, "getLastLayerAlpha")} innerlayer=${call(inner, "getLayer")?.javaClass?.simpleName}")
            if (depth < 9) (call(n, "getChildren") as? List<*>)?.forEach { walk(it!!, depth + 1) }
        }
        walk(node, 0)
        val type = Class.forName("androidx.compose.ui.node.HitTestResult")
        val result = type.getDeclaredConstructor().also { it.isAccessible = true }.newInstance()
        val packed = (at.x.toRawBits().toLong() shl 32) or (at.y.toRawBits().toLong() and 0xFFFFFFFFL)
        val method = node.javaClass.declaredMethods.first { it.name.startsWith("hitTest-") && it.parameterCount == 4 }
        method.isAccessible = true
        runCatching { method.invoke(node, packed, result, true, true) }.onFailure { mark("hit error ${it.cause ?: it}") }
        for (hit in (result as List<*>)) mark("HIT ${hit!!.javaClass.name} in ${call(hit, "getCoordinator")?.let { c -> call(c, "getLayoutNode")?.let(::name) }}")
    }
    @Test fun start() {
        ascendancy.designsystem.Trace.lines.clear()
        fun mark(s: String) = ascendancy.designsystem.Trace.add("TEST $s")
        wait("menu", hasTestTag("new_campaign") and isEnabled())
        val vm = compose.runOnIdle { ViewModelProvider(compose.activity)[CampaignViewModel::class.java] }
        if (round % 2 == 0) compose.waitUntil(15_000) { vm.art.count() >= 88 }
        compose.onNodeWithTag("new_campaign").performScrollTo().performClick()
        for (tag in listOf("templates", "v1.JEDI_GENERAL")) { wait(tag, hasTestTag(tag)); mark(tag); compose.onNodeWithTag(tag).performScrollTo(); mark("scrolled"); compose.onNodeWithTag(tag).performClick(); mark("clicked") }
        wait("name", hasTestTag("origins_name_input"))
        compose.onNodeWithTag("origins_name_input").performScrollTo().performTextReplacement("Ari Sol")
        val route = System.getenv("ROUTE") ?: "compose"
        fun clicked() = ascendancy.designsystem.Trace.lines.any { "begin blocked" in it }
        fun node() = compose.onNodeWithTag("origins_begin").fetchSemanticsNode()
        fun touch(where: String) {
            val bounds = node().boundsInRoot
            val view = (node().root as androidx.compose.ui.platform.ViewRootForTest).view
            compose.runOnIdle {
                val target = if (where == "decor") compose.activity.window.decorView else view
                val place = IntArray(2); view.getLocationInWindow(place)
                val x = bounds.center.x + if (where == "decor") place[0] else 0; val y = bounds.center.y + if (where == "decor") place[1] else 0
                val now = android.os.SystemClock.uptimeMillis()
                val down = android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_DOWN, x, y, 0)
                val a = target.dispatchTouchEvent(down)
                val up = android.view.MotionEvent.obtain(now, now + 40, android.view.MotionEvent.ACTION_UP, x, y, 0)
                val b = target.dispatchTouchEvent(up)
                mark("$where touch at $x,$y view=${view.width}x${view.height} at ${place.toList()} down=$a up=$b clicked=${clicked()}")
            }
        }
        mark("begin at ${node().boundsInRoot} clock=${compose.mainClock.currentTime} disabled=${node().config.contains(SemanticsProperties.Disabled)}")
        if (route == "compose") compose.onNodeWithTag("origins_begin").performClick() else touch(route)
        compose.waitForIdle(); mark("begun clock=${compose.mainClock.currentTime}")
        if (clicked() && round == 2) throw AssertionError("GOOD ONE\nTRACE\n" + ascendancy.designsystem.Trace.lines.takeLast(30).joinToString("\n"))
        if (clicked() && round == 3) { dump(node().root!!, androidx.compose.ui.geometry.Offset(328f, 2637f)); throw AssertionError("GOOD DUMP\nTRACE\n" + ascendancy.designsystem.Trace.lines.takeLast(200).joinToString("\n")) }
        if (!clicked()) {
            mark("LOST, now by hand"); dump(node().root!!, node().boundsInRoot.center); touch("view"); compose.waitForIdle()
            repeat(40) { ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS) }; compose.waitForIdle(); mark("two seconds later"); touch("decor"); compose.waitForIdle()
            compose.onNodeWithTag("origins_name_input").performClick(); compose.waitForIdle(); mark("tapped the name field"); touch("decor"); compose.waitForIdle()
            if (!clicked()) { compose.onNodeWithTag("origins_begin").performClick(); compose.waitForIdle(); mark("again performClick clicked=${clicked()}") }
            throw AssertionError("ROUND $round route=$route lost\nTRACE\n" + ascendancy.designsystem.Trace.lines.takeLast(260).joinToString("\n"))
        }
        wait("launch", hasTestTag("origins_launch_campaign"))
        mark("launch"); compose.onNodeWithTag("origins_launch_campaign").performClick(); mark("launched")
        wait("world", hasTestTag("campaign_list"))
    }
}
