package com.drivedash.ui

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

@Composable
fun DriveDashRoot(deepLink: String?, onDeepLinkConsumed: () -> Unit) {
    val vm: DriveViewModel = viewModel()
    val s by vm.state.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val st = s ?: run { CenterLoading(); return }

    val nav = rememberNavController()
    val start = remember { if (st.vehicle == null) "setup" else "dashboard" }
    val hasVehicle = st.vehicle != null

    // Opportunistic refresh whenever the app is opened (uses the API-saving cache rules).
    LaunchedEffect(hasVehicle) { if (hasVehicle) vm.refresh(false) }
    LaunchedEffect(deepLink, hasVehicle) {
        if (deepLink != null && hasVehicle) {
            if (deepLink in listOf("efficiency", "cost", "weather")) nav.navigate(deepLink)
            onDeepLinkConsumed()
        }
    }

    val toDashboard: () -> Unit = { nav.navigate("dashboard") { popUpTo(nav.graph.id) { inclusive = true } } }
    val back: () -> Unit = { nav.popBackStack() }

    NavHost(nav, startDestination = start) {
        composable("setup") {
            WizardScreen(vm.catalog, st.vehicle, onSave = { v -> vm.saveVehicle(v, toDashboard) },
                onBack = if (nav.previousBackStackEntry != null) back else null)
        }
        composable("dashboard") { DashboardScreen(st, refreshing, { vm.refresh(true) }) { nav.navigate(it) } }
        composable("vehicle") { VehicleScreen(st, back) { nav.navigate("setup") } }
        composable("places") { PlacesScreen(st, vm, back) }
        composable("prices") { PricesScreen(st, back, { vm.savePrices(it) }) { vm.refresh(true) } }
        composable("efficiency") { EfficiencyScreen(st, back) }
        composable("cost") { CostScreen(st, back) { nav.navigate("prices") } }
        composable("weather") { WeatherScreen(st, back) }
        composable("widget") { WidgetScreen(st, back) { vm.setShowEta(it) } }
        composable("sources") { SourcesScreen(back) }
        composable("about") { AboutScreen(back) }
    }
}
