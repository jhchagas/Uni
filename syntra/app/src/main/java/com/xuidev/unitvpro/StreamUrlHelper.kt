package com.xuidev.unitvpro

import android.net.Uri
import java.util.LinkedHashSet

object StreamUrlHelper {

    fun buildLiveCandidates(dns: String, user: String, pass: String, streamId: Int): List<String> {
        val base = dns.trimEnd('/')
        val candidates = linkedSetOf(
            "$base/live/$user/$pass/$streamId.ts",
            "$base/live/$user/$pass/$streamId.m3u8",
            "$base/live/$user/$pass/$streamId/index.m3u8",
            "$base/live/$user/$pass/$streamId.mpd"
        )
        return candidates.toList()
    }

    fun buildVodCandidates(primaryUrl: String, preferredContainer: String? = null): List<String> {
        if (primaryUrl.isBlank()) return emptyList()
        val candidates = LinkedHashSet<String>()
        candidates.add(primaryUrl)

        val uri = Uri.parse(primaryUrl)
        val url = uri.toString()
        val lastSegment = uri.lastPathSegment ?: return candidates.toList()
        val dot = lastSegment.lastIndexOf('.')
        if (dot <= 0) return candidates.toList()

        val stem = url.removeSuffix(lastSegment) + lastSegment.substring(0, dot)
        val preferred = preferredContainer?.trim()?.lowercase().orEmpty()
        val extensions = linkedSetOf<String>()
        if (preferred.isNotEmpty()) extensions.add(preferred)
        extensions.addAll(listOf("mp4", "mkv", "avi", "ts", "m3u8"))

        for (ext in extensions) {
            candidates.add("$stem.$ext")
        }
        return candidates.toList()
    }
}
