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

    val pressedCardScale = 0.975f
    val selectedNavigationIconScale = 1.12f
    val pressSpringStiffness = 700f
    val navigationSpringStiffness = 520f
}
