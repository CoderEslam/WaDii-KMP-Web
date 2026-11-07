package com.wadii.data.catalog

import com.wadii.core.UploadFile
import com.wadii.core.network.ApiClient
import com.wadii.data.shared.AreaDto
import com.wadii.data.shared.CategoryDto
import com.wadii.data.shared.FileRefDto
import com.wadii.data.shared.PublicConfigDto
import com.wadii.data.shared.toDomain
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.domain.catalog.FilesRepository
import com.wadii.domain.shared.Area
import com.wadii.domain.shared.Category
import com.wadii.domain.shared.FilePurpose
import com.wadii.domain.shared.FileRef
import com.wadii.domain.shared.PublicConfig
import com.wadii.utils.RequestState

class CatalogRepositoryImpl(private val api: ApiClient) : CatalogRepository {
    private var categories: List<Category>? = null
    private var areas: List<Area>? = null
    private var config: PublicConfig? = null

    override suspend fun categories(): RequestState<List<Category>> {
        categories?.let { return RequestState.Success(it) }
        return api.get<List<CategoryDto>>("/catalog/categories")
            .map { list -> list.map { it.toDomain() }.sortedBy { it.sortOrder } }
            .also { r -> if (r is RequestState.Success) { categories = r.data; Catalog.categories = r.data } }
    }

    override suspend fun areas(): RequestState<List<Area>> {
        areas?.let { return RequestState.Success(it) }
        return api.get<List<AreaDto>>("/catalog/areas")
            .map { list -> list.map { it.toDomain() } }
            .also { r -> if (r is RequestState.Success) { areas = r.data; Catalog.areas = r.data } }
    }

    override suspend fun publicConfig(): RequestState<PublicConfig> {
        config?.let { return RequestState.Success(it) }
        return api.get<PublicConfigDto>("/config/public")
            .map { it.toDomain() }
            .also { r -> if (r is RequestState.Success) { config = r.data; Catalog.config = r.data } }
    }

    override fun refresh() {
        categories = null; areas = null; config = null
    }
}

class FilesRepositoryImpl(private val api: ApiClient) : FilesRepository {
    override suspend fun upload(file: UploadFile, purpose: FilePurpose): RequestState<FileRef> =
        api.upload<FileRefDto>("/files", file, mapOf("purpose" to purpose.name)).map { it.toDomain() }
}
