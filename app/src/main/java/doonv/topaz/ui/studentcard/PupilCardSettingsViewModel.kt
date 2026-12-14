package doonv.topaz.ui.studentcard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import doonv.topaz.data.LoginData
import doonv.topaz.data.PupilCardSettings
import doonv.topaz.data.PupilCardSettingsRepository
import doonv.topaz.data.loginDataStore
import doonv.topaz.ui.LoadTrigger
import doonv.topaz.ui.Refreshable
import doonv.topaz.ui.UiState
import doonv.topaz.ui.load
import doonv.topaz.ui.startLoading
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class PupilCardSettingsViewModel(
    app: Application,
    private val repository: PupilCardSettingsRepository
) : AndroidViewModel(app), Refreshable {
    private val store = app.applicationContext.loginDataStore
    val state: StateFlow<UiState<PupilCardSettings>> field =
    MutableStateFlow<UiState<PupilCardSettings>>(UiState.Loading)

    init {
        runBlocking {
            repository.loadBlocking()?.let { cached ->
                state.value = UiState.Success(cached.data)
            }
        }
        viewModelScope.launch {
            repository.events.collect { cached ->
                if (cached != null)
                    state.value = UiState.Success(cached.data)
            }
        }
        viewModelScope.launch {
            store.data.distinctUntilChanged().collect { login ->
                if (login != null) fetch(login, LoadTrigger.Automatic)
                else {
                    repository.clear()
                    state.value = UiState.Loading
                }
            }
        }
    }

    private suspend fun fetch(login: LoginData, trigger: LoadTrigger) {
        state.value = state.value.startLoading(trigger)
        state.value = state.value.load {
            repository.refresh(login).data
        }
    }

    override fun refresh() {
        viewModelScope.launch {
            store.data.first()?.let { fetch(it, LoadTrigger.Refresh) }
        }
    }
}
