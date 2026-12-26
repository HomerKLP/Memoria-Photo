package app.memoria.ui.categories

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.memoria.data.Category
import app.memoria.data.Place
import app.memoria.data.Tile
import app.memoria.data.peopleSaved
import app.memoria.ui.common.TopBar
import app.memoria.ui.common.lift
import app.memoria.ui.library.CoverTile
import app.memoria.ui.library.RowEnd
import app.memoria.ui.library.SectionHead
import app.memoria.ui.library.keepDrag
import app.memoria.ui.photos.rememberPick
import app.memoria.ui.places.PlaceContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

/** Library's Categories row: up to 12, most photos first, as 96 x 115 dp tiles (5:6), then the round arrow. null (loading) or none yet: grey tiles hold the space, like [PlaceRow]. */
@Composable
fun CategoryRow(categories: List<Category>?, onOpen: (String) -> Unit, onSeeAll: () -> Unit) {
    val shown: List<Category?> = categories?.take(12)?.takeIf { it.isNotEmpty() } ?: List(3) { null }
    LazyRow(
        Modifier.testTag("categoryRow").nestedScroll(keepDrag).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(shown) { c ->
            if (c == null) CoverTile(null, "", "", Modifier.width(96.dp), ratio = 5 / 6f)
            else CoverTile(c.cover, c.name, "${c.tiles.size}", Modifier.width(96.dp).clickable { onOpen(c.id) }, ratio = 5 / 6f)
        }
        if (categories.orEmpty().isNotEmpty()) item { RowEnd(onSeeAll) }
    }
}

/** Every category with photos in the user's order (a drag), then most photos first. Layout per docs/design.html "Categories", like Places. */
@Composable
fun CategoriesScreen(onBack: () -> Unit, onOpenCategory: (String) -> Unit, reload: Int = 0) {
    val context = LocalContext.current
    val model = viewModel { CategoriesViewModel(context.applicationContext as Application) }
    val saved by peopleSaved.collectAsState()
    LaunchedEffect(saved, reload) { model.load(saved, reload) }
    val data by model.data.collectAsState()
    CategoriesContent(data?.categories, onBack, onOpenCategory, onReorder = model::reorder)
}

@Composable
fun CategoriesContent(categories: List<Category>?, onBack: () -> Unit = {}, onOpenCategory: (String) -> Unit = {}, onReorder: (List<Category>) -> Unit = {}) {
    // the order while dragging; the next load starts it over from the saved one. [saved]: the last order given to onReorder
    var order by remember(categories) { mutableStateOf(categories.orEmpty()) }
    var saved by remember(categories) { mutableStateOf(categories.orEmpty()) }
    val haptic = LocalHapticFeedback.current
    val gridState = rememberLazyGridState()
    val reorder = rememberReorderableLazyGridState(gridState) { from, to ->
        order = order.toMutableList().apply { add(indexOfFirst { it.id == to.key }, removeAt(indexOfFirst { it.id == from.key })) }
    }
    // saved on drop, here and not in the handle's onDragStopped: the handle keeps its first lambda, which can hold an old [order]
    LaunchedEffect(reorder.isAnyItemDragging) { if (!reorder.isAnyItemDragging && order != saved) { saved = order; onReorder(order) } }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Categories", categories?.let { if (it.size == 1) "1 category" else "${it.size} categories" }, onBack = onBack)
        SectionHead("In your photos", hint = "Hold and drag to reorder")
        LazyVerticalGrid(
            GridCells.Fixed(3), Modifier.testTag("categoriesGrid"), state = gridState, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(order, key = { it.id }) { c ->
                ReorderableItem(reorder, c.id, animateItemModifier = Modifier.animateItem(fadeInSpec = null)) { lifted ->
                    CoverTile(
                        c.cover, c.name, "${c.tiles.size}",
                        Modifier.longPressDraggableHandle(onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) })
                            .lift(lifted, RoundedCornerShape(12.dp))
                            .testTag("categoryTile").clickable { if (!reorder.isAnyItemDragging) onOpenCategory(c.id) }, // a lift dropped in place is not a tap
                    )
                }
            }
        }
    }
}

/** One category's photos (mockup "Category"): the Place page, since both are a name and photos by month. */
@Composable
fun CategoryScreen(id: String, onBack: () -> Unit, onOpen: (List<Tile>, Tile) -> Unit) {
    val context = LocalContext.current
    val pick = rememberPick()
    val model = viewModel { CategoryViewModel(context.applicationContext as Application, id) }
    LaunchedEffect(pick.changes) { model.load() }
    // the last photo was deleted, or the tags are gone: close instead of a blank page
    LaunchedEffect(model.gone) { if (model.gone) onBack() }
    // no filter: a tag never has videos, so Videos would always be empty
    PlaceContent(model.category?.let { Place(0, it.name, it.tiles) }, onBack, onOpen, pick, filterable = false)
}
