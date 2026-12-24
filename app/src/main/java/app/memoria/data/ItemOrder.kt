package app.memoria.data

import android.content.Context
import androidx.room.withTransaction
import app.memoria.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** The one order rule of Albums, Places and Categories: moved items first by their saved place, the rest as they came (the sort is stable). */
fun <T> List<T>.byItemOrder(saved: Map<String, Int>, key: (T) -> String): List<T> = sortedBy { saved[key(it)] ?: Int.MAX_VALUE }

/** Saves a dragged list: [items] are the ids of the whole list for [kind], so a gone item leaves no row. */
suspend fun saveItemOrder(context: Context, kind: String, items: List<String>) = withContext(Dispatchers.IO + NonCancellable) {
    val db = Db.get(context)
    db.withTransaction {
        db.index().clearItemOrder(kind)
        db.index().insertItemOrder(items.mapIndexed { i, id -> ItemOrderRow(kind, id, i) })
    }
    AppLog.i("$kind: reordered ${items.size} items")
}
