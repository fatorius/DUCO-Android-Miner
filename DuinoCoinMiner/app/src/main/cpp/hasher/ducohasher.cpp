#include "jni.h"

#include "sha1.h"

#include <string>
#include <thread>
#include <chrono>

// Hashes checked between two throttling pauses.
static const long THROTTLE_INTERVAL = 5000;

// Returns the nonce that solves the job, or -1 if no nonce in 0..100*difficulty does.
extern "C"
JNIEXPORT jint JNICALL
Java_com_fatorius_duinocoinminer_algorithms_DUCOS1Hasher_findNonce(JNIEnv *env, jobject thiz,
                                                                   jstring lastHash,
                                                                   jstring expectedHash,
                                                                   jint miningDifficulty,
                                                                   jfloat miningEfficiency) {

    const char *last_hash_chars = env->GetStringUTFChars(lastHash, nullptr);
    const char *expected_hash_chars = env->GetStringUTFChars(expectedHash, nullptr);

    const std::string last_hash(last_hash_chars);
    const std::string expected_hash(expected_hash_chars);

    env->ReleaseStringUTFChars(lastHash, last_hash_chars);
    env->ReleaseStringUTFChars(expectedHash, expected_hash_chars);

    const long max_nonce = 100L * static_cast<long>(miningDifficulty);
    const auto mining_efficiency = static_cast<float>(miningEfficiency);

    // Same pause as the official PC miner: sleep(eff / 100) seconds every 5000 hashes.
    const auto throttle_pause = std::chrono::duration<float>(mining_efficiency / 100.0f);

    SHA1 hasher;
    hasher.update(last_hash);

    for (long nonce = 0; nonce <= max_nonce; nonce++){
        SHA1 temp_hasher = hasher.copy();
        temp_hasher.update(std::to_string(nonce));
        const std::string result = temp_hasher.final();

        if (mining_efficiency > 0 && nonce % THROTTLE_INTERVAL == 0){
            std::this_thread::sleep_for(throttle_pause);
        }

        if (result == expected_hash){
            return static_cast<jint>(nonce);
        }
    }

    return -1;
}
