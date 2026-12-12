package cz.ingelingo.app.update

import org.junit.Assert.assertFalse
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
}
