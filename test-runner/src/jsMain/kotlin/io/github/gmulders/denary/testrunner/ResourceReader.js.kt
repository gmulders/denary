package io.github.gmulders.denary.testrunner

private val fs: dynamic by lazy {
    try {
        js("require('fs')")
    } catch (_: dynamic) {
        null
    }
}

private fun findResourceRoot(): String? {
    if (fs == null) return null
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
            if (fs.existsSync(candidate) as Boolean) return candidate
        } catch (_: dynamic) {
            continue
        }
    }
    return null
}

actual fun readCorpusResource(path: String): String? {
    val root = findResourceRoot() ?: return null
    val fullPath = "$root/$path"
    return try {
        fs.readFileSync(fullPath, "utf8") as String
    } catch (_: dynamic) {
        null
    }
}

actual fun writeReportFile(path: String, content: String) {
    try {
        fs?.writeFileSync(path, content)
    } catch (_: dynamic) {
        // ignore
    }
}

actual fun listCorpusResources(dirPath: String): List<String>? {
    val root = findResourceRoot() ?: return null
    val fullPath = "$root/$dirPath"
    return try {
        val entries = fs.readdirSync(fullPath) as Array<String>
        entries.sorted()
    } catch (_: dynamic) {
        null
    }
}
