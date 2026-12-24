package eu.kanade.tachiyomi.util

import tachiyomi.domain.manga.model.Manga

private val HENTAI_CONTENT_TAGS = setOf("hentai", "adult", "18+", "18plus")

/**
 * Uses explicit adult-content genre tags only. Ecchi and other adjacent genres are intentionally excluded.
 */
fun Manga.isHentaiContent(): Boolean = genre.orEmpty().any { rawTag ->
    rawTag.split(',', '/', '|', ';').any { part ->
        val tag = part.trim().lowercase().replace(Regex("[^a-z0-9+]"), "")
        tag in HENTAI_CONTENT_TAGS
    }
}
