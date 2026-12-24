package app.memoria.ui.library

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import androidx.work.WorkManager
import app.memoria.AppLog
import app.memoria.R
import app.memoria.Shortcut
import app.memoria.data.Db
import app.memoria.data.FaceVec
import app.memoria.data.Person
import app.memoria.data.Thumb
import app.memoria.data.Tile
import app.memoria.data.byItemOrder
import app.memoria.data.peopleSaved
import app.memoria.data.personOf
import app.memoria.data.trash
import app.memoria.data.withCover
import app.memoria.ml.Models
import app.memoria.ui.albums.Album
import app.memoria.ui.albums.albumsInOrder
import app.memoria.ui.categories.Category
import app.memoria.ui.categories.CategoryRow
import app.memoria.ui.categories.loadCategories
import app.memoria.ui.categories.niceScores
import app.memoria.ui.categories.scoredTags
import app.memoria.ui.common.MotionSpec
import app.memoria.ui.common.pollWhile
import app.memoria.ui.common.sharedValue
import app.memoria.ui.common.updateShared
import app.memoria.ui.people.FaceImage
import app.memoria.ui.photos.viewerEdits
import app.memoria.ui.places.Place
import app.memoria.ui.places.PlaceRow
import app.memoria.ui.places.places
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** Everything the Library tab shows, loaded in one pass. */
data class LibraryData(
    val faces: List<Person>,        // one person per row entry (main face + name), same order as the People screen
    val unsure: List<FaceVec>,      // unsure faces for the "Help recognize" card
    val albums: List<Album>,        // device folders, in the user's order, then biggest first
    val favorites: Int,
    val videos: Int,
    val trash: Int,
    val places: List<Place> = emptyList(), // towns, in the user's order, then most photos first
    val categories: List<Category> = emptyList(), // tags, in the user's order, then most photos first
)

/** The tiles Library's rows and the Albums, Places and Categories lists draw as covers: the first ones the warm-up makes. */
fun LibraryData.covers(): List<Tile> =
    albums.mapNotNull { it.tiles.firstOrNull() } + places.mapNotNull { it.cover } + categories.map { it.cover }

/** The same data with one person's cover changed (see [LibraryStore.change]). */
fun LibraryData.withCover(personId: Long, faceId: Long?) =
    copy(faces = faces.map { if (it.id == personId) it.withCover(faceId) else it })

/** Everything Library shows, loaded in one pass. Each step's ms goes to the log, for `bench/perf.py`. */
suspend fun libraryData(context: Context): LibraryData = withContext(Dispatchers.IO) {
    val dao = Db.get(context).index()
    val start = System.nanoTime()
    val steps = mutableListOf<String>()
    suspend fun <T> timed(name: String, block: suspend () -> T): T {
        val t = System.nanoTime()
        return block().also { steps += "$name ${(System.nanoTime() - t) / 1_000_000}" }
    }
    // Faces without vectors: the row only shows covers. Merge with loads the vectors when it opens.
    val people = timed("people") {
        val faces = dao.taggedFaces()
        val byPerson = faces.groupBy { it.personId }
        dao.people().filter { !it.hidden }.mapNotNull { p -> personOf(p, byPerson[p.id].orEmpty().map { it.toVec() }) }
            .sortedWith(compareBy({ it.name.isNullOrBlank() }, { it.pos ?: Int.MAX_VALUE }, { -it.photos })) // named first, moved ones in their order, then by photo count
    }
    val albums = timed("albums") { albumsInOrder(context) }
    val all = albums.flatMap { it.tiles }
    // one tag pass for both rows below: each scored the same vectors again before
    val scored = timed("tags") { scoredTags(context) }
    val result = LibraryData(
        faces = people,
        unsure = people.flatMap { p -> p.shownFaces.filter { !it.sure } }.sortedBy { it.quality },
        albums = albums,
        favorites = all.count { it.favorite },
        videos = all.count { it.duration != null },
        trash = timed("trash") { runCatching { trash(context).size }.getOrDefault(0) },
        places = timed("places") { places(dao.placed(), all, niceScores(scored.second)).byItemOrder(dao.itemOrder("places")) { "${it.id}" } },
        categories = timed("categories") { loadCategories(context, all, scored).byItemOrder(dao.itemOrder("categories")) { it.id } },
    )
    AppLog.i("library load: ${steps.joinToString(", ")}, total ${(System.nanoTime() - start) / 1_000_000}")
    result
}

/**
 * The one owner of Library's data, for as long as the app process lives (a ViewModel dies with its activity, and Library
 * would open on grey placeholders again). [data] shows at once, [load] refreshes it, [change] takes what a screen just changed.
 */
object LibraryStore {
    val data = MutableStateFlow<LibraryData?>(null)
    @Volatile private var asked: List<Any?>? = null

    /**
     * [libraryData] for its keys, shared: Search, Places and Categories show the same snapshot instead of scanning MediaStore
     * and scoring tags again. [viewerEdits] too: Places opened again after a delete in a town must not show the old copy.
     */
    suspend fun load(context: Context, saved: Int, reload: Int): LibraryData =
        load(listOf(saved, reload, viewerEdits)) { libraryData(context) }

    internal suspend fun load(stamp: List<Any?>, read: suspend () -> LibraryData): LibraryData {
        asked = stamp
        // an older load that ends late must not replace a newer one; but a screen must not wait forever on an empty store
        return sharedValue("library", stamp) { read().also { if (asked == stamp) data.value = it } }.also { data.compareAndSet(null, it) }
    }

    /** Albums alone, scanned again: a folder list must not wait for the rest of the load. */
    suspend fun loadAlbums(context: Context): List<Album> = albumsInOrder(context).also { list -> data.update { it?.copy(albums = list) } }

    /** The next screen shows the change on its first frame, before any load. */
    fun change(transform: (LibraryData) -> LibraryData) {
        asked = null // a load still running read the data from before this change, so it must not write
        data.update { it?.let(transform) }
        updateShared("library", LibraryData::class.java, transform) // the copy the same keys get again
    }
}

/** The albums for Albums and Folders to skip: Library's copy, scanned again on each open. Null: still loading. */
@Composable
fun libraryAlbums(): List<Album>? {
    val context = LocalContext.current
    val data by LibraryStore.data.collectAsState()
    val scanned by produceState<List<Album>?>(null) { value = LibraryStore.loadAlbums(context) }
    return data?.albums ?: scanned // Library itself may not have loaded yet
}

/** Loads Library once at app start: its first open has no data, so it would show grey skeletons. */
suspend fun preloadLibrary(context: Context) {
    if (LibraryStore.data.value != null) return
    // a failed warm-up is dropped, not thrown: at app start a missing permission would crash the launch
    runCatching { LibraryStore.load(context, peopleSaved.value, 0) }
}

/** Shown at once when the tab opens again, then replaced by a fresh load. */
@Composable
fun LibraryScreen(
    onOpenSearch: () -> Unit,
    onOpenPeople: () -> Unit,
    onOpenPerson: (Long) -> Unit,
    onOpenAlbums: () -> Unit,
    onOpenAlbum: (Long) -> Unit,
    onOpenPlaces: () -> Unit,
    onOpenPlace: (Int) -> Unit,
    onOpenCategories: () -> Unit,
    onOpenCategory: (String) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenVideos: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenLocked: () -> Unit,
    onHelpRecognize: () -> Unit,
    onOpenSettings: () -> Unit,
    reload: Int = 0,
    scrollToTop: Int = 0, // bumped by a tab tap, like Photos'
) {
    val context = LocalContext.current
    val work by remember { WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow("index") }.collectAsState(emptyList())
    val running = work.any { it.state == WorkInfo.State.RUNNING }
    // cached, not null: an empty first frame is shorter and the tab's restored scroll clamps to it.
    // Keyed on [saved]: the run saves people every so often, so they show up while indexing. [reload]: back from a screen opened over it.
    val saved by peopleSaved.collectAsState()
    LaunchedEffect(saved, reload) { LibraryStore.load(context, saved, reload) }
    val data by LibraryStore.data.collectAsState()
    // the models card: read again on return from Settings and once a second while a download runs
    var models by remember { mutableStateOf(Models.status(context)) }
    val modelsChanged by Models.changed.collectAsState()
    LaunchedEffect(reload, modelsChanged) {
        pollWhile(
            watch = { it.first == Models.Status.Downloading },
            read = { withContext(Dispatchers.IO) { Models.status(context) } },
        ) { models = it }
    }
    LibraryContent(
        data = data,
        indexing = running,
        models = models.first,
        modelsDone = models.second,
        onOpenSearch = onOpenSearch,
        onOpenPeople = onOpenPeople,
        onOpenPerson = onOpenPerson,
        onOpenAlbums = onOpenAlbums,
        onOpenAlbum = onOpenAlbum,
        onOpenPlaces = onOpenPlaces,
        onOpenPlace = onOpenPlace,
        onOpenCategories = onOpenCategories,
        onOpenCategory = onOpenCategory,
        onOpenFavorites = onOpenFavorites,
        onOpenVideos = onOpenVideos,
        onOpenTrash = onOpenTrash,
        onOpenLocked = onOpenLocked,
        onHelpRecognize = onHelpRecognize,
        onOpenSettings = onOpenSettings,
        scrollToTop = scrollToTop,
    )
}

/** Library tab: people, review, albums, places, categories, shortcuts. Layout per docs/design.html; the index run shows in Settings. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryContent(
    data: LibraryData?,
    indexing: Boolean = false,
    onOpenSearch: () -> Unit = {},
    onOpenPeople: () -> Unit = {},
    onOpenPerson: (Long) -> Unit = {},
    onOpenAlbums: () -> Unit = {},
    onOpenAlbum: (Long) -> Unit = {},
    onOpenPlaces: () -> Unit = {},
    onOpenPlace: (Int) -> Unit = {},
    onOpenCategories: () -> Unit = {},
    onOpenCategory: (String) -> Unit = {},
    onOpenFavorites: () -> Unit = {},
    onOpenVideos: () -> Unit = {},
    onOpenTrash: () -> Unit = {},
    onOpenLocked: () -> Unit = {},
    onHelpRecognize: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    scrollToTop: Int = 0,
    models: Models.Status = Models.Status.Ready,
    modelsDone: Long = 0,
) {
    val scroll = rememberScrollState()
    // Tab tap to the top, like Photos. The value it had when the tab came back is an old tap: only a newer one scrolls.
    val seenScrollToTop = remember { scrollToTop }
    LaunchedEffect(scrollToTop) {
        if (scrollToTop == seenScrollToTop) return@LaunchedEffect
        scroll.animateScrollTo(0, MotionSpec.scroll())
    }
    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        // the list scrolls under the status bar, like Photos
        Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility))
        // top 8: the title sits 18 dp down, like the Photos tab's, so it doesn't jump on a tab swipe
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Library", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            IconButton(onOpenSettings) { Icon(painterResource(R.drawable.ic_settings), "Settings") }
        }
        SearchBar(onOpenSearch)
        SectionHead("People & pets", onAction = onOpenPeople)
        PeopleRow(data?.faces, onOpenPerson, onOpenPeople, finding = indexing)
        // the card keeps its last state while it fades out and collapses, so the rows below glide up instead of jumping
        val lastStatus = remember { arrayOf(Models.Status.Missing) }
        val lastDone = remember { longArrayOf(0L) }
        val cardShown = models != Models.Status.Ready
        if (cardShown) { lastStatus[0] = models; lastDone[0] = modelsDone }
        AnimatedVisibility(
            visible = cardShown,
            enter = fadeIn(MotionSpec.swap()) + expandVertically(MotionSpec.swap()),
            exit = fadeOut(MotionSpec.swap()) + shrinkVertically(MotionSpec.swap()),
        ) { ModelsCard(lastStatus[0], lastDone[0], onOpenSettings) }
        // still loading: an invisible card holds its space, so Albums does not jump down when it arrives
        if (data == null) Box(Modifier.alpha(0f)) { ReviewCard(emptyList(), {}) }
        else if (data.unsure.isNotEmpty()) ReviewCard(data.unsure, onHelpRecognize)

        SectionHead("Albums", onAction = onOpenAlbums)
        AlbumRow(data?.albums, onOpenAlbum, onOpenAlbums)
        SectionHead("Places", onAction = onOpenPlaces)
        PlaceRow(data?.places, onOpenPlace, onOpenPlaces)
        SectionHead("Categories", onAction = onOpenCategories)
        CategoryRow(data?.categories, onOpenCategory, onOpenCategories)

        Shortcuts(onOpenFavorites, onOpenVideos, onOpenTrash, onOpenLocked, data?.favorites ?: 0, data?.videos ?: 0, data?.trash ?: 0)
        // room for the floating tabs, so the last row can scroll above them
        Spacer(Modifier.windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility).height(72.dp))
    }
}

/** Rounded search field from the mockup: 48 dp tall, 24 dp corners, 16 dp from the edge. A tap opens Search. */
@Composable
fun SearchBar(onClick: () -> Unit) {
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 4.dp).fillMaxWidth()
            .height(48.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text("Search people, places, dates", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** "People" / "See all" header row. With [onAction] and no [action], the title (no ripple) and the arrow open the whole list (mockup Library's heads). */
@Composable
fun SectionHead(title: String, action: String? = null, onAction: (() -> Unit)? = null, hint: String? = null, chevron: Boolean = true) {
    val open = if (action == null) onAction else null
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (open != null) {
            Text(title, Modifier.clickable(interactionSource = null, indication = null, onClick = open), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
        } else Text(
            title, if (hint == null) Modifier.weight(1f) else Modifier, style = MaterialTheme.typography.titleMedium,
        )
        if (action != null) Row(
            Modifier.clip(RoundedCornerShape(18.dp)).clickable(enabled = onAction != null) { onAction?.invoke() }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(action, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
            if (chevron) Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        }
        // a 40 dp target that reaches past the end padding and keeps the head's height (mockup `.head a.go`)
        if (action == null && onAction != null) Box(Modifier.size(28.dp, 20.dp)) {
            Box(
                Modifier.testTag("seeAll").offset(x = 6.dp).requiredSize(40.dp).clip(CircleShape).clickable(onClick = onAction).semantics { contentDescription = "See all" },
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary) }
        }
        if (hint != null) Text(
            hint, Modifier.weight(1f).padding(start = 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Small accent pill button, like the mockup's Review / Pause. */
@Composable
fun PillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, sides: Dp = 16.dp) {
    Text(
        text,
        modifier.clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.primary)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = sides, vertical = 9.dp),
        // 18 sp line + 9 dp padding = the mockup's 36 dp
        color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.labelMedium,
        textAlign = TextAlign.Center, // for a fixed [modifier] width
    )
}

/** Takes what the row leaves over at its ends, so a drag on it never slides to the other tab (mockup "Tabs" swipe). */
internal val keepDrag = object : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = available.copy(y = 0f)
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available.copy(y = 0f)
}

/** Horizontal row of up to 12 people, 72 dp faces, then the round arrow. Tap opens the person; naming happens on the person screen. */
@Composable
fun PeopleRow(faces: List<Person>?, onOpen: (Long) -> Unit, onSeeAll: () -> Unit, finding: Boolean = false) {
    // people a regroup adds fade in; the first load shows at once
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(faces != null) { if (faces != null) loaded = true }
    // A row follows its first person when they move (a drag on People), so it scrolled to the end; at the start, stay there.
    // Read without observing, or every scroll would recompose the row.
    val state = rememberLazyListState()
    // remember, not LaunchedEffect: the reset must run before the row measures, or the row anchors to the moved person first
    val firstId = faces?.firstOrNull()?.id
    remember(firstId) {
        Snapshot.withoutReadObservation { if (state.firstVisibleItemIndex == 0 && state.firstVisibleItemScrollOffset == 0) state.requestScrollToItem(0) }
        firstId
    }
    LazyRow(
        Modifier.testTag("peopleRow").nestedScroll(keepDrag).fillMaxWidth().padding(bottom = 2.dp),
        state = state,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // null = still loading: same-size grey circles, so nothing below moves when the faces arrive
        if (faces == null) items(5) {
            Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
                Spacer(Modifier.height(8.dp))
                Text("", style = MaterialTheme.typography.labelMedium, minLines = 1)
            }
        }
        items(faces.orEmpty().take(12), key = { it.id }) { p ->
            Column(Modifier.animateItem(fadeInSpec = if (loaded) MotionSpec.swap() else null).width(72.dp).clickable { onOpen(p.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                FaceImage(p.cover, Modifier.size(72.dp).clip(CircleShape))
                Spacer(Modifier.height(8.dp))
                // empty line for unnamed people too: the row's height follows the visible items, so it jumped while scrolling
                Text(p.name.orEmpty(), style = MaterialTheme.typography.labelMedium, minLines = 1, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!faces.isNullOrEmpty()) item { RowEnd(onSeeAll, Modifier.padding(top = 12.dp)) } // on the faces
        if (faces?.isEmpty() == true) item {
            // same 72 dp item as a face: the row keeps its height, so Albums below does not move when people arrive.
            // Width is free to grow for the one-line label; only the height has to match.
            Column(Modifier.widthIn(min = 72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_person), null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(8.dp))
                Text(if (finding) "Finding faces…" else "No people yet", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 1, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** "Help recognize" card: the first 3 unsure faces as a stack and a Review button. [note] defaults to the face count. */
@Composable
fun ReviewCard(unsure: List<FaceVec>, onReview: () -> Unit, title: String = "Help recognize", note: String? = null, plain: Boolean = false) {
    // plain: Person's Review row (mockup `.facebar`), no card, the rings in the page color
    val ring = if (plain) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.primaryContainer
    Row(
        if (plain) Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        else Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)).background(ring).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 36 dp faces, each 12 dp over the last; the ring sits outside the photo, so no photo edge shows around it.
        // Always 3 faces wide and one face high, so the text does not shift left when fewer are left,
        // and the empty loading card is as tall as a full one.
        Row(Modifier.size(96.dp, 40.dp), horizontalArrangement = Arrangement.spacedBy((-12).dp, Alignment.CenterHorizontally)) {
            unsure.take(3).forEach { f ->
                FaceImage(f, Modifier.size(40.dp).background(ring, CircleShape).padding(2.dp).clip(CircleShape))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Text(note ?: "${unsure.size} face${if (unsure.size == 1) "" else "s"} to check", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        PillButton("Review", onReview)
    }
}

/** Library models card (mockup Library): says what is missing, downloading or stopped and opens Settings. Every state keeps the same height, so Albums below stays put. */
@Composable
fun ModelsCard(status: Models.Status, done: Long, onSettings: () -> Unit) {
    if (status == Models.Status.Ready) return
    val total = Models.mb(Models.TOTAL)
    val title: String
    val lines: List<Pair<String, Boolean>>
    when (status) {
        Models.Status.Missing -> { title = "Models not downloaded"; lines = listOf("Download in Settings" to false, "$total MB" to true) }
        Models.Status.Downloading -> { title = "Downloading models"; lines = listOf("${Models.mb(done)} of $total MB" to true, "\u00A0" to true) }
        else -> { title = "Download stopped"; lines = listOf("Retry in Settings" to false, "${Models.mb(done)} of $total MB" to true) }
    }
    Row(
        Modifier.testTag("modelsCard").padding(start = 16.dp, end = 16.dp, top = 16.dp).fillMaxWidth()
            .clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_download), null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            lines.forEach { (text, tn) ->
                Text(
                    text, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = if (tn) "tnum" else null),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 1, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                { if (status == Models.Status.Missing) 0f else (done.toFloat() / Models.TOTAL).coerceIn(0f, 1f) },
                Modifier.testTag("modelsCardBar").fillMaxWidth().height(4.dp),
                color = MaterialTheme.colorScheme.primary, trackColor = MaterialTheme.colorScheme.outlineVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        PillButton("Settings", onSettings, modifier = Modifier.testTag("modelsCardAction"))
    }
}

/** A Library row's end (mockup `.row-end`): a round 48 dp arrow, no words, that opens the whole list. */
@Composable
fun RowEnd(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.testTag("rowEnd").size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick).semantics { contentDescription = "See all" },
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary) }
}

/** Library's Albums row (mockup `.albums-big`): up to 12 square 112 dp covers, name and count under them, then the round arrow. null or none: grey covers hold the space. */
@Composable
fun AlbumRow(albums: List<Album>?, onOpen: (Long) -> Unit, onSeeAll: () -> Unit) {
    val shown: List<Album?> = albums?.take(12)?.takeIf { it.isNotEmpty() } ?: List(3) { null }
    LazyRow(
        Modifier.testTag("albumRow").nestedScroll(keepDrag).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(shown) { a ->
            Column(Modifier.width(112.dp).then(if (a == null) Modifier else Modifier.clickable { onOpen(a.id) }), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(112.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    if (a != null) Thumb(a.tiles.first().copy(duration = null, motion = false), Modifier.fillMaxSize()) // no badge on a cover
                }
                // 4 dp in: flush, the names looked off next to the cover's round corner
                Column(Modifier.padding(horizontal = 4.dp)) {
                    Text(a?.name.orEmpty(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, minLines = 1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(a?.let { "${it.tiles.size}" }.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 1, maxLines = 1)
                }
            }
        }
        if (albums.orEmpty().isNotEmpty()) item { RowEnd(onSeeAll, Modifier.padding(top = 32.dp)) } // mid-cover, not mid-names
    }
}

/**
 * Album and place cover (mockup `.place`): the photo, square, name and count on it over a dark fade with a text shadow, so white
 * covers stay readable. One line each, a long name ends with …. Grey when [cover] is null.
 */
@Composable
fun CoverTile(cover: Tile?, label: String, note: String, modifier: Modifier = Modifier, ratio: Float = 1f) {
    Box(modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (cover == null) return@Box
        Thumb(cover.copy(duration = null, motion = false), Modifier.fillMaxSize()) // no badge on a cover
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
        val shadow = with(LocalDensity.current) { TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.5f), Offset(0f, 1.dp.toPx()), 2.dp.toPx())) }
        Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
            Text(label, color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium.merge(shadow))
            Text(note, color = Color.White.copy(alpha = 0.9f), maxLines = 1, style = MaterialTheme.typography.bodySmall.merge(shadow))
        }
    }
}

/** Favorites, Videos, Locked folder, Trash. */
@Composable
fun Shortcuts(onOpenFavorites: () -> Unit, onOpenVideos: () -> Unit, onOpenTrash: () -> Unit, onOpenLocked: () -> Unit, favorites: Int, videos: Int, trash: Int) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Shortcut(R.drawable.ic_favorite, "Favorites", favorites.toString(), Modifier.weight(1f), onOpenFavorites)
            Shortcut(R.drawable.ic_video, "Videos", videos.toString(), Modifier.weight(1f), onOpenVideos)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Shortcut(R.drawable.ic_lock, "Locked folder", "Private", Modifier.weight(1f), onOpenLocked)
            Shortcut(R.drawable.ic_trash, "Trash", if (trash == 0) "Empty" else trash.toString(), Modifier.weight(1f), onOpenTrash)
        }
    }
}
