package com.hinnka.mycamera.processor.experimentc.original129.gallery;
public class Iris27008JpegFdNative {
 public native long writeNative(Object bitmap,int fd,int quality,byte[] icc,byte[] exif);
 public native long writeJpegRNative(Object base,Object gainmap,int fd,int quality,int gainQuality,byte[] icc,byte[] exif,int gamut,float[] ratioMin,float[] ratioMax,float[] gamma,float[] epsilonSdr,float[] epsilonHdr,float displaySdr,float displayHdr,boolean useBase);
 public native boolean isJpegRNative(String file);
}
