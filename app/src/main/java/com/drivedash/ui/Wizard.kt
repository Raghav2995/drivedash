@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
package com.drivedash.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.drivedash.data.Catalog
import com.drivedash.domain.FuelType
import com.drivedash.domain.Vehicle
import kotlin.math.roundToInt

private const val OTHER = "Other"

@Composable
fun WizardScreen(catalog: Catalog, initial: Vehicle?, onSave: (Vehicle) -> Unit, onBack: (() -> Unit)?) {
    val initBrand = catalog.brands.firstOrNull { it.name == initial?.brand }
    val initModel = initBrand?.models?.firstOrNull { it.name == initial?.model }
    var step by remember { mutableIntStateOf(0) }
    var brandSel by remember { mutableStateOf(initial?.let { if (initBrand != null) it.brand else OTHER }) }
    var brandText by remember { mutableStateOf(if (initial != null && initBrand == null) initial.brand else "") }
    var modelSel by remember { mutableStateOf(initial?.let { if (initModel != null) it.model else OTHER }) }
    var modelText by remember { mutableStateOf(if (initial != null && initModel == null) initial.model else "") }
    var yearSel by remember { mutableStateOf(initial?.let { if (initModel != null && it.year in initModel.from..initModel.to) it.year.toString() else OTHER }) }
    var yearText by remember { mutableStateOf(initial?.year?.toString() ?: "") }
    var fuel by remember { mutableStateOf(initial?.fuel) }
    var nickname by remember { mutableStateOf(initial?.nickname ?: "") }
    var engine by remember { mutableStateOf(initial?.engine ?: "") }
    var trans by remember { mutableStateOf(initial?.transmission ?: "") }
    var useClaimed by remember { mutableStateOf(initial?.claimedEfficiency != null) }
    var useOwnAverage by remember { mutableStateOf(initial?.userEfficiency != null) }
    var claimed by remember { mutableFloatStateOf(initial?.claimedEfficiency?.toFloat() ?: 18f) }
    var real by remember { mutableFloatStateOf(initial?.userEfficiency?.toFloat() ?: 16f) }

    val brand = if (brandSel == OTHER) brandText.trim() else brandSel.orEmpty()
    val models = catalog.brands.firstOrNull { it.name == brandSel }?.models.orEmpty()
    val model = if (modelSel == OTHER) modelText.trim() else modelSel.orEmpty()
    val modelEntry = models.firstOrNull { it.name == modelSel }
    val year = if (yearSel == OTHER) yearText.toIntOrNull() else yearSel?.toIntOrNull()
    val claimedV = claimed.toDouble().takeIf { useClaimed && it > 0 }
    val realV = real.toDouble().takeIf { useOwnAverage && it > 0 }
    val unit = fuel?.unit ?: "km/l"

    val canNext = when (step) {
        0 -> brand.isNotBlank()
        1 -> model.isNotBlank()
        2 -> year != null && year in 1980..2035
        3 -> fuel != null
        else -> true
    }
    val titles = listOf("Brand", "Model", "Year", "Fuel type", "Mileage & details")

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (initial == null) "Set up your vehicle" else "Edit vehicle") },
            navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }, bottomBar = {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (step > 0) OutlinedButton({ step-- }, Modifier.weight(1f)) { Text("Back") }
            Button(
                onClick = {
                    if (step < 4) step++ else onSave(
                        Vehicle(brand, model, year!!, fuel!!, nickname.trim().ifBlank { null }, engine.trim().ifBlank { null },
                            trans.trim().ifBlank { null }, claimedV,
                            initial?.realWorldEfficiency?.takeIf { initial.brand == brand && initial.model == model && initial.year == year && initial.fuel == fuel },
                            realV,
                            source = initial?.source?.takeIf { initial.brand == brand && initial.model == model && initial.year == year },
                            imageUrl = initial?.imageUrl?.takeIf { initial.brand == brand && initial.model == model },
                            imageSource = initial?.imageSource?.takeIf { initial.brand == brand && initial.model == model }),
                    )
                },
                enabled = canNext, modifier = Modifier.weight(1f),
            ) { Text(if (step < 4) "Next" else "Save") }
        }
    }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LinearProgressIndicator(progress = { (step + 1) / 5f }, Modifier.fillMaxWidth())
            Text("Step ${step + 1} of 5 · ${titles[step]}", style = MaterialTheme.typography.titleLarge)
            when (step) {
                0 -> {
                    ChipPicker(catalog.brands.map { it.name } + OTHER, brandSel) { if (it != brandSel) { brandSel = it; modelSel = null; yearSel = null } }
                    if (brandSel == OTHER) OutlinedTextField(brandText, { brandText = it }, label = { Text("Brand name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
                1 -> {
                    ChipPicker(models.map { it.name } + OTHER, modelSel) { if (it != modelSel) { modelSel = it; yearSel = null } }
                    if (modelSel == OTHER || brandSel == OTHER) {
                        OutlinedTextField(modelText, { modelText = it; modelSel = OTHER }, label = { Text("Model name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    }
                }
                2 -> {
                    if (modelEntry != null) {
                        ChipPicker((modelEntry.to downTo modelEntry.from).map { it.toString() } + OTHER, yearSel) { yearSel = it }
                    } else yearSel = OTHER
                    if (yearSel == OTHER) OutlinedTextField(yearText, { yearText = it.filter(Char::isDigit).take(4) }, label = { Text("Manufacturing year") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
                3 -> ChipPicker(FuelType.entries.map { it.label }, fuel?.label) { l -> fuel = FuelType.entries.first { it.label == l } }
                else -> {
                    Note("Mileage is optional. DriveDash can use a public owner-reported reference when the make, model, year and fuel match. You can add your own average or the brochure figure below.")
                    OptionalMileageSlider(
                        title = "Your real-world average", unit = unit, value = real,
                        enabled = useOwnAverage, onEnabledChange = { useOwnAverage = it }, fuel = fuel!!,
                        onValueChange = { real = it },
                    )
                    OptionalMileageSlider(
                        title = "Manufacturer claimed", unit = unit, value = claimed,
                        enabled = useClaimed, onEnabledChange = { useClaimed = it }, fuel = fuel!!,
                        onValueChange = { claimed = it },
                    )
                    OutlinedTextField(nickname, { nickname = it }, label = { Text("Vehicle name (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    OutlinedTextField(engine, { engine = it }, label = { Text("Engine capacity (optional, e.g. 1.2 L)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Text("Transmission (optional)")
                    ChipPicker(listOf("Manual", "Automatic", "AMT", "CVT", "DCT", "iMT"), trans.ifBlank { null }) { trans = it }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun OptionalMileageSlider(
    title: String,
    unit: String,
    value: Float,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    fuel: FuelType,
    onValueChange: (Float) -> Unit,
) {
    val (min, max) = when (fuel) {
        FuelType.CNG -> 5f to 40f
        FuelType.ELECTRIC -> 2f to 12f
        FuelType.LPG -> 4f to 32f
        else -> 4f to 40f
    }
    val step = 0.5f
    val points = ((max - min) / step).toInt()
    val haptic = LocalHapticFeedback.current
    var lastTick by remember(title) { mutableIntStateOf(-1) }
    AppCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(if (enabled) "${"%.1f".format(value)} $unit" else "Optional · not set",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = enabled, onCheckedChange = onEnabledChange)
        }
        if (enabled) {
            Slider(
                value = value.coerceIn(min, max),
                onValueChange = { raw ->
                    val index = ((raw - min) / step).roundToInt().coerceIn(0, points)
                    if (index != lastTick) {
                        lastTick = index
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onValueChange(min + index * step)
                },
                valueRange = min..max,
                steps = points - 1,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("$min $unit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("$max $unit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ChipPicker(options: List<String>, selected: String?, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FilterChip(selected == o, { onPick(o) }, label = { Text(o) }) }
    }
}
