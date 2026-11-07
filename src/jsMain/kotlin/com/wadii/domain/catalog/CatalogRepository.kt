package com.wadii.domain.catalog

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wadii.core.i18n.tr
import com.wadii.domain.shared.Area
import com.wadii.domain.shared.Category
import com.wadii.domain.shared.FilePurpose
import com.wadii.domain.shared.FileRef
import com.wadii.domain.shared.PublicConfig
import com.wadii.core.UploadFile
import com.wadii.utils.RequestState

/** Reference data of API_V1 §2 (public). Results are cached for the session; [refresh] drops the cache. */
interface CatalogRepository {
    suspend fun categories(): RequestState<List<Category>>
    suspend fun areas(): RequestState<List<Area>>
    suspend fun publicConfig(): RequestState<PublicConfig>
    fun refresh()
}

/** `POST /files` (§4). Private purposes are fetched back with the bearer token (ui `PrivateImage`). */
interface FilesRepository {
    suspend fun upload(file: UploadFile, purpose: FilePurpose): RequestState<FileRef>
}

/**
 * Compose-readable copy of the cached reference data, for display lookups in any screen (area name of an id,
 * category of a code). Filled by [CatalogRepository]; the app preloads it after sign-in.
 */
object Catalog {
    var categories by mutableStateOf<List<Category>>(emptyList())
        internal set
    var areas by mutableStateOf<List<Area>>(emptyList())
        internal set
    var config by mutableStateOf(PublicConfig.Defaults)
        internal set

    fun areaName(id: Long?): String = id?.let { a -> areas.firstOrNull { it.id == a }?.name } ?: ""
    fun category(code: String): Category? = categories.firstOrNull { it.code == code }
    fun categoryName(code: String): String = category(code)?.name ?: tr(code.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() })
    fun categoryById(id: Long): Category? = categories.firstOrNull { it.id == id }
}
