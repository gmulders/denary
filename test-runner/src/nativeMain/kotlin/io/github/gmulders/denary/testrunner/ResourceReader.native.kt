@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package io.github.gmulders.denary.testrunner

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.toKString
import platform.posix.closedir
import platform.posix.fclose
import platform.posix.fgets
import platform.posix.fopen
import platform.posix.fputs
import platform.posix.getenv
import platform.posix.opendir
import platform.posix.readdir

// Set this when the tests don't start inside the project.
private val libFolder: String? = getenv("DENARY_TEST_LIB_FOLDER")?.toKString()

private fun findResourceRoot(): String? {
    val candidates = listOfNotNull(
        libFolder?.let { "$it/src/commonTest/resources" },
        "lib/src/commonTest/resources",
        "../lib/src/commonTest/resources",
        "../../lib/src/commonTest/resources",
        "src/commonTest/resources",
    )
    for (candidate in candidates) {
        val dir = opendir(candidate)
        if (dir != null) {
            closedir(dir)
            return candidate
        }
    }
    return null
}

actual fun readCorpusResource(path: String): String? {
    val root = findResourceRoot() ?: return null
    val fullPath = "$root/$path"
    val file = fopen(fullPath, "r") ?: return null
    return try {
        memScoped {
            val sb = StringBuilder()
            val buf = allocArray<ByteVar>(8192)
            while (fgets(buf, 8192, file) != null) {
                sb.append(buf.toKString())
            }
            sb.toString()
        }
    } finally {
        fclose(file)
    }
}

actual fun writeReportFile(path: String, content: String) {
    val file = fopen(libFolder?.let { "$it/$path" } ?: path, "w") ?: return
    try {
        fputs(content, file)
    } finally {
        fclose(file)
    }
}

actual fun listCorpusResources(dirPath: String): List<String>? {
    val root = findResourceRoot() ?: return null
    val fullPath = "$root/$dirPath"
    val dir = opendir(fullPath) ?: return null
    val names = mutableListOf<String>()
    try {
        while (true) {
            val entry = readdir(dir) ?: break
            val name = entry.pointed.d_name.toKString()
            if (name != "." && name != "..") {
                names.add(name)
            }
        }
    } finally {
        closedir(dir)
    }
    return names.sorted()
}
