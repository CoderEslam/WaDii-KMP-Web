package com.wadii.features

import androidx.compose.runtime.Composable
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Text

/** Placeholder used by contract stubs while a feature is being built. Delete once no stub remains. */
@Composable
fun StubScreen(title: String) {
    EmptyState(Icons.SPARKLE, title, "This screen is being rebuilt for the new backend.")
}

@Composable
fun StubNote(title: String) {
    P { Text("$title: coming soon") }
}
