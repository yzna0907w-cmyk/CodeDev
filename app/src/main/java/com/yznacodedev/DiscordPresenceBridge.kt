package com.yznacodedev

import com.discord.socialsdk.DiscordSocialSdkInit

object DiscordPresenceBridge {
    private var loaded = false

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
        nativeUpdatePresence(details, state, largeImage, largeText, smallImage)
    }

    fun clearPresence() {
        if (loaded) nativeClearPresence()
    }

    fun runCallbacks() {
        if (loaded) nativeRunCallbacks()
    }

    fun status(): String =
        if (loaded) nativeGetStatus() else "Discord SDK is not initialized"

    fun shutdown() {
        if (loaded) nativeShutdown()
    }

    private external fun nativeInitialize()
    private external fun nativeUpdatePresence(details: String, state: String, largeImage: String, largeText: String, smallImage: String)
    private external fun nativeClearPresence()
    private external fun nativeRunCallbacks()
    private external fun nativeGetStatus(): String
    private external fun nativeShutdown()
}
