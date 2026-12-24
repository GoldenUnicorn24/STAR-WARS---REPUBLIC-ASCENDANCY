package ascendancy.app

import ascendancy.model.CompanionRole

/** The first three days and the new ways, on a running Android system. */
class FirstDaysCitizenDeviceTest : FirstDaysFlow("CITIZEN", null)
class FirstDaysCaptainDeviceTest : FirstDaysFlow("COMMANDER", CompanionRole.COMMANDER)
class NavigationDeviceTest : NavigationFlow()
