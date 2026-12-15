package cz.ingelingo.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun detectsNewerPatchAndMinorVersions() {
        assertTrue(VersionComparator.isNewer("0.1.1", "0.1.0"))
        assertTrue(VersionComparator.isNewer("v0.2.0", "0.1.9"))
        assertTrue(VersionComparator.isNewer("V1.0.0", "0.9.9"))
        assertTrue(VersionComparator.isNewer("1.0.1", "1.0"))
    }

    @Test
    fun returnsFalseForEqualOrOlderVersions() {
        assertFalse(VersionComparator.isNewer("0.1.0", "0.1.0"))
        assertFalse(VersionComparator.isNewer("v0.1.0", "0.1.0"))
        assertFalse(VersionComparator.isNewer("0.1.0", "0.1.1"))
        assertFalse(VersionComparator.isNewer("1.0", "1.0.0"))
    }

    @Test
    fun handlesPreReleaseSuffixesAndInvalidStrings() {
        assertTrue(VersionComparator.isNewer("0.1.2-rc1", "0.1.1"))
        assertFalse(VersionComparator.isNewer("0.1.1-beta", "0.1.1"))
        assertFalse(VersionComparator.isNewer("", "0.1.0"))
        assertFalse(VersionComparator.isNewer("invalid", "0.1.0"))
    }

    @Test
    fun comparesDevPreReleaseVersionsAndDebugSuffixes() {
        assertTrue(VersionComparator.isNewerDev("0.7.0-dev.1", "0.7.0-debug"))
        assertTrue(VersionComparator.isNewerDev("dev-0.7.0-dev.2", "0.7.0-dev.1"))
        assertTrue(VersionComparator.isNewerDev("0.7.1-dev.1", "0.7.0-dev.9"))
        assertFalse(VersionComparator.isNewerDev("0.7.0-dev.2", "0.7.0-dev.2"))
        assertFalse(VersionComparator.isNewerDev("0.7.0-dev.1", "0.7.0-dev.2"))
        assertFalse(VersionComparator.isNewerDev("0.6.9-dev.5", "0.7.0-debug"))
    }

    @Test
    fun parsesLatestDevPreReleaseAndPrefersDebugApkAsset() {
        val sampleJson = """
            [
              {
                "tag_name": "v0.7.0",
                "draft": false,
                "prerelease": false,
                "body": "Prod",
                "assets": [
                  { "name": "IngeLingo-v0.7.0.apk", "browser_download_url": "https://example.com/prod.apk", "size": 100 }
                ]
              },
              {
                "tag_name": "dev-0.7.0-dev.1",
                "draft": false,
                "prerelease": true,
                "body": "First dev",
                "assets": [
                  { "name": "IngeLingo-debug-dev-0.7.0-dev.1.apk", "browser_download_url": "https://example.com/dev1.apk", "size": 200 }
                ]
              },
              {
                "tag_name": "dev-0.7.0-dev.3",
                "draft": false,
                "prerelease": true,
                "body": "Third dev",
                "assets": [
                  { "name": "other.apk", "browser_download_url": "https://example.com/other.apk", "size": 50 },
                  { "name": "IngeLingo-debug-dev-0.7.0-dev.3.apk", "browser_download_url": "https://example.com/dev3.apk", "size": 300 }
                ]
              },
              {
                "tag_name": "dev-0.7.0-dev.9",
                "draft": true,
                "prerelease": true,
                "body": "Draft",
                "assets": [
                  { "name": "IngeLingo-debug-dev-0.7.0-dev.9.apk", "browser_download_url": "https://example.com/dev9.apk", "size": 400 }
                ]
              }
            ]
        """.trimIndent()
        val parsed = GitHubUpdateClient().parseDebugPreReleaseListJson(sampleJson)
        assertNotNull(parsed)
        assertEquals("0.7.0-dev.3", parsed!!.versionName)
        assertEquals("dev-0.7.0-dev.3", parsed.tagName)
        assertEquals("https://example.com/dev3.apk", parsed.apkDownloadUrl)
        assertEquals(300L, parsed.apkSizeBytes)
    }
}
