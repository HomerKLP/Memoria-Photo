package app.memoria.ui.people

import android.app.Application
import android.content.Context
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.memoria.R
import app.memoria.data.Db
import app.memoria.data.MergeRow
import app.memoria.data.PeopleData
import app.memoria.data.PeopleRepository
import app.memoria.data.Person
import app.memoria.data.Tile
import app.memoria.data.faceBitmaps
import app.memoria.data.mergedParts
import app.memoria.data.peopleAndPets
import app.memoria.data.peopleSaved
import app.memoria.ml.canMerge
import app.memoria.ui.common.ActionBar
import app.memoria.ui.common.EmptyState
import app.memoria.ui.common.Filter
import app.memoria.ui.common.MotionSpec
import app.memoria.ui.common.Note
import app.memoria.ui.common.TopBar
import app.memoria.ui.library.ReviewCard
import app.memoria.ui.library.SectionHead
import app.memoria.ui.photos.Pick
import app.memoria.ui.photos.rememberPick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

/** Loads the list and its first covers at app start, so the first open shows faces instead of grey circles. */
suspend fun preloadPeople(context: Context) {
    if (PeopleRepository.data.value != null) return
    runCatching { // a failed warm-up is dropped, like [preloadLibrary]'s
        val data = PeopleRepository.load(context) // Library waits for it too, so the pictures come after
        val dao = Db.get(context).index()
        withContext(Dispatchers.IO) {
            data.people.filter { !it.hidden }.take(60).forEach { p ->
                if (faceBitmaps.get(p.cover.id) == null) runCatching {
                    dao.thumb(p.cover.id)?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
                }.getOrNull()?.also { faceBitmaps.put(p.cover.id, it) }
            }
        }
    }
}

/** People & pets, or one person: [PeopleViewModel]'s data in [PeopleContent], and the sheets and dialogs over it. */
@Composable
fun PeopleScreen(
    openId: Long?,
    onOpenPerson: (Long) -> Unit,
    onPersonBack: () -> Unit,
    onBack: () -> Unit,
    onOpen: (List<Tile>, Tile) -> Unit = { _, _ -> },
    onHelpRecognize: (Long?) -> Unit = {},
    hiddenOnly: Boolean = false,
) {
    val context = LocalContext.current
    val model = viewModel { PeopleViewModel(context.applicationContext as Application) }
    var naming by remember { mutableStateOf<Person?>(null) }
    var merging by remember { mutableStateOf<Person?>(null) }
    var covering by remember { mutableStateOf<Person?>(null) }
    var hiding by remember { mutableStateOf<Person?>(null) }
    var selected by remember { mutableStateOf<List<Long>?>(null) }
    var hidingAll by remember { mutableStateOf<List<Person>?>(null) }
    var unmerging by remember { mutableStateOf<Person?>(null) }
    // [saved] as a key: the run saves people every so often, so they show up while indexing.
    val saved by peopleSaved.collectAsState()
    LaunchedEffect(saved) { model.load() }
    val result by model.data.collectAsState()
    LaunchedEffect(model.error) { model.error?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show(); model.errorShown() } }
    // the app's own Back closes the list, with the back swipe preview
    BackHandler(naming != null || selected != null || openId != null) { if (naming != null) naming = null else if (selected != null) selected = null else onPersonBack() }
    val pick = rememberPick()
    LaunchedEffect(openId) { pick.set(null) }
    val photos by model.photos.collectAsState()
    // keyed on the photos, not only the person: a merge or a fixed face keeps the id
    val photoIds = remember(result, openId) { result?.people?.firstOrNull { it.id == openId }?.faces?.map { it.photoId }?.distinct() }
    LaunchedEffect(openId, photoIds, pick.changes) { if (openId != null && photoIds != null) model.loadPhotos(openId, photoIds) }
    // The open person left the list (faces removed or regrouped away): go back to the list instead of a
    // stale page. Close only after the person was seen once, so a stale cached list missing a person
    // just created elsewhere (Library -> the person) does not close the screen on open.
    var sawOpen by remember { mutableStateOf(false) }
    LaunchedEffect(result, openId) {
        if (openId == null) sawOpen = false
        else if (result?.people?.any { it.id == openId } == true) sawOpen = true
        else if (sawOpen && result != null) onPersonBack()
    }

    val r = result
    PeopleContent(
        data = r,
        openId = openId,
        onBack = onBack,
        onOpenPerson = onOpenPerson,
        onClosePerson = onPersonBack,
        onName = { naming = it },
        onOpen = onOpen,
        onHelpRecognize = onHelpRecognize,
        hiddenOnly = hiddenOnly,
        pick = pick,
        onMerge = { merging = it },
        onCover = { covering = it },
        onHide = { p -> if (p.hidden) model.setHidden(listOf(p), false) else hiding = p },
        selected = selected,
        onSelect = { selected = it },
        onMergeAll = { selected = null; model.mergeAll(it) },
        onHideAll = { hidingAll = it },
        merges = model.merges,
        onUnmerge = { unmerging = it },
        onReorder = model::reorder,
        photos = photos,
    )
    merging?.let { p ->
        MergeSheet(p, r?.people.orEmpty().filter { it.id != p.id && !it.hidden && canMerge(it, p) }, model::meanFaces, onDismiss = { merging = null }) { other ->
            merging = null
            model.merge(p, other)
        }
    }
    covering?.let { p ->
        ChangeCoverSheet(p, model::withVectors, onDismiss = { covering = null }) { faceId ->
            covering = null
            model.setCover(p, faceId)
        }
    }
    hiding?.let { p ->
        val name = p.name?.takeIf { it.isNotBlank() }
        AlertDialog(
            onDismissRequest = { hiding = null },
            icon = { Icon(painterResource(R.drawable.ic_block), null) },
            title = { Text("Hide ${name ?: if (p.pet) "this pet" else "this person"}?") },
            text = {
                Text(
                    if (p.pet) "${name ?: "This pet"} leaves People & pets, Library and search. Show it again in Settings, Hidden people & pets."
                    else "${name ?: "This person"} leaves People & pets, Library and search. Show them again in Settings, Hidden people & pets.",
                )
            },
            confirmButton = {
                TextButton({
                    hiding = null
                    model.setHidden(listOf(p), true)
                    onPersonBack()
                }) { Text("Hide") }
            },
            dismissButton = { TextButton({ hiding = null }) { Text("Cancel") } },
            containerColor = MaterialTheme.colorScheme.background,
            iconContentColor = MaterialTheme.colorScheme.primary,
        )
    }
    hidingAll?.let { list ->
        val pets = list.count { it.pet }
        val people = list.size - pets
        val what = listOfNotNull(
            people.takeIf { it > 0 }?.let { "$it ${if (it == 1) "person" else "people"}" },
            pets.takeIf { it > 0 }?.let { "$it pet${if (it == 1) "" else "s"}" },
        ).joinToString(" and ")
        AlertDialog(
            onDismissRequest = { hidingAll = null },
            icon = { Icon(painterResource(R.drawable.ic_block), null) },
            title = { Text("Hide $what?") },
            text = { Text("They leave People & pets, Library and search. Show them again in Settings, Hidden people & pets.") },
            confirmButton = {
                TextButton({
                    hidingAll = null
                    selected = null
                    model.setHidden(list, true)
                }) { Text("Hide") }
            },
            dismissButton = { TextButton({ hidingAll = null }) { Text("Cancel") } },
            containerColor = MaterialTheme.colorScheme.background,
            iconContentColor = MaterialTheme.colorScheme.primary,
        )
    }
    unmerging?.let { p ->
        // the sheet stays open until the split is saved
        UnmergeSheet(p, mergedParts(p, model.merges), model.unmerging, onDismiss = { unmerging = null }) { faces -> model.unmerge(p, faces) { unmerging = null } }
    }
    naming?.let { p ->
        NamePersonSheet(
            person = p,
            onDismiss = { naming = null },
        ) { name ->
            naming = null
            model.rename(p, name)
        }
    }
}

/** People list, or one person, per docs/design.html. Split from the load so previews can pass fake data. */
@Composable
fun PeopleContent(
    data: PeopleData?,
    openId: Long? = null,
    onBack: () -> Unit = {},
    onOpenPerson: (Long) -> Unit = {},
    onClosePerson: () -> Unit = {},
    onName: (Person) -> Unit = {},
    onOpen: (List<Tile>, Tile) -> Unit = { _, _ -> },
    onHelpRecognize: (Long?) -> Unit = {},
    hiddenOnly: Boolean = false,
    pick: Pick = Pick(null),
    onMerge: (Person) -> Unit = {},
    onCover: (Person) -> Unit = {},
    onHide: (Person) -> Unit = {},
    onReorder: (List<Long>) -> Unit = {}, // the named people's ids in their new order, after a drag
    selected: List<Long>? = null, // select mode: the picked ids in pick order (Merge keeps the first name), null = not selecting
    onSelect: (List<Long>?) -> Unit = {},
    onMergeAll: (List<Person>) -> Unit = {},
    onHideAll: (List<Person>) -> Unit = {},
    merges: List<MergeRow> = emptyList(), // a person with parts merged in gets Unmerge in More
    onUnmerge: (Person) -> Unit = {},
    photos: Map<Long, List<Tile>> = emptyMap(), // by person id
) {
    // hoisted: switching to a person and back must not lose the list scroll
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    // people a regroup adds fade in; the first load shows at once
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(data != null) { if (data != null) loaded = true }
    val fadeIn = if (loaded) MotionSpec.swap<Float>() else null
    // A person slides in from the right and Back slides them out, like a screen push in MainActivity.
    // Keyed by id, not the person, so a direct open waits for the data instead of showing the list first.
    AnimatedContent(openId, transitionSpec = {
        val dir = if (targetState != null) 1 else -1
        slideInHorizontally(MotionSpec.move()) { it * dir } togetherWith slideOutHorizontally(MotionSpec.move()) { -it * dir }
    }, label = "person") { id ->
        val open = data?.people?.firstOrNull { it.id == id }
        if (id != null) {
            // All until you leave the screen
            var filter by remember(id) { mutableStateOf(Filter.All) }
            // the person screen pads itself, so its More menu can cover the whole screen, like Album's
            if (open != null) PersonDetail(
                open, onBack = onClosePerson, onName = { onName(open) }, onOpen = onOpen, onReview = { onHelpRecognize(open.id) },
                onMerge = { onMerge(open) }, onCover = { onCover(open) }, onHide = { onHide(open) }, pick = pick,
                onUnmerge = if (mergedParts(open, merges).isEmpty()) null else { { onUnmerge(open) } },
                filter = filter, onFilter = { filter = it }, photos = photos[open.id],
            )
            // a zero size would clip the slide
            else Box(Modifier.fillMaxSize())
        }
        // People come in rows of 4, the mockup's grid: 16 dp sides like the parts above it, 6 dp gaps
        else Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            if (hiddenOnly) {
                val hidden = data?.people.orEmpty().filter { it.hidden }
                TopBar("Hidden people & pets", data?.let { if (hidden.isEmpty()) "None" else "${hidden.size} hidden" }, onBack = onBack)
                LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (hidden.isNotEmpty()) item {
                        Note(R.drawable.ic_info, "Tap one, then Show person or Show pet in More", Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp))
                    }
                    items(hidden.chunked(4), key = { it.first().id }) { row ->
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { PersonCard(it, Modifier.weight(1f)) { onOpenPerson(it.id) } }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    if (data != null && hidden.isEmpty()) item {
                        EmptyState(R.drawable.ic_eye, "Nothing hidden", "Hide a person or pet from their screen's More")
                    }
                }
            } else {
                val shown = data?.people.orEmpty().filter { !it.hidden }
                val sel = selected
                val picked = sel.orEmpty().mapNotNull { id -> shown.firstOrNull { it.id == id } }
                val toggle = { id: Long -> sel?.let { onSelect(if (id in it) it - id else it + id) } }
                // the bar fades in place at the same height, so the grid never moves
                Crossfade(sel != null, Modifier.fillMaxWidth(), animationSpec = MotionSpec.swap(), label = "topBar") { on ->
                    if (on) {
                        val pets = picked.count { it.pet }
                        val people = picked.size - pets
                        val kinds = listOfNotNull(
                            people.takeIf { it > 0 }?.let { "$it ${if (it == 1) "person" else "people"}" },
                            pets.takeIf { it > 0 }?.let { "$it pet${if (it == 1) "" else "s"}" },
                        ).joinToString(" · ")
                        TopBar("${picked.size} selected", kinds.ifEmpty { "0 people" }, onBack = { onSelect(null) }, backIcon = R.drawable.ic_close, backLabel = "Cancel")
                    } else TopBar("People & pets", data?.summary, onBack = onBack) {
                        IconButton({ onSelect(emptyList()) }) { Icon(painterResource(R.drawable.ic_select), "Select") }
                    }
                }
                // the mockup splits them: named 96 dp 3 a row (name and count), unnamed 56 dp 5 a row (faces only)
                val (named, unnamed) = shown.partition { !it.name.isNullOrBlank() }
                // the order while dragging; the next load starts it over from the saved one
                var order by remember(named) { mutableStateOf(named) }
                val haptic = LocalHapticFeedback.current
                // only the named cards are ReorderableItems, so a drag never lands among the unnamed or on a head
                val reorder = rememberReorderableLazyGridState(gridState) { from, to ->
                    order = order.toMutableList().apply { add(indexOfFirst { "n${it.id}" == to.key }, removeAt(indexOfFirst { "n${it.id}" == from.key })) }
                }
                // saved on drop, here and not in the handle's onDragStopped: the handle keeps its first lambda, which can hold an old [order]
                LaunchedEffect(reorder.isAnyItemDragging) { if (!reorder.isAnyItemDragging && order != named) onReorder(order.map { it.id }) }
                // one grid, not rows, so a card that leaves lets the next ones slide over. 15 columns: a named card takes 5, an unnamed one 3.
                LazyVerticalGrid(
                    GridCells.Fixed(15), Modifier.weight(1f), state = gridState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    data?.let { d ->
                        if (d.unsure.isNotEmpty()) item("review", { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.animateItem(fadeInSpec = fadeIn).overSides()) { ReviewCard(d.unsure, { onHelpRecognize(null) }) }
                        }
                        if (named.isNotEmpty()) {
                            item("namedHead", { GridItemSpan(maxLineSpan) }) {
                                Box(Modifier.animateItem(fadeInSpec = fadeIn).overSides()) { SectionHead("Named", hint = peopleAndPets(named)) }
                            }
                            items(order, key = { "n${it.id}" }, span = { GridItemSpan(5) }) {
                                ReorderableItem(reorder, "n${it.id}", animateItemModifier = Modifier.animateItem(fadeInSpec = fadeIn)) { lifted ->
                                    PersonCard(
                                        it,
                                        // fillMaxWidth: ReorderableItem's Box lets the card shrink to its face and sit left in the cell
                                        // no moving while selecting: a tap picks
                                        Modifier.longPressDraggableHandle(enabled = sel == null, onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) })
                                            .fillMaxWidth().padding(vertical = 8.dp).testTag("namedCard"),
                                        faceSize = 96.dp, picked = sel?.contains(it.id) == true, lifted = lifted,
                                    ) { if (sel != null) toggle(it.id) else if (!reorder.isAnyItemDragging) onOpenPerson(it.id) } // a lift dropped in place is not a tap
                                }
                            }
                        }
                        if (unnamed.isNotEmpty()) {
                            item("unnamedHead", { GridItemSpan(maxLineSpan) }) {
                                Box(Modifier.animateItem(fadeInSpec = fadeIn).overSides()) { SectionHead("No name yet", hint = "Name them to move them up") }
                            }
                            items(unnamed, key = { "u${it.id}" }, span = { GridItemSpan(3) }) {
                                // an unnamed card never moves, so its long press is free to start select mode
                                PersonCard(
                                    it, Modifier.animateItem(fadeInSpec = fadeIn).padding(vertical = 4.dp).testTag("unnamedCard"), faceSize = 56.dp,
                                    picked = sel?.contains(it.id) == true, showName = false, showCount = false,
                                    onLongClick = { if (sel == null) onSelect(listOf(it.id)) else toggle(it.id) },
                                ) { if (sel != null) toggle(it.id) else onOpenPerson(it.id) }
                            }
                        }
                        if (shown.isEmpty()) item("empty", { GridItemSpan(maxLineSpan) }) {
                            EmptyState(R.drawable.ic_person, "No people yet", "Index your photos in Library, then faces group into people here.", Modifier.overSides())
                        }
                    }
                }
                // under the grid, so nothing above it moves. A person and a pet never merge (canMerge).
                if (sel != null) ActionBar(
                    "Hide", R.drawable.ic_block, { onHideAll(picked) },
                    "Merge", R.drawable.ic_person_add, { onMergeAll(picked) },
                    danger = false, dangerEnabled = picked.isNotEmpty(),
                    primaryEnabled = picked.size > 1 && picked.all { p -> canMerge(p, picked[0]) },
                )
            }
        }
    }
}
