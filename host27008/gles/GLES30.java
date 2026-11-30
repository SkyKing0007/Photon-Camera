package android.opengl;
import java.nio.*;
public class GLES30 {
static {System.loadLibrary("gleshost");}
public static final int GL_BLEND=3042;
public static final int GL_CLAMP_TO_EDGE=33071;
public static final int GL_COLOR_ATTACHMENT0=36064;
public static final int GL_FLOAT=5126;
public static final int GL_FRAMEBUFFER=36160;
public static final int GL_FRAMEBUFFER_COMPLETE=36053;
public static final int GL_MAX_TEXTURE_SIZE=3379;
public static final int GL_NEAREST=9728;
public static final int GL_NO_ERROR=0;
public static final int GL_PACK_ALIGNMENT=3333;
public static final int GL_PIXEL_PACK_BUFFER=35051;
public static final int GL_PIXEL_UNPACK_BUFFER=35052;
public static final int GL_R16I=33331;
public static final int GL_R16UI=33332;
public static final int GL_R8UI=33330;
public static final int GL_RED_INTEGER=36244;
public static final int GL_RG16I=33337;
public static final int GL_RG32I=33339;
public static final int GL_RGBA=6408;
public static final int GL_RGBA16F=34842;
public static final int GL_RGBA16I=36232;
public static final int GL_RGBA16UI=36214;
public static final int GL_RGBA32F=34836;
public static final int GL_RGBA32UI=36208;
public static final int GL_RGBA_INTEGER=36249;
public static final int GL_SHORT=5122;
public static final int GL_TEXTURE0=33984;
public static final int GL_TEXTURE_2D=3553;
public static final int GL_TEXTURE_MAG_FILTER=10240;
public static final int GL_TEXTURE_MIN_FILTER=10241;
public static final int GL_TEXTURE_WRAP_S=10242;
public static final int GL_TEXTURE_WRAP_T=10243;
public static final int GL_TRIANGLES=4;
public static final int GL_UNPACK_ALIGNMENT=3317;
public static final int GL_UNSIGNED_INT=5125;
public static final int GL_UNSIGNED_SHORT=5123;
public static native void glActiveTexture(int a0);
public static native void glBindBuffer(int a0, int a1);
public static native void glBindFramebuffer(int a0, int a1);
public static native void glBindTexture(int a0, int a1);
public static native void glDeleteProgram(int a0);
public static native void glDisable(int a0);
public static native void glDrawArrays(int a0, int a1, int a2);
public static native void glFramebufferTexture2D(int a0, int a1, int a2, int a3, int a4);
public static native void glPixelStorei(int a0, int a1);
public static native void glTexParameteri(int a0, int a1, int a2);
public static native void glTexStorage2D(int a0, int a1, int a2, int a3, int a4);
public static native void glUniform1f(int a0, float a1);
public static native void glUniform1i(int a0, int a1);
public static native void glUniform1ui(int a0, int a1);
public static native void glUniform2i(int a0, int a1, int a2);
public static native void glUniform2ui(int a0, int a1, int a2);
public static native void glUniform3f(int a0, float a1, float a2, float a3);
public static native void glUniform3ui(int a0, int a1, int a2, int a3);
public static native void glUseProgram(int a0);
public static native void glViewport(int a0, int a1, int a2, int a3);
public static native int glGetError();
public static native int glCheckFramebufferStatus(int a0);
public static native void glGenTextures(int n,int[] a,int offset);
public static native void glGenFramebuffers(int n,int[] a,int offset);
public static native void glDeleteTextures(int n,int[] a,int offset);
public static native void glDeleteFramebuffers(int n,int[] a,int offset);
public static native void glDrawBuffers(int n,int[] a,int offset);
public static native void glGetIntegerv(int n,int[] a,int offset);
public static native void glUniform3fv(int loc,int count,float[] a,int offset);
public static native void glUniform4fv(int loc,int count,float[] a,int offset);
public static native int glGetUniformLocation(int program,String name);
public static native void readDirect(int x,int y,int w,int h,int fmt,int type,Buffer b);
public static void glReadPixels(int x,int y,int w,int h,int fmt,int type,Buffer b){if(!b.isDirect())throw new IllegalArgumentException("not direct");readDirect(x,y,w,h,fmt,type,b);}
public static native void uploadDirect(int t,int l,int x,int y,int w,int h,int fmt,int type,Buffer b);
public static void glTexSubImage2D(int t,int l,int x,int y,int w,int h,int fmt,int type,Buffer b){if(!b.isDirect()){if(b instanceof ShortBuffer){ShortBuffer q=(ShortBuffer)b;ShortBuffer out=ByteBuffer.allocateDirect(q.remaining()*2).order(ByteOrder.nativeOrder()).asShortBuffer();out.put(q.duplicate()).rewind();b=out;}else if(b instanceof FloatBuffer){FloatBuffer q=(FloatBuffer)b;FloatBuffer out=ByteBuffer.allocateDirect(q.remaining()*4).order(ByteOrder.nativeOrder()).asFloatBuffer();out.put(q.duplicate()).rewind();b=out;}else throw new IllegalArgumentException("not direct");}uploadDirect(t,l,x,y,w,h,fmt,type,b);}
public static native String init();
public static native int link(String vertex,String fragment,String label);
public static native void finish();
// Early native smoke check uses exactly the same JNI EGL initializer as the graph.
public static void main(String[] args) {
    System.out.println("27008 EGL smoke renderer: " + init());
    int p=link("#version 300 es\nvoid main(){gl_Position=vec4(0.,0.,0.,1.);}",
        "#version 300 es\nprecision highp float;out vec4 color;void main(){color=vec4(1.);}","27008 EGL preflight");
    if(p==0 || glGetError()!=GL_NO_ERROR) throw new IllegalStateException("GLES shader smoke failed");
    glDeleteProgram(p);
    System.out.println("PASS actual headless ES3 context and shader compile/link");
}
}