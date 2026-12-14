IDE: Extract Interface

Extract a public instance method with a body into a new interface while keeping the implementation in the source class.

```kotlin[IU]
import com.intellij.psi.search.GlobalSearchScope
import com.intellij.refactoring.extractSuperclass.ExtractSuperClassUtil
import com.intellij.refactoring.memberPullUp.PullUpProcessor
import com.intellij.refactoring.util.DocCommentPolicy
import com.intellij.refactoring.util.classMembers.MemberInfo

// Configuration - modify these for your use case
val sourceClassFqn = "com.example.Source" // TODO: Set class FQN
val interfaceName = "NewInterface"  // TODO: Set interface name
val targetDirPath = "/path/to/target/dir" // TODO: Set target directory
val memberName = "methodToExtract"  // TODO: Set member name
val dryRun = true


fun PsiMethod.canExtract() =
    body != null && !isConstructor && hasModifierProperty(PsiModifier.PUBLIC) && !hasModifierProperty(PsiModifier.STATIC)

data class ExtractPlan(
    val summary: String,
    val sourceFqn: String,
    val interfaceName: String,
    val targetDirPath: String,
    val memberName: String
)

val (summary, plan) = readAction {
    val scope = GlobalSearchScope.projectScope(project)
    val sourceClass = JavaPsiFacade.getInstance(project).findClass(sourceClassFqn, scope)
        ?: return@readAction "Source class not found: $sourceClassFqn" to null
    val member = sourceClass.findMethodsByName(memberName, false).firstOrNull()
        ?: return@readAction "Method not found: $memberName in $sourceClassFqn" to null
    if (!member.canExtract()) return@readAction "Expected a public instance method with a body: $memberName" to null
    val targetDirVf = findFile(targetDirPath)
        ?: return@readAction "Target directory not found: $targetDirPath" to null
    val targetDir = PsiManager.getInstance(project).findDirectory(targetDirVf)
        ?: return@readAction "Cannot resolve target directory: $targetDirPath" to null

    val summary = "Prepared to extract interface $interfaceName from $sourceClassFqn"
    summary to ExtractPlan(summary, sourceClassFqn, interfaceName, targetDir.virtualFile.path, member.name)
}

if (plan == null || dryRun) {
    println(summary)
    if (plan != null && dryRun) {
        println("Set dryRun=false to apply changes.")
    }
    return
}

writeIntentReadAction {
    val scope = GlobalSearchScope.projectScope(project)
    val sourceClass = JavaPsiFacade.getInstance(project).findClass(plan.sourceFqn, scope)
    if (sourceClass == null) {
        println("Source class not found: ${plan.sourceFqn}")
        return@writeIntentReadAction
    }
    val targetDirVf = findFile(plan.targetDirPath)
    if (targetDirVf == null) {
        println("Target directory not found: ${plan.targetDirPath}")
        return@writeIntentReadAction
    }
    val targetDir = PsiManager.getInstance(project).findDirectory(targetDirVf)
    if (targetDir == null) {
        println("Cannot resolve target directory: ${plan.targetDirPath}")
        return@writeIntentReadAction
    }
    val member = sourceClass.findMethodsByName(plan.memberName, false).firstOrNull()
    if (member == null) {
        println("Method not found: ${plan.memberName} in ${plan.sourceFqn}")
        return@writeIntentReadAction
    }
    if (!member.canExtract()) {
        println("Expected a public instance method with a body: ${plan.memberName}")
        return@writeIntentReadAction
    }
    val fileName = "${plan.interfaceName}.java"
    if (targetDir.findFile(fileName) != null) {
        println("Target file already exists: $fileName")
        return@writeIntentReadAction
    }
    // ExtractInterfaceProcessor.run() renames the source and gives the interface its old name.
    // Use the same pull-up operation as IDEA's direct extraction to keep the original class.
    val members = arrayOf(MemberInfo(member).apply { isToAbstract = true })
    WriteCommandAction.runWriteCommandAction(project) {
        val references = checkNotNull(if (sourceClass.isInterface) sourceClass.extendsList else sourceClass.implementsList)
        val api = JavaDirectoryService.getInstance().createInterface(targetDir, plan.interfaceName)
        references.add(ExtractSuperClassUtil.createExtendingReference(api, sourceClass, members))
        PullUpProcessor(sourceClass, api, members, DocCommentPolicy(DocCommentPolicy.COPY)).moveMembersToBase()
        PsiDocumentManager.getInstance(project).commitAllDocuments()
        check(sourceClass.isInheritor(api, false) && member.findSuperMethods().any { it.containingClass == api }) {
            "Interface extraction did not complete: ${plan.interfaceName}"
        }
    }
    println("Extracted interface: ${plan.interfaceName}")
}
```

# See also

- [Code Action](mcp-steroid://lsp/code-action) - Quick fixes and refactorings
- [IntelliJ API Power User Guide](mcp-steroid://prompt/skill) - Core API patterns
