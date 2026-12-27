package com.cramsan.hirsh.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost

/**
 * A [NavHost] that switches pages at once. By default it cross-fades them for 0.7 seconds, and when
 * going back the page being closed stays on top meanwhile, still taking clicks: those meant for the
 * page underneath were lost, and a second click on "close" went back twice.
 */
@Composable
fun PageNavHost(navController: NavHostController, startDestination: String, builder: NavGraphBuilder.() -> Unit) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        builder = builder,
    )
}
