import com.intellij.openapi.util.Disposer
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.psi.KtPsiFactory
import java.io.File
fun main(args:Array<String>){val d=Disposer.newDisposable();try{val env=KotlinCoreEnvironment.createForProduction(d,CompilerConfiguration(),EnvironmentConfigFiles.JVM_CONFIG_FILES);val factory=KtPsiFactory(env.project,false);for(path in args){val f=factory.createFile(File(path).name,File(path).readText());val errors=PsiTreeUtil.collectElementsOfType(f,PsiErrorElement::class.java);check(errors.isEmpty()){errors.joinToString("\n"){it.errorDescription+" at "+it.textOffset}};println("PASS Kotlin PSI "+File(path).name)}}finally{Disposer.dispose(d)}}
