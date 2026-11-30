#pragma once
#include <jni.h>
#include <stdint.h>
struct AndroidBitmapInfo {uint32_t width,height,stride; int32_t format; uint32_t flags;};
#define ANDROID_BITMAP_RESULT_SUCCESS 0
#define ANDROID_BITMAP_FORMAT_RGBA_8888 1
#define ANDROID_BITMAP_FORMAT_A_8 8
int AndroidBitmap_getInfo(JNIEnv*,jobject,AndroidBitmapInfo*);
int AndroidBitmap_lockPixels(JNIEnv*,jobject,void**);
int AndroidBitmap_unlockPixels(JNIEnv*,jobject);
