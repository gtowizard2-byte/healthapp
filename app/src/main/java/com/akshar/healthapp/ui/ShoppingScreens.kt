package com.akshar.healthapp.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.data.ShoppingItem
import com.akshar.healthapp.data.ShoppingSection
import com.akshar.healthapp.data.newId
import com.akshar.healthapp.data.now
import kotlinx.coroutines.launch

private fun key(name: String) = name.trim().lowercase()

/** A line on the generated shopping list: same item from several sections merged. */
private data class ToBuy(val name: String, val count: Int, val sections: List<String>, val freq: Int)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingScreen(app: HealthApp, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    val sections by app.db.lists().sections().collectAsState(initial = emptyList())
    val items by app.db.lists().items().collectAsState(initial = emptyList())
    var tab by remember { mutableStateOf(0) }
    val need = items.filter { !it.checked }
    val toBuy = need.groupBy { key(it.name) }.map { (_, v) ->
        ToBuy(v.first().name, v.sumOf { it.quantity }, v.mapNotNull { i -> sections.find { it.id == i.sectionId }?.name }.distinct(), v.maxOf { it.timesNeeded })
    }.sortedWith(compareByDescending<ToBuy> { it.freq }.thenBy { it.name.lowercase() })

    Scaffold(topBar = {
        TopAppBar(title = { Text("Shopping") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(tab == 0, { tab = 0 }, { Text("My lists") })
                FilterChip(tab == 1, { tab = 1 }, { Text("To buy (${toBuy.size})") })
            }
            if (tab == 0) {
                Text("Tick = you have it. Untick what you need, then open To buy.", style = MaterialTheme.typography.bodySmall)
                sections.forEach { sec ->
                    val its = items.filter { it.sectionId == sec.id }.sortedWith(compareByDescending<ShoppingItem> { it.timesNeeded }.thenBy { it.position })
                    StatCard {
                        Text(sec.name, style = MaterialTheme.typography.titleMedium)
                        its.forEach { i ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Checkbox(i.checked, { c ->
                                    scope.launch { app.db.lists().upsertItem(i.copy(checked = c, timesNeeded = if (!c) i.timesNeeded + 1 else i.timesNeeded, updatedAt = now())) }
                                })
                                Text(i.name + if (i.quantity > 1) " x${i.quantity}" else "", Modifier.weight(1f),
                                    color = if (i.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                                IconButton(onClick = { scope.launch { app.db.lists().deleteItem(i) } }) {
                                    Icon(Icons.Filled.Close, "Delete ${i.name}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        var text by remember(sec.id) { mutableStateOf("") }
                        fun add() {
                            val n = text.trim(); if (n.isEmpty()) return
                            text = ""
                            scope.launch { app.db.lists().upsertItem(ShoppingItem(sectionId = sec.id, name = n, checked = true, position = (its.maxOfOrNull { it.position } ?: 0) + 1)) }
                        }
                        OutlinedTextField(text, { text = it }, placeholder = { Text("+ Add item") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }),
                            modifier = Modifier.fillMaxWidth())
                    }
                }
                var newSec by remember { mutableStateOf("") }
                OutlinedTextField(newSec, { newSec = it }, label = { Text("New section") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        val n = newSec.trim()
                        if (n.isNotEmpty()) scope.launch { app.db.lists().upsertSection(ShoppingSection(name = n, position = (sections.maxOfOrNull { it.position } ?: 0) + 1)) }
                        newSec = ""
                    }), modifier = Modifier.fillMaxWidth())
            } else {
                if (toBuy.isEmpty()) EmptyNote("Nothing to buy. Untick items in My lists to build a shopping list.")
                StatCard {
                    toBuy.forEach { t ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Checkbox(false, { scope.launch { app.db.lists().tickByName(key(t.name), now()) } })
                            Column(Modifier.weight(1f)) {
                                Text(t.name + if (t.count > 1) " x${t.count}" else "")
                                if (t.sections.size > 1) Text(t.sections.joinToString(", "), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                Text("Tick an item when it's in the basket and it goes back to \"have it\" in your lists.", style = MaterialTheme.typography.bodySmall)
            }
            Gap()
        }
    }
}

/** Puts a recipe's ingredients on the to-buy list. Skips ones already unticked; unticks ones you have; adds unknown ones to "Other". Returns how many were added. */
suspend fun addToShopping(app: HealthApp, names: List<String>): Int {
    val dao = app.db.lists()
    var added = 0
    for (name in names.map { it.trim() }.filter { it.isNotEmpty() }) {
        val same = dao.itemsNow().filter { key(it.name) == key(name) }
        when {
            same.any { !it.checked } -> {}
            same.isNotEmpty() -> { val i = same.first(); dao.upsertItem(i.copy(checked = false, timesNeeded = i.timesNeeded + 1, updatedAt = now())); added++ }
            else -> {
                val secs = dao.sectionsNow()
                val sec = secs.find { it.name == "Other" } ?: ShoppingSection(id = newId(), name = "Other", position = (secs.maxOfOrNull { it.position } ?: 0) + 1).also { dao.upsertSection(it) }
                dao.upsertItem(ShoppingItem(sectionId = sec.id, name = name, checked = false, timesNeeded = 1)); added++
            }
        }
    }
    return added
}
