package doonv.topaz.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import doonv.topaz.data.ApiClient
import doonv.topaz.data.ApiConfig
import doonv.topaz.data.InboxMessage
import doonv.topaz.data.LoginData
import doonv.topaz.data.MessagesPagingSource
import doonv.topaz.data.WebtopApi
import doonv.topaz.data.loginDataStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class MessagesViewModel(app: Application) : AndroidViewModel(app) {
    private val api: WebtopApi = ApiClient.api
    private val store = app.applicationContext.loginDataStore

    val locallyRead: StateFlow<Set<String>> field = MutableStateFlow<Set<String>>(emptySet())

    private val loginFlow = store.data.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val messages: Flow<PagingData<InboxMessage>> =
        loginFlow.flatMapLatest { login ->
            if (login == null) return@flatMapLatest emptyFlow()
            pagesFor(login, "")
        }.cachedIn(viewModelScope)

    private val draft = MutableStateFlow("")

    @OptIn(FlowPreview::class)
    private val settledQuery: Flow<String> =
        draft.debounce(300.milliseconds)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctUntilChanged()

    fun onQueryChange(raw: String) {
        draft.value = raw
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val searchMessages: Flow<PagingData<InboxMessage>> =
        loginFlow.flatMapLatest { login ->
            if (login == null) return@flatMapLatest emptyFlow()
            settledQuery.flatMapLatest { query ->
                pagesFor(login, query)
            }
        }.cachedIn(viewModelScope)

    private fun pagesFor(
        login: LoginData,
        query: String
    ): Flow<PagingData<InboxMessage>> =
        Pager(PagingConfig(ApiConfig.INBOX_PAGE_SIZE, prefetchDistance = 205)) {
            MessagesPagingSource(api, login.cookie(), 0, query, logout = {
                viewModelScope.launch {
                    store.updateData { null }
                }
            })
        }.flow

    fun markLocallyRead(messageId: String): Boolean =
        messageId !in locallyRead.getAndUpdate { it + messageId }
}