package com.yznacodedev

import com.discord.socialsdk.DiscordSocialSdkInit

object DiscordPresenceBridge {
    private data class PresenceSnapshot(
        val details: String,
        val state: String,
        val largeImage: String,
        val largeText: String,
        val smallImage: String
    )

    private var loaded = false
    @Volatile private var lastPresence: PresenceSnapshot? = null

    fun initialize(activity: android.app.Activity) {
        DiscordSocialSdkInit.setEngineActivity(activity)
        if (!loaded) {
            System.loadLibrary("codedev_discord")
            loaded = true
        }
        nativeInitialize()
    }

    fun updatePresence(details: String, state: String, largeImage: String, largeText: String, smallImage: String) {
        check(loaded) { "Discord SDK is not initialized" }
        val snapshot = PresenceSnapshot(
            details = details.take(128),
            state = state.take(128),
            largeImage = largeImage,
            largeText = largeText.take(128),
            smallImage = smallImage
        )
        lastPresence = snapshot
        nativeUpdatePresence(snapshot.details, snapshot.state, snapshot.largeImage, snapshot.largeText, snapshot.smallImage)
    }

    /** Re-applies the latest activity when Android brings CodeDev back to the foreground. */
    fun replayLastPresence() {
        val snapshot = lastPresence ?: return
        if (!loaded) return
        nativeUpdatePresence(snapshot.details, snapshot.state, snapshot.largeImage, snapshot.largeText, snapshot.smallImage)
    }

    fun clearPresence() {
        lastPresence = null
        if (loaded) nativeClearPresence()
    }

    fun runCallbacks() {
        if (loaded) nativeRunCallbacks()
    }

    fun status(): String =
        if (loaded) nativeGetStatus() else "Discord SDK is not initialized"

    fun shutdown() {
        lastPresence = null
        if (loaded) nativeShutdown()
    }

    private external fun nativeInitialize()
    private external fun nativeUpdatePresence(details: String, state: String, largeImage: String, largeText: String, smallImage: String)
    private external fun nativeClearPresence()
    private external fun nativeRunCallbacks()
    private external fun nativeGetStatus(): String
    private external fun nativeShutdown()
}
