#define DISCORDPP_IMPLEMENTATION
#include <discordpp.h>

#include <jni.h>
#include <memory>
#include <string>
#include <ctime>

namespace {
constexpr uint64_t kApplicationId = 1580248222146756711ULL;
std::unique_ptr<discordpp::Client> gClient;
std::string gLastStatus = "Discord presence is inactive";
std::time_t gSessionStart = 0;

std::string imageUrl(const std::string& imageKey) {
    if (imageKey.empty()) return {};
    if (imageKey.rfind("https://", 0) == 0) return imageKey;
    if (imageKey.find('/') != std::string::npos || imageKey.find('\\') != std::string::npos) return {};
    return "https://raw.githubusercontent.com/yzna0907w-cmyk/CodeDev/discord-assets/" + imageKey + ".png?rev=117";
}

std::string fromJava(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

jstring toJava(JNIEnv* env, const std::string& value) {
    return env->NewStringUTF(value.c_str());
}
}

extern "C" JNIEXPORT void JNICALL
Java_com_yznacodedev_DiscordPresenceBridge_nativeInitialize(JNIEnv*, jobject) {
    if (gClient) return;

    gClient = std::make_unique<discordpp::Client>();
    gClient->SetApplicationId(kApplicationId);
    if (gSessionStart == 0) gSessionStart = std::time(nullptr);
    gLastStatus = "Discord SDK initialized; session timer is stable across activity updates";
}

extern "C" JNIEXPORT void JNICALL
Java_com_yznacodedev_DiscordPresenceBridge_nativeUpdatePresence(
    JNIEnv* env, jobject, jstring details, jstring state, jstring largeImage, jstring largeText, jstring smallImage) {
    if (!gClient) {
        gLastStatus = "Discord SDK is not initialized";
        return;
    }

    const std::string detailsText = fromJava(env, details);
    const std::string stateText = fromJava(env, state);
    const std::string largeImageText = fromJava(env, largeImage);
    const std::string largeTextText = fromJava(env, largeText);
    const std::string smallImageText = fromJava(env, smallImage);

    discordpp::Activity activity;
    activity.SetType(discordpp::ActivityTypes::Playing);
    activity.SetName("CodeDev");
    if (!detailsText.empty()) activity.SetDetails(detailsText);
    if (!stateText.empty()) activity.SetState(stateText);
    discordpp::ActivityAssets assets;
    const std::string largeImageUrl = imageUrl(largeImageText);
    if (!largeImageUrl.empty()) assets.SetLargeImage(largeImageUrl);
    if (!largeTextText.empty()) assets.SetLargeText(largeTextText);
    if (!smallImageText.empty()) {
        const std::string smallImageUrl = imageUrl(smallImageText);
        if (!smallImageUrl.empty()) assets.SetSmallImage(smallImageUrl);
        assets.SetSmallText("CodeDev");
    }
    activity.SetAssets(assets);
    discordpp::ActivityTimestamps timestamps;
    timestamps.SetStart(gSessionStart);
    activity.SetTimestamps(timestamps);

    gLastStatus = "Sending Rich Presence update";
    gClient->UpdateRichPresence(
        std::move(activity),
        [](discordpp::ClientResult result) {
            gLastStatus = result.Successful()
                ? "Discord Rich Presence updated"
                : "Discord update failed: " + result.ToString();
        });
}

extern "C" JNIEXPORT void JNICALL
Java_com_yznacodedev_DiscordPresenceBridge_nativeClearPresence(JNIEnv*, jobject) {
    if (gClient) {
        gClient->ClearRichPresence();
        gLastStatus = "Discord Rich Presence cleared";
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_yznacodedev_DiscordPresenceBridge_nativeRunCallbacks(JNIEnv*, jobject) {
    if (gClient) discordpp::RunCallbacks();
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_yznacodedev_DiscordPresenceBridge_nativeGetStatus(JNIEnv* env, jobject) {
    return toJava(env, gLastStatus);
}

extern "C" JNIEXPORT void JNICALL
Java_com_yznacodedev_DiscordPresenceBridge_nativeShutdown(JNIEnv*, jobject) {
    if (gClient) {
        gClient->ClearRichPresence();
        discordpp::RunCallbacks();
        gClient.reset();
    }
    gSessionStart = 0;
    gLastStatus = "Discord presence is inactive";
}
