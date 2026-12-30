#include <jni.h>
#include <stdint.h>
#include <string.h>

// 由 Blood core/main.blood (@export("C")) 导出的符号
extern char* clash_sub_update_json(const uint8_t* config_json_ptr, size_t config_len);
extern void clash_sub_free_str(char* ptr);

JNIEXPORT jstring JNICALL
Java_com_clashsub_updater_BloodBridge_nativeRunUpdate(
    JNIEnv* env,
    jobject thiz,
    jstring configJson
) {
    (void)thiz;
    if (configJson == NULL) {
        return (*env)->NewStringUTF(env, "{\"error\":\"null_input\"}");
    }

    const char* utf = (*env)->GetStringUTFChars(env, configJson, NULL);
    if (utf == NULL) {
        return (*env)->NewStringUTF(env, "{\"error\":\"oom\"}");
    }

    size_t len = strlen(utf);
    char* result_c = clash_sub_update_json((const uint8_t*)utf, len);
    (*env)->ReleaseStringUTFChars(env, configJson, utf);

    if (result_c == NULL) {
        return (*env)->NewStringUTF(env, "{\"error\":\"native_null\"}");
    }

    jstring out = (*env)->NewStringUTF(env, result_c);
    clash_sub_free_str(result_c);
    return out;
}
