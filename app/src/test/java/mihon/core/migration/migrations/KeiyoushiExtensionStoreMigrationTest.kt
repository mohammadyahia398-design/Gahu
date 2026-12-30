package mihon.core.migration.migrations

import mihon.domain.extension.model.ExtensionStore
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class KeiyoushiExtensionStoreMigrationTest {

    @Test
    fun defaultRepositoryUsesTheVerifiedOfficialIndexAndFingerprint() {
        assertEquals(
            "https://raw.githubusercontent.com/keiyoushi/extensions/repo/index.pb",
            KEIYOUSHI_INDEX_URL,
        )
        assertEquals(
            "9add655a78e96c4ec7a53ef89dccb557cb5d767489fac5e785d671a5a75d4da2",
            KEIYOUSHI_SIGNING_KEY,
        )
    }
}
