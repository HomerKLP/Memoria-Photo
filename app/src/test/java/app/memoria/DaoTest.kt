package app.memoria

import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.platform.app.InstrumentationRegistry
import app.memoria.data.AnswerRow
import app.memoria.data.Db
import app.memoria.data.FaceRow
import app.memoria.data.IndexDao
import app.memoria.data.ItemOrderRow
import app.memoria.data.MergeRow
import app.memoria.data.ObjectBoxRow
import app.memoria.data.PersonRow
import app.memoria.data.PhotoClusterRow
import app.memoria.data.PhotoKind
import app.memoria.data.PhotoRow
import app.memoria.data.PhotoTagRow
import app.memoria.data.PhotoVectorRow
import app.memoria.data.Towns
import app.memoria.data.peopleStamp
import app.memoria.data.retown
import app.memoria.ml.CAT
import app.memoria.ml.DOG
import app.memoria.ml.PERSON
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

/** The join, group and EXISTS queries of [IndexDao] on an in-memory DB. */
@RunWith(AndroidJUnit4::class)
class DaoTest {
    private lateinit var db: Db
    private lateinit var dao: IndexDao

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, Db::class.java).build()
        dao = db.index()
    }

    @After fun close() = db.close()

    @Test fun faceVecs_skipsNotFace_andFlagsAnswers() = runBlocking {
        dao.insert(
            PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera),
            listOf(
                FaceRow(id = 1, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0)),
                FaceRow(id = 2, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0), notFace = true),
                FaceRow(id = 3, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0)),
                FaceRow(id = 4, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0)),
            ),
        )
        dao.answer(AnswerRow(faceId = 3, personFace = 1, yes = true))
        dao.answer(AnswerRow(faceId = 4, personFace = 1, yes = false))
        val faces = dao.faceVecs().sortedBy { it.id }
        assertEquals(listOf(1L, 3L, 4L), faces.map { it.id })
        assertEquals(listOf(PhotoKind.camera, PhotoKind.camera, PhotoKind.camera), faces.map { it.kind })
        assertEquals(listOf(false, true, false), faces.map { it.yes })
        assertEquals(listOf(false, false, true), faces.map { it.rejected })
    }

    @Test fun photoFaces_onlyThatPhoto_noNotFace() = runBlocking {
        dao.insert(
            PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera),
            listOf(
                FaceRow(id = 1, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0)),
                FaceRow(id = 2, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0), notFace = true),
            ),
        )
        dao.insert(
            PhotoRow(2, "Download/b.jpg", PhotoKind.other),
            listOf(FaceRow(id = 3, photoId = 2, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0))),
        )
        assertEquals(listOf(1L), dao.photoFaces(1).map { it.id })
        assertEquals(listOf(PhotoKind.other), dao.photoFaces(2).map { it.kind })
    }

    @Test fun taggedFaces_onlyPeopleFaces_noNotFace() = runBlocking {
        dao.insert(
            PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera),
            listOf(
                FaceRow(id = 1, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0), personId = 7),
                FaceRow(id = 2, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0)),
                FaceRow(id = 3, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0), personId = 7, notFace = true),
            ),
        )
        assertEquals(listOf(1L), dao.taggedFaces().map { it.id })
    }

    @Test fun personFaceVecs_onlyPeopleFaces_noNotFace_andFlagsAnswers() = runBlocking {
        dao.insert(
            PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera),
            listOf(
                FaceRow(id = 1, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0), personId = 7),
                FaceRow(id = 2, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0)),
                FaceRow(id = 3, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0), personId = 7, notFace = true),
                FaceRow(id = 4, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0), personId = 7),
                FaceRow(id = 5, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0), personId = 8),
            ),
        )
        dao.answer(AnswerRow(faceId = 4, personFace = 1, yes = true))
        val faces = dao.personFaceVecs().sortedBy { it.id }
        assertEquals(listOf(1L, 4L, 5L), faces.map { it.id })
        assertEquals(listOf(false, true, false), faces.map { it.yes })
        assertEquals(listOf(1L, 4L), dao.personFaceVecs(7).map { it.id })
        assertEquals(listOf(5L), dao.personFaceVecs(8).map { it.id })
    }

    @Test fun taggedIds_onlyThatModel_newVectorReplacesOld() = runBlocking {
        dao.insertVector(PhotoVectorRow(1, 1, FloatArray(768)))
        dao.insertVector(PhotoVectorRow(2, 0, FloatArray(768)))
        dao.insertVector(PhotoVectorRow(2, 1, FloatArray(0)))
        dao.insertVector(PhotoVectorRow(3, 0, FloatArray(768)))
        assertEquals(listOf(1L, 2L), dao.taggedIds(1).sorted())
        dao.deleteVectors(listOf(1))
        assertEquals(listOf(2L), dao.taggedIds(1))
    }

    @Test fun doneCount_needsThisModelsVector_onlyWhileTaggerIsOn() = runBlocking {
        dao.insert(PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera), emptyList())
        dao.insert(PhotoRow(2, "DCIM/Camera/b.jpg", PhotoKind.camera), emptyList())
        dao.insert(PhotoRow(3, "Download/c.jpg", PhotoKind.other), emptyList())
        dao.insertVector(PhotoVectorRow(1, 1, FloatArray(768)))
        dao.insertVector(PhotoVectorRow(2, 0, FloatArray(768)))
        assertEquals(1, dao.doneCount(tagger = true, model = 1, objects = false, objectsModel = 1).first())
        assertEquals(3, dao.doneCount(tagger = false, model = 1, objects = false, objectsModel = 1).first())
    }

    @Test fun kinds_countsPhotosPerKind() = runBlocking {
        dao.insert(PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera), emptyList())
        dao.insert(PhotoRow(2, "DCIM/Camera/b.jpg", PhotoKind.camera), emptyList())
        dao.insert(PhotoRow(3, "Download/c.jpg", PhotoKind.other), emptyList())
        assertEquals(mapOf(PhotoKind.camera to 2, PhotoKind.other to 1), dao.kinds().first())
    }

    @Test fun notFace_dropsThePerson() = runBlocking {
        dao.insert(
            PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera),
            listOf(
                FaceRow(id = 1, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0), personId = 7),
                FaceRow(id = 2, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0), personId = 7),
            ),
        )
        dao.notFace(1)
        assertEquals(listOf(2L), dao.faceVecs().map { it.id })
        assertEquals(listOf(2L), dao.taggedFaces().map { it.id })
    }

    @Test fun movePerson_movesEveryFace_andOnlyThatPersons() = runBlocking {
        dao.insert(
            PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera),
            listOf(
                FaceRow(id = 1, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0), personId = 1),
                FaceRow(id = 2, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0), personId = 1),
                FaceRow(id = 3, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0), personId = 2),
                FaceRow(id = 4, photoId = 1, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0)),
            ),
        )
        dao.movePerson(from = 1, to = 2)
        assertEquals(mapOf(1L to 2L, 2L to 2L, 3L to 2L, 4L to null), dao.faceVecs().associate { it.id to it.personId })
    }

    @Test fun places_nullIsUnplaced_zeroIsNoGps_positiveIsPlaced() = runBlocking {
        dao.insert(PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera), emptyList())
        dao.insert(PhotoRow(2, "DCIM/Camera/b.jpg", PhotoKind.camera, townId = 0), emptyList())
        dao.insert(PhotoRow(3, "DCIM/Camera/c.jpg", PhotoKind.camera, lat = 1.0, lon = 2.0, townId = 5, town = "Town"), emptyList())
        assertEquals(listOf(1L), dao.unplaced())
        assertEquals(listOf(3L), dao.placed().map { it.id })
        dao.setPlace(1, 3.0, 4.0, 6, "Other")
        assertTrue(dao.unplaced().isEmpty())
        assertEquals(setOf(1L, 3L), dao.placed().map { it.id }.toSet())
    }

    @Test fun retown_movesPlacedPhotosToTheNewTown_fromSavedGps() = runBlocking {
        dao.insert(PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera, lat = 40.65, lon = -73.95, townId = 5, town = "Brooklyn"), emptyList())
        dao.insert(PhotoRow(2, "DCIM/Camera/b.mp4", PhotoKind.video, lat = 40.65, lon = -73.95, townId = 5, town = "Brooklyn"), emptyList())
        dao.insert(PhotoRow(3, "DCIM/Camera/c.jpg", PhotoKind.camera, lat = 60.0, lon = 10.0, townId = 7, town = "North"), emptyList())
        dao.insert(PhotoRow(4, "DCIM/Camera/d.jpg", PhotoKind.camera, townId = 0), emptyList()) // no GPS
        dao.insert(PhotoRow(5, "DCIM/Camera/e.jpg", PhotoKind.camera), emptyList()) // GPS not read yet
        assertEquals(2, retown(db, Towns.parse(listOf("6\tNew York City\t40.65\t-73.95", "7\tNorth\t60.0\t10.0"))))
        assertEquals(listOf(6, 6, 7, 0, null), (1L..5L).map { dao.photoRow(it)!!.townId })
        assertEquals("New York City", dao.photoRow(1)!!.town)
    }

    @Test fun tagsInTown_onlyThatTown_thisStamp() = runBlocking {
        dao.insert(PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera, townId = 5, town = "Town"), emptyList())
        dao.insert(PhotoRow(2, "DCIM/Camera/b.jpg", PhotoKind.camera, townId = 6, town = "Other"), emptyList())
        dao.insert(PhotoRow(3, "DCIM/Camera/c.jpg", PhotoKind.camera, townId = 5, town = "Town"), emptyList())
        dao.insertTags(listOf(PhotoTagRow(1, 7, "a 0.9"), PhotoTagRow(2, 7, "a 0.8"), PhotoTagRow(3, 6, "a 0.7"))) // 3: an older tags file
        assertEquals(listOf(1L), dao.tagsInTown(5, 7).map { it.photoId })
    }

    @Test fun places_videosWaitInTheirOwnUnplacedList() = runBlocking {
        dao.insert(PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera), emptyList())
        dao.insert(PhotoRow(2, "DCIM/Camera/b.mp4", PhotoKind.video), emptyList())
        // a photo's GPS is EXIF, a video's is a location string in the file: [placePhotos] reads them apart
        assertEquals(listOf(1L), dao.unplaced())
        assertEquals(listOf(2L), dao.unplacedVideos())
        dao.setPlace(2, 1.0, 2.0, 5, "Town")
        assertTrue(dao.unplacedVideos().isEmpty())
        assertEquals(listOf(2L), dao.placed().map { it.id })
    }

    @Test fun untaggedIds_thisModel_noEmpty_noTagsFromThisStamp() = runBlocking {
        dao.insertVector(PhotoVectorRow(1, 1, floatArrayOf(0.6f, 0.8f)))
        dao.insertVector(PhotoVectorRow(2, 1, FloatArray(0))) // couldn't be read
        dao.insertVector(PhotoVectorRow(3, 2, floatArrayOf(1f, 0f))) // another model
        dao.insertVector(PhotoVectorRow(4, 1, floatArrayOf(1f, 0f)))
        dao.insertTags(listOf(PhotoTagRow(4, 7, "a 0.9"), PhotoTagRow(1, 6, ""))) // 1: tagged from an older tags file
        assertEquals(listOf(1L), dao.untaggedIds(1, 7))
        assertEquals(listOf(0.6f, 0.8f), dao.vectorsOf(1, listOf(1L, 2L, 3L)).single().vector.toList())
        assertEquals(listOf(4L), dao.photoTags(7).map { it.photoId })
    }

    @Test fun debugReads_onlyThatPhoto_nullWhenMissing() = runBlocking {
        dao.insert(PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera, objects = 3), emptyList())
        dao.insertVector(PhotoVectorRow(1, 1, floatArrayOf(0.6f, 0.8f)))
        dao.insertVector(PhotoVectorRow(2, 1, FloatArray(0)))
        dao.insertTags(listOf(PhotoTagRow(1, 7, "a 0.9"), PhotoTagRow(2, 7, "b 0.5")))
        dao.insertBoxes(listOf(ObjectBoxRow(photoId = 1, cls = CAT, score = 0.7f, box = FloatArray(4)), ObjectBoxRow(photoId = 2, cls = DOG, score = 0.6f, box = FloatArray(4))))
        assertEquals(PhotoKind.camera, dao.photoRow(1)?.kind)
        assertEquals(null, dao.photoRow(9))
        assertEquals(8, dao.vectorBytes(1))
        assertEquals(0, dao.vectorBytes(2))
        assertEquals(null, dao.vectorBytes(9))
        assertEquals("a 0.9", dao.tagsOf(1, 7))
        assertEquals(null, dao.tagsOf(1, 6)) // an older tags file
        assertEquals(listOf(CAT), dao.boxesOf(1).map { it.cls })
    }

    @Test fun answer_sameFaceAndPersonReplaced_dropYesKeepsNo() = runBlocking {
        dao.answer(AnswerRow(faceId = 5, personFace = 1, yes = false))
        dao.answer(AnswerRow(faceId = 5, personFace = 1, yes = true))
        assertTrue(dao.answers().single().yes)
        dao.answer(AnswerRow(faceId = 6, personFace = 1, yes = false))
        dao.dropYes(5)
        dao.dropYes(6)
        val left = dao.answers().single()
        assertEquals(6L, left.faceId)
        assertFalse(left.yes)
    }

    @Test fun itemOrder_clearAndInsertReplaceOneKind_otherKindsStay() = runBlocking {
        dao.insertItemOrder(listOf(ItemOrderRow("albums", "7", 0), ItemOrderRow("albums", "3", 1), ItemOrderRow("places", "9", 0)))
        dao.clearItemOrder("albums")
        dao.insertItemOrder(listOf(ItemOrderRow("albums", "3", 0)))
        assertEquals(mapOf("3" to 0), dao.itemOrder("albums"))
        assertEquals(mapOf("9" to 0), dao.itemOrder("places"))
    }

    @Test fun boxes_boxedByModel_petPhotosFromCatAndDog05() = runBlocking {
        dao.insert(PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera, objects = 1), emptyList())
        dao.insert(PhotoRow(2, "DCIM/Camera/b.jpg", PhotoKind.camera), emptyList())
        dao.insertBoxes(listOf(
            ObjectBoxRow(photoId = 1, cls = PERSON, score = 0.9f, box = FloatArray(4)),
            ObjectBoxRow(photoId = 1, cls = CAT, score = 0.6f, box = FloatArray(4)),
            ObjectBoxRow(photoId = 1, cls = DOG, score = 0.8f, box = FloatArray(4)),
            ObjectBoxRow(photoId = 2, cls = CAT, score = 0.4f, box = FloatArray(4)), // under 0.5: no pet photo
        ))
        assertEquals(listOf(1L), dao.boxedIds(1))
        assertEquals(1, dao.doneCount(tagger = false, model = 1, objects = true, objectsModel = 1).first())
        assertEquals(2, dao.doneCount(tagger = false, model = 1, objects = false, objectsModel = 1).first())
        dao.setBoxed(2, 1)
        assertEquals(listOf(1L, 2L), dao.boxedIds(1).sorted())
        assertEquals(mapOf(1L to 0.8f), dao.petPhotos()) // the surest box
        dao.deleteBoxes(listOf(1))
        assertEquals(emptyMap<Long, Float>(), dao.petPhotos())
    }

    @Test fun clusters_saveOverOldRows_andFaceQualityIsTheSharpestPersonFace() = runBlocking {
        fun face(id: Long, quality: Float, pet: Boolean = false, notFace: Boolean = false) =
            FaceRow(id = id, photoId = 1, box = FloatArray(4), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = quality, thumb = ByteArray(0), pet = pet, notFace = notFace)
        dao.insert(PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera), listOf(face(1, 0.5f), face(2, 0.7f), face(3, 0.99f, pet = true), face(4, 0.95f, notFace = true)))
        dao.insert(PhotoRow(2, "DCIM/Camera/b.jpg", PhotoKind.camera), emptyList())
        assertEquals(mapOf(1L to 0.7f), dao.faceQuality()) // no pets, no "Not a face", no row for a photo with no face
        dao.replaceClusters(emptyList(), listOf(PhotoClusterRow(1, 1, 900), PhotoClusterRow(2, 1, 900)))
        dao.replaceClusters(listOf(1L), listOf(PhotoClusterRow(2, 2, 850), PhotoClusterRow(3, 2, 850))) // 1 is gone, 2 is saved again, 3 is new
        assertEquals(listOf(2L to 850, 3L to 850), dao.clusters().sortedBy { it.photoId }.map { it.photoId to it.stamp })
    }

    @Test fun pets_areFacesButNotPhotoFaces() = runBlocking {
        dao.insert(
            PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera),
            listOf(
                FaceRow(id = 1, photoId = 1, box = FloatArray(4), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0)),
                FaceRow(id = 2, photoId = 1, box = FloatArray(4), score = 0.8f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.8f, thumb = ByteArray(0), pet = true),
            ),
        )
        assertEquals(listOf(false, true), dao.faceVecs().sortedBy { it.id }.map { it.pet })
        assertEquals(listOf(1L), dao.photoFaces(1).map { it.id }) // the person-box rule sees faces only
        assertEquals(listOf(1L, 2L), dao.viewerFaces(1).map { it.id }.sorted()) // the viewer shows pets too
        dao.deletePets(1)
        assertEquals(listOf(1L), dao.faceVecs().map { it.id })
    }

    @Test fun forgetPhotos_dropsEveryRowAcrossChunks_otherPhotosStay() = runBlocking {
        fun face(id: Long, photo: Long) = FaceRow(id = id, photoId = photo, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0))
        dao.insert(PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera, objects = 1), listOf(face(1, 1)))
        dao.insert(PhotoRow(2, "DCIM/Camera/b.jpg", PhotoKind.camera, objects = 1), listOf(face(2, 2)))
        for (p in listOf(1L, 2L)) {
            dao.insertVector(PhotoVectorRow(p, 1, floatArrayOf(1f, 0f)))
            dao.insertTags(listOf(PhotoTagRow(p, 7, "a 0.9")))
            dao.insertBoxes(listOf(ObjectBoxRow(photoId = p, cls = CAT, score = 0.7f, box = FloatArray(4))))
        }
        dao.replaceClusters(emptyList(), listOf(PhotoClusterRow(1, 1, 900), PhotoClusterRow(2, 2, 900)))
        // 500 ids before it put 1 in a later chunk: SQLite's 999-variable limit
        dao.forgetPhotos((100..599).map { it.toLong() } + 1L)
        assertEquals(null, dao.photoRow(1))
        assertEquals(null, dao.thumb(1))
        assertEquals(null, dao.vectorBytes(1))
        assertEquals(null, dao.tagsOf(1, 7))
        assertTrue(dao.boxesOf(1).isEmpty())
        assertEquals(listOf(2L), dao.clusters().map { it.photoId })
        assertEquals(PhotoKind.camera, dao.photoRow(2)?.kind)
        assertEquals(8, dao.vectorBytes(2))
        assertEquals("a 0.9", dao.tagsOf(2, 7))
        assertEquals(1, dao.boxesOf(2).size)
    }

    @Test fun peopleStamp_changesWithEveryRegroupInput() = runBlocking {
        fun face(id: Long, photo: Long) = FaceRow(id = id, photoId = photo, box = FloatArray(0), score = 0.9f, landmarks = FloatArray(0), vector = FloatArray(0), quality = 0.9f, thumb = ByteArray(0))
        suspend fun stamp() = withContext(Dispatchers.IO) { peopleStamp(db) }
        dao.insert(PhotoRow(1, "DCIM/Camera/a.jpg", PhotoKind.camera), listOf(face(1, 1), face(2, 1)))
        val stamps = mutableListOf(db.withTransaction { peopleStamp(db) }) // the worker takes it inside the regroup's transaction
        assertEquals(stamps[0], stamp()) // nothing changed: the same stamp
        dao.answer(AnswerRow(faceId = 2, personFace = 1, yes = true)); stamps += stamp()
        dao.merge(MergeRow(face = 2, personFace = 1)); stamps += stamp()
        dao.insertPerson(PersonRow(5, 1, "A", false, null, null)); stamps += stamp()
        dao.setPerson(listOf(1L), 5); stamps += stamp()
        dao.notFace(2); stamps += stamp()
        dao.insert(PhotoRow(2, "DCIM/Camera/b.jpg", PhotoKind.camera), listOf(face(3, 2))); stamps += stamp()
        assertEquals(stamps.size, stamps.toSet().size)
    }
}
