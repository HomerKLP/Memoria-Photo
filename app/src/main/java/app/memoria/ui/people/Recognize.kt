package app.memoria.ui.people

import android.content.ContentUris
import android.graphics.ImageDecoder
import android.provider.MediaStore
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import app.memoria.AppLog
import app.memoria.R
import app.memoria.data.AnswerRow
import app.memoria.data.Db
import app.memoria.data.FaceVec
import app.memoria.data.IndexDao
import app.memoria.data.PeopleRepository
import app.memoria.data.Person
import app.memoria.data.PersonRow
import app.memoria.data.answered
import app.memoria.data.personOf
import app.memoria.ml.plainSource
import app.memoria.ml.turnedBy
import app.memoria.ui.common.ActionBar
import app.memoria.ui.common.EmptyState
import app.memoria.ui.common.TopBar
import app.memoria.ui.library.LibraryStore
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Help recognize, per docs/design.html: one unsure face at a time, "Is this X?". Yes keeps it with X, No rules X out
 * (the next index run may put it with someone else), Someone else moves it, Not a face hides it, Skip asks again next time.
 * [personId]: only that person's faces (the Person screen's "Unsure faces" card).
 */
@Composable
fun HelpRecognizeScreen(personId: Long?, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = remember { Db.get(context) }
    val dao = remember { db.index() }
    // loaded once: answers do not reload it, pos just moves on
    val people by produceState<List<Person>?>(null) {
        value = withContext(Dispatchers.IO) {
            val byPerson = dao.personFaceVecs().groupBy { it.personId!! }
            // pets stay in: they have no unsure faces, but a New person's name must not be a pet's (Who is this? lists only the face's kind)
            dao.people().mapNotNull { p -> personOf(p, byPerson[p.id].orEmpty()) }
                .sortedWith(compareBy({ it.name.isNullOrBlank() }, { it.pos ?: Int.MAX_VALUE }, { -it.photos })) // People screen order
        }
    }
    val queue = remember(people) {
        people?.filter { if (personId == null) !it.hidden else it.id == personId }
            // one person at a time, so the faces to compare stay put; clearest faces first
            ?.flatMap { p -> p.shownFaces.filter { !it.sure }.sortedByDescending { it.quality }.map { it to p } }
    }
    var pos by remember { mutableIntStateOf(0) }
    var skipped by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(emptySet<Long>()) } // look-alikes of a face answered Yes: settled with it, not asked
    var picking by remember { mutableStateOf(false) }
    var added by remember { mutableStateOf(emptyList<Person>()) } // made here by New person, so the next face can pick them
    val q = queue
    val at = q?.let { l -> (pos until l.size).firstOrNull { l[it].first.id !in done } ?: l.size } ?: 0 // a fast double tap must not jump over the next face
    val current = q?.getOrNull(at)
    // People and Library take each answer at once, so a Review row or card that is now empty is gone before they show again
    val settle = { changed: Map<Long, FaceVec?> ->
        PeopleRepository.change { it.answered(changed) }
        LibraryStore.change { it.copy(unsure = it.unsure.answered(changed).filter { f -> !f.sure }) }
    }
    // NonCancellable: Back right after an answer closes this scope, and the answer must still land
    val answer: (Map<Long, FaceVec?>, suspend () -> Unit) -> Unit = { changed, write ->
        scope.launch { withContext(Dispatchers.IO + NonCancellable) { write() } }; settle(changed); pos = at + 1
    }
    HelpRecognizeContent(
        current, at, q?.size, skipped, onBack,
        onSkip = { skipped++; pos = at + 1 },
        onNo = { face, person -> answer(mapOf(face.id to null)) { removeTag(db, face, person); AppLog.i("recognize: no, face ${face.id} is not ${person.id}") } },
        onYes = { face, person ->
            val twinFaces = person.twinsOf(face)
            val twins = twinFaces.map { it.id }
            done += twins
            answer(twinFaces.associate { it.id to it.withNearSure(true) } + (face.id to face.withYes())) {
                dao.answer(AnswerRow(face.id, person.main.id, true)); if (twins.isNotEmpty()) dao.setNearSure(twins)
                AppLog.i("recognize: yes, face ${face.id} is ${person.id}, ${twins.size} look-alikes settled")
            }
        },
        onSomeoneElse = { picking = true },
        onNotFace = { face -> answer(mapOf(face.id to null)) { dao.notFace(face.id); AppLog.i("recognize: face ${face.id} is not a face") } },
    )
    if (picking && current != null) {
        val (face, person) = current
        WhoIsThisSheet(
            face, person, people.orEmpty() + added,
            onDismiss = { picking = false },
            onPick = { to -> picking = false; answer(mapOf(face.id to null)) { moveFace(db, face, person, to); AppLog.i("recognize: face ${face.id} moved from ${person.id} to ${to.id}") } },
        ) { name ->
            picking = false
            settle(mapOf(face.id to null))
            pos = at + 1
            scope.launch {
                val id = withContext(Dispatchers.IO + NonCancellable) { newPerson(db, face, person, name) }
                AppLog.i("recognize: face ${face.id} became new person $id")
                added = added + Person(listOf(face), face, id, name)
            }
        }
    }
}

/** Help recognize without the DB: [current] is the face asked about and its person (null: all done), [total] is null while loading. */
@Composable
fun HelpRecognizeContent(
    current: Pair<FaceVec, Person>?,
    at: Int,
    total: Int?,
    skipped: Int,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onNo: (FaceVec, Person) -> Unit,
    onYes: (FaceVec, Person) -> Unit,
    onSomeoneElse: () -> Unit,
    onNotFace: (FaceVec) -> Unit,
) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        TopBar("Help recognize", total?.let { "${min(at + 1, it)} of $it" }, onBack = onBack, tabularSubtitle = true) {
            if (current != null) TextButton(onSkip, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) { Text("Skip") }
        }
        if (total != null && current == null) EmptyState(
            R.drawable.ic_check, "All done",
            if (skipped > 0) "$skipped skipped faces come back next time" else "New unsure faces show up after the next index run",
        )
        if (current != null) {
            val (face, person) = current
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                FacePhoto(face)
                Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    FaceImage(face, Modifier.size(88.dp).clip(CircleShape))
                    Text(
                        if (person.name.isNullOrBlank()) "Is this the same person?" else "Is this ${person.name}?",
                        Modifier.padding(start = 16.dp),
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 2, // two lines fit next to the 88 dp face
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    "Known faces",
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    person.shownFaces.filter { it.sure }.sortedByDescending { it.quality }.take(5).forEach { FaceImage(it, Modifier.size(40.dp).clip(CircleShape)) }
                }
            }
            // the answers stay at the bottom, in thumb reach; only Yes takes the accent (mockup "Help recognize")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            val plain = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                TextButton(onSomeoneElse, colors = plain) {
                    Icon(painterResource(R.drawable.ic_person), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text("Someone else")
                }
                TextButton({ onNotFace(face) }, colors = plain) {
                    Icon(painterResource(R.drawable.ic_block), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(6.dp))
                    Text("Not a face")
                }
            }
            ActionBar(
                "No", R.drawable.ic_close, { onNo(face, person) },
                "Yes", R.drawable.ic_check, { onYes(face, person) },
                danger = false,
            )
        }
    }
}

/** "Who is this?" > a person: [face] is not [from] (if it had one) but [to]. */
suspend fun moveFace(db: Db, face: FaceVec, from: Person?, to: Person) = db.withTransaction { retag(db.index(), face, from, to.main.id, to.id) }

/** "Who is this?" > New person: a person that starts from [face], its main face. Returns the new person's id. */
suspend fun newPerson(db: Db, face: FaceVec, from: Person?, name: String): Long = db.withTransaction {
    val dao = db.index()
    val id = dao.nextPersonId()
    dao.insertPerson(PersonRow(id, face.id, name))
    retag(dao, face, from, face.id, id)
    id
}

/** "Who is this?" > Remove tag: like No, the next index run may put the face with someone else. */
suspend fun removeTag(db: Db, face: FaceVec, from: Person) = db.withTransaction {
    val dao = db.index()
    dao.dropYes(face.id)
    dao.answer(AnswerRow(face.id, from.main.id, false))
    dao.leavePerson(face.id)
}

/** [face] is not [from] but the person whose main face is [toFace]. One yes per face, so an older yes goes. */
private suspend fun retag(dao: IndexDao, face: FaceVec, from: Person?, toFace: Long, to: Long) {
    dao.dropYes(face.id)
    if (from != null) dao.answer(AnswerRow(face.id, from.main.id, false))
    dao.answer(AnswerRow(face.id, toFace, true))
    dao.setPerson(listOf(face.id), to)
}

/**
 * "Who is this?" sheet from the mockup: pick a named person, or type a name for a new one.
 * [now] is the face's person (null: none), left out of the list. A new name must not be taken.
 * A pet picture lists pets only and makes a New pet (docs/design.html, Who is this? for a pet).
 * [onRemove] adds Remove tag (the viewer, not Help recognize).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhoIsThisSheet(
    face: FaceVec,
    now: Person?,
    people: List<Person>,
    onDismiss: () -> Unit,
    onPick: (Person) -> Unit,
    onRemove: (() -> Unit)? = null,
    onNew: (String) -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var text by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = MaterialTheme.colorScheme.background) {
        // body split out: a ModalBottomSheet renders blank in the screenshot tests (see NamePersonContent)
        WhoIsThisContent(face, now, people, text, { text = it }, onPick, onRemove, onNew)
    }
}

/** The sheet's body without the bottom-sheet chrome, so tests can render it directly. */
@Composable
fun WhoIsThisContent(
    face: FaceVec,
    now: Person?,
    people: List<Person>,
    text: String,
    onText: (String) -> Unit,
    onPick: (Person) -> Unit,
    onRemove: (() -> Unit)?,
    onNew: (String) -> Unit,
) {
    val typed = text.trim()
    val named = people.filter { it.id != now?.id && !it.name.isNullOrBlank() && !it.hidden && it.pet == face.pet }
    val shown = named.filter { it.name.orEmpty().contains(typed, ignoreCase = true) }
    val canAdd = typed.isNotEmpty() && people.none { it.name.equals(typed, ignoreCase = true) }
    Column(Modifier.padding(bottom = 28.dp).verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            FaceImage(face, Modifier.size(48.dp).clip(CircleShape))
            Column(Modifier.padding(start = 16.dp)) {
                Text("Who is this?", style = MaterialTheme.typography.titleLarge)
                Text(
                    when {
                        now == null -> "Not tagged yet"
                        now.name.isNullOrBlank() -> if (face.pet) "Now with an unnamed pet" else "Now with an unnamed person"
                        else -> "Now tagged as ${now.name}"
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(48.dp)
                .clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_search), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.padding(start = 12.dp).weight(1f)) {
                if (text.isEmpty()) Text("Search or type a new name", color = MaterialTheme.colorScheme.onSurfaceVariant)
                BasicTextField(
                    text, { if (it.length <= 40) onText(it) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        shown.forEach { p ->
            Row(
                Modifier.fillMaxWidth().height(52.dp).clickable { onPick(p) }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FaceImage(p.cover, Modifier.size(40.dp).clip(CircleShape))
                Text(p.name.orEmpty(), Modifier.padding(start = 16.dp).weight(1f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${p.photos} photo${if (p.photos == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // rows hidden by the search keep their space here, where they were: a shorter list would
        // slide the New person row and Remove tag up under the field you are typing in
        Box(Modifier.fillMaxWidth().height(52.dp * (named.size - shown.size)).padding(horizontal = 16.dp)) {
            if (shown.isEmpty() && named.isNotEmpty()) Text(
                "Nothing for \"$typed\"", Modifier.height(52.dp).wrapContentHeight(),
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            Modifier.fillMaxWidth().height(52.dp).alpha(if (canAdd) 1f else 0.4f).clickable(enabled = canAdd) { onNew(typed) }.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                Icon(painterResource(if (face.pet) R.drawable.ic_paw else R.drawable.ic_person_add), null, tint = MaterialTheme.colorScheme.primary)
            }
            Text(if (face.pet) "New pet" else "New person", Modifier.padding(start = 16.dp).weight(1f), fontWeight = FontWeight.Medium)
            Text(typed, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onRemove != null) {
            HorizontalDivider(Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().height(52.dp).clickable(onClick = onRemove).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_close), null, tint = MaterialTheme.colorScheme.primary)
                }
                Text("Remove tag", Modifier.padding(start = 16.dp), fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** The whole photo fitted into a 4:3 frame, with a box on [face]. Grey while it loads; the frame keeps its size. */
@Composable
private fun FacePhoto(face: FaceVec) {
    val context = LocalContext.current
    val photo by produceState<Pair<ImageBitmap, Float>?>(null, face.id) {
        value = null // produceState keeps the old value on a new face: never draw this box on the last photo
        value = withContext(Dispatchers.IO) {
            runCatching {
                var side = 0
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, face.photoId)
                val (source, turn) = plainSource(context.contentResolver, uri)
                val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    side = max(info.size.width, info.size.height)
                    val s = 1440f / side
                    if (s < 1) decoder.setTargetSize((info.size.width * s).toInt(), (info.size.height * s).toInt())
                }.turnedBy(turn)
                // boxes are in index pixels: the photo with its longest side capped at 4096 (loadPhoto)
                bitmap.asImageBitmap() to max(bitmap.width, bitmap.height).toFloat() / min(side, 4096)
            }.onFailure { AppLog.w("recognize: photo ${face.photoId} failed", it) }.getOrNull()
        }
    }
    Canvas(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp).fillMaxWidth().aspectRatio(4f / 3)
            .clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        val (image, k) = photo ?: return@Canvas
        val s = min(size.width / image.width, size.height / image.height)
        val left = (size.width - image.width * s) / 2
        val top = (size.height - image.height * s) / 2
        drawImage(
            image,
            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
            dstSize = IntSize((image.width * s).roundToInt(), (image.height * s).roundToInt()),
            filterQuality = FilterQuality.Medium,
        )
        val b = face.box
        val f = k * s
        val corner = Offset(left + b[0] * f, top + b[1] * f)
        val boxSize = Size((b[2] - b[0]) * f, (b[3] - b[1]) * f)
        val round = CornerRadius(8.dp.toPx())
        // dark edge under the white line, so the box shows on light photos too
        drawRoundRect(Color.Black.copy(alpha = 0.35f), corner, boxSize, round, style = Stroke(4.dp.toPx()))
        drawRoundRect(Color.White, corner, boxSize, round, style = Stroke(2.dp.toPx()))
    }
}
