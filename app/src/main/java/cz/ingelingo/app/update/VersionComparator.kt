package cz.ingelingo.app.update

/** Compares semantic-like dot-separated application version strings. */
object VersionComparator {

    /**
     * Returns true when [remoteVersion] represents a strictly newer version than [currentVersion].
     * Leading 'v'/'V' prefixes and '-suffix'/'+' build metadata are stripped before numeric comparison.
     */
    fun isNewer(remoteVersion: String, currentVersion: String): Boolean {
        val remoteParts = parseParts(remoteVersion) ?: return false
        val currentParts = parseParts(currentVersion) ?: return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val remotePart = remoteParts.getOrElse(i) { 0 }
            val currentPart = currentParts.getOrElse(i) { 0 }
            if (remotePart != currentPart) {
                return remotePart > currentPart
            }
        }
        return false
    }

    /**
     * Compares development pre-release versions (e.g. "dev-0.7.0-dev.3" or "0.7.0-debug").
     * First compares base dot-separated numeric parts; if equal, compares the numeric `-dev.<N>` suffix
     * (treating `-debug` or missing suffix as dev build 0).
     */
    fun isNewerDev(remoteVersion: String, currentVersion: String): Boolean {
        val remoteParts = parseParts(remoteVersion) ?: return false
        val currentParts = parseParts(currentVersion) ?: return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val remotePart = remoteParts.getOrElse(i) { 0 }
            val currentPart = currentParts.getOrElse(i) { 0 }
            if (remotePart != currentPart) {
                return remotePart > currentPart
            }
        }
        return parseDevBuildNumber(remoteVersion) > parseDevBuildNumber(currentVersion)
    }

    private fun parseParts(raw: String): List<Int>? {
        val cleaned = raw.trim()
            .removePrefix("dev-")
            .removePrefix("DEV-")
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
            .trim()
        if (cleaned.isEmpty()) return null
        val segments = cleaned.split('.')
        val numbers = ArrayList<Int>(segments.size)
        for (segment in segments) {
            val num = segment.toIntOrNull() ?: return null
            if (num < 0) return null
            numbers.add(num)
        }
        return numbers
    }

    private fun parseDevBuildNumber(raw: String): Int {
        val match = Regex("""(?:^|[-.])dev\.(\d+)(?:$|[+-])""", RegexOption.IGNORE_CASE).find(raw.trim())
        return match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }
}
