package io.github.gmulders.denary.testrunner

// Node can turn a signaling NaN into a quiet one, and not at a predictable moment.
actual val keepsSignalingFloats: Boolean = false
