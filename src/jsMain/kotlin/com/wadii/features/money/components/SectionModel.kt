package com.wadii.features.money.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wadii.utils.RequestState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * State holder of a section embedded in another feature's screen (the order screen). Those sections can't own a
 * Voyager ScreenModel, so they use the composition's coroutine scope (cancelled when the section leaves) and
 * Compose state. Same rules as a ViewModel: one mutation at a time, re-fetch after it ([RequestState.settle]).
 */
abstract class SectionModel(protected val scope: CoroutineScope, private val onChanged: () -> Unit) {
    var busy by mutableStateOf(false)
        private set

    /** Re-reads everything this section shows from the server. */
    abstract suspend fun reload()

    protected fun <T> mutate(
        successMessage: String?,
        call: suspend () -> RequestState<T>,
        onDone: (ok: Boolean) -> Unit = {}
    ) {
        if (busy) return
        scope.launch {
            busy = true
            val ok = try { call().settle(successMessage) { reload() } } finally { busy = false }
            if (ok) onChanged()
            onDone(ok)
        }
    }
}
