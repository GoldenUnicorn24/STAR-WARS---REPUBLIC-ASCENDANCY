package ascendancy.app

import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import org.junit.rules.ExternalResource
import java.lang.reflect.Modifier

/**
 * Every test starts with an empty app. Robolectric creates a new Application per test, but the
 * lifecycle library keeps the first one in a static factory. All ViewModels of the JVM then shared the
 * first test's database, and deleting the current one had no effect.
 */
class FreshAppRule(private val introduced: Boolean = true) : ExternalResource() {
    override fun before() {
        val factory = ViewModelProvider.AndroidViewModelFactory::class.java
        val held = factory.declaredFields.filter { Modifier.isStatic(it.modifiers) && it.type == factory }
        check(held.isNotEmpty()) { "The lifecycle library changed how it holds its factory" }
        held.forEach { it.isAccessible = true; it.set(null, null) }
        ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase("campaign.db")
        // Every test but the one about the introduction begins where the introduction has been seen.
        if (introduced) kotlinx.coroutines.runBlocking {
            ascendancy.data.CampaignRepository(ApplicationProvider.getApplicationContext()).apply { writePreference("intro", "done"); close() }
        }
    }
}
