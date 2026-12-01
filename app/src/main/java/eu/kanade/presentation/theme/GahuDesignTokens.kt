package eu.kanade.presentation.theme

import androidx.compose.ui.unit.dp

/**
 * Gahu's native Compose design tokens.
 *
 * Palette colors remain sourced from MaterialTheme.colorScheme so light/dark
 * themes and accessible foreground colors stay coordinated.
 */
internal object GahuDesignTokens {
    val cardCornerRadius = 14.dp
    val cardContentInset = 5.dp

    const val pressedCardScale = 0.975f
    const val selectedNavigationIconScale = 1.12f
    const val pressSpringStiffness = 700f
    const val navigationSpringStiffness = 520f
}
