package com.petouha.xilek.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A version of Xilek published on GitHub. */
data class Release(val version: String, val url: String, val bytes: Long, val sha256: String)

@Serializable
private data class GitHubRelease(@SerialName("tag_name") val tag: String, val assets: List<Asset>) {
    @Serializable
    data class Asset(val name: String, val size: Long, val digest: String, @SerialName("browser_download_url") val url: String)
}

private val json = Json { ignoreUnknownKeys = true }

/** The release GitHub describes in [answer], or null if [current] is already that version or a later one. */
fun newerRelease(answer: String, current: String): Release? {
    val latest = json.decodeFromString<GitHubRelease>(answer)
    val version = latest.tag.removePrefix("v")
    if (!isNewer(version, current)) return null
    val apk = latest.assets.first { it.name.endsWith(".apk") }
    return Release(version, apk.url, apk.size, apk.digest.removePrefix("sha256:"))
}

/** Number by number: as texts, "0.10" would come before "0.9". */
fun isNewer(version: String, than: String): Boolean {
    val new = version.split('.').map(String::toInt)
    val old = than.split('.').map(String::toInt)
    for (i in 0 until maxOf(new.size, old.size)) {
        val gap = new.getOrElse(i) { 0 } - old.getOrElse(i) { 0 }
        if (gap != 0) return gap > 0
    }
    return false
}
