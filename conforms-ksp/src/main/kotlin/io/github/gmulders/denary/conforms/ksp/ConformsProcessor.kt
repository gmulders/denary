package io.github.gmulders.denary.conforms.ksp

import com.google.devtools.ksp.getVisibility
import com.google.devtools.ksp.isConstructor
import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSAnnotation
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSFile
import com.google.devtools.ksp.symbol.KSFunctionDeclaration
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.KSTypeReference
import com.google.devtools.ksp.symbol.Origin
import com.google.devtools.ksp.symbol.Visibility
import java.io.OutputStreamWriter

private const val IEEE754_ANNOTATION_NAME = "io.github.gmulders.denary.Ieee754"
private const val EXTENSION_ANNOTATION_NAME = "io.github.gmulders.denary.Extension"

private const val OPERATIONS_RESOURCE = "/ieee754-2019-operations.tsv"

// The members of this class only pass their call on to the operation of the
// same name, so they conform exactly as that operation does, and need no tag
// of their own. We still collect them, because API.md marks which operations
// the scope offers.
private const val SCOPE_CLASS = "Decimal128Scope"

// Nearly every operation ends with a context and a status, so API.md shows
// those two as three dots, which keeps the signatures short. We go by the
// type and not the name, so a context under another name is shortened too.
private val ELIDED_PARAMETER_TYPES = setOf("Decimal128Context", "Decimal128Status")

private val KDOC_LINK = Regex("""\[([^\[\]]+)]""")

/**
 * This processor checks that every public function, property and enum entry
 * in commonMain carries an @Ieee754 or an @Extension tag, and that a tag on
 * clause 5 or 9 names an operation of the standard. A failed check is an error
 * at that line, so the build fails and the IDE shows it. It is reported as an
 * error and not a warning, because, really, who reads warnings?
 *
 * It also writes two files. API.md lists every declaration with its
 * signature, its summary and its tag. CONFORMANCE.md lists every operation
 * of clauses 5 and 9, with what provides it, or why it does not apply.
 */
class ConformsProcessor(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
) : SymbolProcessor {

    private data class Tag(
        val clauses: List<String>,
        val operations: List<String>,
        val inherited: Boolean = false,
    ) {
        val isExtension get() = clauses.isEmpty()
    }

    private data class IeeeOperation(
        val clause: String,
        val name: String,
        val covers: String,
        val notApplicable: String,
    )

    private val ieeeOperations: List<IeeeOperation> by lazy {
        val stream = checkNotNull(ConformsProcessor::class.java.getResourceAsStream(OPERATIONS_RESOURCE)) {
            "the processor jar has no $OPERATIONS_RESOURCE"
        }
        stream.bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith("#") }
                .map { it.split('\t') }
                .map { IeeeOperation(it[0], it[1], it.getOrElse(2) { "" }, it.getOrElse(3) { "" }) }
                .toList()
        }
    }

    private data class Entry(
        val packageName: String,
        val fileName: String,
        val enclosingType: String?,
        val receiver: String?,
        val simpleName: String,
        val signature: String,
        val summary: String?,
        val tag: Tag?,
        val scopeCandidate: Boolean,
    )

    private val entries = mutableListOf<Entry>()
    private val seenFiles = mutableListOf<KSFile>()

    override fun process(resolver: Resolver): List<KSAnnotated> {
        val files = resolver.getAllFiles().toList()
        seenFiles += files

        for (file in files) {
            for (declaration in file.declarations.flatMap(::taggableDeclarations)) {
                val tag = declaration.tag() ?: declaration.tagOfTheEnum()
                // A companion's members are reached through the class, so name the class.
                val enclosingType = (declaration.parentDeclaration as? KSClassDeclaration)
                    ?.let { if (it.isCompanionObject) it.parentDeclaration ?: it else it }
                    ?.simpleName?.asString()

                if (tag == null && enclosingType != SCOPE_CLASS) {
                    val qualifiedName = declaration.qualifiedName?.asString() ?: declaration.simpleName.asString()
                    logger.error(
                        "$qualifiedName is public API but has no @Ieee754 or @Extension tag " +
                            "(use @Extension if IEEE 754-2019 does not define it)",
                        declaration,
                    )
                }
                if (tag != null && !tag.inherited) checkAgainstTheStandard(declaration, tag)

                entries += Entry(
                    packageName = declaration.packageName.asString(),
                    fileName = file.fileName,
                    enclosingType = enclosingType,
                    receiver = declaration.receiverType(),
                    simpleName = declaration.simpleName.asString(),
                    signature = declaration.renderSignature(),
                    summary = declaration.summaryLine() ?: declaration.nestedObject()?.summaryLine(),
                    tag = tag,
                    scopeCandidate = declaration.isScopeCandidate(),
                )
            }
        }

        return emptyList()
    }

    override fun finish() {
        if (entries.isEmpty()) return

        val required = entries.filterNot { it.enclosingType == SCOPE_CLASS }
        val tagged = required.count { it.tag != null }
        logger.info(
            "Conforms: $tagged/${required.size} public declarations tagged, " +
                "${required.size - tagged} missing a tag",
        )

        writeMarkdown("API", toMarkdown(entries))
        writeMarkdown("CONFORMANCE", toConformanceTable(entries))
    }

    private fun writeMarkdown(name: String, text: String) {
        val stream = codeGenerator.createNewFile(Dependencies(true, *seenFiles.toTypedArray()), "", name, "md")
        OutputStreamWriter(stream).use { it.write(text) }
    }

    // The IEEE names a tag claims: the ones it lists, or the Kotlin name when it lists none.
    private fun Tag.claimedOperations(simpleName: String): List<String> =
        operations.ifEmpty { listOf(simpleName) }

    private fun checkAgainstTheStandard(declaration: KSDeclaration, tag: Tag) {
        if (tag.isExtension) return
        val definingClause = tag.clauses.first()
        if (!definingClause.startsWith("5.") && !definingClause.startsWith("9.")) return
        for (name in tag.claimedOperations(declaration.simpleName.asString())) {
            val known = ieeeOperations.filter { it.name == name }
            when {
                known.isEmpty() -> logger.error(
                    "@Ieee754 names the operation '$name', which is not in the list of " +
                        "IEEE 754-2019 clause 5 and 9 operations (give the IEEE name in operations = [...])",
                    declaration,
                )
                known.none { it.clause in tag.clauses } -> logger.error(
                    "@Ieee754 puts '$name' in clause ${tag.clauses.joinToString()}, " +
                        "but the standard defines it in ${known.joinToString { it.clause }}",
                    declaration,
                )
            }
        }
    }

    private fun taggableDeclarations(declaration: KSDeclaration): Sequence<KSDeclaration> = sequence {
        if (declaration.origin == Origin.KOTLIN && declaration.isEffectivelyPublic()) {
            when (declaration) {
                is KSFunctionDeclaration -> if (!declaration.isConstructor()) yield(declaration)
                is KSPropertyDeclaration -> yield(declaration)
                is KSClassDeclaration -> if (declaration.classKind == ClassKind.ENUM_ENTRY) yield(declaration)
                else -> {}
            }
        }
        if (declaration is KSClassDeclaration) {
            for (member in declaration.declarations) {
                yieldAll(taggableDeclarations(member))
            }
        }
    }

    private fun KSDeclaration.isEffectivelyPublic(): Boolean {
        var current: KSDeclaration? = this
        while (current != null) {
            if (current.getVisibility() != Visibility.PUBLIC) return false
            current = current.parentDeclaration
        }
        return true
    }

    private fun KSDeclaration.renderSignature(): String {
        val owner = nestedObject()?.let { it.simpleName.asString() + "." }.orEmpty()
        return owner + when (this) {
            is KSFunctionDeclaration -> renderFunction()
            is KSPropertyDeclaration -> renderProperty()
            else -> listOfNotNull(parentDeclaration?.simpleName?.asString(), simpleName.asString()).joinToString(".")
        }
    }

    private fun KSDeclaration.nestedObject(): KSClassDeclaration? =
        (parentDeclaration as? KSClassDeclaration)?.takeIf {
            it.classKind == ClassKind.OBJECT && !it.isCompanionObject && it.parentDeclaration is KSClassDeclaration
        }

    private fun KSFunctionDeclaration.renderFunction(): String = buildString {
        extensionReceiver?.let { append(it.render()).append('.') }
        append(simpleName.asString())
        if (typeParameters.isNotEmpty()) {
            append(typeParameters.joinToString(", ", "<", ">") { it.name.asString() })
        }
        append('(')
        // Only a context and status at the end become three dots.
        var kept = parameters.size
        while (kept > 0 && parameters[kept - 1].type.isElided()) kept--
        val rendered = parameters.subList(0, kept).map { parameter ->
            val name = parameter.name?.asString() ?: "_"
            "$name: ${parameter.type.render()}" + if (parameter.hasDefault) " = …" else ""
        }.toMutableList()
        if (kept < parameters.size) rendered += "…"
        append(rendered.joinToString(", "))
        append(')')
        returnType?.let { append(": ").append(it.render()) }
    }

    private fun KSPropertyDeclaration.renderProperty(): String = buildString {
        extensionReceiver?.let { append(it.render()).append('.') }
        append(simpleName.asString())
        append(": ").append(type.render())
    }

    private fun KSDeclaration.receiverType(): String? = when (this) {
        is KSFunctionDeclaration -> extensionReceiver?.render()
        is KSPropertyDeclaration -> extensionReceiver?.render()
        else -> null
    }

    private fun KSTypeReference.isElided(): Boolean =
        resolve().declaration.simpleName.asString() in ELIDED_PARAMETER_TYPES

    private fun KSDeclaration.isScopeCandidate(): Boolean {
        // A function that ends with a context and a status could also be
        // offered inside a decimal { } block, which supplies those two. If the
        // block does not offer it, API.md marks it unscoped.
        if (this !is KSFunctionDeclaration) return false
        val count = parameters.size
        if (count < 2) return false
        fun typeName(index: Int) = parameters[index].type.resolve().declaration.simpleName.asString()
        return typeName(count - 2) == "Decimal128Context" && typeName(count - 1) == "Decimal128Status"
    }

    private fun KSTypeReference.render(): String {
        val type = resolve()
        // KSP turns a function type into its interface, so a parameter of type
        // `Decimal128Scope.() -> R` would show as `Function1<Decimal128Scope, R>`.
        // So we write it the way Kotlin does. The mark that says it has a receiver
        // sits on the reference and not on the resolved type, so we read it here
        // and pass it down.
        if (type.isFunctionType || type.isSuspendFunctionType) {
            return type.renderFunctionType(hasExtensionReceiverAnnotation() || type.hasExtensionReceiverAnnotation())
        }
        return type.render()
    }

    private fun KSType.render(): String {
        if (isFunctionType || isSuspendFunctionType) return renderFunctionType(hasExtensionReceiverAnnotation())

        val name = declaration.simpleName.asString()
        val args = if (arguments.isEmpty()) {
            ""
        } else {
            arguments.joinToString(", ", "<", ">") { it.type?.render() ?: "*" }
        }
        return name + args + if (isMarkedNullable) "?" else ""
    }

    private fun KSTypeReference.hasExtensionReceiverAnnotation(): Boolean =
        annotations.any { it.shortName.asString() == "ExtensionFunctionType" }

    private fun KSType.hasExtensionReceiverAnnotation(): Boolean =
        annotations.any { it.shortName.asString() == "ExtensionFunctionType" }

    private fun KSType.renderFunctionType(isExtension: Boolean): String {
        val typeArguments = arguments.map { it.type?.render() ?: "*" }
        val returnType = typeArguments.lastOrNull() ?: "Unit"
        var parameters = typeArguments.dropLast(1)

        val prefix = StringBuilder()
        if (isSuspendFunctionType) prefix.append("suspend ")
        if (isExtension && parameters.isNotEmpty()) {
            prefix.append(parameters.first()).append('.')
            parameters = parameters.drop(1)
        }

        val core = "$prefix${parameters.joinToString(", ", "(", ")")} -> $returnType"
        return if (isMarkedNullable) "($core)?" else core
    }

    private fun KSDeclaration.summaryLine(): String? {
        // The summary is the first paragraph of the KDoc. It can wrap onto a
        // second line, so we take every line up to the first blank line or
        // tag, and join them.
        val lines = docString
            ?.lineSequence()
            ?.map { it.trim().removePrefix("*").trim() }
            ?.dropWhile { it.isEmpty() }
            ?.takeWhile { it.isNotEmpty() && !it.startsWith("@") }
            ?.toList()
            ?: return null
        return lines.joinToString(" ").ifEmpty { null }
    }

    private fun KSDeclaration.tag(): Tag? {
        for (annotation in annotations) {
            val name = annotation.shortName.asString()
            if (name != "Ieee754" && name != "Extension") continue
            when (annotation.annotationType.resolve().declaration.qualifiedName?.asString()) {
                IEEE754_ANNOTATION_NAME ->
                    return Tag(annotation.strings("clauses"), annotation.strings("operations"))
                EXTENSION_ANNOTATION_NAME -> return Tag(emptyList(), emptyList())
            }
        }
        return null
    }

    private fun KSDeclaration.tagOfTheEnum(): Tag? {
        if (this !is KSClassDeclaration || classKind != ClassKind.ENUM_ENTRY) return null
        return parentDeclaration?.tag()?.copy(inherited = true)
    }

    private fun KSAnnotation.strings(argument: String): List<String> =
        arguments.firstOrNull { it.name?.asString() == argument }
            ?.value
            ?.let { it as? List<*> }
            ?.filterIsInstance<String>()
            ?: emptyList()

    private fun toMarkdown(entries: List<Entry>): String = buildString {
        appendLine("# Decimal128 public API")
        appendLine()
        appendLine("This file is generated by the `conforms-ksp` build step. Do not edit it by hand;")
        appendLine("re-run the build to refresh it.")
        appendLine()
        appendLine("Signatures elide the trailing context and status parameters")
        appendLine("(`ctx: Decimal128Context`, `status: Decimal128Status?`), shown as `…`. The line")
        appendLine("under each one gives the IEEE 754-2019 clause that defines it, with the IEEE name")
        appendLine("of the operation where that differs from the Kotlin name. _Extension_ marks a")
        appendLine("library extra that the standard does not define. `CONFORMANCE.md` turns this")
        appendLine("around and lists every IEEE operation with what provides it.")
        appendLine()
        appendLine("Most operations also have a mirror inside a `decimal { }` block (the scoped API")
        appendLine("tier, `Decimal128Scope`), so each one is listed once here and tagged with how it")
        appendLine("relates to that block. An operation the block offers is marked _scoped_. One that")
        appendLine("takes the trailing `ctx`/`status` pair, so the block could offer it but doesn't, is")
        appendLine("marked _unscoped_. Anything that takes neither, like `Int.toDecimal128()`,")
        appendLine("is left unmarked.")
        appendLine()

        val scoped = entries
            .filter { it.enclosingType == SCOPE_CLASS }
            .map { it.receiver to it.simpleName }
            .toSet()
        val listed = entries.filter { it.enclosingType != SCOPE_CLASS }

        val bySection = listed.groupBy { it.section() }.toSortedMap(String.CASE_INSENSITIVE_ORDER)

        appendLine("## Contents")
        appendLine()
        for ((section, declarations) in bySection) {
            appendLine("- [$section](#${section.anchor()}) (${declarations.size})")
        }
        appendLine()

        for ((section, declarations) in bySection) {
            appendLine("## $section")
            appendLine()
            for (entry in declarations.sortedBy { it.simpleName }) {
                append("### `").append(entry.signature).append("`\n")
                entry.summary?.let { append(renderSummary(it)).append("  \n") }
                append(standardAndScope(entry, scoped)).append("\n")
                append('\n')
            }
        }
    }

    private fun Entry.section(): String {
        val root = "io.github.gmulders.denary"
        return when {
            packageName == root -> fileName.removeSuffix(".kt")
            packageName.startsWith("$root.") -> packageName.removePrefix("$root.")
            else -> packageName
        }
    }

    private fun String.anchor(): String =
        // The anchor GitHub gives a heading, so that the links in Contents work.
        lowercase()
            .filter { it.isLetterOrDigit() || it == ' ' || it == '-' || it == '_' }
            .replace(' ', '-')

    private fun renderSummary(summary: String): String =
        // KDoc writes cross-references as [name]. In Markdown, we turn them
        // into inline code. Text that is already inside backticks is code, so
        // there a bracket is an index, as in `p[i]`, and we leave it alone.
        summary.split('`').mapIndexed { index, part ->
            if (index % 2 == 0) KDOC_LINK.replace(part) { "`${it.groupValues[1]}`" } else part
        }.joinToString("`")

    private fun standardAndScope(entry: Entry, scoped: Set<Pair<String?, String>>): String {
        val inScope =
            if (entry.receiver == null) scoped.any { it.second == entry.simpleName }
            else (entry.receiver to entry.simpleName) in scoped
        val scope = when {
            inScope -> "scoped"
            entry.scopeCandidate -> "unscoped"
            else -> null
        }
        return listOfNotNull(tagText(entry.tag), scope).joinToString(" · ") { "_${it}_" }
    }

    private fun tagText(tag: Tag?): String = when {
        tag == null -> "untagged"
        tag.isExtension -> "Extension"
        tag.operations.isEmpty() -> "IEEE 754-2019 ${tag.clauses.joinToString(", ")}"
        else -> "IEEE 754-2019 ${tag.clauses.joinToString(", ")} (${tag.operations.joinToString(", ")})"
    }

    /**
     * Builds a table that holds the list from the standard. Then it tells what
     * implements it.
     */
    private fun toConformanceTable(entries: List<Entry>): String = buildString {
        val providers = mutableMapOf<String, MutableSet<String>>()
        for (entry in entries) {
            val tag = entry.tag ?: continue
            // An entry that only inherits its enum's tag is a value of the operation's result,
            // not something that provides the operation, so it stays out of the table.
            if (tag.isExtension || tag.inherited) continue
            for (name in tag.claimedOperations(entry.simpleName)) {
                providers.getOrPut(name) { sortedSetOf() } += entry.providerName()
            }
        }

        val applicable = ieeeOperations.filter { it.notApplicable.isEmpty() }
        val gaps = applicable.filter { it.name !in providers }

        appendLine("# IEEE 754-2019 conformance")
        appendLine()
        appendLine("This file is generated by the `conforms-ksp` build step from the `@Ieee754` tags.")
        appendLine("Do not edit it by hand; re-run the build to refresh it.")
        appendLine()
        appendLine("It lists every operation of clause 5 (required) and clause 9 (recommended) with")
        appendLine("the declarations that provide it. A row that stands for a family of operations")
        appendLine("names the members under it.")
        appendLine()
        appendLine("|                | Operations |")
        appendLine("|----------------|------------|")
        appendLine("| Provided       | ${applicable.size - gaps.size} |")
        appendLine("| Missing        | ${gaps.size} |")
        appendLine("| Not applicable | ${ieeeOperations.size - applicable.size} |")
        appendLine()
        if (gaps.isNotEmpty()) {
            appendLine("Missing: ${gaps.joinToString(", ") { "`${it.name}` (${it.clause})" }}.")
            appendLine()
        }

        for ((clause, operations) in ieeeOperations.groupBy { it.clause }) {
            appendLine("## $clause")
            appendLine()
            appendLine("| IEEE operation | Provided by |")
            appendLine("|----------------|-------------|")
            for (operation in operations) {
                val name = if (operation.covers.isEmpty()) "`${operation.name}`" else "`${operation.name}`: ${operation.covers}"
                val providedBy = when {
                    operation.notApplicable.isNotEmpty() -> "not applicable: ${operation.notApplicable}"
                    operation.name in providers -> providers.getValue(operation.name).joinToString(", ") { "`$it`" }
                    else -> "**missing**"
                }
                appendLine("| $name | $providedBy |")
            }
            appendLine()
        }
    }

    private fun Entry.providerName(): String {
        val head = signature.substringBefore('(').substringBefore(':')
        return if (enclosingType != null && !head.startsWith("$enclosingType.")) "$enclosingType.$head" else head
    }
}
