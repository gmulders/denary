package io.github.gmulders.denary.testrunner

/**
 * Read a test corpus resource file as a String.
 */
expect fun readCorpusResource(path: String): String?

/**
 * List file names (without path) in a resource directory.
 */
expect fun listCorpusResources(dirPath: String): List<String>?

/**
 * Write a failure report to a file (best-effort).
 * On platforms that don't support file writing, this is a no-op.
 */
expect fun writeReportFile(path: String, content: String)
