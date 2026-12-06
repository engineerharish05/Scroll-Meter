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

    companion object {
        fun of(packageName: String?): Target? = entries.firstOrNull { it.packageName == packageName }
    }
}

/** A node counts as the player only if it is visible and nearly as tall as the window. */
fun isFullScreen(visible: Boolean, nodeHeight: Int, windowHeight: Int): Boolean =
    visible && windowHeight > 0 && nodeHeight >= windowHeight * 0.8
