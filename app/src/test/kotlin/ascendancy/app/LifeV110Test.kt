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
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") class LongGeneralV110Test : LongPlayFlow(ascendancy.model.LifePath.JEDI_GENERAL)
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi") class LongCitizenV110Test : LongPlayFlow(ascendancy.model.LifePath.CITIZEN)
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w430dp-h932dp-xhdpi") class LongSeparatistV110Test : LongPlayFlow(ascendancy.model.LifePath.CIS)
