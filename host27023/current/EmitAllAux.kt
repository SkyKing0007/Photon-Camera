package com.hinnka.mycamera.processor.experimentc.original129.processor
import java.io.File
fun main(args:Array<String>){val d=File(args[0]);d.mkdirs();for(obj in listOf(Iris27020SabreAuxiliaryShaders,Iris27023RawCalibration))for(m in obj.javaClass.declaredMethods)if(m.parameterCount==0&&m.returnType==String::class.java&&java.lang.reflect.Modifier.isPublic(m.modifiers)){val s=m.invoke(obj) as String;if(s.trimStart().startsWith("#version"))File(d,m.name.removePrefix("get").replaceFirstChar{it.lowercase()}+".frag").writeText(s)}}
