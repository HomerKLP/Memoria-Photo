package app.memoria

import android.content.Context
import android.net.Uri
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.memoria.data.Tile
import app.memoria.ui.common.MemoriaTheme
import app.memoria.ui.viewer.DetailsContent
import app.memoria.ui.viewer.PhotoInfo
import app.memoria.ui.viewer.cityIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

/** Viewer details: Place names the nearest town and never shows coordinates (mockup "Viewer, swiped up"). */
@RunWith(AndroidJUnit4::class)
class DetailsPlaceTest {

    @get:Rule val rule = createComposeRule()

    private val tile = Tile(1, Uri.parse("content://media/external/images/media/1"), 1_700_000_000_000L, null)

    @Test fun place_showsTownName() {
        rule.setContent { MemoriaTheme { Surface { DetailsContent(tile, PhotoInfo("a.jpg", "DCIM/Camera", 0, 0, 0, "Riverton", null, null), emptyList(), emptyMap()) } } }
        rule.onNodeWithText("Place").assertIsDisplayed()
        rule.onNodeWithText("Riverton").assertIsDisplayed()
    }

    @Test fun knownCity_showsItsLandmark_andTheNameStaysInLine() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var city by mutableStateOf<ImageVector?>(null)
        rule.setContent { MemoriaTheme { Surface { DetailsContent(tile, PhotoInfo("a.jpg", "DCIM/Camera", 0, 0, 0, "Paris", null, null, city = city), emptyList(), emptyMap()) } } }
        rule.onNodeWithTag("cityIcon", useUnmergedTree = true).assertDoesNotExist()
        val left = rule.onNodeWithText("Paris").getUnclippedBoundsInRoot().left
        city = cityIcon(context, 2988507)
        rule.onNodeWithTag("cityIcon", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(left, rule.onNodeWithText("Paris").getUnclippedBoundsInRoot().left)
    }

    @Test fun placeTap_opensTheTown_butIsPlainTextWithoutAScreenToOpen() {
        var opened: Int? = null
        var open by mutableStateOf<((Int) -> Unit)?>({ opened = it })
        rule.setContent { MemoriaTheme { Surface {
            DetailsContent(tile, PhotoInfo("a.jpg", "DCIM/Camera", 0, 0, 0, "Riverton", null, null, townId = 7), emptyList(), emptyMap(), onOpenPlace = open)
        } } }
        rule.onNodeWithText("Riverton").performClick()
        assertEquals(7, opened)
        open = null
        rule.onNodeWithText("Riverton").assertHasNoClickAction()
    }

    @Test fun cityIcons_allLoad_andBelongToATownOfTheList() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val towns = context.assets.open("towns.tsv").bufferedReader().useLines { l -> l.map { it.substringBefore('\t') }.toSet() }
        val ids = context.assets.list("cities")!!
        assertTrue("${ids.size} icons", ids.size > 250)
        for (id in ids) {
            assertNotNull(id, cityIcon(context, id.toInt()))
            assertTrue("$id is not in towns.tsv: run bench/city_icons.py", id in towns)
        }
        assertNull(cityIcon(context, 1))
    }

    @Test fun noGps_hidesPlace() {
        rule.setContent { MemoriaTheme { Surface { DetailsContent(tile, PhotoInfo("a.jpg", "DCIM/Camera", 0, 0, 0, null, null, null), emptyList(), emptyMap()) } } }
        rule.onNodeWithText("Place").assertDoesNotExist()
    }
}
