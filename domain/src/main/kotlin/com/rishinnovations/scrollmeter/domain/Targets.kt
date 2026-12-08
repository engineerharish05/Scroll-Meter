package com.rishinnovations.scrollmeter.domain

/**
 * The apps ScrollMeter watches. These view ids change when the apps update,
 * so they live in one place. Ids were taken from the open-source app Nudge.
 */
enum class Target(val packageName: String, val label: String, val playerIds: List<String>) {
    INSTAGRAM(
        "com.instagram.android",
        "Instagram Reels",
        listOf(
            "com.instagram.android:id/clips_viewer_view_pager",
            "com.instagram.android:id/clips_video_container",
            "com.instagram.android:id/clips_media_component",
        ),
    ),
    YOUTUBE(
        "com.google.android.youtube",
        "YouTube Shorts",
        listOf(
            "com.google.android.youtube:id/reel_recycler",
            "com.google.android.youtube:id/reel_player_page_container",
        ),
    );

    /**
     * True when [viewId] is a known player id, or looks like one. The apps rename ids between
     * versions, so ids made of the usual words still count (the full screen check guards false hits).
     */
    fun isPlayerId(viewId: String?): Boolean {
        if (viewId == null) return false
        if (viewId in playerIds) return true
        val name = viewId.substringAfter(":id/").lowercase()
        return fallbackWords.any { it in name } && skipWords.none { it in name }
    }

    private val fallbackWords: List<String>
        get() = if (this == INSTAGRAM) listOf("clips_viewer", "clips_video", "clips_media") else listOf("reel_", "shorts_")

    private val skipWords = listOf("shelf", "ad_", "thumbnail", "button", "tab", "chip", "header", "title")

    companion object {
        fun of(packageName: String?): Target? = entries.firstOrNull { it.packageName == packageName }
    }
}

/** A node counts as the player only if it is visible and nearly as tall as the window. */
fun isFullScreen(visible: Boolean, nodeHeight: Int, windowHeight: Int, share: Double = 0.8): Boolean =
    visible && windowHeight > 0 && nodeHeight >= windowHeight * share
