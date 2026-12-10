#define DISCORDPP_IMPLEMENTATION
#include <discordpp.h>

#include <jni.h>
#include <memory>
#include <string>

namespace {
constexpr uint64_t kApplicationId = 1580248222146756711ULL;
std::unique_ptr<discordpp::Client> gClient;
std::string gLastStatus = "Discord presence is inactive";
std::string gPendingDetails;
std::string gPendingState;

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
    gClient->SetStatusChangedCallback(
        [](discordpp::Client::Status status,
           discordpp::Client::Error error,
           int32_t errorDetail) {
            (void)errorDetail;
            switch (status) {
                case discordpp::Client::Status::Ready:
                    gLastStatus = "Discord SDK ready";
                    if (!gPendingDetails.empty() || !gPendingState.empty()) {
                        discordpp::Activity activity;
                        activity.SetType(discordpp::ActivityTypes::Playing);
                        if (!gPendingDetails.empty()) activity.SetDetails(gPendingDetails);
                        if (!gPendingState.empty()) activity.SetState(gPendingState);
                        gClient->UpdateRichPresence(std::move(activity),
                            [](discordpp::ClientResult result) {
                                gLastStatus = result.Successful()
                                    ? "Discord Rich Presence updated"
                                    : "Discord update failed: " + result.ToString();
                            });
                    }
                    break;
                case discordpp::Client::Status::Connecting:
                    gLastStatus = "Connecting to Discord";
                    break;
                case discordpp::Client::Status::Reconnecting:
                    gLastStatus = "Reconnecting to Discord";
                    break;
                case discordpp::Client::Status::Disconnected:
                    gLastStatus = error == discordpp::Client::Error::None
                        ? "Discord RPC is idle"
                        : "Discord RPC disconnected";
                    break;
                default:
                    gLastStatus = "Discord SDK status changed";
                    break;
            }
        });
    gLastStatus = "Connecting to Discord";
    gClient->Connect();
}

extern "C" JNIEXPORT void JNICALL
Java_com_yznacodedev_DiscordPresenceBridge_nativeUpdatePresence(
    JNIEnv* env, jobject, jstring details, jstring state) {
    if (!gClient) {
        gLastStatus = "Discord SDK is not initialized";
        return;
    }

    gPendingDetails = fromJava(env, details);
    gPendingState = fromJava(env, state);
    if (gClient->GetStatus() != discordpp::Client::Status::Ready) {
        gLastStatus = "Waiting for Discord connection";
        return;
    }

    discordpp::Activity activity;
    activity.SetType(discordpp::ActivityTypes::Playing);
    if (!gPendingDetails.empty()) activity.SetDetails(gPendingDetails);
    if (!gPendingState.empty()) activity.SetState(gPendingState);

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
        gPendingDetails.clear();
        gPendingState.clear();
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
        gClient->Disconnect();
        for (int i = 0; i < 4; ++i) discordpp::RunCallbacks();
        gClient.reset();
    }
    gLastStatus = "Discord presence is inactive";
}
