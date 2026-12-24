package app.memoria

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The back stack's saved form. Where Back goes is checked on the real app in `NavigationTest`. */
class ScreenStackTest {

    // Android saves the stack the same way when it stops the app; a screen that can't be written crashes that save
    @Test fun everyScreen_survivesASaveAndRestore() {
        val stack = listOf(
            Screen.Settings(atUpdates = true), Screen.Licenses, Screen.Skip, Screen.Dev, Screen.Hidden(3), Screen.People(5, direct = true), Screen.Recognize(5),
            Screen.Favorites, Screen.Cluster(11), Screen.Albums(naming = "Trip"), Screen.NewAlbum("Trip"), Screen.Album(7), Screen.Places, Screen.Place(9),
            Screen.Categories, Screen.Category("pet"), Screen.Videos, Screen.Search, Screen.Trash, Screen.Locked,
        ).map { OpenScreen(it) }
        val bytes = ByteArrayOutputStream().also { ObjectOutputStream(it).use { o -> o.writeObject(ArrayList(stack)) } }.toByteArray()
        assertEquals(stack, ObjectInputStream(ByteArrayInputStream(bytes)).readObject())
    }

    @Test fun replaceTop_keepsTheId_soPeopleKeepsItsStateWhenAPersonOpens() {
        val stack = listOf(OpenScreen(Screen.Search), OpenScreen(Screen.People()))
        assertEquals(listOf(stack[0], OpenScreen(Screen.People(5), stack[1].id)), stack.replaceTop(Screen.People(5)))
    }

    @Test fun eachOpening_hasItsOwnId() = assertNotEquals(OpenScreen(Screen.Album(7)).id, OpenScreen(Screen.Album(7)).id)

    @Test fun openOnly_dropsTheOthers_andKeepsTheSameKind() {
        val settings = OpenScreen(Screen.Settings())
        assertEquals(listOf(OpenScreen(Screen.Settings(atUpdates = true), settings.id)), listOf(settings).openOnly(Screen.Settings(atUpdates = true)))
        val fresh = listOf(settings, OpenScreen(Screen.Licenses)).openOnly(Screen.Settings())
        assertEquals(listOf(Screen.Settings()), fresh.map { it.screen })
        assertNotEquals(settings.id, fresh[0].id)
    }

    // every screen the debug shortcut can open (`make jump`), and a name that means nothing gives no screen
    @Test fun screenNamed_knowsEveryScreenKind_andNothingElse() {
        val names = listOf("settings", "dev", "licenses", "skip", "hidden", "people", "albums", "places", "categories", "favorites", "videos", "search", "trash", "locked")
        val screens = names.map { screenNamed(it) }
        assertEquals(names.size, screens.filterNotNull().distinct().size)
        assertEquals(null, screenNamed("person42"))
        assertEquals(null, screenNamed(null))
    }
}
