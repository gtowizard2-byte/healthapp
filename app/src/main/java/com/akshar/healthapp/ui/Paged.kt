package com.akshar.healthapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

private const val PAGE_BREAK = "__page_break__"

/** The page the visible screen is on. The bottom bar shows 1, 2, 3... for it. Only one screen is current at a time. */
object PageNav {
    var count by mutableIntStateOf(0)
    var page by mutableIntStateOf(0)
    private var owner: Any? = null
    /** The screen being shown claims the page bar. A screen that is leaving must not clear what the new one just set. */
    fun claim(who: Any) { owner = who; page = 0; count = 0; pending = null; targets.clear() }
    /** Page each tagged item (see PagedListScope.pageItem) is on, filled in while laying out. */
    val targets = HashMap<Any, Int>()
    var pending by mutableStateOf<Any?>(null)
    /** Turn to the page holding the tagged item (as soon as it exists). */
    fun jumpTo(id: Any) { pending = id }
    /** Only the screen that owns the bar may set the page count (a screen that is fading out must not). */
    fun publish(who: Any, n: Int) {
        if (owner !== who) return
        if (count != n) count = n
        if (page >= n) page = 0
    }
    fun release(who: Any) { if (owner === who) { owner = null; count = 0; page = 0 } }
    fun go(p: Int) { if (count > 0) page = p.coerceIn(0, count - 1) }
    fun swipe(dir: Int) = go(page + dir)
}

/**
 * A column that never scrolls. Its top-level children are measured and packed onto pages that fit the screen;
 * the bottom bar shows the page numbers and a sideways swipe turns the page.
 */
@Composable
fun PagedColumn(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable () -> Unit,
) {
    val me = remember { Any() }
    val lastCount = remember { intArrayOf(1) }
    DisposableEffect(Unit) {
        PageNav.claim(me)
        PageNav.publish(me, lastCount[0])
        onDispose { PageNav.release(me) }
    }
    var drag by remember { mutableIntStateOf(0) }
    SubcomposeLayout(
        modifier.fillMaxSize().clipToBounds().pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { drag = 0 },
                onDragEnd = { if (drag < -90) PageNav.swipe(1) else if (drag > 90) PageNav.swipe(-1) },
                onHorizontalDrag = { _, dx -> drag += dx.toInt() },
            )
        },
    ) { constraints ->
        val gap = verticalArrangement.spacing.roundToPx()
        val childC = Constraints(minWidth = 0, maxWidth = constraints.maxWidth, minHeight = 0, maxHeight = constraints.maxHeight)
        val measurables = subcompose("content", content)
        val placeables = measurables.map { it.measure(childC) }
        val pages = mutableListOf<MutableList<Int>>()
        var used = 0
        var breakNext = false
        placeables.forEachIndexed { i, p ->
            val h = p.height
            if (measurables[i].layoutId == PAGE_BREAK) { breakNext = true; return@forEachIndexed }
            val cur = pages.lastOrNull()
            if (breakNext) { breakNext = false; pages += mutableListOf(i); used = h }
            else if (cur == null || (used + gap + h > constraints.maxHeight && cur.isNotEmpty())) {
                // A short item (a heading) is never left alone at the bottom of a page: it moves along with what follows.
                val last = cur?.lastOrNull()
                if (cur != null && cur.size > 1 && last != null && placeables[last].height <= 48.dp.roundToPx()) {
                    cur.removeAt(cur.lastIndex)
                    pages += mutableListOf(last, i); used = placeables[last].height + gap + h
                } else { pages += mutableListOf(i); used = h }
            }
            else { cur += i; used += gap + h }
        }
        val count = pages.size.coerceAtLeast(1)
        lastCount[0] = count
        PageNav.publish(me, count)
        PageNav.targets.clear()
        pages.forEachIndexed { pi, l -> l.forEach { i -> measurables[i].layoutId?.let { id -> PageNav.targets[id] = pi } } }
        PageNav.pending?.let { id -> PageNav.targets[id]?.let { PageNav.page = it; PageNav.pending = null } }
        val page = PageNav.page.coerceIn(0, count - 1)
        layout(constraints.maxWidth, constraints.maxHeight) {
            var y = 0
            pages.getOrNull(page)?.forEach { i ->
                placeables[i].placeRelative(0, y)
                y += placeables[i].height + gap
            }
        }
    }
}

/** Bottom bar content: 1 2 3 ... for the current screen's pages (a compact "3 / 12" with arrows when there are many). */
@Composable
fun PageNumbers() {
    val n = PageNav.count.coerceAtLeast(1)
    if (n > 6) {
        Row(Modifier.height(48.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clickable { PageNav.swipe(-1) }, contentAlignment = Alignment.Center) { Text("‹", style = MaterialTheme.typography.headlineSmall) }
            Box(Modifier.background(MaterialTheme.colorScheme.primary, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("${PageNav.page + 1} / $n", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleSmall)
            }
            Box(Modifier.size(40.dp).clickable { PageNav.swipe(1) }, contentAlignment = Alignment.Center) { Text("›", style = MaterialTheme.typography.headlineSmall) }
        }
        return
    }
    Row(Modifier.height(48.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until n) {
            val on = i == PageNav.page
            Box(
                Modifier.size(36.dp).background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                    .clickable { PageNav.go(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text("${i + 1}", color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

/** Same shape as LazyColumn's item/items, but the entries are laid out on non-scrolling pages. */
class PagedListScope {
    internal val entries = mutableListOf<@Composable () -> Unit>()
    fun item(key: Any? = null, content: @Composable () -> Unit) { entries += content }
    /** An item that can be jumped to with PageNav.jumpTo(id). */
    fun pageItem(id: Any, content: @Composable () -> Unit) { entries += { Box(Modifier.layoutId(id)) { content() } } }
    /** Whatever comes next starts a new page. */
    fun pageBreak() { entries += { Box(Modifier.layoutId(PAGE_BREAK).height(0.dp)) } }
    fun <T> items(list: List<T>, key: ((T) -> Any)? = null, itemContent: @Composable (T) -> Unit) {
        entries += { list.forEach { x -> androidx.compose.runtime.key(key?.invoke(x) ?: x) { itemContent(x) } } }
    }
}

@Composable
fun PagedList(
    modifier: Modifier = Modifier,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: PagedListScope.() -> Unit,
) {
    val scope = PagedListScope().apply(content)
    PagedColumn(modifier, verticalArrangement) { scope.entries.forEach { it() } }
}

/** For pickers inside dialogs: shows [perPage] rows with 1 2 3 page buttons under them instead of scrolling. */
@Composable
fun <T> DialogPages(list: List<T>, perPage: Int, row: @Composable (T) -> Unit) {
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val pages = ((list.size + perPage - 1) / perPage).coerceAtLeast(1)
    val p = page.coerceIn(0, pages - 1)
    androidx.compose.foundation.layout.Column {
        list.drop(p * perPage).take(perPage).forEach { row(it) }
        if (pages > 1) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center) {
            for (i in 0 until pages) {
                val on = i == p
                Box(Modifier.padding(horizontal = 3.dp).size(32.dp)
                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                    .clickable { page = i }, contentAlignment = Alignment.Center) {
                    Text("${i + 1}", style = MaterialTheme.typography.labelLarge,
                        color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
