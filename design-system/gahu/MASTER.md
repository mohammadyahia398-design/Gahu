# Gahu — Crimson Pulse Design System

This document is the project-side implementation contract for the visual direction approved for Gahu.

## Source references

- [UI/UX Pro Max](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill): design hierarchy, mobile-first layout, accessibility, typography, semantic tokens, and interaction quality.
- [UI Moments](https://github.com/guanmo-ai/ui-moments): interaction references for press feedback, animated selection, pull-to-refresh, progress feedback, and state transitions.

These projects are design references, not Android runtime dependencies. Gahu is implemented natively with Kotlin and Jetpack Compose; web demos are translated into native Compose behavior rather than embedded in the APK.

## Brand primitives

| Token | Value | Use |
|---|---|---|
| Crimson | `#E01A4F` | Main brand color, primary actions, active emphasis |
| Sky blue | `#4C8DF1` | Secondary visual design, information, and supporting accents |
| Deep charcoal | `#1A1A1A` | Dark backgrounds and layered dark surfaces |
| Soft white | `#F2F2F2` | Light backgrounds, cards, and dark-theme foreground |

## Semantic color rules

- Components must read colors from `MaterialTheme.colorScheme`, not add isolated hard-coded hex values.
- Crimson is the primary action color; do not spread it across every icon, label, or manga cover.
- Electric blue is reserved for secondary emphasis and information.
- Preserve manga cover artwork exactly as supplied by the source.
- Keep dark and light surfaces distinct enough to establish hierarchy without harsh contrast.

## Layout and typography

- Prefer a clear title → supporting information → content hierarchy.
- Use the shared 4dp spacing scale in `GahuDesignTokens`: 4, 8, 12, 16, 24, and 32dp; use 20dp page gutters and 24dp section spacing.
- Use 16dp standard cards and 24dp feature cards. Avoid arbitrary one-off padding values.
- Apply the 60/30/10 color balance as a visual guideline, not a rigid per-screen quota; crimson remains the brand lead, sky blue supports visual design, and charcoal/soft white establish surfaces.
- Keep touch targets comfortably tappable and retain descriptive content labels.
- Avoid dense decoration, excessive badges, noisy gradients, and tiny body text.
- Keep manga artwork visually dominant; do not place decorative overlays over the artwork unless the existing component already provides a functional control.

## Motion language

- Motion must explain state changes, not decorate empty space.
- Use short spring-based feedback for press and selection.
- Keep transitions calm and interruptible; do not use particle or sparkle effects.
- Prefer scale/opacity/position feedback over layout reflow.
- Compose animation APIs are used so Android's system animation scale remains respected.

## Native implementation map

| Area | Implementation |
|---|---|
| Palette and light/dark schemes | `presentation/theme/colorscheme/TachiyomiColorScheme.kt` |
| Shared geometry and motion tokens | `presentation/theme/GahuDesignTokens.kt` |
| Bottom navigation selection motion and adaptive suite | `tachiyomi/ui/home/HomeScreen.kt` |
| Manga card surface and press feedback | `presentation/library/components/CommonMangaItem.kt` |
| Library toolbar and category navigation | `presentation/library/components/LibraryToolbar.kt`, `LibraryTabs.kt` |

## Quality gate

Before merging to `main`, the design branch must pass the repository's required Gradle verification and the full app build. A successful compilation alone does not prove the UI is visually complete; verify the generated APK on-device and inspect Library, Browse, Manga Details, Reader, and Settings.


## Reference repositories

- [UI/UX Pro Max](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill): design intelligence and UX review rules, adapted to native Compose.
- [Now in Android](https://github.com/android/nowinandroid): adaptive navigation, Material 3 composition, and production Android patterns.
- [Official Compose samples](https://github.com/android/compose-samples): custom design systems, animation, and responsive UI examples.
- [RikkaUI](https://github.com/rainxchzed/RikkaUi): component anatomy, spacing presets, and visual treatment ideas. Use as a reference only; do not add it as a runtime dependency.

Reference projects are not copied wholesale. Rebuild selected patterns with the libraries already present in Gahu, and preserve existing business logic and navigation events.
