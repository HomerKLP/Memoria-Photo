package app.memoria

import app.memoria.data.FaceVec
import app.memoria.data.PeopleData
import app.memoria.data.Person
import app.memoria.data.PhotoKind
import app.memoria.data.withCover
import org.junit.Assert.assertEquals
import org.junit.Test

/** A cover change patches the people Library and People show, so both have it on their first frame back. */
class CoverCacheTest {

    private fun face(id: Long) = FaceVec(id, photoId = id, box = floatArrayOf(0f, 0f, 50f, 50f), vector = FloatArray(512).also { it[0] = 1f }, quality = 0.9f, kind = PhotoKind.camera, personId = 1)

    private fun person(id: Long, faceIds: List<Long>) = Person(faceIds.map { face(it) }, face(faceIds.first()), id, "P$id")

    @Test fun peopleData_withCover_changesOnlyThatPerson() {
        val data = PeopleData("2 people", listOf(person(1, listOf(10, 11)), person(2, listOf(20))), emptyList())

        val updated = data.withCover(1, 11)

        assertEquals(11L, updated.people[0].cover.id)
        assertEquals(20L, updated.people[1].cover.id)
    }

    @Test fun withCover_isNoOpForAMissingPerson() {
        val data = PeopleData("1 person", listOf(person(1, listOf(10))), emptyList())
        assertEquals(data.people, data.withCover(99, 10).people)
    }
}
