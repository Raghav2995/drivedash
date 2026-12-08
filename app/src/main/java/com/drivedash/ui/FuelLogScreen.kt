@file:OptIn(ExperimentalMaterial3Api::class)
package com.drivedash.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.drivedash.domain.*
import com.drivedash.util.*

@Composable
fun FuelLogScreen(
    s: AppState,
    onBack: () -> Unit,
    onAdd: (odometerKm: Double, amount: Double, full: Boolean) -> Unit,
    onDelete: (Long) -> Unit,
) = Page("Fill-up log", onBack) {
    val fuel = s.vehicle?.fuel
    val amountUnit = fuel?.consumptionUnit ?: "L"
    val effUnit = fuel?.unit ?: "km/l"
    val measured = FuelLog.measured(s.fillUps)
    val perFill = FuelLog.perFill(s.fillUps)

    var odo by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var full by remember { mutableStateOf(true) }
    val lastOdo = s.fillUps.maxOfOrNull { it.odometerKm }
    val odoValue = odo.replace(',', '.').toDoubleOrNull()
    val amountValue = amount.replace(',', '.').toDoubleOrNull()
    val odoError = odoValue != null && lastOdo != null && odoValue <= lastOdo
    val canSave = odoValue != null && amountValue != null && amountValue > 0.0 && !odoError

    AppCard {
        Label("Measured mileage")
        if (measured == null) {
            Text("Not enough data yet", style = MaterialTheme.typography.titleLarge)
            Note("Log a full-tank fill-up now and another the next time you fill up (at least ${FuelLog.MIN_TOTAL_KM.toInt()} km apart). DriveDash then calibrates its predictions to your car, your fuel and your driving.")
        } else {
            Text("${fmtEff(measured.value)} $effUnit", style = MaterialTheme.typography.displayMedium)
            Note("Tank-to-tank average over ${measured.intervals} interval(s), ${measured.totalKm.toInt()} km. Predictions are calibrated to this number.")
        }
    }
    AppCard {
        Label("Add fill-up")
        Note("Fill the tank completely, note the odometer, and enter the amount added.")
        OutlinedTextField(
            odo, { odo = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Odometer (km)") },
            isError = odoError,
            supportingText = { if (odoError) Text("Must be higher than your last entry (${lastOdo!!.toInt()} km)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        OutlinedTextField(
            amount, { amount = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Amount added ($amountUnit)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(full, { full = it })
            Text("Tank filled completely")
        }
        Note("Untick for a part-fill; it is counted towards the next full one.")
        Button({
            onAdd(odoValue!!, amountValue!!, full)
            odo = ""; amount = ""; full = true
        }, Modifier.fillMaxWidth(), enabled = canSave) { Text("Save fill-up") }
    }
    AppCard {
        Label("History")
        if (s.fillUps.isEmpty()) Note("No fill-ups logged yet.")
        s.fillUps.sortedByDescending { it.odometerKm }.forEach { f ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${f.odometerKm.toInt()} km · ${fmtAmount(f.amount)} $amountUnit" + if (f.full) "" else " (partial)")
                    Note(fmtDate(f.timestamp) + (perFill[f.id]?.let { " · ${fmtEff(it)} $effUnit for this tank" } ?: ""))
                }
                IconButton({ onDelete(f.id) }) { Icon(Icons.Filled.Delete, "Delete fill-up") }
            }
        }
    }
}
