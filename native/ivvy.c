#include <jni.h>
#include <string.h>
#include <android/bitmap.h>
#include "libretro.h"

static char dir[512];
static char skipv[2] = "1";
static bool changed;
static int keys, tx, ty, touching;
static void *pixels;
static AndroidBitmapInfo bmp;
static int16_t snd[8192];
static int nsnd, drew;

static bool env_cb(unsigned cmd, void *data) {
    if (cmd == RETRO_ENVIRONMENT_GET_SYSTEM_DIRECTORY || cmd == RETRO_ENVIRONMENT_GET_SAVE_DIRECTORY) {
        *(const char **)data = dir; return true;
    }
    if (cmd == RETRO_ENVIRONMENT_SET_PIXEL_FORMAT)
        return *(enum retro_pixel_format *)data == RETRO_PIXEL_FORMAT_RGB565;
    if (cmd == RETRO_ENVIRONMENT_GET_CAN_DUPE) { *(bool *)data = true; return true; }
    if (cmd == RETRO_ENVIRONMENT_GET_VARIABLE_UPDATE) { *(bool *)data = changed; changed = false; return true; }
    if (cmd == RETRO_ENVIRONMENT_GET_VARIABLE) {
        struct retro_variable *v = data;
        v->value = NULL;
        if (!strcmp(v->key, "desmume_cpu_mode")) v->value = "jit";
        if (!strcmp(v->key, "desmume_num_cores")) v->value = "4";
        if (!strcmp(v->key, "desmume_frameskip")) v->value = skipv;
        if (!strcmp(v->key, "desmume_advanced_timing")) v->value = "disabled";
        if (!strcmp(v->key, "desmume_gfx_edgemark")) v->value = "disabled";
        if (!strcmp(v->key, "desmume_pointer_type")) v->value = "touch";
        if (!strcmp(v->key, "desmume_screens_layout")) v->value = "top/bottom";
        return v->value != NULL;
    }
    return false;
}
static void video_cb(const void *data, unsigned w, unsigned h, size_t pitch) {
    if (!data || !pixels) return; drew = 1;
    unsigned rows = h < bmp.height ? h : bmp.height;
    unsigned cols = w < bmp.width ? w : bmp.width;
    for (unsigned y = 0; y < rows; y++)
        memcpy((char *)pixels + y * bmp.stride, (const char *)data + y * pitch, cols * 2);
}
static void audio_cb(int16_t l, int16_t r) {}
static size_t batch_cb(const int16_t *d, size_t frames) { size_t n = frames * 2; if (n > 8192 - nsnd) n = 8192 - nsnd; memcpy(snd + nsnd, d, n * 2); nsnd += n; return frames; }
static void poll_cb(void) {}
static int16_t input_cb(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (port) return 0;
    if (device == RETRO_DEVICE_JOYPAD) return (keys >> id) & 1;
    if (device == RETRO_DEVICE_POINTER) {
        if (id == RETRO_DEVICE_ID_POINTER_X) return tx;
        if (id == RETRO_DEVICE_ID_POINTER_Y) return ty;
        if (id == RETRO_DEVICE_ID_POINTER_PRESSED) return touching;
    }
    return 0;
}

JNIEXPORT jboolean JNICALL Java_com_ivvy_ds_Core_load(JNIEnv *e, jclass c, jstring rom, jstring files) {
    const char *f = (*e)->GetStringUTFChars(e, files, 0);
    strncpy(dir, f, sizeof(dir) - 1);
    (*e)->ReleaseStringUTFChars(e, files, f);
    retro_set_environment(env_cb);
    retro_set_video_refresh(video_cb);
    retro_set_audio_sample(audio_cb);
    retro_set_audio_sample_batch(batch_cb);
    retro_set_input_poll(poll_cb);
    retro_set_input_state(input_cb);
    retro_init();
    const char *path = (*e)->GetStringUTFChars(e, rom, 0);
    struct retro_game_info game = { path, NULL, 0, NULL };
    bool ok = retro_load_game(&game);
    (*e)->ReleaseStringUTFChars(e, rom, path);
    return ok;
}
JNIEXPORT jint JNICALL Java_com_ivvy_ds_Core_step(JNIEnv *e, jclass c, jobject bitmap, jint k, jint x, jint y, jboolean down, jshortArray out) {
    keys = k; tx = x; ty = y; touching = down; nsnd = 0; drew = 0;
    AndroidBitmap_getInfo(e, bitmap, &bmp);
    if (AndroidBitmap_lockPixels(e, bitmap, &pixels)) return 0;
    retro_run();
    AndroidBitmap_unlockPixels(e, bitmap);
    pixels = NULL;
    (*e)->SetShortArrayRegion(e, out, 0, nsnd, snd);
    return nsnd | (drew << 16);
}
JNIEXPORT void JNICALL Java_com_ivvy_ds_Core_close(JNIEnv *e, jclass c) {
    retro_unload_game();
    retro_deinit();
}
JNIEXPORT void JNICALL Java_com_ivvy_ds_Core_setSkip(JNIEnv *e, jclass c, jint n) {
    skipv[0] = '0' + n;
    changed = true;
}
