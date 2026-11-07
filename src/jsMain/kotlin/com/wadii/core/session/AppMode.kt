package com.wadii.core.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wadii.core.i18n.tr
import kotlinx.browser.document
import kotlinx.browser.localStorage

/**
 * The hat the user is wearing. One account, several capabilities (API_V1 §0 "Modes"): the client switches mode
 * locally; the server checks capabilities on every endpoint. The mode is the colour of the band at the top of the app.
 */
enum class AppMode(private val en: String) {
    CUSTOMER("Customer"), PROVIDER("Provider"), SELLER("Seller"), ADMIN("Admin console");

    val label: String get() = tr(en)

    /** CSS variable holding the band colour (docs/DESIGN.md §2). */
    val bandVar: String get() = "var(--band-${name.lowercase()})"
}

object AppModeState {
    private const val KEY = "wadii.mode"

    var mode by mutableStateOf(saved())
        private set

    /** Modes this account may use now. Provider needs `capabilities.provider.canOperate`; Admin needs `admin`. */
    fun available(user: SessionUser?): List<AppMode> {
        if (user == null) return emptyList()
        return buildList {
            if (user.capabilities.customer) add(AppMode.CUSTOMER)
            if (user.canOperateAsProvider) add(AppMode.PROVIDER)
            if (user.capabilities.seller) add(AppMode.SELLER)
            if (user.admin) add(AppMode.ADMIN)
        }
    }

    fun select(mode: AppMode) {
        this.mode = mode
        try { localStorage.setItem(KEY, mode.name) } catch (_: Throwable) {}
        applyToDocument()
    }

    /** Falls back to a mode the account still has (e.g. provider suspended → customer). */
    fun reconcile(user: SessionUser) {
        val modes = available(user)
        if (mode !in modes) select(modes.firstOrNull() ?: AppMode.CUSTOMER) else applyToDocument()
    }

    fun applyToDocument() {
        document.documentElement?.setAttribute("data-mode", mode.name)
    }

    private fun saved(): AppMode {
        val raw = try { localStorage.getItem(KEY) } catch (_: Throwable) { null }
        return AppMode.entries.firstOrNull { it.name == raw } ?: AppMode.CUSTOMER
    }
}
