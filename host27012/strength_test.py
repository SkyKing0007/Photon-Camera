from pathlib import Path
import subprocess
r=Path(__file__).resolve().parents[1];p=next((r/'candidate').rglob('Iris26978CFinalOutput.kt'));s=p.read_text();fn=s[s.index('    internal fun naturalToneStrength27012'):s.index('    // 27002:',s.index('    internal fun naturalToneStrength27012'))]; t=r/'tests'; q=t/'Strength.kt';q.write_text(fn+'''fun main() {
 for(s in listOf(null,Float.NaN,Float.POSITIVE_INFINITY,-1f,0f,2f,4f,8f)) check(naturalToneStrength27012(s,1f)==0f)
 for(g in listOf(null,Float.NaN,Float.POSITIVE_INFINITY,-1f,0f,4f,6f,10f,26.5f)) check(naturalToneStrength27012(100f,g)==0f)
 for((snr,gain) in listOf(133.61304f to .9454826f,74.48416f to 2.1204264f,59.33853f to 1.2595438f)) check(naturalToneStrength27012(snr,gain)==1f)
 for((snr,gain) in listOf(2.4514372f to 6.7706203f, .90280735f to 2.2805748f,5.0317597f to 10.846347f,1.373284f to 2.6543982f)) check(naturalToneStrength27012(snr,gain)==0f)
 val partial=naturalToneStrength27012(9.48057f,3.3444724f);check(partial in 0f..0.01f)
 var n=0
 for(i in 1..401) { var last=1f; for(j in 1..201){val v=naturalToneStrength27012(i*.25f,j*.025f);check(v in 0f..1f && v<=last+1e-6f);last=v;n++}}
 for(j in 1..201) { var last=0f; for(i in 1..401){val v=naturalToneStrength27012(i*.25f,j*.025f);check(v>=last-1e-6f);last=v}}
 println("PASS $n measured strength combinations, monotonic SNR/gain, invalid input fallback, three references full strength, five previous low-light cases protected; partial=$partial")
}''');subprocess.run(['kotlinc','-Xjdk-release=17',str(q),'-include-runtime','-d',str(t/'strength.jar')],check=True);subprocess.run(['java','-jar',str(t/'strength.jar')],check=True)
