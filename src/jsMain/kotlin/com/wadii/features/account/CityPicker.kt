package com.wadii.features.account

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import com.wadii.domain.catalog.CatalogRepository
import com.wadii.domain.shared.NamedRef
import com.wadii.ui.SelectField
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Text
import org.koin.compose.koinInject

/**
 * Country -> province -> city cascade from the public catalog (§4). Reports the chosen city id; the server
 * stores only `cityId`. Lists are cached by the catalog repository.
 */
@Composable
fun CityPicker(error: String? = null, onCity: (Long?) -> Unit) {
    val catalog = koinInject<CatalogRepository>()
    var countries by remember { mutableStateOf<List<NamedRef>>(emptyList()) }
    var provinces by remember { mutableStateOf<List<NamedRef>>(emptyList()) }
    var cities by remember { mutableStateOf<List<NamedRef>>(emptyList()) }
    var country by remember { mutableStateOf<NamedRef?>(null) }
    var province by remember { mutableStateOf<NamedRef?>(null) }
    var city by remember { mutableStateOf<NamedRef?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        when (val r = catalog.countries()) {
            is RequestState.Success -> {
                countries = r.data
                // Egypt-first marketplace: skip a one-option step.
                if (r.data.size == 1) country = r.data.first()
            }
            is RequestState.Error -> loadError = r.message
            else -> {}
        }
    }
    LaunchedEffect(country) {
        provinces = emptyList(); cities = emptyList(); province = null; city = null; onCity(null)
        val c = country ?: return@LaunchedEffect
        (catalog.provinces(c.id) as? RequestState.Success)?.let { provinces = it.data }
    }
    LaunchedEffect(province) {
        cities = emptyList(); city = null; onCity(null)
        val p = province ?: return@LaunchedEffect
        (catalog.cities(p.id) as? RequestState.Success)?.let { cities = it.data }
    }

    val none = NamedRef(0, "")
    Div(attrs = { classes("space-y-3") }) {
        if (countries.size > 1) {
            SelectField(tr("Country"), listOf(none) + countries, country ?: none, { if (it.id == 0L) tr("Choose a country") else it.name }, required = true) {
                country = it.takeIf { c -> c.id != 0L }
            }
        }
        if (provinces.isNotEmpty()) {
            SelectField(tr("Province"), listOf(none) + provinces, province ?: none, { if (it.id == 0L) tr("Choose a province") else it.name }, required = true) {
                province = it.takeIf { p -> p.id != 0L }
            }
        }
        if (cities.isNotEmpty()) {
            SelectField(tr("City"), listOf(none) + cities, city ?: none, { if (it.id == 0L) tr("Choose a city") else it.name }, required = true) {
                city = it.takeIf { c -> c.id != 0L }
                onCity(city?.id)
            }
        }
        (error ?: loadError)?.let { P(attrs = { classes("field-error"); attr("role", "alert") }) { Text(it) } }
    }
}
