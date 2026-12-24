package app.memoria

import app.memoria.data.byItemOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class ItemOrderTest {
    @Test fun byItemOrder_movedFirstInSavedOrder_restKeepTheirOrder() {
        val saved = mapOf("c" to 0, "a" to 1)
        assertEquals(listOf("c", "a", "b", "d"), listOf("a", "b", "c", "d").byItemOrder(saved) { it })
    }

    @Test fun byItemOrder_nothingSaved_keepsTheOrder() {
        assertEquals(listOf("b", "a"), listOf("b", "a").byItemOrder(emptyMap()) { it })
    }
}
