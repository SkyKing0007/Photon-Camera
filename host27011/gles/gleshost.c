#include <jni.h>
#include <stdio.h>
#include <stdint.h>
#include <stdlib.h>
#include <dlfcn.h>
#include <string.h>
typedef unsigned int U; typedef int I; typedef float F; typedef void* P;
static P (*getp)(const char*);
static P proc(const char* n){P a=getp(n);if(!a){fprintf(stderr,"Missing %s\n",n);abort();}return a;}
#define GL(n,r,...) ((r(*)(__VA_ARGS__))proc("gl" #n))
#define J(n) Java_android_opengl_GLES30_##n
JNIEXPORT void JNICALL J(glActiveTexture)(JNIEnv* e,jclass z, jint a0){ GL(ActiveTexture,void,I)(a0); }
JNIEXPORT void JNICALL J(glBindBuffer)(JNIEnv* e,jclass z, jint a0, jint a1){ GL(BindBuffer,void,I, I)(a0, a1); }
JNIEXPORT void JNICALL J(glBindFramebuffer)(JNIEnv* e,jclass z, jint a0, jint a1){ GL(BindFramebuffer,void,I, I)(a0, a1); }
JNIEXPORT void JNICALL J(glBindTexture)(JNIEnv* e,jclass z, jint a0, jint a1){ GL(BindTexture,void,I, I)(a0, a1); }
JNIEXPORT void JNICALL J(glDeleteProgram)(JNIEnv* e,jclass z, jint a0){ GL(DeleteProgram,void,I)(a0); }
JNIEXPORT void JNICALL J(glDisable)(JNIEnv* e,jclass z, jint a0){ GL(Disable,void,I)(a0); }
JNIEXPORT void JNICALL J(glDrawArrays)(JNIEnv* e,jclass z, jint a0, jint a1, jint a2){ GL(DrawArrays,void,I, I, I)(a0, a1, a2); }
JNIEXPORT void JNICALL J(glFramebufferTexture2D)(JNIEnv* e,jclass z, jint a0, jint a1, jint a2, jint a3, jint a4){ GL(FramebufferTexture2D,void,I, I, I, I, I)(a0, a1, a2, a3, a4); }
JNIEXPORT void JNICALL J(glPixelStorei)(JNIEnv* e,jclass z, jint a0, jint a1){ GL(PixelStorei,void,I, I)(a0, a1); }
JNIEXPORT void JNICALL J(glTexParameteri)(JNIEnv* e,jclass z, jint a0, jint a1, jint a2){ GL(TexParameteri,void,I, I, I)(a0, a1, a2); }
JNIEXPORT void JNICALL J(glTexStorage2D)(JNIEnv* e,jclass z, jint a0, jint a1, jint a2, jint a3, jint a4){ GL(TexStorage2D,void,I, I, I, I, I)(a0, a1, a2, a3, a4); }
JNIEXPORT void JNICALL J(glUniform1f)(JNIEnv* e,jclass z, jint a0, jfloat a1){ GL(Uniform1f,void,I, F)(a0, a1); }
JNIEXPORT void JNICALL J(glUniform1i)(JNIEnv* e,jclass z, jint a0, jint a1){ GL(Uniform1i,void,I, I)(a0, a1); }
JNIEXPORT void JNICALL J(glUniform1ui)(JNIEnv* e,jclass z, jint a0, jint a1){ GL(Uniform1ui,void,I, I)(a0, a1); }
JNIEXPORT void JNICALL J(glUniform2i)(JNIEnv* e,jclass z, jint a0, jint a1, jint a2){ GL(Uniform2i,void,I, I, I)(a0, a1, a2); }
JNIEXPORT void JNICALL J(glUniform2ui)(JNIEnv* e,jclass z, jint a0, jint a1, jint a2){ GL(Uniform2ui,void,I, I, I)(a0, a1, a2); }
JNIEXPORT void JNICALL J(glUniform3f)(JNIEnv* e,jclass z, jint a0, jfloat a1, jfloat a2, jfloat a3){ GL(Uniform3f,void,I, F, F, F)(a0, a1, a2, a3); }
JNIEXPORT void JNICALL J(glUniform3ui)(JNIEnv* e,jclass z, jint a0, jint a1, jint a2, jint a3){ GL(Uniform3ui,void,I, I, I, I)(a0, a1, a2, a3); }
JNIEXPORT void JNICALL J(glUseProgram)(JNIEnv* e,jclass z, jint a0){ GL(UseProgram,void,I)(a0); }
JNIEXPORT void JNICALL J(glViewport)(JNIEnv* e,jclass z, jint a0, jint a1, jint a2, jint a3){ GL(Viewport,void,I, I, I, I)(a0, a1, a2, a3); }
JNIEXPORT jint JNICALL J(glGetError)(JNIEnv* e,jclass z){ return GL(GetError,I,void)(); }
JNIEXPORT jint JNICALL J(glCheckFramebufferStatus)(JNIEnv* e,jclass z, jint a0){ return GL(CheckFramebufferStatus,I,I)(a0); }
JNIEXPORT void JNICALL J(glGenTextures)(JNIEnv* e,jclass z,jint n,jintArray a,jint off){jint* p=(*e)->GetIntArrayElements(e,a,0);GL(GenTextures,void,I,I*)(n,p+off);(*e)->ReleaseIntArrayElements(e,a,p,0);}
JNIEXPORT void JNICALL J(glGenFramebuffers)(JNIEnv* e,jclass z,jint n,jintArray a,jint off){jint* p=(*e)->GetIntArrayElements(e,a,0);GL(GenFramebuffers,void,I,I*)(n,p+off);(*e)->ReleaseIntArrayElements(e,a,p,0);}
JNIEXPORT void JNICALL J(glDeleteTextures)(JNIEnv* e,jclass z,jint n,jintArray a,jint off){jint* p=(*e)->GetIntArrayElements(e,a,0);GL(DeleteTextures,void,I,I*)(n,p+off);(*e)->ReleaseIntArrayElements(e,a,p,0);}
JNIEXPORT void JNICALL J(glDeleteFramebuffers)(JNIEnv* e,jclass z,jint n,jintArray a,jint off){jint* p=(*e)->GetIntArrayElements(e,a,0);GL(DeleteFramebuffers,void,I,I*)(n,p+off);(*e)->ReleaseIntArrayElements(e,a,p,0);}
JNIEXPORT void JNICALL J(glDrawBuffers)(JNIEnv* e,jclass z,jint n,jintArray a,jint off){jint* p=(*e)->GetIntArrayElements(e,a,0);GL(DrawBuffers,void,I,I*)(n,p+off);(*e)->ReleaseIntArrayElements(e,a,p,0);}
JNIEXPORT void JNICALL J(glGetIntegerv)(JNIEnv* e,jclass z,jint n,jintArray a,jint off){jint* p=(*e)->GetIntArrayElements(e,a,0);GL(GetIntegerv,void,I,I*)(n,p+off);(*e)->ReleaseIntArrayElements(e,a,p,0);}
JNIEXPORT void JNICALL J(glUniform3fv)(JNIEnv* e,jclass z,jint l,jint n,jfloatArray a,jint off){jfloat* p=(*e)->GetFloatArrayElements(e,a,0);GL(Uniform3fv,void,I,I,F*)(l,n,p+off);(*e)->ReleaseFloatArrayElements(e,a,p,JNI_ABORT);}
JNIEXPORT void JNICALL J(glUniform4fv)(JNIEnv* e,jclass z,jint l,jint n,jfloatArray a,jint off){jfloat* p=(*e)->GetFloatArrayElements(e,a,0);GL(Uniform4fv,void,I,I,F*)(l,n,p+off);(*e)->ReleaseFloatArrayElements(e,a,p,JNI_ABORT);}
JNIEXPORT jint JNICALL J(glGetUniformLocation)(JNIEnv* e,jclass z,jint p,jstring name){const char* s=(*e)->GetStringUTFChars(e,name,0);I l=GL(GetUniformLocation,I,U,const char*)(p,s);(*e)->ReleaseStringUTFChars(e,name,s);return l;}
JNIEXPORT void JNICALL J(readDirect)(JNIEnv* e,jclass z,jint x,jint y,jint w,jint h,jint fmt,jint type,jobject b){GL(ReadPixels,void,I,I,I,I,U,U,P)(x,y,w,h,fmt,type,(*e)->GetDirectBufferAddress(e,b));}
JNIEXPORT void JNICALL J(uploadDirect)(JNIEnv* e,jclass z,jint t,jint l,jint x,jint y,jint w,jint h,jint fmt,jint type,jobject b){GL(TexSubImage2D,void,U,I,I,I,I,I,U,U,P)(t,l,x,y,w,h,fmt,type,(*e)->GetDirectBufferAddress(e,b));}
/* Explicit headless Mesa EGL setup.  Log the failed stage and EGL status before
 * throwing; never silently skip the real shader/render checks. */
static P eglSymbol(P lib,const char* name){P f=dlsym(lib,name);if(!f){fprintf(stderr,"EGL missing symbol %s: %s\n",name,dlerror());fflush(stderr);abort();}return f;}
#define EGL(n,r,...) ((r(*)(__VA_ARGS__))eglSymbol(lib,"egl" #n))
static jstring eglFail(JNIEnv* e,P lib,const char* stage){
 I error=lib?EGL(GetError,I,void)():0;
 char msg[512];snprintf(msg,sizeof(msg),"27008 host EGL %s failed (EGL error 0x%04x)",stage,error);
 fprintf(stderr,"%s\n",msg);fflush(stderr);
 jclass ex=(*e)->FindClass(e,"java/lang/IllegalStateException");if(ex)(*e)->ThrowNew(e,ex,msg);return NULL;
}
JNIEXPORT jstring JNICALL J(init)(JNIEnv* e,jclass z){
 P lib=dlopen("libEGL.so.1",RTLD_NOW|RTLD_GLOBAL);
 if(!lib){fprintf(stderr,"27008 host dlopen libEGL.so.1: %s\n",dlerror());return eglFail(e,NULL,"dlopen");}
 getp=eglSymbol(lib,"eglGetProcAddress");
 /* Use Mesa's explicit surfaceless platform (no X11 or Wayland dependence),
  * but bind a real pbuffer rather than assuming EGL_KHR_surfaceless_context. */
 P (*platform)(U,P,const I*)=getp("eglGetPlatformDisplayEXT");
 if(!platform)return eglFail(e,lib,"eglGetPlatformDisplayEXT unavailable");
 P d=platform(0x31DD,NULL,NULL);if(!d)return eglFail(e,lib,"get surfaceless display");
 I a=0,b=0,n=0;P config=NULL,ctx=NULL,surface=NULL;
 if(!EGL(Initialize,U,P,I*,I*)(d,&a,&b))return eglFail(e,lib,"eglInitialize");
 fprintf(stderr,"27008 host EGL %d.%d vendor=%s\n",a,b,EGL(QueryString,const char*,P,I)(d,0x3053));fflush(stderr);
 if(!EGL(BindAPI,U,U)(0x30A0))return eglFail(e,lib,"eglBindAPI ES");
 I attrs[]={0x3040,0x40,0x3033,1,0x3024,8,0x3023,8,0x3022,8,0x3038};
 if(!EGL(ChooseConfig,U,P,const I*,P*,I,I*)(d,attrs,&config,1,&n)||n<1)return eglFail(e,lib,"eglChooseConfig ES3 pbuffer");
 I pa[]={0x3057,1,0x3056,1,0x3038};surface=EGL(CreatePbufferSurface,P,P,P,const I*)(d,config,pa);
 if(!surface)return eglFail(e,lib,"eglCreatePbufferSurface");
 I ca[]={0x3098,3,0x3038};ctx=EGL(CreateContext,P,P,P,P,const I*)(d,config,NULL,ca);
 if(!ctx)return eglFail(e,lib,"eglCreateContext ES3");
 if(!EGL(MakeCurrent,U,P,P,P,P)(d,surface,surface,ctx))return eglFail(e,lib,"eglMakeCurrent pbuffer");
 const char* rend=GL(GetString,const char*,U)(0x1F01);const char* version=GL(GetString,const char*,U)(0x1F02);
 if(!rend||!version||strncmp(version,"OpenGL ES 3.",12)!=0)return eglFail(e,lib,"OpenGL ES 3 required");
 fprintf(stderr,"27008 host GLES %s renderer=%s\n",version,rend);fflush(stderr);
 if(!strstr(rend,"llvmpipe"))return eglFail(e,lib,"required llvmpipe software renderer unavailable");
 return (*e)->NewStringUTF(e,rend);
}
static U shader(U kind,const char* s,const char* label){U sh=GL(CreateShader,U,U)(kind);GL(ShaderSource,void,U,I,const char**,I*)(sh,1,&s,0);GL(CompileShader,void,U)(sh);I ok;GL(GetShaderiv,void,U,U,I*)(sh,0x8B81,&ok);if(!ok){char msg[16384];GL(GetShaderInfoLog,void,U,I,I*,char*)(sh,sizeof(msg),0,msg);fprintf(stderr,"%s: %s\n",label,msg);abort();}return sh;}
JNIEXPORT jint JNICALL J(link)(JNIEnv* e,jclass z,jstring vs,jstring fs,jstring label){const char* v=(*e)->GetStringUTFChars(e,vs,0),*f=(*e)->GetStringUTFChars(e,fs,0),*l=(*e)->GetStringUTFChars(e,label,0);U a=shader(0x8B31,v,l),b=shader(0x8B30,f,l),p=GL(CreateProgram,U,void)();GL(AttachShader,void,U,U)(p,a);GL(AttachShader,void,U,U)(p,b);GL(LinkProgram,void,U)(p);I ok;GL(GetProgramiv,void,U,U,I*)(p,0x8B82,&ok);if(!ok){char msg[16384];GL(GetProgramInfoLog,void,U,I,I*,char*)(p,sizeof(msg),0,msg);fprintf(stderr,"%s: %s\n",l,msg);abort();}GL(DeleteShader,void,U)(a);GL(DeleteShader,void,U)(b);(*e)->ReleaseStringUTFChars(e,vs,v);(*e)->ReleaseStringUTFChars(e,fs,f);(*e)->ReleaseStringUTFChars(e,label,l);return p;}
JNIEXPORT void JNICALL J(finish)(JNIEnv* e,jclass z){GL(Finish,void,void)();}
