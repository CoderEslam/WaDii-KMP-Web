package com.wadii.ui

import com.wadii.core.i18n.tr
import com.wadii.core.i18n.trCount
import androidx.compose.runtime.Composable
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Text
import com.wadii.ui.Icons

/** One to five tappable stars. [stars] = 0 means nothing is picked yet. */
@Composable
fun StarPicker(stars: Int, error: String? = null, onPick: (Int) -> Unit) {
    Div(attrs = { classes("flex", "gap-1", "mb-1"); attr("role", "radiogroup"); attr("aria-label", tr("Star rating")) }) {
        (1..5).forEach { n ->
            Button(attrs = {
                classes("text-3xl", "leading-none", "p-1", "transition-transform", "hover:scale-110")
                attr("type", "button")
                attr("aria-label", trCount(n, "{0} star", "{0} stars"))
                style {
                    property("background", "none"); property("border", "none"); property("cursor", "pointer")
                    property("opacity", "1")
                }
                onClick { onPick(n) }
            }) { Icon(Icons.STAR, 30, if (n <= stars) "text-fg-warning" else "text-fg-disabled", strokeWidth = if (n <= stars) 2.4 else 1.8) }
        }
    }
    error?.let { P(attrs = { classes("field-error", "mb-2"); attr("role", "alert") }) { Text(it) } }
}
