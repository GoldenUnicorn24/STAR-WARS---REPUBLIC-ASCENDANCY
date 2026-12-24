package ascendancy.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import ascendancy.app.ui.RepublicApp
import ascendancy.designsystem.RepublicTheme

class MainActivity : ComponentActivity() {
    private lateinit var model: CampaignViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        model = ViewModelProvider(this)[CampaignViewModel::class.java]
        setContent { RepublicTheme { RepublicApp(model) } }
    }

    override fun onResume() {
        super.onResume()
        model.foreground = true
    }

    override fun onPause() {
        model.foreground = false
        model.npc.quiet()
        model.checkpoint()
        super.onPause()
    }
}
