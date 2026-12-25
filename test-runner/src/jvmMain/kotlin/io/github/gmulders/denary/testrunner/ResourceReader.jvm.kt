package io.github.gmulders.denary.testrunner

actual fun readCorpusResource(path: String): String? =
    Thread.currentThread().contextClassLoader
        .getResourceAsStream(path)
        ?.bufferedReader()
        ?.readText()

actual fun listCorpusResources(dirPath: String): List<String>? {
    val url = Thread.currentThread().contextClassLoader.getResource(dirPath)
        ?: return null
    val dir = java.io.File(url.toURI())
    if (!dir.isDirectory) return null
    return dir.listFiles()
        ?.map { it.name }
        ?.sorted()
}

actual fun writeReportFile(path: String, content: String) {
    val file = java.io.File(path)
    file.parentFile.mkdirs()
    file.writeText(content)
}
