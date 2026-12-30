package com.akshar.healthapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.data.DayTotals
import com.akshar.healthapp.data.Food
import com.akshar.healthapp.data.FoodApi
import com.akshar.healthapp.data.FoodEntry
import com.akshar.healthapp.data.Prefs
import com.akshar.healthapp.data.SavedMeal
import com.akshar.healthapp.data.SavedMealItem
import com.akshar.healthapp.data.newId
import com.akshar.healthapp.data.now
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

val MEALS = listOf("Breakfast", "Lunch", "Dinner", "Snacks")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodScreen(app: HealthApp, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    var date by remember { mutableStateOf(LocalDate.now()) }
    val key = date.toString()
    val prefs by app.prefs.prefs.collectAsState(initial = Prefs())
    val entries by remember(key) { app.db.food().entries(key) }.collectAsState(initial = emptyList())
    val totals by remember(key) { app.db.food().totals(key) }.collectAsState(initial = DayTotals(0.0, 0.0, 0.0, 0.0))
    val week by remember { app.db.food().kcalSince(LocalDate.now().minusDays(6).toString()) }.collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<FoodEntry?>(null) }
    var savingMeal by remember { mutableStateOf<Int?>(null) }

    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Food") },
            actions = {
                IconButton(onClick = { nav.navigate("meals") }) { Icon(Icons.Filled.Bookmarks, "Saved meals") }
                IconButton(onClick = { nav.navigate("shopping") }) { Icon(Icons.Filled.ShoppingCart, "Shopping list") }
                IconButton(onClick = { nav.navigate("recipes") }) { Icon(Icons.Filled.MenuBook, "Recipes") }
                IconButton(onClick = { nav.navigate("settings/food") }) { Icon(Icons.Filled.Settings, "Food settings") }
            },
        )
    }) { pad ->
        PagedColumn(
            Modifier.padding(pad).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = { date = date.minusDays(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous day") }
                Text(day(date), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { date = date.plusDays(1) }, enabled = date < LocalDate.now()) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next day")
                }
            }
            StatCard {
                val eaten = totals.kcal ?: 0.0
                val left = prefs.kcalTarget - eaten
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(fmt(eaten), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    HGap(6)
                    Text("of ${fmt(prefs.kcalTarget.toLong())} kcal", modifier = Modifier.padding(bottom = 4.dp))
                    Text(if (left >= 0) "${fmt(left)} left" else "${fmt(-left)} over", modifier = Modifier.weight(1f).padding(bottom = 4.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        color = if (left >= 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
                }
                Gap(6)
                Progress(eaten, prefs.kcalTarget.toDouble())
                Gap(12)
                MacroRow("Protein", totals.protein ?: 0.0, prefs.proteinTarget)
                Gap(6)
                MacroRow("Carbs", totals.carbs ?: 0.0, prefs.carbsTarget)
                Gap(6)
                MacroRow("Fat", totals.fat ?: 0.0, prefs.fatTarget)
            }

            MEALS.forEachIndexed { mi, mealName ->
                val items = entries.filter { it.meal == mi }
                StatCard(Modifier.padding(top = 6.dp), tight = true) {
                    var menu by remember { mutableStateOf(false) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(mealName, style = MaterialTheme.typography.titleMedium)
                            Text("${fmt(items.sumOf { it.kcal })} kcal", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { nav.navigate("food_add/$key/$mi") }) { Icon(Icons.Filled.Add, "Add to $mealName") }
                        Column {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(text = { Text("Copy from yesterday") }, onClick = {
                                    menu = false
                                    scope.launch {
                                        app.db.food().entriesFor(date.minusDays(1).toString(), mi).forEach {
                                            app.db.food().upsertEntry(it.copy(id = newId(), date = key, createdAt = now(), updatedAt = now()))
                                        }
                                    }
                                })
                                DropdownMenuItem(text = { Text("Save as a meal") }, enabled = items.isNotEmpty(), onClick = { menu = false; savingMeal = mi })
                            }
                        }
                    }
                }
                items.forEach { e ->
                    Row(Modifier.fillMaxWidth().clickable { editing = e }.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(e.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                            Text("${fmt(e.grams)} g · P ${fmt(e.protein)} C ${fmt(e.carbs)} F ${fmt(e.fat)}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Text("${fmt(e.kcal)}", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            StatCard {
                Text("Calories this week", style = MaterialTheme.typography.titleMedium)
                Gap()
                val days = (6 downTo 0).map { LocalDate.now().minusDays(it.toLong()) }
                val byDay = week.associate { it.date to it.kcal }
                Bars(days.map { byDay[it.toString()] ?: 0.0 }, days.map { it.dayOfWeek.name.take(1) }, goal = prefs.kcalTarget.toDouble())
                Gap()
                val logged = days.mapNotNull { byDay[it.toString()] }
                Text(if (logged.isEmpty()) "Nothing logged this week yet." else "Average on logged days: ${fmt(logged.average())} kcal",
                    style = MaterialTheme.typography.bodySmall)
            }
            Gap()
        }
    }

    editing?.let { e ->
        var grams by remember(e.id) { mutableStateOf(fmt1(e.grams)) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(e.name) },
            text = {
                Column {
                    NumberField("Amount (g)", grams, { grams = it }, decimal = true)
                    Gap()
                    val g = grams.toDoubleOrNull() ?: 0.0
                    val r = if (e.grams > 0) g / e.grams else 0.0
                    Text("${fmt(e.kcal * r)} kcal · P ${fmt(e.protein * r)} C ${fmt(e.carbs * r)} F ${fmt(e.fat * r)}")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val g = grams.toDoubleOrNull() ?: return@TextButton
                    val r = if (e.grams > 0) g / e.grams else 0.0
                    scope.launch {
                        app.db.food().upsertEntry(e.copy(grams = g, kcal = e.kcal * r, protein = e.protein * r, carbs = e.carbs * r, fat = e.fat * r, updatedAt = now()))
                    }
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { scope.launch { app.db.food().deleteEntry(e) }; editing = null }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }

    savingMeal?.let { mi ->
        var name by remember { mutableStateOf("${MEALS[mi]} ${day(date)}") }
        AlertDialog(
            onDismissRequest = { savingMeal = null },
            title = { Text("Save as a meal") },
            text = {
                Column {
                    Text("Save these foods so you can add them all in one tap next time.")
                    Gap()
                    OutlinedTextField(name, { name = it }, label = { Text("Meal name") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val meal = SavedMeal(name = name.ifBlank { MEALS[mi] })
                    val items = entries.filter { it.meal == mi }.map {
                        SavedMealItem(mealId = meal.id, foodId = it.foodId, name = it.name, grams = it.grams,
                            kcal = it.kcal, protein = it.protein, carbs = it.carbs, fat = it.fat)
                    }
                    scope.launch { app.db.food().upsertMeal(meal); app.db.food().insertMealItems(items) }
                    savingMeal = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { savingMeal = null }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodAddScreen(app: HealthApp, nav: NavHostController, date: String, initialMeal: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var meal by remember { mutableStateOf(initialMeal) }
    var query by remember { mutableStateOf("") }
    var local by remember { mutableStateOf<List<Food>>(emptyList()) }
    var online by remember { mutableStateOf<List<Food>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var onlineError by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<Food?>(null) }
    var creating by remember { mutableStateOf<String?>(null) } // barcode or "" for a new custom food
    val recent by app.db.food().recent().collectAsState(initial = emptyList())
    val favorites by app.db.food().favorites().collectAsState(initial = emptyList())
    val meals by app.db.food().meals().collectAsState(initial = emptyList())

    LaunchedEffect(query) {
        online = emptyList(); onlineError = null
        if (query.isBlank()) { local = emptyList(); return@LaunchedEffect }
        local = app.db.food().searchLocal(query.trim())
        delay(700)
        if (query.trim().length < 3) return@LaunchedEffect
        searching = true
        try { online = FoodApi.search(query.trim()).filter { o -> local.none { it.id == o.id } } }
        catch (e: Exception) { onlineError = "Online search isn't working right now. You can still add foods by hand." }
        searching = false
    }

    fun scan() {
        val options = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
            .build()
        GmsBarcodeScanning.getClient(ctx, options).startScan()
            .addOnSuccessListener { code ->
                val value = code.rawValue ?: return@addOnSuccessListener
                scope.launch {
                    val found = app.db.food().byBarcode(value) ?: try { FoodApi.barcode(value) } catch (e: Exception) { null }
                    if (found != null) picked = found
                    else { snack.showSnackbar("That barcode isn't in the database. Add it once and it'll be remembered."); creating = value }
                }
            }
            .addOnFailureListener { scope.launch { snack.showSnackbar("Scanner couldn't start: ${it.message}") } }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add to ${MEALS[meal]}") },
                navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = { scan() }) { Icon(Icons.Filled.QrCodeScanner, "Scan barcode") }
                    IconButton(onClick = { creating = "" }) { Icon(Icons.Filled.EditNote, "Add food by hand") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MEALS.forEachIndexed { i, m -> FilterChip(selected = meal == i, onClick = { meal = i }, label = { Text(m) }) }
            }
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Search foods, e.g. porridge") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            PagedList(Modifier) {
                if (query.isBlank()) {
                    item {
                        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { scan() }) { Icon(Icons.Filled.QrCodeScanner, null); HGap(6); Text("Scan barcode") }
                            OutlinedButton(onClick = { creating = "" }) { Text("Add by hand") }
                        }
                    }
                    if (meals.isNotEmpty()) {
                        item { SectionTitle("Saved meals", Modifier.padding(horizontal = 16.dp)) }
                        items(meals, key = { "m" + it.id }) { m ->
                            ListItem(
                                headlineContent = { Text(m.name) },
                                supportingContent = { Text("Tap to add everything in this meal") },
                                modifier = Modifier.clickable {
                                    scope.launch {
                                        app.db.food().mealItems(m.id).forEach {
                                            app.db.food().upsertEntry(FoodEntry(date = date, meal = meal, foodId = it.foodId, name = it.name,
                                                grams = it.grams, kcal = it.kcal, protein = it.protein, carbs = it.carbs, fat = it.fat))
                                        }
                                        snack.showSnackbar("Added ${m.name}")
                                    }
                                },
                            )
                        }
                    }
                    if (favorites.isNotEmpty()) {
                        item { SectionTitle("Favourites", Modifier.padding(horizontal = 16.dp)) }
                        items(favorites, key = { "f" + it.id }) { FoodRow(it) { picked = it } }
                    }
                    item { SectionTitle(if (recent.isEmpty()) "Common foods" else "Recent", Modifier.padding(horizontal = 16.dp)) }
                    if (recent.isEmpty()) item {
                        Text("Search above to see more. Tap a food to choose how much.",
                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
                    }
                    items(recent, key = { "r" + it.id }) { FoodRow(it) { picked = it } }
                } else {
                    items(local, key = { "l" + it.id }) { FoodRow(it) { picked = it } }
                    item { HorizontalDivider(Modifier.padding(vertical = 4.dp)) }
                    if (searching) item { EmptyNote("  Searching Open Food Facts…") }
                    onlineError?.let { item { EmptyNote("  $it") } }
                    items(online, key = { "o" + it.id }) { FoodRow(it) { picked = it } }
                    if (!searching && local.isEmpty() && online.isEmpty() && query.trim().length >= 3) item {
                        TextButton(onClick = { creating = "" }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Can't find it? Add \"$query\" by hand") }
                    }
                }
            }
        }
    }

    picked?.let { f ->
        PortionDialog(f, onDismiss = { picked = null }) { grams, fav ->
            val r = grams / 100.0
            scope.launch {
                app.db.food().upsertFood(f.copy(lastUsed = now(), favorite = fav, updatedAt = now()))
                app.db.food().upsertEntry(FoodEntry(date = date, meal = meal, foodId = f.id, name = f.name, grams = grams,
                    kcal = f.kcal100 * r, protein = f.protein100 * r, carbs = f.carbs100 * r, fat = f.fat100 * r))
                snack.showSnackbar("Added ${f.name} to ${MEALS[meal]}")
            }
            picked = null
        }
    }

    creating?.let { code ->
        CustomFoodDialog(initialName = query, barcode = code.ifBlank { null }, onDismiss = { creating = null }) { food ->
            scope.launch { app.db.food().upsertFood(food) }
            creating = null
            picked = food
        }
    }
}

@Composable
private fun FoodRow(f: Food, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(f.name) },
        supportingContent = {
            Text(listOf(f.brand, "${fmt(f.kcal100 * f.servingGrams / 100)} kcal per ${f.servingLabel}").filter { it.isNotBlank() }.joinToString(" · "))
        },
        trailingContent = if (f.favorite) ({ Icon(Icons.Filled.Star, "Favourite", tint = MaterialTheme.colorScheme.primary) }) else null,
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun PortionDialog(f: Food, onDismiss: () -> Unit, onAdd: (Double, Boolean) -> Unit) {
    var grams by remember { mutableStateOf(fmt1(f.servingGrams)) }
    var fav by remember { mutableStateOf(f.favorite) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(f.name, modifier = Modifier.weight(1f))
                IconButton(onClick = { fav = !fav }) { Icon(if (fav) Icons.Filled.Star else Icons.Filled.StarBorder, "Favourite") }
            }
        },
        text = {
            Column {
                if (f.brand.isNotBlank()) Text(f.brand, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (f.servingGrams != 100.0) AssistChip(onClick = { grams = fmt1(f.servingGrams) }, label = { Text(f.servingLabel) })
                    AssistChip(onClick = { grams = fmt1(f.servingGrams * 2) }, label = { Text("2 × serving") })
                    AssistChip(onClick = { grams = "100" }, label = { Text("100 g") })
                }
                NumberField("Amount (g or ml)", grams, { grams = it }, decimal = true)
                Gap()
                val r = (grams.toDoubleOrNull() ?: 0.0) / 100
                Text("${fmt(f.kcal100 * r)} kcal", style = MaterialTheme.typography.titleLarge)
                Text("Protein ${fmt(f.protein100 * r)} g · Carbs ${fmt(f.carbs100 * r)} g · Fat ${fmt(f.fat100 * r)} g")
            }
        },
        confirmButton = { TextButton(onClick = { grams.toDoubleOrNull()?.takeIf { it > 0 }?.let { onAdd(it, fav) } }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun CustomFoodDialog(initialName: String, barcode: String?, onDismiss: () -> Unit, onSave: (Food) -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    var perServing by remember { mutableStateOf(true) }
    var serving by remember { mutableStateOf("100") }
    var kcal by remember { mutableStateOf("") }
    var p by remember { mutableStateOf("") }
    var c by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    var step by remember { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (step == 0) "Add a food (1 of 2)" else "Add a food (2 of 2)") },
        text = {
            Column {
                if (step == 0) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    Gap()
                    Text("Copy the numbers from the label.", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(perServing, { perServing = true }, { Text("Per serving") })
                        FilterChip(!perServing, { perServing = false }, { Text("Per 100 g") })
                    }
                    if (perServing) NumberField("Serving size (g)", serving, { serving = it }, decimal = true)
                } else {
                    NumberField("Calories (kcal)", kcal, { kcal = it }, decimal = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NumberField("Protein g", p, { p = it }, Modifier.weight(1f), decimal = true)
                        NumberField("Carbs g", c, { c = it }, Modifier.weight(1f), decimal = true)
                        NumberField("Fat g", fat, { fat = it }, Modifier.weight(1f), decimal = true)
                    }
                }
            }
        },
        confirmButton = {
            if (step == 0) TextButton(onClick = { step = 1 }) { Text("Next") }
            else TextButton(onClick = {
                val k = kcal.toDoubleOrNull() ?: return@TextButton
                val s = if (perServing) serving.toDoubleOrNull()?.takeIf { it > 0 } ?: return@TextButton else 100.0
                val m = 100.0 / s
                onSave(Food(name = name.ifBlank { "My food" }, barcode = barcode, kcal100 = k * m,
                    protein100 = (p.toDoubleOrNull() ?: 0.0) * m, carbs100 = (c.toDoubleOrNull() ?: 0.0) * m,
                    fat100 = (fat.toDoubleOrNull() ?: 0.0) * m, servingGrams = s,
                    servingLabel = if (perServing) "1 serving (${fmt1(s)} g)" else "100 g"))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { if (step == 0) onDismiss() else step = 0 }) { Text(if (step == 0) "Cancel" else "Back") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedMealsScreen(app: HealthApp, nav: NavHostController) {
    val scope = rememberCoroutineScope()
    val meals by app.db.food().meals().collectAsState(initial = emptyList())
    Scaffold(topBar = {
        TopAppBar(
            title = { Text("Saved meals") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        )
    }) { pad ->
        PagedList(Modifier.padding(pad).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (meals.isEmpty()) item {
                EmptyNote("No saved meals yet. On the Food page, tap ⋮ next to a meal and choose \"Save as a meal\".")
            }
            items(meals, key = { it.id }) { m ->
                var items by remember(m.id) { mutableStateOf<List<SavedMealItem>>(emptyList()) }
                LaunchedEffect(m.id) { items = app.db.food().mealItems(m.id) }
                StatCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.name, style = MaterialTheme.typography.titleMedium)
                            Text("${fmt(items.sumOf { it.kcal })} kcal", style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { scope.launch { app.db.food().deleteMealItems(m.id); app.db.food().deleteMeal(m.id) } }) {
                            Icon(Icons.Filled.Delete, "Delete meal")
                        }
                    }
                    items.forEach { Text("• ${it.name}, ${fmt(it.grams)} g", style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}
