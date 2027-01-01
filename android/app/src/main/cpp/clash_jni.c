#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

// 由 Blood core/main.blood (@export("clash_sub_update_json")) 导出的符号
// Blood 切片 [u8] / mut [u8] 在 C ABI 中映射为 (ptr, size_t)
extern int32_t clash_sub_update_json(
    const uint8_t* config_json_ptr,
    size_t config_len,
    uint8_t* out_ptr,
    size_t out_cap
);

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

    const size_t out_cap = 262144; // 256 KiB JSON report buffer
    char* out_buf = (char*)malloc(out_cap + 1);
    if (out_buf == NULL) {
        (*env)->ReleaseStringUTFChars(env, configJson, utf);
        return (*env)->NewStringUTF(env, "{\"error\":\"oom\"}");
    }

    size_t len = strlen(utf);
    int32_t written = clash_sub_update_json(
        (const uint8_t*)utf,
        len,
        (uint8_t*)out_buf,
        out_cap
    );
    (*env)->ReleaseStringUTFChars(env, configJson, utf);

    if (written < 0) {
        free(out_buf);
        return (*env)->NewStringUTF(env, "{\"error\":\"report_buffer_overflow\"}");
    }

    out_buf[written] = '\0';
    jstring out = (*env)->NewStringUTF(env, out_buf);
    free(out_buf);
    return out;
}
