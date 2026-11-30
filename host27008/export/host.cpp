#include "android/bitmap.h"
#include <fcntl.h>
#include <unistd.h>
#include <cstdlib>
#include <cstring>
#include <cassert>
#include <cstdio>
#include <vector>
#include <fstream>
#include <turbojpeg.h>
#include <ultrahdr_api.h>
static thread_local jbyte* active=nullptr;
static thread_local jbyteArray activeArray=nullptr;
int AndroidBitmap_getInfo(JNIEnv* e,jobject b,AndroidBitmapInfo* i){if(!b)return -1;auto c=e->GetObjectClass(b);i->width=e->GetIntField(b,e->GetFieldID(c,"width","I"));i->height=e->GetIntField(b,e->GetFieldID(c,"height","I"));i->stride=e->GetIntField(b,e->GetFieldID(c,"stride","I"));i->format=e->GetIntField(b,e->GetFieldID(c,"format","I"));e->DeleteLocalRef(c);return 0;}
int AndroidBitmap_lockPixels(JNIEnv* e,jobject b,void** p){assert(!active);auto c=e->GetObjectClass(b);activeArray=(jbyteArray)e->GetObjectField(b,e->GetFieldID(c,"pixels","[B"));e->DeleteLocalRef(c);active=e->GetByteArrayElements(activeArray,nullptr);*p=active;return active?0:-1;}
int AndroidBitmap_unlockPixels(JNIEnv* e,jobject){assert(active);e->ReleaseByteArrayElements(activeArray,active,JNI_ABORT);e->DeleteLocalRef(activeArray);active=nullptr;activeArray=nullptr;return 0;}
// Old donor source is used for container assembly with the same libuhdr archive.
#include "old/jpeg_r_encoder.h"
extern "C" JNIEXPORT jint JNICALL Java_Test_openFd(JNIEnv* e,jclass,jstring p){auto s=e->GetStringUTFChars(p,nullptr);int fd=open(s,O_WRONLY|O_CREAT|O_TRUNC,0600);e->ReleaseStringUTFChars(p,s);return fd;}
extern "C" JNIEXPORT void JNICALL Java_Test_closeFd(JNIEnv*,jclass,jint fd){assert(close(fd)==0);}
// Legacy donor's exact compressor configuration, including grayscale, quality, ICC and row stride.
extern "C" JNIEXPORT jbyteArray JNICALL Java_Test_referenceEncode(JNIEnv* e,jclass,jobject b,jint q,jbyteArray icc){AndroidBitmapInfo i{};assert(AndroidBitmap_getInfo(e,b,&i)==0);void* pixels=nullptr;assert(AndroidBitmap_lockPixels(e,b,&pixels)==0);auto enc=tj3Init(TJINIT_COMPRESS);assert(enc);bool gray=i.format==8;assert(tj3Set(enc,TJPARAM_QUALITY,q)==0);assert(tj3Set(enc,TJPARAM_SUBSAMP,gray?TJSAMP_GRAY:TJSAMP_444)==0);assert(tj3Set(enc,TJPARAM_OPTIMIZE,1)==0);if(icc){std::vector<unsigned char> bytes(e->GetArrayLength(icc));e->GetByteArrayRegion(icc,0,bytes.size(),(jbyte*)bytes.data());assert(tj3SetICCProfile(enc,bytes.data(),bytes.size())==0);}unsigned char* out=nullptr;size_t sz=0;assert(tj3Compress8(enc,(unsigned char*)pixels,i.width,i.stride,i.height,gray?TJPF_GRAY:TJPF_RGBA,&out,&sz)==0);AndroidBitmap_unlockPixels(e,b);auto result=e->NewByteArray(sz);e->SetByteArrayRegion(result,0,sz,(jbyte*)out);tj3Free(out);tj3Destroy(enc);return result;}
extern "C" JNIEXPORT jboolean JNICALL Java_Test_referencePackage(JNIEnv* e,jclass,jstring base,jstring gain,jstring out){auto b=e->GetStringUTFChars(base,nullptr);auto g=e->GetStringUTFChars(gain,nullptr);auto o=e->GetStringUTFChars(out,nullptr);photon_old::JpegRGainmapMetadata m;m.ratio_min={1,1,1};m.ratio_max={4,4,4};m.gamma={1,1,1};m.epsilon_sdr={0,0,0};m.epsilon_hdr={0,0,0};m.display_ratio_sdr=1;m.display_ratio_hdr=4;std::string error;bool ok=photon_old::packageJpegR(b,g,o,0,m,&error);if(!ok)fprintf(stderr,"reference package %s\n",error.c_str());e->ReleaseStringUTFChars(base,b);e->ReleaseStringUTFChars(gain,g);e->ReleaseStringUTFChars(out,o);return ok;}
