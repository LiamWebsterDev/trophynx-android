// JNI entry points for dev.tnxport.android.NativeEngine. Every call is guarded by one lock: the watcher
// service and the UI may both call in, and the engine is not thread-safe.
#include "tnx_engine.h"
#include "cJSON.h"
#include <android/log.h>
#include <jni.h>
#include <cstdlib>
#include <memory>
#include <mutex>

#define LOG_TAG "tnx"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace {
std::mutex g_lock;
std::unique_ptr<tnx::Engine> g_engine;

std::string str(JNIEnv* env, jstring s) {
    if (!s) return {};
    const char* c = env->GetStringUTFChars(s, nullptr);
    std::string out = c ? c : "";
    if (c) env->ReleaseStringUTFChars(s, c);
    return out;
}

jstring jstr(JNIEnv* env, const std::string& s) { return env->NewStringUTF(s.c_str()); }

uint64_t parseId(const std::string& hex) { return strtoull(hex.c_str(), nullptr, 16); }
}  // namespace

#define FN(name) Java_dev_tnxport_android_NativeEngine_##name

extern "C" {

// (Re)creates the engine: dataDir holds unlocks.json, keysDir the passwords of encrypted saves. Returns how many lists were loaded from
// each folder of listDirs, in order (later folders override earlier ones: built-in, then downloaded/custom).
JNIEXPORT jstring JNICALL FN(init)(JNIEnv* env, jclass, jstring dataDir, jstring keysDir, jobjectArray listDirs) {
    std::lock_guard<std::mutex> l(g_lock);
    g_engine.reset(new tnx::Engine(str(env, dataDir), str(env, keysDir)));
    std::string errors;
    int total = 0;
    jsize n = listDirs ? env->GetArrayLength(listDirs) : 0;
    for (jsize i = 0; i < n; i++) {
        auto d = (jstring)env->GetObjectArrayElement(listDirs, i);
        total += g_engine->loadDefinitions(str(env, d), errors);
        env->DeleteLocalRef(d);
    }
    LOGI("engine ready: %d lists", total);
    cJSON* root = cJSON_CreateObject();
    cJSON_AddNumberToObject(root, "lists", total);
    cJSON_AddStringToObject(root, "errors", errors.c_str());
    char* s = cJSON_PrintUnformatted(root);
    std::string out = s;
    cJSON_free(s);
    cJSON_Delete(root);
    return jstr(env, out);
}

// "<16 hex>" when the folder name starts with a title id (Peanuts: <id>, <id>_user_<n>), else "".
JNIEXPORT jstring JNICALL FN(titleIdFromFolder)(JNIEnv* env, jclass, jstring name) {
    uint64_t id = tnx::titleIdFromFolderName(str(env, name));
    if (!id) return jstr(env, "");
    char b[17];
    snprintf(b, sizeof(b), "%016llX", (unsigned long long)id);
    return jstr(env, b);
}

JNIEXPORT jboolean JNICALL FN(hasList)(JNIEnv* env, jclass, jstring titleId) {
    std::lock_guard<std::mutex> l(g_lock);
    return g_engine && g_engine->hasDefinition(parseId(str(env, titleId)));
}

JNIEXPORT jstring JNICALL FN(gameName)(JNIEnv* env, jclass, jstring titleId) {
    std::lock_guard<std::mutex> l(g_lock);
    return jstr(env, g_engine ? g_engine->gameName(parseId(str(env, titleId))) : "");
}

// Reads the save folder, unlocks what is met, returns the scan as JSON (scanResultJson).
JNIEXPORT jstring JNICALL FN(scan)(JNIEnv* env, jclass, jstring titleId, jstring saveDir) {
    std::lock_guard<std::mutex> l(g_lock);
    if (!g_engine) return jstr(env, "{\"status\":\"not_ready\"}");
    tnx::ScanResult r = g_engine->scan(parseId(str(env, titleId)), str(env, saveDir));
    return jstr(env, tnx::scanResultJson(r));
}

// A game's achievements with their state, as JSON.
JNIEXPORT jstring JNICALL FN(gameJson)(JNIEnv* env, jclass, jstring titleId) {
    std::lock_guard<std::mutex> l(g_lock);
    return jstr(env, g_engine ? g_engine->gameJson(parseId(str(env, titleId))) : "{}");
}

// Forgets the unlocks of one game ("" = every game) so they pop up again. Returns how many were forgotten.
JNIEXPORT jint JNICALL FN(resetUnlocks)(JNIEnv* env, jclass, jstring titleId) {
    std::lock_guard<std::mutex> l(g_lock);
    std::string id = str(env, titleId);
    return g_engine ? g_engine->resetUnlocks(id.empty() ? 0 : parseId(id)) : 0;
}

}  // extern "C"
