@file:OptIn(ExperimentalWasmJsInterop::class)
@file:Suppress("UNUSED_PARAMETER")

package io.github.gmulders.denary.testrunner

@Suppress("RedundantNullableReturnType") // The js null becomes a Kotlin null
private fun tryRequireFs(): JsAny? = js("""(function() {
    try { return require('fs'); } catch(e) {}
    try { return require('node:fs'); } catch(e) {}
    return null;
})()""")

private fun fsReadFileSync(fs: JsAny, path: JsString): JsString =
    js("fs.readFileSync(path, 'utf8')")

private fun fsExistsSync(fs: JsAny, path: JsString): JsBoolean =
    js("fs.existsSync(path)")

private fun fsReaddirSync(fs: JsAny, path: JsString): JsArray<JsString> =
    js("fs.readdirSync(path)")

private fun fsWriteFileSync(fs: JsAny, path: JsString, content: JsString): Unit =
    js("fs.writeFileSync(path, content)")

private val fs: JsAny? by lazy { tryRequireFs() }

private fun findResourceRoot(): String? {
    val nodeFs = fs ?: return null
    val candidates = arrayOf(
        "lib/src/commonTest/resources",
        "../lib/src/commonTest/resources",
        "../../lib/src/commonTest/resources",
        "../../../lib/src/commonTest/resources",
        "../../../../lib/src/commonTest/resources",
        "src/commonTest/resources",
    )
    for (candidate in candidates) {
        try {
            if (fsExistsSync(nodeFs, candidate.toJsString()).toBoolean()) return candidate
        } catch (_: JsException) {
            continue
        }
    }
    return null
}

actual fun readCorpusResource(path: String): String? {
    val nodeFs = fs ?: return null
    val root = findResourceRoot() ?: return null
    val fullPath = "$root/$path"
    return try {
        fsReadFileSync(nodeFs, fullPath.toJsString()).toString()
    } catch (_: JsException) {
        null
    }
}

actual fun listCorpusResources(dirPath: String): List<String>? {
    val nodeFs = fs ?: return null
    val root = findResourceRoot() ?: return null
    val fullPath = "$root/$dirPath"
    return try {
        val entries = fsReaddirSync(nodeFs, fullPath.toJsString())
        (0 until entries.length).map { entries[it].toString() }.sorted()
    } catch (_: JsException) {
        null
    }
}

actual fun writeReportFile(path: String, content: String) {
    val nodeFs = fs ?: return
    try {
        fsWriteFileSync(nodeFs, path.toJsString(), content.toJsString())
    } catch (_: JsException) {
        // ignore
    }
}