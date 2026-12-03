import java.io.File
import com.intellij.openapi.util.Disposer
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.psi.KtPsiFactory
fun main(args:Array<String>){
 val d=Disposer.newDisposable();try{
 val e=KotlinCoreEnvironment.createForProduction(d,CompilerConfiguration(),EnvironmentConfigFiles.JVM_CONFIG_FILES)
 val factory=KtPsiFactory(e.project,false)
 for(p in args){val f=File(p);val a=factory.createFile(f.name,f.readText());val errors=PsiTreeUtil.collectElementsOfType(a,PsiErrorElement::class.java);check(errors.isEmpty()){f.name+" "+errors.joinToString{it.errorDescription}}}
 println("PASS actual Kotlin PSI parse ${args.size} changed Kotlin sources")
 }finally{Disposer.dispose(d)}
}
