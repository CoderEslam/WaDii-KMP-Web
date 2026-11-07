package com.wadii.features.marketplace.components

import com.wadii.core.i18n.trCount
import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import com.wadii.core.formatDate
import com.wadii.core.network.ApiConfig
import com.wadii.domain.marketplace.MarketplaceRules
import com.wadii.domain.marketplace.PromoOffer
import com.wadii.domain.marketplace.PublicProvider
import com.wadii.ui.Avatar
import com.wadii.ui.AvatarShape
import com.wadii.ui.AvatarSize
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.StatusPill
import com.wadii.ui.Tilt
import com.wadii.ui.Tone
import com.wadii.ui.classNames
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

/** Average + count; a provider without ratings reads "New", not a discouraging 0.0. */
@Composable
fun RatingLine(avg: Double, count: Int) {
    if (count <= 0) {
        Badge(tr("New"), variant = BadgeVariant.Success, pill = true)
    } else {
        Span(attrs = { classes("inline-flex", "items-center", "gap-1", "text-heading", "font-medium", "tnum") }) {
            Icon(Icons.STAR, 14, "text-fg-warning")
            Text(MarketplaceRules.ratingLabel(avg))
            Span(attrs = { classes("text-body-subtle", "font-normal") }) { Text("(${count})") }
        }
    }
}

@Composable
fun VerifiedMark() {
    Badge(tr("Verified"), variant = BadgeVariant.Brand, pill = true, icon = Icons.BADGE_CHECK)
}

/** Five read-only stars for a score 1..5. */
@Composable
fun Stars(score: Int) {
    Span(attrs = { classes("inline-flex", "items-center", "gap-0.5"); attr("aria-label", tr("{0} out of 5 stars", score)); attr("role", "img") }) {
        (1..5).forEach { i -> Icon(Icons.STAR, 14, if (i <= score) "text-fg-warning" else "text-fg-disabled", strokeWidth = if (i <= score) 2.6 else 1.6) }
    }
}

/**
 * A provider in a list. [branchLine] is the address to show (the nearest branch when the caller shared a location).
 */
@Composable
fun ProviderCard(provider: PublicProvider, branchLine: String?, onOpen: () -> Unit) {
    Tilt(classes = "rounded-neu-base h-full", max = 5.0) {
        Div(attrs = {
            classes("h-full")
            style { property("cursor", "pointer") }
            attr("role", "link")
            attr("tabindex", "0")
            attr("aria-label", tr("Open {0}", provider.name))
            onClick { onOpen() }
            onKeyDown { if (it.key == "Enter") onOpen() }
        }) {
            Card(classes = "p-5 hover:shadow-neu-md transition-all h-full flex flex-col") {
                Div(attrs = { classes("flex", "items-start", "gap-4") }) {
                    Avatar(ApiConfig.publicFile(provider.image), provider.initials, AvatarSize.XL, AvatarShape.RoundedSquare)
                    Div(attrs = { classes("flex-1", "min-w-0") }) {
                        Div(attrs = { classes("flex", "items-center", "gap-2", "flex-wrap") }) {
                            P(attrs = { classes("font-semibold", "text-heading", "truncate", "text-base") }) { Text(provider.name) }
                            if (provider.verified) Icon(Icons.BADGE_CHECK, 16, "text-fg-brand", label = tr("Verified"))
                        }
                        Div(attrs = { classes("flex", "items-center", "flex-wrap", "gap-3", "mt-1", "text-sm", "text-body-subtle") }) {
                            RatingLine(provider.ratingAvg, provider.ratingCount)
                            Span(attrs = { classes("inline-flex", "items-center", "gap-1", "tnum") }) {
                                Icon(Icons.USERS, 14)
                                Text(trCount(provider.followersCount, "{0} follower", "{0} followers"))
                            }
                        }
                    }
                }
                if (provider.services.isNotEmpty()) {
                    Div(attrs = { classes("flex", "flex-wrap", "gap-1", "mt-3", "items-center") }) {
                        provider.services.take(3).forEach { s -> Badge(s.name, variant = BadgeVariant.Alternative, pill = true) }
                        if (provider.services.size > 3) Span(attrs = { classes("text-xs", "text-body-subtle") }) { Text(tr("+{0} more", provider.services.size - 3)) }
                    }
                }
                Div(attrs = { classes("flex-1") }) {}
                Div(attrs = { classes("flex", "items-center", "justify-between", "gap-3", "mt-4", "pt-3", "border-t", "border-default", "text-xs") }) {
                    Span(attrs = { classes("inline-flex", "items-center", "gap-1", "text-body-subtle", "min-w-0") }) {
                        Icon(Icons.MAP_PIN, 13)
                        Span(attrs = { classes("truncate") }) { Text(branchLine ?: tr("No branch listed")) }
                    }
                    if (provider.acceptingOrders) StatusPill(tr("Taking orders"), Tone.Success)
                    else StatusPill(tr("Not taking orders"), Tone.Neutral)
                }
            }
        }
    }
}

/**
 * A promotional offer. [onToggleSave] null hides the bookmark (e.g. own offers); [onOpenProvider] null hides the link.
 */
@Composable
fun OfferCard(
    offer: PromoOffer,
    busy: Boolean,
    onToggleSave: (() -> Unit)?,
    onOpenProvider: (() -> Unit)?
) {
    val ended = MarketplaceRules.ended(offer)
    Card(classes = "p-5 flex flex-col h-full") {
        Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
            Div(attrs = { classes("flex-1", "min-w-0") }) {
                P(attrs = { classes("font-semibold", "text-heading", "text-base", "break-words") }) { Text(offer.title) }
                if (offer.description.isNotBlank()) P(attrs = { classes("text-sm", "text-body", "mt-1", "break-words") }) { Text(offer.description) }
            }
            if (onToggleSave != null) {
                Button(attrs = {
                    classes(*classNames("icon-btn", "flex-shrink-0", if (offer.saved) "text-fg-brand bg-brand-softer" else null))
                    attr("type", "button")
                    attr("aria-pressed", offer.saved.toString())
                    val saveLabel = if (offer.saved) tr("Remove from saved offers") else tr("Save this offer")
                    attr("aria-label", saveLabel)
                    attr("title", saveLabel)
                    if (busy) attr("disabled", "")
                    onClick { if (!busy) onToggleSave() }
                }) { Icon(Icons.BOOKMARK, 18, strokeWidth = if (offer.saved) 2.8 else 2.0) }
            }
        }
        if (offer.services.isNotEmpty()) {
            Div(attrs = { classes("flex", "flex-wrap", "gap-1", "mt-3") }) {
                offer.services.take(4).forEach { s -> Badge(s.name, variant = BadgeVariant.Alternative, pill = true) }
            }
        }
        Div(attrs = { classes("flex-1") }) {}
        Div(attrs = { classes("flex", "items-center", "justify-between", "flex-wrap", "gap-2", "mt-4", "pt-3", "border-t", "border-default", "text-xs", "text-body-subtle") }) {
            if (ended) StatusPill(tr("Ended {0}", formatDate(offer.endDate)), Tone.Neutral)
            else Span(attrs = { classes("inline-flex", "items-center", "gap-1") }) {
                Icon(Icons.CALENDAR, 13); Text(if (offer.endDate != null) tr("Until {0}", formatDate(offer.endDate)) else tr("No end date"))
            }
            if (onOpenProvider != null && offer.providerName.isNotBlank()) {
                Button(attrs = {
                    classes("text-fg-brand", "font-semibold", "hover:underline", "inline-flex", "items-center", "gap-1", "min-h-8")
                    attr("type", "button")
                    style { property("background", "none"); property("border", "none"); property("cursor", "pointer") }
                    onClick { onOpenProvider() }
                }) { Text(offer.providerName); Icon(Icons.CHEVRON_RIGHT, 12) }
            }
        }
    }
}

/** Grid used for cards on every marketplace screen. */
const val CARD_GRID = "grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4"
