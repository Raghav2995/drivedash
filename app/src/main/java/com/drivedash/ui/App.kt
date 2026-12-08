package com.drivedash.ui

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.drivedash.domain.AppState
import com.drivedash.domain.ThemeMode
import com.drivedash.domain.ThemePalette

@Composable
fun DriveDashRoot(deepLink: String?, onDeepLinkConsumed: () -> Unit) {
    val vm: DriveViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val usualTrafficTrend by vm.usualTrafficTrend.collectAsStateWithLifecycle()

    DriveDashTheme(
        themeMode = state?.settings?.themeMode ?: ThemeMode.SYSTEM,
        palette = state?.settings?.palette ?: ThemePalette.OCEAN,
    ) {
        val st = state
        if (st == null) CenterLoading()
        else DriveDashNavigation(st, vm, refreshing, usualTrafficTrend, deepLink, onDeepLinkConsumed)
    }
}

@Composable
private fun DriveDashNavigation(
    st: AppState,
    vm: DriveViewModel,
    refreshing: Boolean,
    usualTrafficTrend: UsualTrafficTrend,
    deepLink: String?,
    onDeepLinkConsumed: () -> Unit,
) {
    val nav = rememberNavController()
    val start = remember { if (st.vehicle == null) "setup" else "dashboard" }
    val hasVehicle = st.vehicle != null

    LaunchedEffect(hasVehicle) { if (hasVehicle) vm.refresh(false) }
    LaunchedEffect(st.vehicle?.brand, st.vehicle?.model, st.vehicle?.year, st.vehicle?.fuel) {
        vm.ensureVehicleReferences()
    }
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
        composable("dashboard") {
            DashboardScreen(
                st,
                refreshing,
                usualTrafficTrend,
                { vm.refresh(true) },
                { vm.loadUsualTrafficTrend() },
                { mode, time -> vm.setCommuteTiming(mode, time) },
            ) { nav.navigate(it) }
        }
        composable("vehicle") { VehicleScreen(st, back, { nav.navigate("setup") }) { vm.retryVehiclePhoto() } }
        composable("places") { PlacesScreen(st, vm, back) }
        composable("prices") { PricesScreen(st, back, { vm.savePrices(it) }) { vm.refreshLiveFuelPrices() } }
        composable("efficiency") { EfficiencyScreen(st, back) }
        composable("cost") { CostScreen(st, back) { nav.navigate("prices") } }
        composable("weather") { WeatherScreen(st, back) }
        composable("widget") { WidgetScreen(st, back) { vm.setShowEta(it) } }
        composable("appearance") {
            AppearanceScreen(st, back, { vm.setThemeMode(it) }, { vm.setPalette(it) }, { vm.setWidgetStyle(it) })
        }
        composable("fuellog") {
            FuelLogScreen(st, back, { odo, amount, full -> vm.addFillUp(odo, amount, full) }) { vm.deleteFillUp(it) }
        }
        composable("sources") { SourcesScreen(back) }
        composable("about") { AboutScreen(back) }
    }
}
