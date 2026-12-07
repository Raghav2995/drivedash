@file:OptIn(ExperimentalMaterial3Api::class)
package com.drivedash.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.drivedash.domain.AppState
import com.drivedash.domain.SavedPlace
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlacesScreen(s: AppState, vm: DriveViewModel, onBack: () -> Unit) {
    var searchFor by remember { mutableStateOf<Boolean?>(null) }
    var renameFor by remember { mutableStateOf<Boolean?>(null) }
    val ctx = LocalContext.current

    Page("Home & Work", onBack) {
        for (isHome in listOf(true, false)) item {
            val p = if (isHome) s.home else s.work
            AppCard {
                Label(if (isHome) "Home" else "Work")
                Text(p?.name ?: "Not set", style = MaterialTheme.typography.titleLarge)
                if (p != null) Note(p.address)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton({
                        vm.useCurrent(isHome) { ok -> if (!ok) Toast.makeText(ctx, "Couldn't get location – check permission and GPS", Toast.LENGTH_SHORT).show() }
                    }) { Text("Use current location") }
                    FilledTonalButton({ searchFor = isHome }) { Text("Search") }
                    if (p != null) {
                        FilledTonalButton({ renameFor = isHome }) { Text("Rename") }
                        FilledTonalButton({ vm.setPlace(isHome, null) }) { Text("Delete") }
                    }
                }
            }
        }
        item { Note("Within 1 km of Work the commute shows Home; within 1 km of Home it shows Work; elsewhere it heads to the opposite of whichever is nearer. Small GPS jitter won't flip the destination.") }
    }

    searchFor?.let { isHome ->
        SearchDialog(vm, onDismiss = { searchFor = null }) { place -> vm.setPlace(isHome, place); searchFor = null }
    }
    renameFor?.let { isHome ->
        var text by remember { mutableStateOf((if (isHome) s.home else s.work)?.name ?: "") }
        AlertDialog(onDismissRequest = { renameFor = null },
            confirmButton = { TextButton({ vm.rename(isHome, text.trim().ifBlank { if (isHome) "Home" else "Work" }); renameFor = null }) { Text("Save") } },
            dismissButton = { TextButton({ renameFor = null }) { Text("Cancel") } },
            title = { Text("Rename") }, text = { OutlinedTextField(text, { text = it }, singleLine = true) })
    }
}

@Composable
private fun SearchDialog(vm: DriveViewModel, onDismiss: () -> Unit, onPick: (SavedPlace) -> Unit) {
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<SavedPlace>()) }
    LaunchedEffect(q) {
        if (q.trim().length < 3) { results = emptyList(); return@LaunchedEffect }
        delay(400) // debounce to save the free daily quota
        results = vm.search(q.trim())
    }
    AlertDialog(onDismissRequest = onDismiss, confirmButton = {}, dismissButton = { TextButton(onDismiss) { Text("Close") } },
        title = { Text("Search address or place") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), leadingIcon = { Icon(Icons.Filled.Search, null) })
                LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(results) { p ->
                        Column(Modifier.fillMaxWidth().clickable { onPick(p) }.padding(vertical = 10.dp)) {
                            Text(p.name, style = MaterialTheme.typography.bodyLarge)
                            if (p.address.isNotBlank() && p.address != p.name) Note(p.address)
                        }
                    }
                }
                if (q.trim().length >= 3 && results.isEmpty()) Note("No results (or the TomTom key isn't set / daily limit reached).")
            }
        })
}
