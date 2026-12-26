package app.memoria.ui.search

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.memoria.AppLog
import app.memoria.data.LibraryRepository
import app.memoria.data.PeopleRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A recent search is saved as this, not as its name, so a rename shows. */
val Hit.line get() = "$kind $key"

/** Search's rows, built from [PeopleRepository] and [LibraryRepository], and what the user opened from it. */
class SearchViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("search", Context.MODE_PRIVATE)

    // Eagerly: a person renamed on their page must have the new name on Search's first frame back
    val data: StateFlow<SearchData?> = combine(PeopleRepository.data.filterNotNull(), LibraryRepository.data.filterNotNull()) { people, library ->
        searchData(people.people.filter { !it.hidden }, library)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The [line]s of what was opened, newest first. */
    var recent by mutableStateOf(prefs.getString("recent", "").orEmpty().lines().filter { it.isNotBlank() })
        private set

    /** Library's own keys, so its snapshot is shared instead of loaded again. */
    fun load(saved: Int, reload: Int) {
        viewModelScope.launch { PeopleRepository.load(getApplication<Application>()) }
        viewModelScope.launch { LibraryRepository.load(getApplication(), saved, reload) }
    }

    fun opened(h: Hit) = save((listOf(h.line) + recent.filter { it != h.line }).take(10))

    fun forget(h: Hit) {
        save(recent.filter { it != h.line })
        AppLog.i("search: removed 1 recent")
    }

    fun forgetAll() {
        save(emptyList())
        AppLog.i("search: cleared recents")
    }

    private fun save(lines: List<String>) {
        recent = lines
        prefs.edit { putString("recent", lines.joinToString("\n")) }
    }
}
