package eu.kanade.presentation.theme

import androidx.compose.ui.unit.dp

/**
 * Shared geometry, spacing, and motion values for Gahu's native Compose UI.
 *
 * Keep screen layouts on this 4dp rhythm; semantic colors stay in MaterialTheme.
 */
internal object GahuDesignTokens {
    val spaceXs = 4.dp
    val spaceSm = 8.dp
    val spaceMd = 12.dp
    val spaceLg = 16.dp
    val spaceXl = 24.dp
    val space2Xl = 32.dp
    val pageHorizontalInset = 20.dp
    val pageVerticalInset = 16.dp
    val sectionSpacing = 24.dp
    val componentSpacing = 16.dp
    val itemSpacing = 12.dp
    val navigationItemSpacing = 8.dp
    val navigationItemHorizontalInset = 4.dp
    val navigationElevation = 3.dp
    val touchTargetSize = 48.dp

    val cardCornerRadius = 16.dp
    val cardContentInset = 8.dp
    val featuredCardCornerRadius = 24.dp

    val pressedCardScale = 0.975f
    val selectedNavigationIconScale = 1.08f
    val pressSpringStiffness = 700f
    val navigationSpringStiffness = 520f
}
