package com.cramsan.hirsh.e2e

import com.cramsan.hirsh.e2e.ScreenSize.PHONE
import com.cramsan.hirsh.e2e.ScreenSize.TABLET

// Every group of scenarios on the smaller screens. Those on a desktop's are next to the scenarios.
// "Desktop" and "Web" are how the app runs; "Phone" and "Tablet", how large it is.

class DesktopPhoneE2ETest : HissE2EScenarios(DesktopApp(PHONE))

class DesktopPhoneRolesTest : RoleScenarios(DesktopApp(PHONE))

class DesktopPhoneNavigationTest : NavigationScenarios(DesktopApp(PHONE))

class DesktopPhoneCollapsedMenuTest : CollapsedMenuScenarios(DesktopApp(PHONE))

class DesktopPhoneFailuresTest : FailureScenarios(DesktopApp(PHONE))

class WebPhoneE2ETest : HissE2EScenarios(WebApp(PHONE))

class WebPhoneRolesTest : RoleScenarios(WebApp(PHONE))

class WebPhoneNavigationTest : NavigationScenarios(WebApp(PHONE))

class WebPhoneCollapsedMenuTest : CollapsedMenuScenarios(WebApp(PHONE))

class WebPhoneFailuresTest : FailureScenarios(WebApp(PHONE))

class DesktopTabletE2ETest : HissE2EScenarios(DesktopApp(TABLET))

class DesktopTabletRolesTest : RoleScenarios(DesktopApp(TABLET))

class DesktopTabletNavigationTest : NavigationScenarios(DesktopApp(TABLET))

class DesktopTabletCollapsedMenuTest : CollapsedMenuScenarios(DesktopApp(TABLET))

class DesktopTabletFailuresTest : FailureScenarios(DesktopApp(TABLET))

class WebTabletE2ETest : HissE2EScenarios(WebApp(TABLET))

class WebTabletRolesTest : RoleScenarios(WebApp(TABLET))

class WebTabletNavigationTest : NavigationScenarios(WebApp(TABLET))

class WebTabletCollapsedMenuTest : CollapsedMenuScenarios(WebApp(TABLET))

class WebTabletFailuresTest : FailureScenarios(WebApp(TABLET))

class DesktopPhoneWindowCloseTest : WindowCloseScenarios(DesktopApp(PHONE))

class DesktopTabletWindowCloseTest : WindowCloseScenarios(DesktopApp(TABLET))

class WebPhoneTabCloseTest : TabCloseScenarios(WebApp(PHONE))

class WebTabletTabCloseTest : TabCloseScenarios(WebApp(TABLET))
