package com.health.openscale.core.update

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdateManifestTest {
    private val packageName = "com.health.openscale.debug"
    private val manifest = AppUpdateManifest(1797313035, 32_000_000, "a".repeat(64))

    @Test
    fun thePublishedMetadataCanBeStoredWithADownload() {
        assertThat(AppUpdateManifest.decode(manifest.encode(packageName), packageName)).isEqualTo(manifest)
    }

    @Test
    fun rejectsTheWrongPackageAndUnusableDownloadMetadata() {
        for (invalid in listOf(
            manifest.encode("com.health.openscale"),
            manifest.copy(version = 0).encode(packageName),
            manifest.copy(size = AppUpdateManifest.MAX_APK_BYTES + 1).encode(packageName),
            manifest.copy(sha256 = "abc").encode(packageName),
            "{",
        )) {
            assertThrows(InvalidAppUpdate::class.java) { AppUpdateManifest.decode(invalid, packageName) }
        }
    }
}
