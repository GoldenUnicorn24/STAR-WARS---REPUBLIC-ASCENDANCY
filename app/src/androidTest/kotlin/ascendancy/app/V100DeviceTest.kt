package ascendancy.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith

// The flows of 1.0.0 on a running Android system, with injected touches. The steps themselves stand in src/sharedTest.

@RunWith(AndroidJUnit4::class)
class PetitionDeviceTest : PetitionFlow()

@RunWith(AndroidJUnit4::class)
class TreatyDeviceTest : TreatyFlow()

@RunWith(AndroidJUnit4::class)
class SmallSpaceDeviceTest : SmallSpaceFlow()

@RunWith(AndroidJUnit4::class)
class MediumSpaceDeviceTest : MediumSpaceFlow()

@RunWith(AndroidJUnit4::class)
class LargeSpaceDeviceTest : LargeSpaceFlow()

@RunWith(AndroidJUnit4::class)
class SmallGroundDeviceTest : SmallGroundFlow()

@RunWith(AndroidJUnit4::class)
class LargeGroundDeviceTest : LargeGroundFlow()

@RunWith(AndroidJUnit4::class)
class SupplyDeviceTest : SupplyFlow()
