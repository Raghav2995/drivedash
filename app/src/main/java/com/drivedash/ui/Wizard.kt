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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.drivedash.data.Catalog
import com.drivedash.domain.FuelType
import com.drivedash.domain.Vehicle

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
    var claimed by remember { mutableStateOf(initial?.claimedEfficiency?.toString() ?: "") }
    var real by remember { mutableStateOf(initial?.userEfficiency?.toString() ?: "") }

    val brand = if (brandSel == OTHER) brandText.trim() else brandSel.orEmpty()
    val models = catalog.brands.firstOrNull { it.name == brandSel }?.models.orEmpty()
    val model = if (modelSel == OTHER) modelText.trim() else modelSel.orEmpty()
    val modelEntry = models.firstOrNull { it.name == modelSel }
    val year = if (yearSel == OTHER) yearText.toIntOrNull() else yearSel?.toIntOrNull()
    val claimedV = claimed.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    val realV = real.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
    val unit = fuel?.unit ?: "km/l"

    val canNext = when (step) {
        0 -> brand.isNotBlank()
        1 -> model.isNotBlank()
        2 -> year != null && year in 1980..2035
        3 -> fuel != null
        else -> claimedV != null || realV != null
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
                            trans.trim().ifBlank { null }, claimedV, null, realV,
                            source = if (realV != null) "Entered by you" else null,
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
                    Note("DriveDash does not guess your mileage. Enter your own average, or the brochure (claimed) figure — a claimed figure is discounted by 15% and always labelled as claimed.")
                    OutlinedTextField(real, { real = it }, label = { Text("Your real-world average ($unit)") }, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(claimed, { claimed = it }, label = { Text("Manufacturer-claimed ($unit, optional)") }, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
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
private fun ChipPicker(options: List<String>, selected: String?, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o -> FilterChip(selected == o, { onPick(o) }, label = { Text(o) }) }
    }
}
