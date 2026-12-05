---
name: gahu-ui-ux-pro-max
description: Apply UI/UX Pro Max design intelligence to Gahu's native Android UI. Use when creating, refactoring, reviewing, or polishing Compose screens, navigation, spacing, motion, cards, themes, and responsive layouts.
---

# Gahu UI/UX Pro Max

Use the upstream [UI/UX Pro Max design intelligence](https://github.com/nextlevelbuilder/ui-ux-pro-max-skill) as the design-review reference, then translate every recommendation into native Kotlin and Jetpack Compose. This project-specific skill is the implementation contract for Gahu.

## Non-negotiable platform rules

- Android native UI only: Kotlin + Jetpack Compose.
- Reuse the current project architecture, Material 3, navigation, icons, and image-loading stack.
- Do not add web views, React components, CSS systems, or new UI dependencies for visual effects.
- Preserve all existing ViewModels, state flows, event buses, navigation routes, selection behavior, and accessibility semantics unless the task explicitly changes them.
- Do not replace real data with mock content or remove existing actions to simplify a redesign.

## Gahu brand

- Primary crimson: `#E01A4F`.
- Sky blue: `#4C8DF1`.
- Deep charcoal: `#1A1A1A`.
- Soft white: `#F2F2F2`.
- Crimson leads the identity. Sky blue supports visual composition and informational emphasis. Charcoal and soft white build dark/light surfaces.
- Use semantic `MaterialTheme.colorScheme` roles, never scatter raw hex values through screen composables.
- Apply the 60/30/10 balance as a visual guide; it is not a rigid quota on every screen.

## Layout and spacing

Use `GahuDesignTokens` as the single source for shared geometry:
- 4, 8, 12, 16, 24, and 32dp spacing rhythm.
- 20dp page horizontal inset.
- 16dp component spacing and 24dp section spacing.
- 16dp standard card corners; 24dp feature-card corners.
- At least 48dp touch targets.
- Respect status/navigation bars, display cutouts, gesture insets, RTL, font scaling, landscape, and tablet layouts.
- Do not compress layouts to fit more content. Establish hierarchy with spacing, typography, surface layers, and alignment.

## Visual quality

- Avoid flat, single-plane layouts. Build depth with tonal surface layers, restrained elevation, subtle borders, and carefully grouped cards.
- Keep manga covers and artwork dominant and unobstructed.
- Use gradients only when they support the crimson/sky-blue brand and remain restrained.
- Use one consistent icon family and no emoji as interface icons.
- Keep primary actions visually distinct; secondary actions remain quieter.
- Use badges only for actionable counts or meaningful status.

## Motion and interaction

- Motion must explain navigation, selection, loading, or feedback.
- Prefer short spring/opacity/scale transitions; keep them interruptible and respect system animation settings.
- Provide visible pressed, selected, disabled, loading, and empty states.
- Preserve predictable back behavior and tab reselection behavior.
- Avoid decorative particles, sparkles, and large layout-shifting animations.

## Required review before delivery

1. Check dark and light themes.
2. Check Arabic RTL and English LTR.
3. Check compact and large phones, tablet/rail, and landscape.
4. Verify safe insets, 48dp touch targets, text contrast, content descriptions, and dynamic text scaling.
5. Confirm existing tab routes, badges, search events, download shortcuts, and state restoration still work.
6. Run the repository's required Gradle checks in GitHub Actions. Never claim success until the run reports success.
7. Do not merge to `main` without explicit user approval.
