# Mister Wind / 米斯特温德 — Cross-platform design system

## Product

A local-first, calm planning workspace for people who want a visual weekly plan without the density of enterprise task managers. The primary experience combines week navigation, daily focus, categorized tasks, inbox capture, reflection, and completion review. Phone and desktop share the same mental model; desktop exposes a wider comparison layout and editable calendar widget.

## Visual direction

Light journal paper with a subtle dot grid. The atmosphere is quiet, tactile, and spacious rather than childish or skeuomorphic. Use warm ivory cards over an extremely pale blue-lilac canvas. Keep ornament restrained: one soft shadow, large rounded corners, tiny paper-like dot texture, and muted macaron accents.

## Color tokens

- Canvas: `#F2F4FB`
- Canvas lilac tint: `#F4F1FA`
- Paper: `#FFFDF8`
- Paper raised: `#FFFFFF`
- Dot grid: `#D8D8D2` at 44–55% opacity
- Ink: `#252B2A`
- Ink secondary: `#67706D`
- Ink quiet: `#9AA19E`
- Border: `#E7E6DE`
- Mint: `#CFE7D4`; mint strong/current day: `#5D9874`
- Pink: `#F4D6DA`
- Blue: `#D6E5F4`
- Yellow: `#F4E6B7`
- Lilac: `#DED8F0`
- Danger: `#C77878`

Only use these colors. No saturated violet gradients, pure black, or stark cool-white task panels.

## Typography

- UI: system sans-serif (`SF Pro`, `Inter`, `HarmonyOS Sans`, `Noto Sans SC`, fallback sans-serif).
- Display: same family, 700–800 weight, compact tracking.
- Reflection/handwritten note: `Kaiti SC`, `STKaiti`, or platform cursive fallback, used only in the daily review body.
- Desktop title 28–32; phone title 24–28; section title 16–18; body 14–15; captions 11–12.

## Geometry and spacing

- 4px base grid; primary gaps 8/12/16/20/24/32.
- Main paper card radius 28px desktop, 22px phone.
- Inner cards radius 18–20px; chips 10–12px; circular controls are fully round.
- Desktop max workspace 1440px with 24–36px canvas padding.
- Phone uses 14–16px edge padding and a bottom navigation bar.

## Elevation

- Paper shadow: `0 12px 40px rgba(75, 82, 110, .09)`.
- Floating control: `0 6px 18px rgba(75, 82, 110, .12)`.
- Do not stack multiple heavy shadows.

## Dot grid

Paper surface only. Use evenly spaced 1–1.5px dots on an 18–22px square grid. Keep contrast low enough that text remains dominant. Never place the grid on opaque mint/pink/blue/yellow cards.

## Core components

### Week calendar
Horizontal seven-day row. Header reads the current month plus “今天”, with circular previous/next arrows. Current day uses a solid `#5D9874` circle with white text. Other dates are gray; selected-but-not-today may use a thin mint ring.

### Daily focus / review
Pale mint rounded panel. Focus mode supports one to three pinned items and the placeholder “今天最想完成什么？”. Review mode uses the handwriting fallback. Trailing controls include a small sparkle/snowflake glyph and close button.

### Category label
Rounded rectangular macaron block with an ordinal and name, e.g. “1. 工作”. Default mapping: work pink, drawing blue, startup yellow, leisure mint. Label remains compact and never becomes a full-width banner.

### Task row
No enclosing border. 44–48px minimum row height; hollow 20px circle at left; one-line ellipsized title; quiet metadata/trailing drag handle. Completion animates with check fill, strikethrough, 12–20px horizontal slide, and fade into the completed column/list over 220–300ms.

### Inbox
Independent panel on desktop; collapsible section on phone. Envelope icon, item count, chevron, inline quick-entry field. Items can be long-pressed and dragged into categories.

### Navigation
Desktop uses a compact left rail or top-left menu cluster with search, flag, more, and primary destinations. Phone uses a light bottom bar with four destinations and one emphasized capture action.

## Responsive behavior

- `< 720px`: single-column phone layout; daily focus/review uses tabs; inbox and completed sections collapse; horizontal week gesture changes weeks.
- `720–1099px`: tablet two-column task/inbox layout; focus and review may sit side-by-side.
- `>= 1100px`: desktop three-zone shell: compact navigation rail, central paper workspace, right inbox/insights sidebar. Main task area can compare completed on the left and pending on the right.

## Motion and interaction

- Standard ease-out, 180–240ms.
- Task completion: spring-light lateral movement then settle into completed list, total under 320ms.
- Dragging: long-press scale 1.02, soft shadow, destination tint. Support reorder within a category and inbox-to-category transfer.
- Week change: restrained 16–24px horizontal slide; respect reduced-motion settings.
- Avoid decorative looping animation.

## Free feature policy

Every product feature is free on phone and desktop. Do not show subscriptions, membership tiers, premium labels, feature locks, paywalls, upgrade calls to action, or upsell teasers anywhere in the interface. Time blocking, timeline scheduling, cloud sync, statistics, widgets, search, priority planning, and all future functions are fully enabled core features.

## Timeline scheduling

- Provide a concrete vertical day timeline with an all-day area, a 24-hour scale, a clear current-time line, and 15-minute snapping. Users may switch the visible scale between 15, 30, and 60 minutes.
- Inbox tasks can be long-pressed or grabbed and dragged onto a time slot. A tinted ghost preview shows the snapped start time and duration; dropping converts the inbox item into a scheduled Todo and removes it from the inbox.
- Scheduled blocks use category macaron colors and show title, start/end time, completion control, and subtle top/bottom resize handles. Dragging the body reschedules the block; dragging either handle changes its duration.
- During dragging and resizing, support edge auto-scroll, collision warnings, cross-day confirmation, haptic cues on phone, and an undo toast. Removing a block from the timeline returns the task to the inbox instead of deleting it.
- Phone uses a single-day vertical timeline with a collapsible bottom-sheet inbox and touch targets at least 44px. Desktop uses an inbox/timeline/inspector workspace and supports mouse, trackpad, and keyboard editing.
- Android and desktop share the same offline-first schedule fields: `taskId`, `startAt`, `endAt`, `timezone`, `version`, `updatedAt`, and `deletedAt`. Save optimistically to SQLite, enqueue sync operations, show quiet sync state, and provide conflict recovery without blocking editing.

## Required views

1. Today dashboard with week calendar, focus/review, categories, pending/completed comparison, inbox, and plan/completion summary.
2. Fully enabled timeline/time-block day view with inbox-to-time drag, block move, and duration resize on phone and desktop.
3. Four-quadrant priority board with drag sorting.
4. Search overlay across tasks, notes, and dates.
5. Monthly/yearly statistics dashboard.
6. Sync/account settings and conflict status.
7. Desktop editable calendar widget configuration.

## Platform architecture intent

Use a shared Flutter presentation/domain layer for Android, iOS, HarmonyOS-compatible builds, Windows, macOS, and Linux where supported. Persist tasks in SQLite through a repository abstraction, manage reactive state with Riverpod/Bloc, and place notifications, sync, and widgets behind platform adapters. Native widget extensions remain platform-specific but consume the shared task schema and sync service.
