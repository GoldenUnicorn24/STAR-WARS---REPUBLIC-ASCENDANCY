package ascendancy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import ascendancy.designsystem.Republic

/** Where the action bars of the open page begin, in pixels of the window. Notices stay above them. */
internal val LocalNoticeFloor = staticCompositionLocalOf { mutableStateMapOf<Any, Float>() }

/** For the bar with the buttons that lead on. A notice must never cover it. */
@Composable
internal fun Modifier.noticesAbove(): Modifier {
    val floors = LocalNoticeFloor.current
    val key = remember { Any() }
    DisposableEffect(key) { onDispose { floors.remove(key) } }
    return onGloballyPositioned { if (it.isAttached) floors[key] = it.boundsInRoot().top }
}

/**
 * The short messages of the app. They stand above the buttons that lead on, and a tap anywhere on them closes them. A message that
 * lies on a button and swallows the tap without a sign looks like a broken button.
 */
@Composable
internal fun BoxScope.NoticeHost(state: SnackbarHostState, usual: Int) {
    val floor = LocalNoticeFloor.current.values.minOrNull()
    val height = LocalView.current.height
    val above = with(LocalDensity.current) { floor?.let { (height - it).coerceAtLeast(0f).toDp() } }
    SnackbarHost(state, Modifier.align(Alignment.BottomCenter).then(if (above != null) Modifier.padding(bottom = above + 8.dp) else Modifier.navigationBarsPadding().padding(bottom = usual.dp))) { data ->
        Row(
            Modifier.padding(horizontal = 12.dp).widthIn(max = 560.dp).fillMaxWidth().clip(Republic.SmallCorner).background(Republic.Raised).border(1.dp, Republic.Line, Republic.SmallCorner).clickable(onClickLabel = "Meldung schließen", onClick = data::dismiss).testTag("notice"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(data.visuals.message, Modifier.weight(1f).padding(start = 16.dp, top = 14.dp, bottom = 14.dp), color = Republic.Paper, style = MaterialTheme.typography.bodyMedium)
            IconButton(data::dismiss, Modifier.size(48.dp)) { Icon(Icons.Outlined.Close, "Meldung schließen", tint = Republic.Muted) }
        }
    }
}
