package eu.kanade.tachiyomi.data.export

enum class ChapterExportFormat(val extension: String, val mimeType: String) {
    ZIP("zip", "application/zip"),
    PDF("pdf", "application/pdf"),
}
