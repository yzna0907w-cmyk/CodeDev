#define DISCORDPP_IMPLEMENTATION
#include <discordpp.h>

#include <jni.h>
#include <memory>
#include <string>

namespace {
constexpr uint64_t kApplicationId = 1580248222146756711ULL;
std::unique_ptr<discordpp::Client> gClient;
std::string gLastStatus = "Discord presence is inactive";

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
    gLastStatus = "Discord SDK initialized for direct Rich Presence RPC";
}

extern "C" JNIEXPORT void JNICALL
Java_com_yznacodedev_DiscordPresenceBridge_nativeUpdatePresence(
    JNIEnv* env, jobject, jstring details, jstring state) {
    if (!gClient) {
        gLastStatus = "Discord SDK is not initialized";
        return;
    }

    const std::string detailsText = fromJava(env, details);
    const std::string stateText = fromJava(env, state);

    discordpp::Activity activity;
    activity.SetType(discordpp::ActivityTypes::Playing);
    activity.SetName("CodeDev");
    if (!detailsText.empty()) activity.SetDetails(detailsText);
    if (!stateText.empty()) activity.SetState(stateText);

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
    gLastStatus = "Discord presence is inactive";
}
