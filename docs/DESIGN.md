# WaDii web — design language ("Plate & Ticket")

WaDii is a cash-only automotive-services marketplace in Egypt. Three very different people use the same app:

| Who | Device / context | What the UI must do |
|---|---|---|
| Customer (car owner) | Phone, outdoors, one hand, often Arabic | Big touch targets, one clear action per screen, prices and deadlines readable at a glance |
| Provider (workshop owner) | Phone in the workshop, laptop at the counter | Dense operational lists, fast offer composing, numbers aligned |
| Admin (SUPER / SUPPORT / FINANCE / CONTENT) | Desktop | Data-dense tables, filters, audit trails, no decoration |

The old UI (yellow / Barlow / neumorphic cards / Tailwind CDN) is gone. Nothing here reuses it.

## 1. Concept

Two objects from the real world of Egyptian car service give the language its shapes:

1. **The licence plate.** Egyptian plates are a white body with a coloured top band; the band colour tells you
   the vehicle class (light blue = private, orange = taxi, red = trucks/official, green = diplomatic).
   WaDii uses the plate as its one memorable element:
   - every vehicle is shown as a plate chip (`.plate`, band + label), never a generic icon card;
   - the **mode** you are in (Customer / Provider / Seller / Admin) is the band colour of the header plate and
     a 4px band across the top of the app. Switching mode recolours the band — you always know which hat you wear.
2. **The workshop job ticket.** Lists are tickets torn from one pad, not floating cards: full-width rows separated by
   hairlines; a small square status lamp at the start of each row takes the row's status tone (like a dashboard warning light). The lamp encodes information;
   it is always paired with a text tag, and it is not decoration.

Everything else is quiet: one typeface, flat white sheets on a cool grey floor, no gradients, no glass, no shadows
except under overlays.

## 2. Colour tokens (CSS custom properties in `resources/wadii.css`)

| Token | Hex | Use | Contrast |
|---|---|---|---|
| `--ink` | `#17232B` | Text, plate borders | 15.3:1 on `--sheet` |
| `--ink-2` | `#4D5D66` | Secondary text, labels | 6.6:1 on `--sheet` |
| `--floor` | `#EEF1F0` | Page background (cool workshop floor) | — |
| `--sheet` | `#FFFFFF` | Sections, inputs, tables | — |
| `--line` | `#D3DAD8` | Hairlines, input borders (inputs use `--line-strong` `#9AA7A4`, 3:1) | — |
| `--action` | `#1B5E96` | Primary buttons, links, focus ring | 7.0:1 white on it |
| `--band-customer` | `#6DB0DD` | Customer mode band (private plate blue) | band only |
| `--band-provider` | `#E58A2E` | Provider mode band (taxi orange) | band only |
| `--band-seller` | `#3E9A6C` | Seller mode band (green plate) | band only |
| `--band-admin` | `#C2362F` | Admin console band (official red) | band only |
| `--ok` | `#1F7346` | Success text / stripe | 5.9:1 |
| `--warn` | `#9A5B00` | Countdown, due, attention | 5.4:1 |
| `--bad` | `#B42318` | Errors, destructive | 6.5:1 |
| `--info` | `#1B5E96` | Neutral-informative stripe | 7.0:1 |

Each tone has a pale tint (`--ok-bg`, `--warn-bg`, `--bad-bg`, `--info-bg`, `--muted-bg`) used only behind tags and
alerts (alerts get a 1px outline in the tone, never a one-sided accent bar). Band colours never carry text (contrast is too low for small text); they are surfaces only.

## 3. Type

**Readex Pro** (Google Fonts, Latin + Arabic in one family, designed for Arabic UI) for everything, so English and
Arabic share metrics and the mode switch never reflows. Numbers use `font-variant-numeric: tabular-nums` (`.num`)
so prices line up in offer comparisons and ledgers. No all-caps labels, no monospace labels, no italics.

Scale (minor third, 16px base):

| Token | Size / line-height | Weight | Use |
|---|---|---|---|
| `--t-xs` | 12 / 16 | 500 | Meta lines, table captions |
| `--t-sm` | 14 / 20 | 400 | Secondary text, table cells (admin) |
| `--t-md` | 16 / 24 | 400 | Body, inputs (16px prevents iOS zoom) |
| `--t-lg` | 19 / 26 | 600 | Section titles |
| `--t-xl` | 23 / 30 | 600 | Page titles |
| `--t-2xl` | 28 / 34 | 600 | Key numbers (totals, metrics) |

Line length of prose is capped at 68ch (`.prose`).

## 4. Space, shape, elevation

- Spacing scale (px): 4, 8, 12, 16, 24, 32, 48 (`--s1`…`--s7`). Page gutter 16 on phones, 24 on tablets, 32 on desktop.
- Radius is hierarchical, not uniform: page sections 10px, buttons / inputs 8px, tags 4px, plate 6px, table 0.
- Elevation: none in the page. Dialogs and the toast get one shadow (`--lift`). Borders do the separation work.
- Touch targets ≥ 44×44px (buttons 44px tall, 48px on primary mobile actions; bottom tabs 64px).

## 5. Layout

```
Phone (<900px)                         Desktop (≥900px)
┌──────────────────────────┐           ┌────────┬────────────────────────────┐
│▇▇▇▇ mode band (4px) ▇▇▇▇▇│           │▇ band ▇│▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇▇│
│ [plate: Customer]  🔔 ☰ │           │ WaDii  │ Page title          actions │
├──────────────────────────┤           │ plate  │                            │
│ Page title               │           │ nav    │ content (max 1120px,       │
│ content                  │           │ nav    │ admin: full width)         │
│ ticket rows …            │           │ …      │                            │
├──────────────────────────┤           │ mode   │                            │
│ tab  tab  tab  tab  more │           │ switch │                            │
└──────────────────────────┘           └────────┴────────────────────────────┘
```

Content is start-aligned (left in English, right in Arabic). The rail sits on the inline-start side and flips in RTL
automatically because every rule uses logical properties (`margin-inline-start`, `inset-inline-start`, …).

## 6. Components (Kotlin in `ui/`, CSS in `resources/wadii.css`)

| Component | Notes |
|---|---|
| `Plate(label, band)` | The signature chip: white body, 2px ink border, coloured top band. Vehicles and the mode badge |
| `Ticket(tone, onClick)` | A list row with a square status lamp at its start (tone colour, paired with a text Tag). Lists are `TicketList { … }` |
| `Sheet(title)` | A flat white section with a 1px border; page sections only, never nested |
| `Tag(label, tone)` | Square-ish status tag (radius 4, tint background, toned text). Not a pill |
| `Btn` (`Primary`, `Secondary`, `Quiet`, `Danger`) | One Primary per view. Loading state keeps the width and shows a bar |
| `Field`, `Area`, `Select`, `Check`, `Toggle`, `MoneyField`, `DateTimeField` | Visible `<label>` always; error text under the field linked with `aria-describedby` |
| `Dialog` | Real `role="dialog"`, `aria-modal`, focus moved in, Esc closes, focus returned. Bottom sheet on phones |
| `Confirm` | Dialog wrapper for irreversible / money actions |
| `Track(steps, current)` | Execution status as a road: segments filled up to the current step |
| `CashStrip(status, …)` | Cash collection on its own dashed strip: "reported as collected", never "paid" |
| `Countdown(until)` | Amber text that turns red under 1 hour; `aria-live="off"` (no announcements every tick) |
| `PriceBreakdown(pricing)` | Server numbers only, tabular, totals ruled off |
| `Table(cols)` | Admin: sticky header, zebra-free, hairline rows, right-aligned numbers, horizontal scroll inside its box |
| `StateView` / `Empty` / `ErrorBox` / `Skeleton` | Every screen has loading, empty, error (+ retry) and success |
| `PrivateImage(key)` | Fetches `/files/{key}` with the bearer token into an object URL; never a plain `<img src>` |
| `Toast` | Bottom-centre on phones, bottom-end on desktop; `role="status"` |

## 7. Motion

Motion only answers an action:
- dialog / sheet open: 160ms opacity + 8px rise (sheet: slide up 220ms), close 120ms;
- toast: 200ms slide;
- loading button: an indeterminate 2px bar along its bottom edge;
- the mode band recolours with a 240ms colour transition when the mode changes (the one orchestrated moment).

No page-load entrances, no hover lifts, no fade-ups. `@media (prefers-reduced-motion: reduce)` sets every
duration to ~0 and removes the indeterminate bar's movement.

## 8. Accessibility

- Every input has a visible `<label for>`; errors are linked with `aria-describedby` and announced via `aria-invalid`.
- Focus ring: 3px `--action` outline with 2px offset on every interactive element (`:focus-visible`).
- Dialogs trap focus loosely (focus moved into the dialog, Esc closes, focus restored to the opener).
- Status is never colour-only: tags always carry text; ticket lamps accompany a text tag.
- `<html lang dir>` follow the language; layout uses logical CSS properties so RTL needs no special cases.
- Contrast: all text tokens ≥ 4.5:1 on their backgrounds (table in §2).

## 9. Copy rules

Sentence case, plain verbs, the action name is the result name ("Accept offer" → "Offer accepted").
Cash wording never implies WaDii verified money: "Reported as collected", "Customer confirmed the cash", "Self-reported".
Errors say what happened and what to do; empty states invite the next action.
