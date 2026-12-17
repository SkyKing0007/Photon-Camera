#!/usr/bin/env python3
import sys,xml.etree.ElementTree as ET
import build_27078_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27078'
changed,base,expected=b.scope();assert all(b.sha(root/p)==expected[p] for p in changed)
dump=(root/next(p for p in changed if p.endswith('/Iris27024StageDump.kt'))).read_text()
assert 'Iris27070RawWitness.stage' in dump and 'Iris27070SessionGate()' in dump and 'captureRegion(name,texture,width,height,0,0,width,height' in dump
assert 'put("fullReplayCertified",false)' in dump and 'put("missingRequiredStages"' in dump and 'put("aliasOf"' in dump
assert 'GLES30.glBindFramebuffer(gl,state[0])' in dump and 'GLES30.glBindBuffer(GLES30.GL_PIXEL_PACK_BUFFER,state[1])' in dump
xml=ET.parse(root/'app/src/main/res/xml/preferences.xml');a='{http://schemas.android.com/apk/res/android}'
keys={x.attrib.get(a+'key'):x for x in xml.getroot().iter() if a+'key' in x.attrib};assert keys['pref_iris_27024_intermediate_dump'].attrib[a+'defaultValue']=='false' and keys['pref_iris_27024_intermediate_dump'].attrib[a+'title']=='Experiment C Diagnostic Dumps';assert not {'pref_iris_27065_full_tone_replay','pref_iris_27038_full_replay'}&keys.keys()
print('PASS consolidated diagnostic capture contract; default OFF; original rendering source sealed')
# Advance the existing physical source guard for the requested menu cleanup.
assert not ({'@string/pref_sharpness_seekbar_key'}|{f'pref_iris_26982_c_mgc_band_{i}' for i in range(4)})&keys.keys()
assert {f'pref_iris_26982_c_mgc_band_{i}' for i in range(4,7)}<=keys.keys()
settings=root/'app/src/main/java/com/particlesdevs/photoncamera/settings'
ab=(settings/'Iris26856ABSettings.java').read_text()
sharp=(settings/'Iris26982CSharpenSettings.java').read_text()
pk=(settings/'PreferenceKeys.java').read_text()
ui=(root/'app/src/main/java/com/particlesdevs/photoncamera/ui/settings/SettingsActivity.java').read_text()
assert ab.count('return Mode.BJZHOU_26972C;')==1 and 'return BJZHOU_26972C;' in ab and 'void write(Context context, String lensId, Mode mode)' not in ab
assert sharp.count('if (!isContrast(band)) return "0.00";')==2 and 'MASTER_DEFAULT = 0.00f' in sharp
assert 'getSharpnessValue() {\n        return 0.00f;' in pk
assert 'Iris26856ABSettings.write(' not in ui
assert 'verified_rawlens26931' not in (root/'app/build.gradle').read_text()
cm=(root/'app/src/main/cpp/CMakeLists.txt').read_text()
assert 'add_library(iris26856amaze SHARED' not in cm and 'add_library(iris26874bjpeg SHARED' not in cm
assert 'Iris26983COnLkrAndroidInterop.cpp' in cm and 'add_subdirectory(mgc1271_upstream)' in cm
print('PASS only-C settings and zero sharpening, independent C private and shared native ownership retained')

sel=(root/next(p for p in changed if p.endswith('/GlesMgcRawBaseFrameSelector.kt'))).read_text()
controller66=(root/next(p for p in changed if p.endswith('/CaptureController.java'))).read_text()
assert 'Iris27062CSnapshotPolicy.anchorEpoch' not in sel and 'Iris27062CSnapshotPolicy.ownedNormal27066' in sel
assert 'measureFrames(frames,owned)' in sel and 'Iris27062CSnapshotPolicy.severeBlur' in sel and 'Iris27062CSnapshotPolicy.longBlur' in sel
assert 'completePinnedPair27066' in controller66 and 'mIris27066PinnedTimestamp' in controller66 and 'Iris27062CSnapshotPolicy.contiguousSuffix' in controller66
assert 'while (!mIris27062SnapshotPinned && mIris26975CZslResultMap.size()' in controller66
print('PASS 27069 owned NORMAL admission, pinned RAW/result completion and ring-only continuity source wiring')
hdr67=(root/next(p for p in changed if p.endswith('/Iris27047SabreHdrShaders.kt'))).read_text()
map67=(root/next(p for p in changed if p.endswith('/DngProfileGainTableMap.kt'))).read_text()
policy67=(root/next(p for p in changed if p.endswith('/Iris27028SdrPolicy.kt'))).read_text()
shader67=(root/next(p for p in changed if p.endswith('/DngProfileGainTableRenderShader.kt'))).read_text()
assert 'signedResidual=(z-n)/sig;' in hdr67 and 'geom>=1.' in hdr67
assert 'quality*=smoothstep(1.,4.,distanceToUnsafe);' in hdr67 and 'if(q.y>.5)return;' in hdr67
assert 'frameWeight=texelFetch(uRejection,clamp(ivec2(referenceUv*vec2(sz)),ivec2(0),sz-1),0).r;' in hdr67
assert 'Iris27028SdrPolicy.broadExposureField27067(gains, mapPointsH, mapPointsV)' in map67
assert 'repeat(3) { pass(true,rx); pass(false,ry) }' in policy67
assert 'uProfileGainTableSize.z == 1 && min(uProfileGainTableSize.x,uProfileGainTableSize.y) >= 32' in shader67
print('PASS 27069 local LONG certificate, direct same-phase radiometry, inward-only feather and scoped SDR broad exposure')
eng68=(root/next(p for p in changed if p.endswith('/Iris26975CPinnedDonorProEngine.kt'))).read_text()
assert 'if (photo) return rangeEv ?: 0f' in eng68
assert 'val rangeEv = mergedRangeEv?.takeIf { admittedShortCount == 0 || shortRangeApplied }' in eng68
assert 'baselineExposureEv = profileBaseline27068,' in eng68
assert 'captureExposureCompensationEv = transaction.captureExposureCompensationEv,' in eng68
assert eng68.count('CONTROL_POST_RAW_SENSITIVITY_BOOST')==1
assert 'appliedOemBoostEv=0' in eng68
if live:
 raw68=next((root/'app/src/main/java').rglob('RawProcessor.kt')).read_text()
 assert 'baselineExposureEv ?: captureResult' in raw68 and 'postRawSensitivityBoost = 1f' in raw68
print('PASS Photo explicit source baseline, accepted SHORT restoration, Night and manual EV wiring')
if not live:sys.exit(0)
def stripDiagnosticGain27076(text):
 for new,old in [['                fragColor=vec4(encodeTone(rgb.r),encodeTone(rgb.g),encodeTone(rgb.b),src.a);\n                if(uMode27078==2 && uMeasure27013==0 && uCaptureProbe27032==0){\n                  vec3 v=fragColor.rgb*255.;\n                  vec3 l=vec3(.24,.68,.08);\n                  float y=dot(v,l);\n                  vec3 guide=vec3(0.);\n                  float total=0.;\n                  if(y<125.) {\n                    for(int j=-3;j<=3;j++)for(int i=-3;i<=3;i++){\n                      vec3 q=texture(uGuide,(vec2(p)+.5+vec2(i,j)*2.6)/vec2(size)).rgb*255.;\n                      float diff=dot(q,l)-y;\n                      float weight=1./(1.+diff*diff*.003+float(i*i+j*j)*.10);\n                      guide+=q*weight;\n                      total+=weight;\n                    }\n                    guide/=max(total,.00001);\n                  } else guide=v;\n                  vec3 key=mix(guide,v,smoothstep(76.,125.,y));\n                  float d=key.r-key.b;\n                  float h=(key.g-key.b)/max(d,1.);\n                  float warm=smoothstep(5.,21.,d)*smoothstep(-.06,.22,h)*(1.-smoothstep(.55,.81,h));\n                  float shade=warm*(1.-smoothstep(46.,118.,y));\n                  float z=irisTone(y)+shade*(17.*smoothstep(3.,35.,y));\n                  float cool=smoothstep(5.,32.,v.b-max(v.r,v.g))*smoothstep(75.,155.,y);\n                  float k=pow(max(z,0.)/max(y,.001),.67);\n                  k*=1.-.31*cool-.075*warm*smoothstep(62.,128.,y);\n                  vec3 diffC=v-vec3(y);\n                  vec3 localC=guide-vec3(dot(guide,l));\n                  float weak=1.-smoothstep(8.,37.,length(localC-diffC));\n                  vec3 delta=mix(diffC,localC,.54*weak*(1.-smoothstep(38.,105.,y)))*k;\n                  vec3 tint=vec3(1.,-1.,3.3)*warm*smoothstep(50.,125.,y)*min(1.,d/50.);\n                  delta+=tint-vec3(dot(tint,l));\n                  float room=min(z/max(.0001,-min(delta.r,min(delta.g,delta.b))),(255.-z)/max(.0001,max(delta.r,max(delta.g,delta.b))));\n                  \n                  float daylight=uLight27078;\n                  float w=mix(1.,.29*smoothstep(19.,88.,y)*(1.-smoothstep(110.,182.,y)),daylight);\n                  vec3 applied=clamp((vec3(z)+delta*min(1.,room))/255.,0.,1.);\n                  fragColor.rgb=mix(fragColor.rgb,applied,w);\n                }', '                fragColor=vec4(encodeTone(rgb.r),encodeTone(rgb.g),encodeTone(rgb.b),src.a);'], ['            uniform highp sampler2D uGuide;\n            uniform int uMode27078;\n            uniform vec4 uCurve27078[10];\n            uniform float uLight27078;\n            float irisTone(float v) {\n                const float nodes[11]=float[11](0.,12.,30.,55.,85.,125.,165.,195.,222.,240.,255.);\n                for(int n=0;n<10;n++) {\n                    if(v<=nodes[n+1]) {\n                        float d=v-nodes[n];\n                        vec4 k=uCurve27078[n];\n                        return ((k.x*d+k.y)*d+k.z)*d+k.w;\n                    }\n                }\n                return 255.;\n            }\n            void main() {\n                if(uMode27078==1) {\n                    fragColor=texelFetch(uGuide,ivec2(gl_FragCoord.xy)*16+ivec2(8),0);\n                    return;\n                }\n                ivec2 size=textureSize(uPhoto,0);', '            void main() {\n                ivec2 size=textureSize(uPhoto,0);'], ['            output?.recycle()\n            extra27078?.release()\n            target?.release()', '            output?.recycle()\n            target?.release()'], ['                drawQuad(photoTone27003Program); checkGlError("27013 unified tone draw")\n                if (iso27078>0 && exposureNs27078>0L && width>=9 && height>=9) {\n                    val sw=(width+7)/16\n                    val sh=(height+7)/16\n                    val bytes=ByteBuffer.allocateDirect(sw*sh*4)\n                    GLES30.glActiveTexture(GLES30.GL_TEXTURE2)\n                    GLES30.glUniform1i(guideUnit27078,2)\n                    val small=createRenderTarget(sw,sh)\n                    try {\n                        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,guide27078.textureId)\n                        GLES30.glUniform1i(mode27078,1)\n                        GLES30.glViewport(0,0,sw,sh)\n                        drawQuad(photoTone27003Program)\n                        GLES30.glReadPixels(0,0,sw,sh,GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,bytes)\n                        checkGlError("27078 display sample")\n                    } finally { small.release() }\n                    val fit=adaptive27078(bytes,iso27078,exposureNs27078)\n                    val corrected=createRenderTarget(width,height)\n                    extra27078=corrected\n                    GLES30.glViewport(0,0,width,height)\n                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,guide27078.textureId)\n                    GLES30.glUniform4fv(GLES30.glGetUniformLocation(photoTone27003Program,"uCurve27078[0]"),10,fit,0)\n                    GLES30.glUniform1f(GLES30.glGetUniformLocation(photoTone27003Program,"uLight27078"),fit[40])\n                    GLES30.glUniform1i(mode27078,2)\n                    drawQuad(photoTone27003Program)\n                    checkGlError("27078 adaptive Photo")\n                    destination=corrected\n                    GLES30.glUniform1i(mode27078,0)\n                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,0)\n                    GLES30.glActiveTexture(GLES30.GL_TEXTURE0)\n                    PLog.i(TAG,"27078 adaptive Photo iso=$iso27078 exposureNs=$exposureNs27078 light=${fit[40]}")\n                }\n', '                drawQuad(photoTone27003Program); checkGlError("27013 unified tone draw")\n'], ['                val guide27078 = createRenderTarget(width,height)\n                var destination = guide27078', '                val destination = createRenderTarget(width,height)'], ['            val mode27078=GLES30.glGetUniformLocation(photoTone27003Program,"uMode27078")\n            val guideUnit27078=GLES30.glGetUniformLocation(photoTone27003Program,"uGuide")\n            GLES30.glUniform1i(mode27078,0)\n            GLES30.glUniform1i(guideUnit27078,0)\n            fun bindToneInputs(curve:', '            fun bindToneInputs(curve:'], ['        var extra27078: RenderTarget? = null\n        var target: RenderTarget? = null\n        var output: Bitmap?', '        var target: RenderTarget? = null\n        var output: Bitmap?'], ["    // Plan only from the current capture's 8 + 16n display samples.\n    private fun adaptive27078(samples: ByteBuffer, iso: Int, exposureNs: Long): FloatArray {\n        fun smooth(lo: Double, hi: Double, value: Double): Double {\n            val t = ((value-lo)/(hi-lo)).coerceIn(0.0,1.0)\n            return t*t*(3.0-2.0*t)\n        }\n        val codes = DoubleArray(samples.capacity()/4)\n        var bright = 0.0\n        for (i in codes.indices) {\n            val j = i*4\n            val v = ((samples.get(j).toInt() and 255) + (samples.get(j+1).toInt() and 255) +\n                (samples.get(j+2).toInt() and 255))/3.0\n            codes[i] = v\n            bright += smooth(209.0,241.0,v)\n        }\n        codes.sort()\n        val broad = smooth(.018,.045,bright/codes.size)\n        val mid = smooth(100.0,126.0,(codes[(codes.size-1)/2]+codes[codes.size/2])*.5)\n        val x = intArrayOf(0,12,30,55,85,125,165,195,222,240,255)\n        val a = intArrayOf(0,7,21,43,68,95,145,179,214,235,255)\n        val b = intArrayOf(0,8,23,49,71,90,135,166,199,228,255)\n        val c = intArrayOf(0,7,21,44,66,93,126,154,180,207,255)\n        val y = DoubleArray(x.size) { (1.0-broad)*(a[it]+(b[it]-a[it])*mid)+broad*c[it] }\n        // Monotone cubic Hermite interpolation. All three anchor curves increase strictly.\n        val h = DoubleArray(10) { (x[it+1]-x[it]).toDouble() }\n        val s = DoubleArray(10) { (y[it+1]-y[it])/h[it] }\n        val d = DoubleArray(11)\n        fun end(i: Int,j: Int) = (((2*h[i]+h[j])*s[i]-h[i]*s[j])/(h[i]+h[j])).coerceAtLeast(0.0)\n        d[0]=end(0,1)\n        d[10]=end(9,8)\n        for (i in 1..9) {\n            val left=2*h[i]+h[i-1]\n            val right=h[i]+2*h[i-1]\n            d[i]=(left+right)/(left/s[i-1]+right/s[i])\n        }\n        val values=FloatArray(41)\n        fun rounded(v:Double, scale:Double)=(Math.rint(v*scale)/scale).toFloat()\n        for(i in 0..9) {\n            val t=(d[i]+d[i+1]-2*s[i])/h[i]\n            values[4*i]=rounded(t/h[i],1e11)\n            values[4*i+1]=rounded((s[i]-d[i])/h[i]-t,1e9)\n            values[4*i+2]=rounded(d[i],1e9)\n            values[4*i+3]=rounded(y[i],1e7)\n        }\n        values[40]=rounded(smooth(6.0,12.0,kotlin.math.log2(1e11/(iso.toDouble()*exposureNs))),1e9)\n        return values\n    }\n\n    internal suspend fun recalibratePhoto27003(source: Bitmap, iso27078: Int, exposureNs27078: Long,", '    internal suspend fun recalibratePhoto27003(source: Bitmap,']]:
  assert text.count(new)==1,"Adaptive Photo source changed"
  text=text.replace(new,old,1)
 sky='if (uSceneShoulder27042!=0 && finiteScene27038) {\n                        float x=dot(scene,weights);\n                        vec4 X=uCaptureX27032, Y=uCaptureY27032;\n                        float rel=x/X.x;\n                        float w=smoothstep(.11,.30,rel)*smoothstep(.30,.46,code27036);\n                        if(w>0.0){\n                            float z=log(rel), span=log(X.z/X.x);\n                            float mid=Y.x+.009;\n                            float sec=(Y.z-mid)/span;\n                            float slope=min(.185,1.18*sec);\n                            float target=z<=0.0?mid*exp(z*slope/mid):\n                                (z<span?captureSegment27032(z,0.,span,mid,Y.z,slope,min(2.*sec,uCaptureSlope27032.z*X.z)):captureCurve27032(x));\n                            float lum=decodeTone(target);\n                            vec3 c=scene/x-vec3(1.);\n                            float blue=max(c.b,0.);\n                            float amount=blue*blue/(.20+blue*blue);\n                            vec3 chroma=c*uSaturation27005*1.40;\n                            chroma+=vec3(.072,-.071,.51)*blue*amount*uSaturation27005;\n                            chroma-=vec3(dot(chroma,weights));\n                            // Reduce weak color casts close to clipped white. Keep saturated colors.\n                            float energy=dot(c,c);\n                            float fragile=.11/(.11+energy);\n                            chroma*=1.-smoothstep(.68,.99,target)*(.18+.76*fragile)*smoothstep(-.14,.14,c.r-c.g);\n                            float hi=max(max(chroma.r,chroma.g),chroma.b)*lum/max(1.0-lum,1e-6);\n                            float lo=-min(min(chroma.r,chroma.g),chroma.b);\n                            float roll=pow(1.+pow(max(hi,0.),4.)+pow(max(lo,0.),4.),-.25);\n                            vec3 display=lum*(vec3(1.)+chroma*roll);\n                            rgb=mix(legacy27036,display,w);\n                            shadowEligible27053=true;\n                        }\n                    } else if(finiteScene27038 && highlight27036>0.0) {'
 assert text.count(sky)==1, "Sky Trial 2 source changed"
 text=text.replace(sky,'if(finiteScene27038 && highlight27036>0.0) {',1)
 for new,old in [('                float whiteEvidence27076=0.0;\n                float measuredRecovery27076=0.0;\n', '                float terminalClip27060=0.;\n'), ('                    // Keep the identical ordinary SDR finish as the baseline, including\n                    // the existing warm correction. A valid NORMAL scene can supply the\n', '                    if(finiteScene27038&&sceneTag27038==16384u)terminalClip27060=fallback;\n                    // Keep the identical ordinary SDR finish as the baseline, including\n                    // the existing warm correction. A valid NORMAL scene can supply the\n'), ('                    // Censored lower bounds do not establish a darker highlight.\n                    // Use the continuous unrecovered clipping coverage, not its\n                    // partial/terminal classification, and only at bright legacy codes.\n                    if(finiteScene27038){\n                        whiteEvidence27076=fallback*smoothstep(.92,.975,code27036);\n                        measuredRecovery27076=float((evidence27036>>6u)&63u)/63.0;\n                    }\n', ''), ('                // Single continuous display-white shoulder for observed and censored\n                // radiance. Avoid a discontinuity caused by switching clipping tags.\n                // Keep the probe and all lower luminances unchanged.\n                if(uMeasure27013==0 && uCaptureProbe27032==0) {\n                    float whiteCode27076=encodeTone(dot(rgb,weights));\n                    rgb=mix(rgb,vec3(1.),max(whiteEvidence27076,(1.0-measuredRecovery27076)*smoothstep(.960,.987,whiteCode27076)));\n                }\n', '                // Fully censored sensor samples have no measured highlight color.\n                // Terminal display white is not recovered radiance. Keep the scene\n                // and fit unchanged; gain follows the existing SDR-linked shoulder.\n                rgb=mix(rgb,vec3(1.),terminalClip27060);\n')]:
  assert text.count(new)==1, "approved highlight continuity source changed"
  text=text.replace(new,old,1)
 for new,old in [('                    dump.gainFootprint27074(sdrBase.width,sdrBase.height,width,height)\n', ''), ('        GLES30.glUniform1i(GLES30.glGetUniformLocation(rawLumaResidualProgram,"uRecordFootprint27074"),if(measure27034 && !probe27049 && Iris27024StageDump.current()!=null)1 else 0)\n', ''), ('            uniform int uRecordFootprint27074;\n', ''), ('                float footprintCode27074=255.0;\n', ''), ('                    if(uRecordFootprint27074!=0){\n                        ivec2 cell=ivec2(int(gl_FragCoord.x),int(uMapSize27034.y)-1-int(gl_FragCoord.y));\n                        ivec2 idealFirst=cell*dims/ivec2(uMapSize27034);\n                        ivec2 idealLast=((cell+1)*dims+ivec2(uMapSize27034)-1)/ivec2(uMapSize27034)-1;\n                        ivec4 d=ivec4(first-idealFirst,last-idealLast)+1;\n                        footprintCode27074=float((any(lessThan(d,ivec4(0)))||any(greaterThan(d,ivec4(2))))?255:(d.x+4*d.y+16*d.z+64*d.w));\n                    }\n\n', ''), ('                if(uMeasure27034!=0){fragColor=vec4(vec3(strengthRatio),uRecordFootprint27074!=0?footprintCode27074:1.0);return;}\n', '                if(uMeasure27034!=0){fragColor=vec4(vec3(strengthRatio),1.0);return;}\n')]:
  assert text.count(new)==1, "gain evidence instrumentation changed"
  text=text.replace(new,old,1)
 return text


for name in ('Iris27024NoiseSupport.kt','Iris26985CLkrNative.java','Iris27027SharpenSupport.kt','GlesMgcSharpenShaders.kt','Jpeg444ExportEncoder.kt','RawSrgbPass.kt','RawSceneExposureEstimator.kt','RawSceneExposureMatcher.kt','dngCreator.cpp','AndroidManifest.xml'):
 paths=[p for p in base if p.endswith('/'+name)];assert paths,name;assert all(base[p]==expected[p] for p in paths),name
assert all(base[p]==expected[p] for p in base if ('/cpp/' in p or '/jniLibs/' in p or '/assets/' in p) and p not in changed and p in expected)
def read(name):
 p=next(p for p in expected if p.endswith('/'+name));return ((root if live or p in changed else b.BASE)/p).read_text()
if live:
 k=read('Iris26998GlesMgcRawSpatialStacker.kt');s=read('Iris27020SabreAuxiliaryShaders.kt');d=read('Iris27024StageDump.kt');svc=read('Iris27030DiagnosticArchiveService.kt')
 if live:
  c=(R/next(p for p in base if p.endswith('/Iris27023RawCalibration.kt'))).read_text()
  assert 'val old=qualifyMetadata(' in c and 'phase_response_disagreement' in c and 'scales[c]=(1-offset)/(1+fit.slope)' in c and 'ratio*common>=1.0' in c and 'gridWidth27031' in c and 'blockResiduals' in c
 assert 'ratio*=fit.exposureCorrection27030' in k and k.index('ratio*=fit.exposureCorrection27030')<k.index('uniform1f(activeAlignment27023,"uExposureScale",ratio)') and 'noiseFrame27024(calibration,null,ratio)' in k
 assert 'frameWeight=min(frameWeight,texelFetch(uRejection,center,0).r);' in s and 'oWeight=vec2(min(center,sum/weights),texelFetch(uMask,p,0).g);' in s and s.count('smoothstep(0.0,4.0,float(d))')==2
 assert all(x in s for x in ('uShortCandidate0','uShortCandidate1','uShortNoiseShot0','uShortNoiseRead0','rawSupport','uReverseFlow'))
 assert 'if(shortCount27020+gainCount27020==0){scene27020=accumulatedColor' in k and 'counts[1]==0L' in k and 'rangeScale27020=1f' in k
 assert 'fullHdrCombine27040' in k and 'Iris27047SabreHdrShaders.longGather27060' in k and 'shortCandidate27031' not in k and 'wide27040 = unifiedHdr27040' in k
 assert d.count('DngCaptureDiagnostics.makerNote(extraFacts=emptyMap())')==1 and 'DngCaptureDiagnostics.makerNote()' not in d
 assert 'noBackupFilesDir' in d and 'durableText27070(File(dir,".ready"),dir.name)' in d and 'commitPublished27070' in d and 'published JPEG bytes differ' in d
 assert svc.index('while(!ready.isFile)')<svc.index('ZipOutputStream(DigestOutputStream') and all(x in svc for x in ('START_REDELIVER_INTENT','Executors.newSingleThreadExecutor()','Iris27070LosslessDng.encode','expectedNames','durableText27070(digestFile,expected)','publishDiagnosticArchive','cleanupFailed27070','recoverReleased27070'))
 assert 'connectedShort27032' in s and 'connectedShortGpu27037' in s and 'connectedShortGpu27037' in k and 'GL_RG8' in k
 assert 'gainTableWitnesses' in d and 'graphTexture27037' in d and 'val rw=w;val rh=h' in d
 assert '27070-[0-9]+-[0-9a-f-]{36}' in svc
 if live:
  e=read('Iris26975CPinnedDonorProEngine.kt')
  assert 'preparation.finalShortGain?.let { it * profileScale27023 }' in e and 'adaptiveHighlight27032' in e
 if live:
  e=read('Iris26975CPinnedDonorProEngine.kt')
  assert 'planCaptureHighlight27032' in read('Iris27028SdrPolicy.kt') and 'captureScene27032' in read('RawDemosaicProcessor.kt')
 assert 'clipFallbackFeatherHorizontal27032' in s and 'exportedUnifiedEvidence27040=evidence27020' in k and 'encodeUnified27040' in read('Iris27023AuxiliaryLateResolve.kt')
 assert 'uReferenceEvidence27032' in s and 'oClipFallback27032=clip*(1.0-smoothstep(0.001,0.5,a))' in s
 if live:
  e=read('Iris26975CPinnedDonorProEngine.kt')
  assert 'auxiliaryClipFallback27032' in read('MultiFrameStacker.kt') and 'auxiliaryClipFallback27032' in read('RawDemosaicProcessor.kt')
 if live:
  e=read('Iris26975CPinnedDonorProEngine.kt')
  assert 'float residual=max(fallbackPair.g,fallback*(1.-accepted));' in read('Iris27023AuxiliaryLateResolve.kt') and 'for(int d=1;d<=6 && fallback<1.;d++)' in read('Iris27023AuxiliaryLateResolve.kt')
 if live:
  e=read('Iris26975CPinnedDonorProEngine.kt')
  assert 'captureRawRgbAt27032' in read('RawOutputPass.kt') and 'uCaptureScene27032!=0' in read('RawOutputPass.kt') and 'captureClipSource27032 = borrowedGpuSource.textureId' in read('RawDemosaicProcessor.kt')
 assert 'bool observed27036=' in read('GpuReferenceGainmapProducer.kt') and 'mix(rendered27036,conservative27036,fallback*(uSceneShoulder27042!=0?sceneJoin27042:1.0))' in read('GpuReferenceGainmapProducer.kt') and 'mix(captureFinish27032(rgb,scene),rgb,fallback)' not in read('GpuReferenceGainmapProducer.kt')
 if live:
  e=read('Iris26975CPinnedDonorProEngine.kt')
  assert 'captureScene27034 = captureScene27032.takeIf { photo1291 }' in e and 'captureScene27032?.recycle()' in e
 if live:
  e=read('Iris26975CPinnedDonorProEngine.kt')
  assert 'selectedRaw27036(referenceFirstFrames, sourceBounds, whiteLevel)' in read('experimentc/original129/processor/GlesMgcRawFusion.kt') and 'Iris27070RawWitness.stage(dir,i,f,ch,orientation27070, f===reference)' in d and 'take(3)+burst.auxiliaryFrames27020' in d
 if live:
  e=read('Iris26975CPinnedDonorProEngine.kt')
  assert e.index('exact_pre_jpeg_sdr')<e.index('Jpeg444ExportEncoder.write(')<e.index('Iris26975CDonorMediaStorePublisher.publish(')<e.index('dump.recordLog27070()')
 if live:
  e=read('Iris26975CPinnedDonorProEngine.kt')
  assert 'val dump=transaction.diagnosticDump27041' in e and 'finally { if (diagnosticLease27041) Iris27024StageDump.captureEnded() }' in read('Iris26972CCaptureToGallery.kt')
 if live:
  b.exact(R,'27078_EXPECTED_FULL_APP.sha256','live source scope')
  p=(R/next(p for p in base if p.endswith('/Iris27020CAuxiliaryPolicy.java'))).read_text();ui=(R/next(p for p in base if p.endswith('/CameraActivity.java'))).read_text()
  assert 'hasCoherentHighlight' in p and 'physicalRoleMatches27041(p.normalShutterNs,p.normalIso,r.role,actualSs,actualIso)' in p and 'new Request(Role.SHADOW_GAIN,normalSs,probe)' in p and 'resumePending(this)' in ui
  xml=ET.parse(R/'app/src/main/AndroidManifest.xml').getroot();a='{http://schemas.android.com/apk/res/android}'
  assert {'android.permission.FOREGROUND_SERVICE','android.permission.FOREGROUND_SERVICE_DATA_SYNC'}<={x.attrib[a+'name'] for x in xml.findall('uses-permission')}
  service=next(x for x in xml.findall('application/service') if x.attrib[a+'name'].endswith('.Iris27030DiagnosticArchiveService'))
  assert service.attrib[a+'exported']=='false' and service.attrib[a+'foregroundServiceType']=='dataSync' and service.attrib[a+'stopWithTask']=='false'
 print('PASS C OFF connected SHORT, physical range, adaptive SDR plan, consolidated diagnostic ZIP and protected native and capture session ownership')
 assert 'uConnectedState27033' in s and 'computeState27033' in s and 'uConnectedState27033' not in k
 assert 'claimArchive' in d and 'reserve27070' in d and 'releaseArchive' in svc and 'cleanupFailed27070' in svc and 'Iris27070SessionGate' in d
 assert 'yellowCandidate27033' in read('GpuReferenceGainmapProducer.kt')
 print('PASS 27033 narrow yellow correction, direct SHORT provenance and bounded diagnostic archive scope')
if live:
 cal=read('Iris27023RawCalibration.kt');stack=read('Iris26998GlesMgcRawSpatialStacker.kt');tone=read('GpuReferenceGainmapProducer.kt');scene=read('RawOutputPass.kt');late=read('Iris27023AuxiliaryLateResolve.kt');eng=read('Iris26975CPinnedDonorProEngine.kt');gain=read('GainmapSource.kt');dump=read('Iris27024StageDump.kt');service=read('Iris27030DiagnosticArchiveService.kt')
 assert 'shortExposureCorrection27034' in cal and 'supported.size<8' in cal and 'phase.any' in cal and 'actual !in 2.0..17.0' in cal
 assert 'qualifyShort27062(calibrationMoments27030' in stack and 'ratio*=correction27034' in stack and 'releaseTexturesFrom(transient)' in stack and 'ratio*=fit.exposureCorrection27030' in stack
 assert 'preserveWarm27034(rgb,encoded)' in tone and 'uCaptureProbe27032' in tone and 'protectCapture27033' in tone
 assert 'float residual=max(fallbackPair.g,fallback*(1.-accepted));' in late and 'acceptedFootprint27034' in scene and 'uint word27036=(valid27036?(lowerBound27038?12288u:8192u):4096u)|(acceptedCode27036<<6)|residualCode27036;' in scene and tone.count('sceneTag27038==12288u')==1
 assert 'measureGainCapacity27034' in tone and 'reduceGainCapacity27036' in tone and 'renderRatioGrid27036' in tone and 'setRatioMax(fullHdrRatio' in tone and 'setDisplayRatioForFullHdr(fullHdrRatio)' in tone and 'uSceneExposure27035' in tone and 'sumEv+=peakEv27049*(3.0*y*y*y/(1.0+2.0*y*y))*min(normalizedStrength,1.0);' in tone
 assert 'captureScene27034 = captureScene27032.takeIf { photo1291 }' in eng and 'captureScene27032?.recycle()' in eng and 'captureScene27034: Bitmap?' in gain
 assert '27070-[0-9]+-[0-9a-f-]{36}' in dump and '27070-[0-9]+-[0-9a-f-]{36}' in service
 print('PASS 27034 exact color/SHORT/adaptive gainmap and diagnostics identity scope')

if live:
 assert 'adaptiveHighlight27032 = photo1291 && preparation.hdrRatio != null' in eng and 'normalClip27035' in stack and 'normalClip27035' in read('MultiFrameStacker.kt') and 'captureSceneExposureGain27035' in eng and 'captureSceneExposureGain27035' in gain
 assert 'uSceneExposure27035' in tone and 'float peak27049=uHdrShoulder27042.z*uSceneExposure27035;' in tone and 'float peakEv27049=log2(1.0+1.5*(excess27049/(3.0+excess27049)));' in tone
 assert 'tag==8192u&&!any(isnan(scene))&&!any(isinf(scene))' in tone and 'float physical27047=' not in tone
 native=R/'app/src/main/cpp/iris26985c_lkr2420/tools/lkr-lite/src/main/cpp'
 assert 'IRIS27035C_LKRL_DERING' in (native/'lkrl_adapter.cpp').read_text()
 assert 'wnet_feat' in (native/'CMakeLists.txt').read_text() and (native/'iris27035_wnet.h').is_file()
 assert 'directClipped27038=e.a==3.0&&e.r>=0.95&&e.b>=0.002' in s and 'if(bad>0.0){oWeight=vec4(0);return;}' in s
 assert 'if(graph27037!=null)return null' in dump and 'val rw=w;val rh=h' in dump and 'pref_iris_27038_full_replay' not in read('preferences.xml')
 assert 'cachedScene27038!==scene' in tone and 'releaseCaptureScene27038(captureScene27032)' in eng
 assert 'GLES30.GL_RG8,\n            GLES30.GL_R16F,' in stack and 'GLES30.GL_R32I,\n            GLES30.GL_R32UI,\n            GLES30.GL_RG16F,' in stack
 assert 'estimatedTextureBytes(spec) // Complete memory-accounting contract before allocation.' in stack
 assert 'if(failure27039!=null)failure27070=true' in dump and 'gate.capturing(dir.name)&&!failure27070' in dump and 'published JPEG bytes differ' in dump
 assert 'dump?.finish("${failure.javaClass.simpleName}: ${failure.message}")' in eng and 'throw failure' in eng
 assert 'withContext(NonCancellable)' in eng and 'cleanup27039("merged RGB")' in eng
 print('PASS 27035 independent NORMAL/SHORT HDR ownership and existing prior source contracts')

if live:
 assert 'Iris27047SabreHdrShaders.demand47' not in stack and all(x in stack for x in ('Iris27047SabreHdrShaders.roleEvidence27060','Iris27047SabreHdrShaders.roleShortFinal27060','Iris27047SabreHdrShaders.roleLongSpatial27060','Iris27047SabreHdrShaders.roleLongFinal27060')) and 'Iris27047SabreHdrShaders.longSupport' in stack
 assert 'wideResolve27040' in stack and 'wideConvert27040' in stack and 'wideGreen27040' in stack
 assert 'encodeUnified27040' in late and 'unifiedHdrEvidence27040' in read('MultiFrameStacker.kt') and 'unifiedHdrEvidence27040' in read('RawDemosaicProcessor.kt')
 assert 'm=clamp(min(m,lo(w)),0.,1.)' in s and 'rgb=mix(base,sc/max(sw,vec3(1e-7)),m)' in s and 'vec3 denominator=nw+lw' in s
 assert 'double[] target={4.0,16.0};' in read('Iris27020CAuxiliaryPolicy.java')
 print('PASS unified FULL HDR source and ownership contract; existing unified fusion retained')

if live:
 burst=read('Iris26975COriginalRawBurst.kt');gallery=read('Iris26972CCaptureToGallery.kt');spool=read('Iris26972CPhysicalRawSpool.kt');aux=read('Iris27020CAuxiliaryRawSpool.kt')
 assert 'physicalRoleMatches27062(ref.metadata.exposureTimeNs' in burst and 'HIGHLIGHT_SHORT -> meta.sensitivityIso==ref.metadata.sensitivityIso' not in burst
 assert 'if (!accepted) continue' not in stack and 'shortAlignment27023' not in stack and 'assessAuxiliaryGpu27037(global,gridW,gridH,false,ratio)' in stack
 assert 'no_measured_gain_benefit' not in aux and 'measured_LONG_sharpness_floor27041' in stack and 'per_phase_calibration_unqualified' in stack
 assert gallery.index('Iris27024StageDump.open(context,diagnosticId27070)')<gallery.index('spool.withOriginalDonorRawBurst')<gallery.index('rawBurst.validateAgainst(shutter)',gallery.index('spool.withOriginalDonorRawBurst'))
 assert 'burst.validateAgainst(shutter)' not in spool and 'dump27041?.ingressFailure27041(failure)' in gallery and 'if(handedOff)return' in dump and '27070-[0-9]+-[0-9a-f-]{36}' in service
 print('PASS 27041 physical SHORT/GAIN ingress, no legacy SHORT whole-frame gate, local LONG ownership, failure isolation')

if live:
 assert 'uSceneShoulder27042' in tone and 'cachedScene27038===scene27034' in tone and 'float peakEv27049=log2(1.0+1.5*(excess27049/(3.0+excess27049)));' in tone
 assert 'finiteScene27038&&sceneY>0.0?-1.0-sceneY:-1.0' in tone and 'sceneShoulder27042=true' in read('Iris27028SdrPolicy.kt')
 assert 'lumaJoin27043' in tone and 'float gain27047=' not in tone and 'strengthRatio=exp2(count>0.0?sumEv/count:0.0);' in tone
 assert 'Iris27047HdrProjectiveFit.fitGpuMatches' in stack and 'HDR_projective_unqualified27047' in stack and 'reverse27023' not in stack and 'Iris27047SabreProjectiveField.make' in stack
 assert 'phase=c^uCfaPattern' in s and 'scope*tapSupport27044' in s and 'weight=min(weight,tapSupport27044)' in s
 assert 'target27045=mix(y,4.,smoothstep(.64,.965,q27045))' not in tone and 'if(m>0.&&valid(sc,sw))m=max(m,smoothstep(.90,.98,peak27046));' not in s and 'if(uHasShort && m<1. && max(max(phase.x,phase.y),max(phase.z,phase.w))>=.98)' in s and 'if(b.a>0. && !any(isnan(b)) && !any(isinf(b)))base=b.rgb;' in s and 'return witnesses>=2;' in read('Iris27047SabreHdrShaders.kt') and 'if(partial && all(lessThan(n,vec4(.98))))return;' in read('Iris27047SabreHdrShaders.kt') and 'oWeight.g=1.;' in read('Iris27047SabreHdrShaders.kt') and 'hdrDefringe(p,src.rgb,xyz,hdrGate)' in read('Iris27018ChromaCleanup.kt')
 print('PASS projective HDR registration, separate censored brightness, HDR chroma cleanup and monotonic scalar HDR ownership')

# Capture ingress is unchanged and protected; run the existing semantic guard on live source.
if live:assert 'beneficialShadowQuads27062(noise(reference),noise(m),sceneEvidence27022,m.exposureProduct/reference.exposureProduct)' in read('Iris27020CAuxiliaryRawSpool.kt')
if live:
 burst=read('Iris26975COriginalRawBurst.kt')
 assert 'meta.sensorTimestampNs < firstTailTimestamp27048' in burst and 'meta.frameNumber < firstTailFrame27048' in burst
 assert 'meta.sensorTimestampNs > lowerTs27061' in burst and 'meta.frameNumber > lowerFrame27061' in burst
 assert 'seenTimestamps.add(meta.sensorTimestampNs)' in burst and 'seenFrameNumbers.add(meta.frameNumber)' in burst
 assert 'meta.sensorTimestampNs>frames.last().metadata.sensorTimestampNs' not in burst
 print('PASS actual pilot/auxiliary/tail ingress window and existing identity checks')

if live:
 # Failure-only focus recovery: existing geometry gate and original requests remain mandatory.
 shutter=read('Iris26972CCamera2ShutterSession.kt');controller=read('CaptureController.java')
 assert 'if (!geometryMatches || !withinAnalog27074 || !exactGroup.admit(actualTime, actualIso))' in shutter
 assert 'kotlin.math.abs(a-b)<=.05f' in shutter and '&& hdrFocusOnlyRejected27050 && !hdrOtherRejected27050' in shutter
 assert 'cropMatches&&zoomMatches&&!focusMatches' in shutter and 'exactGroup.shutter(),exactGroup.iso(),actualTime,actualIso,allowSnapshotIsoRounding27074' in shutter
 assert 'nextResult==1' in shutter and 'HDR_GEOMETRY_REJECT' in shutter
 assert 'final int retryCount=Math.min(missing,owner.attemptsRemaining());' in controller and 'focusRecoveryRequest27050=null;' in controller
 assert '!focusRecoveryAttempted27050 && !cLockedGroup && owner.needsHdrFocusRetry27050()' in controller
 assert 'focusFrozen27022 && direct27022 && !cLockedGroup' in controller and 'recovery.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_OFF);' in controller
 assert 'captureSession.captureBurst(requests,onlyC,captureHandler)' in controller and 'IRIS_27062_CONTIGUOUS_NORMAL_TOPUP' in controller
 assert 'captureSession.captureBurst(tail27061,onlyC,captureHandler)' not in controller and 'captureSession.captureBurst(cAuxEligible27020 ?' not in controller
 assert 'normalPairMatches' in read('Iris26980CExactExposureGroup.java') and 'withinAnalogLimit' in shutter and 'SENSOR_MAX_ANALOG_SENSITIVITY' in controller
 import re
 gp=next(p for p in base if p.endswith('/GpuReferenceGainmapProducer.kt'))
 old=(b.BASE/gp).read_text(); new=(R/gp).read_text()
 assert b.sha(b.BASE/gp)==base[gp]
 pattern=r'(private val PHOTO_TONE_27003_FRAGMENT_SHADER = """)(.*?)(""")'
 assert len(re.findall(pattern,old,re.S))==len(re.findall(pattern,new,re.S))==1
 assert old.replace('                                dump27037?.selectFinalToneRegions27037(data,sampleSize)\n','')==stripDiagnosticGain27076(new), 'Gainmap processing changed beyond diagnostic evidence' 
 print('PASS strict physical admission and exact approved SDR continuity and unchanged gain-map generator; snapshot-tail acquisition')

# Preserve all prior C capture and rendering owners. The only new processing is
# local noise evidence and its one-time consumption in default Photo denoise.
if live:
 stack=read('Iris26998GlesMgcRawSpatialStacker.kt');sh=read('Iris27020SabreAuxiliaryShaders.kt');raw=read('RawDemosaicProcessor.kt');cfg=read('Iris26998MgcGpuDenoiseConfig.kt')
 assert 'localSupport27051(GlesMgcRawSabreShaders.merge)' in sh and 'localSupport27051(Iris27047SabreHdrShaders.longGather27060)' in sh
 assert 'w.g*w.g*uLocalVariance' in sh and 'variance/uBaselineVariance' in sh and 'if(ev.a>=0.98 && ev.g<1.0)return 256u' in sh
 assert 'variance=(1.0-m)*(1.0-m)*variance+m*m*sh.a/(sh.g*sh.g)' in sh
 assert 'val baseline=model.read[1]+model.shot[1]*local.signal' in stack and 'mgcSpatialStrengthMap = localStrength27051' in stack
 assert 'defaultDenoiseMetadata.copy(mgcSpatialStrengthMap=null), timing)' in raw and 'if (applyDefaultDenoise && photo1291)' in raw
 assert 'useSabreModel && adjustablePhoto27008' in cfg and 'val lumaEnabled = finiteLumaScale > 0f' in cfg and 'val lumaConfig = if (lumaEnabled)' in cfg
 assert all(base[p]==expected[p] for p in base if p.endswith(('/Iris27018ChromaCleanup.kt',)))
 assert all(b.sha(R/p)==expected[p] and b.sha(b.BASE/p)==base[p] for p in base if p.endswith('/CaptureController.java'))
 print('PASS local Sabre variance ownership, luma zero guard, protected capture session/HDR and finishing; capture request WB is scoped separately')

# 27052 transfer-only scope; keep exact HDRNet math and physical capture owners.
if live:
 raw=read('RawDemosaicProcessor.kt'); alg=read('DngPhotonProfileGainTableAlgorithm.kt'); engine=read('Iris26975CPinnedDonorProEngine.kt'); coordinator=read('RawCaptureProfileCoordinator.kt')
 assert 'deferHdrNetUpload27052 = photo1291' in engine and 'deferHdrNetUpload27052 = deferHdrNetUpload27052' in coordinator
 assert 'deferHdrNetUpload27052 = deferHdrNetUpload27052 && borrowedGpuSource != null' in raw
 assert 'if (input.deferHdrNetUpload27052)' in alg and 'input.installProfileGainTableTexture(map, 0)' in alg and 'input.installProfileGainTableTexture(map, generated.textureId)' in alg
 assert 'if (allFinite) buffer.put(gains)' in raw and 'metadata.profileGainTableMap?.sdrMonotonic27028' in raw
 assert 'GLES30.GL_R32F' in raw and 'GLES30.GL_UNPACK_ALIGNMENT, 1' in raw and 'GLES30.GL_UNPACK_ROW_LENGTH, 0' in raw and 'GLES30.GL_PIXEL_UNPACK_BUFFER, 0' in raw
 assert all(base[p]==expected[p] for p in base if p.endswith(('/DngPhotonProfileGainTableGenerator.kt','/RawEngineTonePass.kt')))
 print('PASS exact C Photo deferred upload scope; unchanged HDRNet math, guard, shaders, local noise and capture session')

if live:
 assert "googleLtm27054 != null ->" in read("RawDemosaicProcessor.kt")
 assert "Iris27054LtmSettings.freeze()" in read("Iris26975CPinnedDonorProEngine.kt")
 assert "RawGoogleLtmGl()" in read("RawDemosaicProcessor.kt")
print("PASS Google LTM scoped route and physical source allowlist")

# Correct actual 27055 packaged-asset failure, preserve the original curve-bank data and route.
assert all(base[p]==expected[p] for p in base if p.endswith(('/RawGoogleLtmPlanGl.kt','/Iris27054LtmSettings.kt')))
if live:
 ui=read('SettingsActivity.java');prefs=read('preferences.xml')
 plan=read('RawGoogleLtmPlanGl.kt');settings=read('Iris27054LtmSettings.kt')
 assert 'val ASSET = "experimentc/original129/mgc_ltm/curve_bank.bin.gz".removeSuffix(".gz")' in plan
 assert 'context.assets.open(ASSET).use(::uploadBank)' in plan and 'GZIPInputStream' not in plan
 assert 'pref_iris_google_ltm_ratio' not in settings+ui+prefs
 assert 'private const val DEFAULT_HDR_RATIO = 9.8f' in settings and settings.count('Iris27054LtmSettings(DEFAULT_HDR_RATIO,')==2
 assert all(k in settings and k in prefs and k in ui for k in ('pref_iris_google_ltm_dehaze','pref_iris_google_ltm_dha'))
assert all(base[p]==expected[p] for p in base if p.endswith(('/RawGoogleLtmGl.kt','/RawGoogleLtmExposureGl.kt','/RawGoogleLtmDehazeGl.kt','/RawGoogleLtmDehazeOptions.kt','/curve_bank.bin.gz')))
print('PASS exact curve-bank loader, fixed 9.8x, retained sliders, original shader and asset bytes protected')

if live:
 # The existing source guard advances only for the explicitly changed contracts.
 assert 'pref_iris_google_ltm_ratio' not in ui+prefs
 policy=read('Iris27020CAuxiliaryPolicy.java');hdr=read('Iris27047SabreHdrShaders.kt');fit=read('Iris27047HdrProjectiveFit.java')
 assert 'p.auxiliary.contains(r)' in policy and 'physicalRoleMatches27041(p.normalShutterNs,p.normalIso,r.role,actualSs,actualIso)' in policy
 assert 'r.role==Role.SHADOW_GAIN || Math.abs(actualSs/(double)r.shutterNs-1)<=.05' in policy
 assert 'actualIso!=r.iso' not in policy
 assert 'if(texelFetch(uCertificate,cp,0).r<0.)return;' in hdr and 'vec4 tol=vec4(.175)+.7*(phaseHi-phaseLo);' in hdr
 assert 'if(texelFetch(uCertificate,cp,0).r<.1){if(!legacyWitness(p,sz,z))return;}' in hdr
 assert 'err[first]>2.0&&err[second]>2.0' in fit and 'out[y*cw+x]=-.25f;' in fit
 assert 'getBoolean(key(lens,chroma)+"_enabled",chroma)' in read('Iris26998CDenoiseSettings.java')
 assert 'new float[]{0f,0f,1f,0f,1f}' in read('Iris26998CDenoiseSettings.java')
 assert 'coerceIn(0f, 6f)' in read('Iris26998MgcGpuDenoiseConfig.kt') and 'coerceIn(0f, 6f)' in read('RawDemosaicProcessor.kt')
 assert 'it in 0f..96f' in read('MgcLumaNoiseModel.kt') and 'lumaMaster.setRuntimeMaxValue(visible && cameraMode == CameraMode.MOTION ? 6f : 2f)' in ui
 android='{http://schemas.android.com/apk/res/android}';app='{http://schemas.android.com/apk/res-auto}';xml=ET.fromstring(prefs)
 settings_by_key={item.attrib.get(android+'key'):item for item in xml.iter()}
 assert settings_by_key['pref_iris_luma_denoise_v2'].attrib[app+'maxValue']=='6.0'
 assert settings_by_key['pref_iris_26998_c_denoise_chroma'].attrib[android+'defaultValue']=='true'
 if live:
  # Require byte-identical independent LONG and observed SHORT bodies, even though
  # the containing shader owner is modified for the local censored path.
  path=next(p for p in base if p.endswith('/Iris27047SabreHdrShaders.kt'))
  before=(b.BASE/path).read_text()
  assert b.sha(b.BASE/path)==base[path] and b.sha(R/path)==expected[path] and hdr== (b.CAND/path).read_text()
  assert all(base[p]==expected[p] for p in base if p.endswith(('/Iris27020CAuxiliaryRendezvous.java','/RawEngineTonePass.kt','/Iris27018ChromaCleanup.kt')))
 assert 'if(e.a>=1. && accepted<1.)evidence=16384u|uint(clamp(floor(accepted*127.),0.,126.));' in late and 'terminalClipFootprint27060' in scene and 'whiteEvidence27076' in tone and 'measuredRecovery27076' in tone
 assert 'tag==8192u&&!any(isnan(scene))&&!any(isinf(scene))' in tone
 print('PASS actual exposure admission, bounded partial/full censor recovery, motion evidence, default chroma and luma range; protected finishing and independent LONG')

# 27057: native reconstruction replaces only observed SHORT sampling. All other historical guards remain.
if live:
 stack=read('Iris26998GlesMgcRawSpatialStacker.kt'); hdr=read('Iris27047SabreHdrShaders.kt'); aux=read('Iris27020SabreAuxiliaryShaders.kt'); resolve=read('Iris26998GlesMgcSabreResolveShaders.kt')
 assert 'Iris27047SabreHdrShaders.demand47' not in stack and 'Iris27047SabreHdrShaders.shortWeight else' not in stack
 assert 'if(isShort)nativeGather27057 else auxiliaryGather27047' in stack and 'Iris27047SabreHdrShaders.roleShortFinal27060' in stack and 'Iris27047SabreHdrShaders.roleLongFinal27060' in stack and 'Iris27047SabreHdrShaders.longGather27060' in stack
 assert 'uniform1f(program,"uShortRatio",calibration.inputGain)' in stack and 'calibration.gains[it]/calibration.inputGain' in stack
 assert 'renderNativeShort27057(currentRaw,currentExtracted,calibration,' in stack and 'shortIndex27057=shortCount27020' in stack
 assert 'uShortIndex27057==0?vec2(scope,0.):vec2(0.,scope)' in resolve and 'float weight=admission*scope;' in resolve and 'sampleRgb.a<1.0' in resolve
 assert 'm=clamp(min(max(weights.x,weights.y),a.a),0.,1.)' in aux and 'vec3 w=vec3(oColorAndRWeight.a)' in aux
 assert 'nativeShortSupport27057' in stack and 'nativeShortLocalSupport27057' in stack
 assert 'nativeHdrCombine27060 else Iris27020SabreAuxiliaryShaders.fullHdrCombine27040LongOnly27060' in stack and 'nativeShortComposite27057' in stack
 assert stack.index('renderSabreResolve(\n                accumulatedColor = scene27020')<stack.index('val composite=linkProgram(Iris26998GlesMgcSabreResolveShaders.nativeShortComposite27057')
 assert 'ratio*=fit.exposureCorrection27030' in stack and 'ratio*=correction27034' in stack
 assert 'vec3 rgb=base;' in aux and 'oColor=vec4(mix(base.rgb,s.rgb,clamp(s.a,0.,1.)),base.a)' in resolve
 for name in ('Iris27047SabreHdrShaders.kt','Iris26998GlesMgcSabreResolveShaders.kt','Iris27020SabreAuxiliaryShaders.kt','Iris26998GlesMgcRawSpatialStacker.kt'):
  path=next(p for p in base if p.endswith('/'+name));assert (base[path]==expected[path] if path not in changed else b.sha(R/path)==expected[path] and b.sha(b.BASE/path)==base[path])
print('PASS protected native SHORT CFA, Bento and physical admission; NORMAL/LONG owner exact candidate SHA')
if live:
 # 27058 applicable scope checks in the inherited source gate.
 shader=read('experimentc/original129/raw/DngProfileGainTableRenderShader.kt')
 raw=read('experimentc/original129/raw/RawDemosaicProcessor.kt')
 dump=read('experimentc/original129/raw/Iris27024StageDump.kt')
 archive=read('experimentc/original129/raw/Iris27030DiagnosticArchiveService.kt')
 gles=read('experimentc/original129/raw/RawGlesProgram.kt')
 assert 'if (uPgtmEdgeGuard27058 == 0) return profileRgb * gain;' in shader
 assert 'i*i + j*j > 16' in shader and 'otherY < centerY * 0.95 && otherY >= centerY * 0.25' in shader
 assert 'targetY = max(targetY, lowerY);' in shader and 'return profileRgb * (targetY / centerY);' in shader
 assert raw.count('"uPgtmEdgeGuard27058"')==1 and 'if (metadata?.sdrPgtmGuard27028 == true && applyProfileGainTableMap) 1 else 0' in raw
 assert 'minOf(3,totalNormals27070)+totalAux27070' in dump and 'take(3)+burst.auxiliaryFrames27020' in dump and 'f===reference' in dump
 assert 'Iris27070LosslessDng.encode' in archive and 'rawSha256' in archive and 'names+setOf("replay.json","diagnostics.txt","output.jpg")' in archive
 assert 'raw.length()-normals==manifest.getInt("auxDeliveredToSpool")' in archive and 'refs==1' in archive
 assert 'ZipEntry("pipeline.bin")' not in archive and 'ZipEntry("lightweight.json")' in archive and 'ZipEntry("settings/$name")' in archive
 assert 'photoToneCurve27011(effectiveShadows27075)' in read('Iris26975CPinnedDonorProEngine.kt') and '(transaction.shadows27001-0.375f).coerceIn(-1f,1f)' in read('Iris26975CPinnedDonorProEngine.kt')
 assert 'zip.setLevel(1)' in archive and 'stageFiles' in archive and 'aliasOf' in archive and 'outputSha256' in archive
 assert 'val trimmedSource = source.trimStart()' in gles and 'if (trimmedSource.startsWith("#version")) trimmedSource else source' in gles and 'glShaderSource(shader, driverSource)' in gles
 print('PASS scoped SDR PGTM order, bounded lossless RAW witness coverage, strict version formatting')

# Snapshot route replaces fresh-pilot-only policy while preserving existing HDR math.
controller=read('CaptureController.java');shutter=read('Iris26972CCamera2ShutterSession.kt');spool=read('Iris26972CPhysicalRawSpool.kt');burst=read('Iris26975COriginalRawBurst.kt')
assert 'if (!night && cCurrentRaw && (!cAuxEligible27020 || cSnapshotPair27061))' in controller
assert 'if(!cAuxEligible27020){\n                Log.i(TAG, "IRIS_26974_C_PREVIEW_STOP_FOR_BURST' in controller
assert 'owner.stageSnapshot27061()' in controller and 'owner.onHdrReferenceSequenceEnded27047()' in controller and 'owner::onNormalDrainDeadline27062' in controller and 'iris27062CFreezeSnapshotWitnessLocked' in controller
assert 'cameraEventsListener.onProcessingStarted("Experiment C ZSL snapshot acquisition/processing")' in controller
assert 'snapshotReference27061' in shutter and 'referenceFirst27061' in spool and 'snapshotNormalEndTs27061' in burst
if live:assert 'shutterReference27061=burst.hdrSnapshot27061' in read('Iris26975CDonorStackFrameAdapter.kt')
if live:assert 'val frozen=normalIndices.filter { frames[it].shutterReference27061 }' in read('GlesMgcRawBaseFrameSelector.kt')
assert (b.BASE/gp).read_text().replace('                                dump27037?.selectFinalToneRegions27037(data,sampleSize)\n','')==stripDiagnosticGain27076((R/gp).read_text())
if live:assert 'Iris27062CSnapshotPolicy.anchorEpoch' not in read('GlesMgcRawBaseFrameSelector.kt') and 'Iris27062CSnapshotPolicy.ownedNormal27066' in read('GlesMgcRawBaseFrameSelector.kt') and 'Iris27062CSnapshotPolicy.longBlur' in read('GlesMgcRawBaseFrameSelector.kt')
if live:assert 'ShortState27062.CONTRADICTORY' in read('Iris26998GlesMgcRawSpatialStacker.kt')
assert 'physicalRoleMatches27062' in burst
print('PASS snapshot capture/source wiring; 27066 admission retained')

assert 'ArrayDeque<Iris27063CPreviewRaw>' in controller and 'Iris27063CPreviewRaw.copyAndClose(img,' in controller
assert 'mIris27063LastPairedNs' in controller and 'iris27063ScheduleRawWatchdogLocked' in controller
assert 'int pendingLimit=Math.min(8, Math.max(4, reader.getMaxImages()-2));' in controller
assert 'final int maxPreShutter = frames;' in controller and 'rawTickets.markOwned(timestamp)' in shutter
assert 'offerPreRaw27063(image)' in shutter and 'preOwned27063' in spool
assert 'iris27063FreezePreviewWbLocked' in controller and 'cShutterWb27063' in controller
assert 'burst.shutterWb27063 ?: cameraResult' in read('Iris26975CPinnedDonorProEngine.kt')
assert 'readCaptureWhiteBalanceGains(characteristics, colorResult27063)' in read('RawMetadata.kt')
assert 'resolveAsShotNeutral1291(colorResult27063' in read('RawProcessor.kt')
assert 'image.close()' in read('Iris27063CPreviewRaw.kt')
print('PASS private ZSL RAW lease/metadata ownership and shutter-time physical WB routing')

# 27070 exact capture-owned admission and verified terminal, no stale UI or archive paths.
shutter=read('Iris26972CCamera2ShutterSession.kt');gallery=read('Iris26972CCaptureToGallery.kt');store=read('SimpleStorageHelper.java');gate=read('Iris27070SessionGate.kt');ui=read('CameraUIViewImpl.java');fragment=read('CameraFragment.java')
assert 'owner.armDiagnostics27070();' in controller and 'reserve27070(applicationContext,it)' in shutter and 'UUID.randomUUID()' in shutter and 'final boolean diagnosticAtShutter27070' in controller and '&&diagnosticAtShutter27070' in shutter
assert 'publication?.finishDiagnostics27070(uri!=null,displayName)' in shutter and 'endCapture27070(applicationContext,it' in shutter and 'Publication(jpeg, dng, dump27041)' in gallery
assert 'freezeDiagnosticDestination' in store and 'IS_PENDING, 1' in store and 'IS_PENDING, 0' in store and 'findDiagnosticArchive(context, owner, finalPath)' in store
assert 'worker!==token' in gate and 'if(id!=null)return false' in gate and 'isBusy27070' in controller and 'isBusy27070' in ui and 'subscribe27070' in fragment and 'unsubscribe27070' in fragment
assert 'fullReplayCertified' in dump and 'missingRequiredStages' in dump and 'aliasOf' in dump
print('PASS 27070 exact shutter reservation, current-photo publication binding, frozen destination, durable restart state, one owner and consolidated replay')
