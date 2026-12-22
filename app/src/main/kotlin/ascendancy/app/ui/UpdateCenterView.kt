package ascendancy.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import ascendancy.app.BuildConfig
import ascendancy.designsystem.Caption
import ascendancy.designsystem.Disclosure
import ascendancy.designsystem.Republic
import ascendancy.designsystem.RepublicPanel

@Composable
internal fun UpdateCenterSection() {
    RepublicPanel(Modifier.fillMaxWidth().testTag("update_center_panel")) {
        Text("Private Updates", style = MaterialTheme.typography.titleLarge, color = Republic.Paper)
        Caption("Installiert: Version ${BuildConfig.VERSION_NAME} · Build ${BuildConfig.VERSION_CODE}")
        Disclosure("Neu in dieser Version", null, "news_again") { NewsList() }
        Caption("Öffne die privat erhaltene APK im Android-Dateimanager und wähle „Aktualisieren“. Lass die bisherige App installiert.")
        Caption("Bei einem Signaturkonflikt behalte die bestehende Installation und prüfe zuerst deine Spielstandsicherung.")
    }
}
