package ascendancy.app

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") class EveningV110Test : EveningFlow()
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") class RefusalV110Test : RefusalFlow()
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") class CareerV110Test : CareerFlow()
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") class SupplyChainV110Test : SupplyChainFlow()
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") class SecondWayV110Test : SecondWayFlow()
