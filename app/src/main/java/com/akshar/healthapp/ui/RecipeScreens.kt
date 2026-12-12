package com.akshar.healthapp.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.akshar.healthapp.HealthApp
import com.akshar.healthapp.data.Food
import com.akshar.healthapp.data.Recipe
import com.akshar.healthapp.data.RecipeIngredient
import com.akshar.healthapp.data.SavedMeal
import com.akshar.healthapp.data.SavedMealItem
import com.akshar.healthapp.data.newId
import com.akshar.healthapp.data.now
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipesScreen(app: HealthApp, nav: NavHostController) {
    val recipes by app.db.lists().recipes().collectAsState(initial = emptyList())
    var q by remember { mutableStateOf("") }
    val shown = recipes.filter { q.isBlank() || it.name.contains(q, ignoreCase = true) }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Recipes") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = { IconButton(onClick = { nav.navigate("recipe_edit/new") }) { Icon(Icons.Filled.Add, "New recipe") } })
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(q, { q = it }, label = { Text("Search recipes") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (shown.isEmpty()) EmptyNote("No recipes yet. Tap + to add one.")
            shown.forEach { r ->
                StatCard(onClick = { nav.navigate("recipe/${r.id}") }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.name, style = MaterialTheme.typography.titleMedium)
                            val meta = listOfNotNull(if (r.prepMinutes > 0) "${r.prepMinutes} min" else null, if (r.servings > 1) "${r.servings} servings" else null)
                            if (meta.isNotEmpty()) Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        }
                        if (r.favorite) Icon(Icons.Filled.Star, "Favourite", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Gap()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeScreen(app: HealthApp, nav: NavHostController, id: String) {
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    val r by remember(id) { app.db.lists().recipe(id) }.collectAsState(initial = null)
    val ings by remember(id) { app.db.lists().ingredients(id) }.collectAsState(initial = emptyList())
    var confirmDelete by remember { mutableStateOf(false) }
    val rec = r
    Scaffold(snackbarHost = { SnackbarHost(snack) }, topBar = {
        TopAppBar(title = { Text(rec?.name ?: "Recipe") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = {
                if (rec != null) {
                    IconButton(onClick = { scope.launch { app.db.lists().upsertRecipe(rec.copy(favorite = !rec.favorite, updatedAt = now())) } }) {
                        Icon(if (rec.favorite) Icons.Filled.Star else Icons.Filled.StarBorder, "Favourite")
                    }
                    IconButton(onClick = { nav.navigate("recipe_edit/$id") }) { Icon(Icons.Filled.Edit, "Edit") }
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete") }
                }
            })
    }) { pad ->
        if (rec == null) return@Scaffold
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val meta = listOfNotNull(if (rec.prepMinutes > 0) "${rec.prepMinutes} min" else null, "${rec.servings} serving${if (rec.servings == 1) "" else "s"}")
            Text(meta.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            StatCard {
                Text("Ingredients", style = MaterialTheme.typography.titleMedium)
                Gap(6)
                ings.forEach { i ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(i.name, Modifier.weight(1f))
                        if (i.quantity.isNotBlank()) Text(i.quantity)
                        if (i.foodId != null) Icon(Icons.Filled.Link, "Linked to a food", Modifier.padding(start = 6.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (rec.method.isNotBlank()) StatCard { Text("Method", style = MaterialTheme.typography.titleMedium); Gap(6); Text(rec.method) }
            if (rec.notes.isNotBlank()) StatCard { Text("Notes", style = MaterialTheme.typography.titleMedium); Gap(6); Text(rec.notes) }
            if (rec.source.isNotBlank()) Text("Source: ${rec.source}", style = MaterialTheme.typography.bodySmall)
            Button(onClick = {
                scope.launch {
                    val n = addToShopping(app, ings.map { it.name })
                    snack.showSnackbar(if (n == 0) "Everything is already on your to-buy list" else "Added $n to your to-buy list")
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Add ingredients to shopping list") }
            OutlinedButton(onClick = {
                scope.launch { snack.showSnackbar(logAsMeal(app, rec, ings)) }
            }, modifier = Modifier.fillMaxWidth()) { Text("Log this meal") }
            Gap()
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this recipe?") },
        confirmButton = { TextButton(onClick = { scope.launch { app.db.lists().deleteIngredients(id); app.db.lists().deleteRecipe(id); nav.popBackStack() } }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } })
}

/** Grams from text like "200 g" or "1.5 kg"; null if it isn't a weight. */
private fun gramsOf(q: String): Double? {
    val m = Regex("""^\s*([0-9]+(?:[.,][0-9]+)?)\s*(kg|g)\b""", RegexOption.IGNORE_CASE).find(q) ?: return null
    val v = m.groupValues[1].replace(',', '.').toDouble()
    return if (m.groupValues[2].lowercase() == "kg") v * 1000 else v
}

/** Builds or updates the saved meal from food-linked ingredients. Returns a message to show. */
private suspend fun logAsMeal(app: HealthApp, rec: Recipe, ings: List<RecipeIngredient>): String {
    val food = app.db.food()
    val items = mutableListOf<Triple<Food, Double, RecipeIngredient>>()
    for (i in ings) {
        val f = i.foodId?.let { food.food(it) } ?: continue
        items += Triple(f, gramsOf(i.quantity) ?: f.servingGrams, i)
    }
    if (items.isEmpty()) return "Link ingredients to foods first (edit the recipe, tap the link icon) so calories can be worked out."
    val mealId = rec.savedMealId ?: newId()
    if (rec.savedMealId != null) food.deleteMealItems(mealId)
    food.upsertMeal(SavedMeal(id = mealId, name = rec.name, updatedAt = now()))
    food.insertMealItems(items.map { (f, g, _) ->
        val k = g / 100.0
        SavedMealItem(mealId = mealId, foodId = f.id, name = f.name, grams = g, kcal = f.kcal100 * k, protein = f.protein100 * k, carbs = f.carbs100 * k, fat = f.fat100 * k)
    })
    app.db.lists().upsertRecipe(rec.copy(savedMealId = mealId, updatedAt = now()))
    return "Saved as meal \"${rec.name}\" (${items.size} of ${ings.size} ingredients counted). Log it from Saved meals."
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeEditScreen(app: HealthApp, nav: NavHostController, id: String) {
    val scope = rememberCoroutineScope()
    val isNew = id == "new"
    val recipeId = remember { if (isNew) newId() else id }
    var name by remember { mutableStateOf("") }
    var servings by remember { mutableStateOf("1") }
    var prep by remember { mutableStateOf("0") }
    var method by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    var base by remember { mutableStateOf<Recipe?>(null) }
    val rows = remember { mutableStateListOf<RecipeIngredient>() }
    var picking by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(id) {
        if (!isNew) app.db.lists().recipeNow(id)?.let { r ->
            base = r; name = r.name; servings = r.servings.toString(); prep = r.prepMinutes.toString(); method = r.method; notes = r.notes; source = r.source
            rows.clear(); rows.addAll(app.db.lists().ingredientsNow(id))
        }
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text(if (isNew) "New recipe" else "Edit recipe") },
            navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    scope.launch {
                        val l = app.db.lists()
                        l.upsertRecipe((base ?: Recipe(id = recipeId, name = name)).copy(name = name.trim(), servings = servings.toIntOrNull() ?: 1,
                            prepMinutes = prep.toIntOrNull() ?: 0, method = method, notes = notes, source = source, updatedAt = now()))
                        l.deleteIngredients(recipeId)
                        l.upsertIngredients(rows.filter { it.name.isNotBlank() }.mapIndexed { i, r -> r.copy(recipeId = recipeId, position = i, updatedAt = now()) })
                        nav.popBackStack()
                    }
                }) { Text("Save") }
            })
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberField("Servings", servings, { servings = it }, Modifier.weight(1f))
                NumberField("Prep minutes", prep, { prep = it }, Modifier.weight(1f))
            }
            Text("Ingredients", style = MaterialTheme.typography.titleMedium)
            rows.forEachIndexed { idx, r ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(r.name, { rows[idx] = r.copy(name = it) }, label = { Text("Item") }, singleLine = true, modifier = Modifier.weight(2f))
                    OutlinedTextField(r.quantity, { rows[idx] = r.copy(quantity = it) }, label = { Text("Qty") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    IconButton(onClick = { picking = idx }) {
                        Icon(Icons.Filled.Link, "Link to food", tint = if (r.foodId != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { rows.removeAt(idx) }) { Icon(Icons.Filled.Close, "Remove") }
                }
            }
            OutlinedButton(onClick = { rows.add(RecipeIngredient(recipeId = recipeId, name = "")) }) { Icon(Icons.Filled.Add, null); Text(" Add ingredient") }
            OutlinedTextField(method, { method = it }, label = { Text("Method") }, minLines = 4, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(notes, { notes = it }, label = { Text("Notes") }, minLines = 2, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(source, { source = it }, label = { Text("Source (link or where from)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Gap()
        }
    }
    picking?.let { idx ->
        var q by remember { mutableStateOf(rows.getOrNull(idx)?.name ?: "") }
        var results by remember { mutableStateOf<List<Food>>(emptyList()) }
        LaunchedEffect(q) { results = if (q.length >= 2) app.db.food().searchLocal(q) else emptyList() }
        AlertDialog(onDismissRequest = { picking = null }, title = { Text("Link to a food") },
            text = {
                Column {
                    OutlinedTextField(q, { q = it }, label = { Text("Search your foods") }, singleLine = true)
                    results.take(8).forEach { f ->
                        Text("${f.name}${if (f.brand.isNotBlank()) " (${f.brand})" else ""}", Modifier.fillMaxWidth().clickable {
                            rows.getOrNull(idx)?.let { rows[idx] = it.copy(foodId = f.id) }; picking = null
                        }.padding(vertical = 8.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { rows.getOrNull(idx)?.let { rows[idx] = it.copy(foodId = null) }; picking = null }) { Text("Unlink") } },
            dismissButton = { TextButton(onClick = { picking = null }) { Text("Close") } })
    }
}
