package app.memoria

import app.memoria.data.AnswerRow
import app.memoria.data.FaceVec
import app.memoria.data.MergeRow
import app.memoria.data.PeopleData
import app.memoria.data.Person
import app.memoria.data.PhotoKind
import app.memoria.data.answered
import app.memoria.data.peopleAndPets
import app.memoria.data.photosAndVideos
import app.memoria.ml.canMerge
import app.memoria.ml.groupFaces
import app.memoria.ml.groupPets
import app.memoria.ui.people.coverFaces
import app.memoria.ui.people.mergeRoot
import app.memoria.ui.people.mergedParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleLogicTest {

    /** Same face vector every time, so cosine distance is 0 and everything would merge. */
    private fun face(id: Long, photoId: Long, quality: Float = 0.9f, kind: PhotoKind = PhotoKind.camera) =
        FaceVec(id, photoId, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(512).also { it[0] = 1f }, quality, kind, null)

    private fun at(id: Long, quality: Float, vararg x: Float) =
        FaceVec(id, id, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(512).also { v -> x.forEachIndexed { i, f -> v[i] = f } }, quality, PhotoKind.camera, null)

    // Six starting faces on axis 0. Y (axis 1) is far from them. C is 0.4 from Y. D is 0.4 from C but 0.64 from Y.
    private val seeds = (1L..6L).map { face(it, it) }
    private val y = at(7, 0.35f, 0f, 1f)
    private val c = at(8, 0.35f, 0f, 0.6f, 0.8f)
    private val d = at(9, 0.35f, 0f, 0.36f, 0.48f, 0.8f)
    private fun joined(faces: List<FaceVec>, answers: List<AnswerRow>) = groupFaces(seeds + faces, answers).single().faces.map { it.id }.toSet()

    @Test fun aFaceNearAYesFaceJoinsItsPerson() {
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L, 6L), joined(listOf(y, c, d), emptyList()))
        // C joins through Y; D does not, because C only joined and is no reference
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L), joined(listOf(y, c, d), listOf(AnswerRow(7, 1, true))))
    }

    @Test fun aYesFaceUnderTheQualityFloorIsNoReference() {
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L, 6L, 7L), joined(listOf(at(7, 0.2f, 0f, 1f), c), listOf(AnswerRow(7, 1, true))))
    }

    @Test fun aNoAnswerStopsTheJoinThroughAYesFace() {
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L, 6L, 7L), joined(listOf(y, c), listOf(AnswerRow(7, 1, true), AnswerRow(8, 1, false))))
    }

    private fun faceOf(faces: List<FaceVec>, id: Long, answers: List<AnswerRow> = emptyList()) =
        groupFaces(seeds + faces, answers).single().faces.single { it.id == id }

    @Test fun aBlurryFaceCloseToASharpOneIsSure() {
        // 0.4 from the starting faces: joins, and the quality line alone would leave it unsure
        assertTrue(faceOf(listOf(at(7, 0.3f, 0.6f, 0.8f)), 7).sure)
    }

    @Test fun aBlurryFaceFartherThanHalfStaysUnsure() {
        // 0.6 from the starting faces: joins by the average, but nothing vouches for it
        assertFalse(faceOf(listOf(at(7, 0.3f, 0.4f, 0.9165f)), 7).sure)
    }

    @Test fun aBlurryFaceStaysUnsureWhenAnotherPersonIsAlmostAsClose() {
        // X is 0.40 from the first person and 0.45 from the second: a gap under 0.1
        val second = (11L..16L).map { at(it, 0.9f, -0.338f, 0.941f) }
        val people = groupFaces(seeds + second + at(7, 0.3f, 0.6f, 0.8f))
        assertFalse(people.flatMap { it.faces }.single { it.id == 7L }.sure)
    }

    @Test fun aFaceTheUserRejectedIsNeverSureByNeighbours() {
        assertFalse(faceOf(listOf(at(7, 0.3f, 0.6f, 0.8f).withRejected()), 7).sure)
    }

    @Test fun aYesFaceMakesItsLookAlikesSure() {
        val answers = listOf(AnswerRow(7, 1, true))
        val lookAlike = at(8, 0.3f, 0f, 0.96f, 0.28f)  // 0.04 from Y: through Y
        val unvouched = at(9, 0.3f, 0.4f, 0f, 0.9165f) // 0.6 from the starting faces and 1.0 from Y: joins by the average only
        val faces = listOf(y, lookAlike, unvouched)
        assertTrue(faceOf(faces, 8, answers).sure)
        assertFalse(faceOf(faces, 9, answers).sure)
    }

    @Test fun twinsAreTheUnsureFacesWithin03() {
        val a = at(1, 0.3f, 1f)
        val twin = at(2, 0.3f, 0.96f, 0.28f)
        val far = at(3, 0.3f, 0.6f, 0.8f)
        val sharp = at(4, 0.9f, 0.99f, 0.14f)
        assertEquals(listOf(2L), Person(listOf(a, twin, far, sharp), a).twinsOf(a).map { it.id })
    }

    @Test fun coverFaces_keepsCurrentThenClearestDifferentFaces() {
        val cover = at(1, 0.5f, 1f)
        val same = at(2, 0.95f, 0f, 1f)
        val twin = at(3, 0.9f, 0f, 0.99f, 0.14f)
        val other = at(4, 0.8f, 0f, 0f, 1f)
        val unsure = at(5, 0.3f, -1f)
        val p = Person(listOf(cover, same, twin, other, unsure), cover)
        assertEquals(listOf(1L, 2L, 4L), coverFaces(p).map { it.id })
    }

    @Test fun coverFaces_hidesWithin01_butKeeps015() {
        val cover = at(1, 0.5f, 1f)
        val close = at(2, 0.95f, 0.95f, 0.31225f)
        val farther = at(3, 0.9f, 0.85f, 0.52678f)
        val p = Person(listOf(cover, close, farther), cover)
        assertEquals(listOf(1L, 3L), coverFaces(p).map { it.id })
    }

    @Test fun coverFaces_keepsAnUnsureCurrentCover() {
        val cover = at(1, 0.2f, 1f)
        val same = at(2, 0.9f, 1f)
        val p = Person(listOf(cover, same), cover)
        assertEquals(listOf(1L), coverFaces(p).map { it.id })
    }

    @Test fun coverFaces_keepsAllDifferentFaces() {
        val faces = (1L..25L).map {
            FaceVec(it, it, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(512).also { v -> v[(it - 1).toInt()] = 1f }, 0.5f + it / 100f, PhotoKind.camera, null)
        }
        val p = Person(faces, faces.first())
        assertEquals(listOf(1L) + (25L downTo 2L).toList(), coverFaces(p).map { it.id })
    }

    @Test fun aYesUnder03SettlesNoTwins() {
        // the regroup trusts only Yes faces of 0.3+, so look-alikes settled by a weaker one would come back
        val weak = at(1, 0.2f, 1f)
        val twin = at(2, 0.3f, 0.96f, 0.28f)
        assertEquals(emptyList<Long>(), Person(listOf(weak, twin), weak).twinsOf(weak).map { it.id })
        assertEquals(listOf(1L), Person(listOf(weak, twin), weak).twinsOf(twin).map { it.id })
    }

    @Test fun sureNeedsQualityOrAYes() {
        assertTrue(face(1, 1, quality = 0.4f).sure)
        assertFalse(face(1, 1, quality = 0.39f).sure)
        assertTrue(face(1, 1, quality = 0.1f).withYes().sure)   // a yes overrides a low quality
        assertFalse(face(1, 1, quality = 0.9f).withRejected().sure)
    }

    @Test fun aPersonNeedsSixPhotos() {
        assertEquals(1, groupFaces((1L..6L).map { face(it, it) }).size)
        assertEquals(6, groupFaces((1L..6L).map { face(it, it) })[0].photos)
    }

    @Test fun mainFaceIsTheSharpestStartingFace() {
        val faces = (1L..6L).map { face(it, it, quality = 0.5f + it / 100f) }
        assertEquals(6L, groupFaces(faces).single().main.id)
    }

    @Test fun fivePhotosAreNotEnough() {
        assertTrue(groupFaces((1L..5L).map { face(it, it) }).isEmpty())
    }

    @Test fun onePhotoCountsOnce() {
        // 7 faces but only 5 different photos: still not a person
        val faces = (1L..7L).map { face(it, photoId = 1 + (it - 1) % 5) }
        assertTrue(groupFaces(faces).isEmpty())
    }

    @Test fun lowQualityDoesNotStartAPerson() {
        assertTrue(groupFaces((1L..6L).map { face(it, it, quality = 0.2f) }).isEmpty())
    }

    @Test fun nonCameraDoesNotStartAPerson() {
        assertTrue(groupFaces((1L..6L).map { face(it, it, kind = PhotoKind.other) }).isEmpty())
    }

    @Test fun smallFacesAreLeftOut() {
        // box under 40 px on one side: dropped before grouping
        val small = (1L..6L).map { FaceVec(it, it, floatArrayOf(0f, 0f, 20f, 20f), FloatArray(512).also { v -> v[0] = 1f }, 0.9f, PhotoKind.camera, null) }
        assertTrue(groupFaces(small).isEmpty())
    }

    @Test fun sameGroupsAsClosestPairFirst() {
        for (seed in 1L..5L) {
            // 12 people with loose to tight faces (distance 0.3-0.75, the cut is 0.68), plus 60 strangers
            val rnd = java.util.Random(seed)
            fun unit(v: FloatArray) = v.also { val l = kotlin.math.sqrt(v.sumOf { it * it.toDouble() }).toFloat(); for (k in v.indices) v[k] /= l }
            fun noise() = FloatArray(512) { rnd.nextGaussian().toFloat() / kotlin.math.sqrt(512f) }
            val vectors = (1..12).flatMap { _ ->
                val center = unit(noise()); val spread = 0.6f + rnd.nextFloat()
                List(4 + rnd.nextInt(20)) { unit(noise().also { v -> for (k in v.indices) v[k] = center[k] + spread * v[k] }) }
            } + List(60) { unit(noise()) }
            val faces = vectors.mapIndexed { i, v -> FaceVec(i.toLong(), i.toLong(), floatArrayOf(0f, 0f, 50f, 50f), v, 0.9f, PhotoKind.camera, null) }
            assertEquals(closestPairFirst(faces, 0.68f), groupFaces(faces).map { p -> p.faces.map { it.id }.toSet() }.toSet())
        }
    }

    /** The old O(n³) grouping: merge the closest pair until none is within the cut. Each face is its own photo here. */
    private fun closestPairFirst(seeds: List<FaceVec>, cut: Float): Set<Set<Long>> {
        val n = seeds.size
        val d = Array(n) { i -> FloatArray(n) { j -> var s = 0f; for (k in 0 until 512) s += seeds[i].vector[k] * seeds[j].vector[k]; 1 - s } }
        val members = Array(n) { mutableListOf(seeds[it].id) }
        val alive = BooleanArray(n) { true }
        while (true) {
            var best = cut; var a = -1; var b = -1
            for (i in 0 until n) if (alive[i]) for (j in i + 1 until n) if (alive[j] && d[i][j] <= best) { best = d[i][j]; a = i; b = j }
            if (a < 0) break
            val na = members[a].size; val nb = members[b].size
            for (k in 0 until n) { d[a][k] = (na * d[a][k] + nb * d[b][k]) / (na + nb); d[k][a] = d[a][k] }
            members[a].addAll(members[b])
            alive[b] = false
        }
        return (0 until n).filter { alive[it] && members[it].size > 5 }.map { members[it].toSet() }.toSet()
    }

    @Test fun mergedPeopleStayOneAfterARegroup() {
        val other = (11L..16L).map { at(it, 0.9f, 0f, 1f) } // 1.0 from the seeds: a person of its own
        assertEquals(2, groupFaces(seeds + other).size)
        val merged = groupFaces(seeds + other, merges = listOf(MergeRow(face = 11, personFace = 1)))
        assertEquals((1L..6L).toSet() + (11L..16L), merged.single().faces.map { it.id }.toSet())
    }

    private fun saved(f: FaceVec, person: Long) = FaceVec(f.id, f.photoId, f.box, f.vector, f.quality, f.kind, person)

    @Test fun savedPeopleKeepTheirFaces_newFacesJoinOrMakeAPerson() {
        val b = (11L..16L).map { at(it, 0.9f, 0f, 1f) }
        val x = at(20, 0.9f, 0f, 1f) // looks like b, saved with the seeds' person
        val n = at(21, 0.9f, 1f) // new, looks like the seeds
        val c = (31L..36L).map { at(it, 0.9f, 0f, 0f, 1f) } // new, nobody's
        val ids = { people: List<Person> -> people.map { p -> p.faces.map { it.id }.toSet() }.toSet() }
        assertEquals(
            setOf((1L..6L).toSet() + 20L + 21L, (11L..16L).toSet(), (31L..36L).toSet()),
            ids(groupFaces((seeds + x).map { saved(it, 1) } + b.map { saved(it, 2) } + n + c)),
        )
        // from scratch x goes to b
        assertEquals(setOf((1L..6L).toSet() + 21L, (11L..16L).toSet() + 20L, (31L..36L).toSet()), ids(groupFaces(seeds + b + x + n + c)))
    }

    @Test fun anUnmergedPersonSplitsOnlyWhenItsFacesStartOver() {
        val other = (11L..16L).map { at(it, 0.9f, 0f, 1f) }
        assertEquals(1, groupFaces((seeds + other).map { saved(it, 1) }).size)
        assertEquals(2, groupFaces(seeds + other).size)
    }

    @Test fun aNewPersonKeepsItsFace_andNeverGrowsByDistance() {
        val n = at(7, 0.35f, 0.9f, 0.436f) // 0.1 from the seeds
        val twin = at(8, 0.35f, 0.9f, 0.436f)
        val ids = { people: List<Person> -> people.map { p -> p.faces.map { it.id }.toSet() }.sortedBy { it.min() } }
        assertEquals(listOf((1L..8L).toSet()), ids(groupFaces(seeds + n + twin)))
        // New person from face 7, which was with the seeds' person (main face 1): 7 stands alone, its look-alike stays with the seeds
        assertEquals(listOf((1L..6L).toSet() + 8L, setOf(7L)), ids(groupFaces(seeds + n + twin, listOf(AnswerRow(7, 1, false), AnswerRow(7, 7, true)))))
    }

    private fun pet(id: Long, photoId: Long, x: Float, y: Float) =
        FaceVec(id, photoId, floatArrayOf(0f, 0f, 50f, 50f), floatArrayOf(x, y), 0.8f, PhotoKind.camera, null, pet = true)

    @Test fun petsGroupFromSixPhotos_andMergesJoinThem() {
        val cat = (1L..6L).map { pet(it, it, 1f, 0f) }
        val dog = (11L..16L).map { pet(it, it, 0f, 1f) }
        val seenOnce = (21L..25L).map { pet(it, it, -1f, 0f) } // 5 photos: no pet yet
        val pets = groupPets(cat + dog + seenOnce)
        assertEquals(listOf((1L..6L).toSet(), (11L..16L).toSet()), pets.map { p -> p.faces.map { it.id }.toSet() }.sortedBy { it.min() })
        assertTrue(pets.all { it.pet })
        assertEquals(12, groupPets(cat + dog, merges = listOf(MergeRow(face = 11, personFace = 1))).single().faces.size)
    }

    @Test fun splitPetsJoinUnder076_loosePicturesDont() {
        val cat = (1L..6L).map { pet(it, it, 1f, 0f) }
        val near = (11L..16L).map { pet(it, it, 0.26f, 0.966f) } // 0.74 from cat: one cat split by the 0.68 cut
        val far = (11L..16L).map { pet(it, it, 0.22f, 0.975f) } // 0.78: another cat
        assertEquals(12, groupPets(cat + near).single().faces.size)
        assertEquals(2, groupPets(cat + far).size)
        assertEquals(6, groupPets(cat + near.take(5)).single().faces.size) // 5 photos: not a pet, so it never joins
    }

    @Test fun petPicturesFollowTheViewersAnswers() {
        val cat = (1L..7L).map { pet(it, it, 1f, 0f) }
        val dog = (11L..16L).map { pet(it, it, 0f, 1f) }
        val ids = { pets: List<Person> -> pets.map { p -> p.faces.map { it.id }.toSet() }.sortedBy { it.min() } }
        // moved: picture 7 is the dog, though it looks like the cat
        assertEquals(listOf((1L..6L).toSet(), setOf(7L) + (11L..16L)), ids(groupPets(cat + dog, listOf(AnswerRow(7, 1, false), AnswerRow(7, 11, true)))))
        // Remove tag: out of every pet, even the near one
        assertEquals(listOf((1L..6L).toSet(), (11L..16L).toSet()), ids(groupPets(cat + dog, listOf(AnswerRow(7, 1, false)))))
        // New pet: one picture is enough, and it never joins the cat by distance
        assertEquals(listOf((1L..6L).toSet(), setOf(7L), (11L..16L).toSet()), ids(groupPets(cat + dog, listOf(AnswerRow(7, 1, false), AnswerRow(7, 7, true)))))
    }

    @Test fun aPetMergeHolds_whenTheMainPictureWasMovedHereByAnAnswer() {
        // picture 7 is the best of the cat, moved to it in the viewer (Yes to picture 1, No to the dog's main picture)
        val cat = (1L..6L).map { pet(it, it, 1f, 0f) } + FaceVec(7, 7, floatArrayOf(0f, 0f, 50f, 50f), floatArrayOf(1f, 0f), 0.95f, PhotoKind.camera, null, pet = true)
        val dog = (11L..16L).map { pet(it, it, 0f, 1f) }
        val answers = listOf(AnswerRow(7, 11, false), AnswerRow(7, 1, true))
        val (a, b) = groupPets(cat + dog, answers).sortedBy { p -> p.faces.minOf { it.id } }
        assertEquals(7L, a.main.id)
        // the row Merge writes: both main pictures
        val merge = MergeRow(mergeRoot(b, emptyList()), mergeRoot(a, emptyList()))
        assertEquals(13, groupPets(cat + dog, answers, listOf(merge)).single().faces.size)
    }

    @Test fun aPictureMovedOntoAMovedMainPicture_stillJoinsThePet() {
        // 7 was moved to the cat and is its best picture; 8 was moved later, so its Yes points at 7, not at 1
        val cat = (1L..6L).map { pet(it, it, 1f, 0f) } + FaceVec(7, 7, floatArrayOf(0f, 0f, 50f, 50f), floatArrayOf(1f, 0f), 0.95f, PhotoKind.camera, null, pet = true)
        val dog = (11L..16L).map { pet(it, it, 0f, 1f) }
        val answers = listOf(AnswerRow(7, 11, false), AnswerRow(7, 1, true), AnswerRow(8, 11, false), AnswerRow(8, 7, true))
        val pets = groupPets(cat + pet(8, 8, 0f, 1f) + dog, answers)
        assertEquals(8, pets.first { p -> p.faces.any { it.id == 1L } }.faces.size)
    }

    @Test fun aPersonAndAPetNeverMerge() {
        val person = face(1, 1).let { Person(listOf(it), it) }
        val cat = pet(2, 2, 1f, 0f).let { Person(listOf(it), it) }
        assertFalse(canMerge(person, cat))
        assertTrue(canMerge(cat, cat))
        assertEquals("1 person · 1 pet", peopleAndPets(listOf(person, cat)))
        assertEquals("2 people", peopleAndPets(listOf(person, person)))
    }

    @Test fun photosAndVideos_hidesTheVideosPartWhenThereAreNone() {
        assertEquals("224 photos · 6 videos", photosAndVideos(224, 6))
        assertEquals("1 photo · 1 video", photosAndVideos(1, 1))
        assertEquals("81 photos", photosAndVideos(81, 0))
        assertEquals("0 photos · 3 videos", photosAndVideos(0, 3))
    }

    /** After the last answer the cached person has no unsure face left, so Person shows no Review row that drops on reload. */
    @Test fun answered_settlesTheCachedFaces() {
        val dana = Person(listOf(face(1, 1), face(2, 2, 0.2f), face(3, 3, 0.2f), face(4, 4, 0.2f)), face(1, 1), 1, "Dana")
        val data = PeopleData("1 person", listOf(dana), dana.faces.filter { !it.sure })
        val faces = dana.faces.associateBy { it.id }
        // Yes on 2, its twin 3 near sure, No on 4
        val after = data.answered(mapOf(2L to faces.getValue(2).withYes(), 3L to faces.getValue(3).withNearSure(true), 4L to null))
        val p = after.people.single()
        assertEquals(listOf(1L, 2L, 3L), p.faces.map { it.id })
        assertTrue(p.shownFaces.all { it.sure })
        assertEquals(emptyList<FaceVec>(), after.unsure)
    }
}

// Small copies of a face with one flag flipped, so the tests read simply.
class MergeRootTest {
    private fun face(id: Long) = FaceVec(id, id, floatArrayOf(0f, 0f, 50f, 50f), FloatArray(0), 0.9f, PhotoKind.camera, 1)

    @Test fun rootIsTheFirstPersonsFaceAndPartsAreNewestFirst() {
        // X (5) joined Dana (1), Y (9) joined X; Dana's main face has since moved to X's part. Row 20 -> 99 is someone else's.
        val dana = Person((1L..12L).map { face(it) }, face(5), 1, "Dana")
        val rows = listOf(MergeRow(5, 1), MergeRow(20, 99), MergeRow(9, 5))
        assertEquals(1L, mergeRoot(dana, rows))
        assertEquals(listOf(9L, 5L), mergedParts(dana, rows).map { it.id })
        val alone = Person(listOf(face(30)), face(30), 2)
        assertEquals(30L, mergeRoot(alone, rows))
        assertEquals(emptyList<Long>(), mergedParts(alone, rows).map { it.id })
    }
}

private fun FaceVec.withRejected() = FaceVec(id, photoId, box, vector, quality, kind, personId, yes = yes, rejected = true)
