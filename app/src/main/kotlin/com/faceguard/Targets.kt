package com.faceguard

data class AppGroup(val id: String, val name: String, val packages: Set<String>)

/** The apps FaceGuard watches. Each can be switched off in Settings. */
object Targets {
    val GROUPS = listOf(
        AppGroup("whatsapp", "WhatsApp", setOf("com.whatsapp", "com.whatsapp.w4b")),
        AppGroup("facebook", "Facebook", setOf("com.facebook.katana", "com.facebook.lite")),
        AppGroup("messenger", "Messenger", setOf("com.facebook.orca")),
        AppGroup("instagram", "Instagram", setOf("com.instagram.android")),
        AppGroup("youtube", "YouTube", setOf("com.google.android.youtube")),
        AppGroup("snapchat", "Snapchat", setOf("com.snapchat.android")),
        AppGroup("tiktok", "TikTok", setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")),
        AppGroup("x", "X (Twitter)", setOf("com.twitter.android")),
        AppGroup("telegram", "Telegram", setOf("org.telegram.messenger")),
        AppGroup("reddit", "Reddit", setOf("com.reddit.frontpage")),
        AppGroup("pinterest", "Pinterest", setOf("com.pinterest")),
        AppGroup("sharechat", "ShareChat", setOf("in.mohalla.sharechat")),
    )

    private val byPackage = GROUPS.flatMap { g -> g.packages.map { it to g } }.toMap()
    fun group(pkg: String): AppGroup? = byPackage[pkg]

    // shortcut: view-id fragments of the Shorts/Reels pages. Apps rename them in updates, so a miss
    // only means the page is caught by the periodic re-check instead; update the list when it does.
    val SHORT_FORM = mapOf(
        "com.google.android.youtube" to listOf("reel_player", "reel_recycler", "shorts"),
        "com.instagram.android" to listOf("clips_viewer", "clips_swipe_refresh", "reel_viewer"),
        "com.facebook.katana" to listOf("reel"),
        "com.snapchat.android" to listOf("spotlight"),
    )

    val SYSTEM = setOf("com.android.systemui", "android")
    const val SHORT_GAP_MS = 5_000L // at most one check per this long from Shorts/Reels page changes
}
