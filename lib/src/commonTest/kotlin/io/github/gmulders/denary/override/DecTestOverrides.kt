package io.github.gmulders.denary.override

import io.github.gmulders.denary.Signal

// Cases where we intentionally differ from the Cowlishaw dectest corpus.
// GDA v1.70 predates IEEE 754-2019, so a few expected results and signals
// are wrong by the current standard.
val DECTEST_OVERRIDES: Map<String, TestOverride> = buildMap {

    // totalOrder and totalOrderMag are non-computational (section 5.10), so they
    // never signal, not even on sNaN. GDA raises INVALID_OPERATION.
    put("dectest:dqcot9990", TestOverride(
        result = "-1",
        signals = emptySet(),
        reason = "totalOrder is non-computational, never raises (section 5.10)",
    ))
    put("dectest:dqcot9991", TestOverride(
        result = "1",
        signals = emptySet(),
        reason = "totalOrder is non-computational, never raises (section 5.10)",
    ))
    put("dectest:dqctm9990", TestOverride(
        result = "-1",
        signals = emptySet(),
        reason = "totalOrderMag is non-computational, never raises (section 5.10)",
    ))
    put("dectest:dqctm9991", TestOverride(
        result = "1",
        signals = emptySet(),
        reason = "totalOrderMag is non-computational, never raises (section 5.10)",
    ))

    // GDA raises DIVISION_IMPOSSIBLE when the quotient exceeds 34 digits,
    // but IEEE 754-2019 section 5.3.1 has no such limit for remainderNear.
    // The exact remainder is representable in all these cases.
    for ((id, result) in listOf(
        "dqrmn421" to "0",
        "dqrmn1051" to "0E-311", "dqrmn1052" to "0E-311",
        "dqrmn1053" to "-0E-311", "dqrmn1054" to "-0E-311",
        "dqrmn772" to "0.0", "dqrmn773" to "0.00",
    )) {
        put("dectest:$id", TestOverride(
            result = result,
            signals = emptySet(),
            reason = "remainderNear has no DIVISION_IMPOSSIBLE in IEEE 754-2019 (section 5.3.1)",
        ))
    }

    // In these cases dectest writes an operand whose exponent is too large for
    // decimal128, like 1E+6144. denary clamps such an operand while reading
    // it, and raises CLAMPED then. The runner reads operands without a status,
    // so the operation gets an operand that is already in range, and has
    // nothing left to clamp. GDA clamps in the operation and expects CLAMPED
    // from it. The answers agree. CLAMPED comes from GDA and is not an IEEE
    // signal, so the standard has nothing to say about where it comes from.
    val clampedWhileReading = TestOverride(
        signals = emptySet(),
        reason = "CLAMPED is raised when the operand is read, not by the operation",
    )
    for (id in listOf(
        "dqdiv274", "dqdiv275", "dqdiv276", "dqdiv277",
        "dqfma0302", "dqfma0303", "dqfma2505",
        "dqfma2770", "dqfma2771", "dqfma2772", "dqfma2773",
        "dqintx074", "dqintx094",
        "dqrem422", "dqrem423", "dqrem424", "dqrem425", "dqrem426",
        "dqrem427", "dqrem428", "dqrem429", "dqrem430",
        "dqrmn422", "dqrmn423", "dqrmn424", "dqrmn425", "dqrmn426",
        "dqrmn427", "dqrmn428", "dqrmn429", "dqrmn430",
    )) {
        put("dectest:$id", clampedWhileReading)
    }
}