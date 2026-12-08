package org.sensorlight.app.update

object VersionComparator {

    fun normalize(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    fun parseParts(raw: String): List<Int> {
        val core = normalize(raw).substringBefore('-').substringBefore('+')
        if (core.isBlank()) return listOf(0)
        return core.split('.').map { part ->
            part.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    fun isNewer(remoteVersion: String, currentVersion: String): Boolean {
        val remote = parseParts(remoteVersion)
        val current = parseParts(currentVersion)
        val maxLen = maxOf(remote.size, current.size)
        for (i in 0 until maxLen) {
            val r = remote.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }
}
