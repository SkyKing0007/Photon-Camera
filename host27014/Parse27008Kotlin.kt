import com.intellij.openapi.util.Disposer
import com.intellij.psi.PsiErrorElement
import com.intellij.psi.util.PsiTreeUtil
import org.jetbrains.kotlin.cli.jvm.compiler.KotlinCoreEnvironment
import org.jetbrains.kotlin.cli.jvm.compiler.EnvironmentConfigFiles
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.psi.KtPsiFactory
import java.io.File
fun main(args:Array<String>) {
 val d=Disposer.newDisposable();try {
 val env=KotlinCoreEnvironment.createForProduction(d,CompilerConfiguration(),EnvironmentConfigFiles.JVM_CONFIG_FILES)
 val factory=KtPsiFactory(env.project,false)
 for(p in args){val f=File(p);val kt=factory.createFile(f.name,f.readText());val errors=PsiTreeUtil.collectElementsOfType(kt,PsiErrorElement::class.java);check(errors.isEmpty()){p+": "+errors.joinToString { it.errorDescription }};println("PASS actual Kotlin parser: "+f.name)}
 }finally{Disposer.dispose(d)}
}
