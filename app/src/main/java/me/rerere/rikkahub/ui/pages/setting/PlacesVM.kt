package me.rerere.rikkahub.ui.pages.setting

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.model.Place
import kotlin.uuid.Uuid

// Rokka (downstream feature): Workflows

class PlacesVM(
    private val settingsStore: SettingsStore,
) : ViewModel() {
    val settings: StateFlow<Settings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, Settings.dummy())

    /** Creates an empty place and returns it so the caller can open its editor. */
    fun addPlace(): Place {
        val place = Place()
        updateSettings { it.copy(places = it.places + place) }
        return place
    }

    fun updatePlace(place: Place) {
        updateSettings { settings ->
            settings.copy(places = settings.places.map { if (it.id == place.id) place else it })
        }
    }

    fun deletePlace(placeId: Uuid) {
        updateSettings { settings ->
            settings.copy(places = settings.places.filterNot { it.id == placeId })
        }
    }

    private fun updateSettings(transform: (Settings) -> Settings) {
        viewModelScope.launch { settingsStore.update(transform) }
    }
}
