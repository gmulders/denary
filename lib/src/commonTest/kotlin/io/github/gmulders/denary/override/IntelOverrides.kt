package io.github.gmulders.denary.override

import io.github.gmulders.denary.Decimal128
import io.github.gmulders.denary.Signal
import io.github.gmulders.denary.testrunner.model.Operation
import io.github.gmulders.denary.testrunner.model.TestOperand
import io.github.gmulders.denary.testrunner.model.Answer
import io.github.gmulders.denary.testrunner.model.TestCase

// Cases where we intentionally differ from the Intel DFP Math Library corpus.
// Intel has signal bugs (missing INEXACT, OVERFLOW, UNDERFLOW), truncated
// results, and different NaN payload propagation order. Each override
// explains what Intel expects, what we produce, and why we're right.
val INTEL_OVERRIDES: Map<String, TestOverride> = buildMap {

    // exp(tiny): signal and directed-rounding fixes
    //
    // exp(x) for tiny positive x (like 1E-6176) is irrational, so INEXACT
    // must always fire (section 7.6). Intel returns no flags.
    //
    // Under toward-positive, the result is strictly above 1, so it must
    // round up to 1.000...001. Intel returns 1.000...000 which is wrong
    // for that rounding mode (section 4.3.2).

    val expTinySignal = TestOverride(
        signals = setOf(Signal.INEXACT),
        reason = "exp(tiny) is irrational, INEXACT must fire per section 7.6",
    )
    for (line in listOf(
        1960, 1962, 1964, 1966, 1968,
        2007, 2008, 2010, 2011, 2012,
        2179, 2180, 2182, 2183, 2184,
    )) {
        put("intel:bid128_exp:$line", expTinySignal)
    }

    // Under toward-positive the result must be 1+1ULP, not 1.
    val expTinyTowardPositive = TestOverride(
        result = "1.000000000000000000000000000000001",
        signals = setOf(Signal.INEXACT),
        reason = "exp(tiny+) > 1, toward-positive rounds to 1 + 1ULP per section 4.3.2",
    )
    for (line in listOf(2032, 2033, 2035, 2038, 2039)) {
        put("intel:bid128_exp:$line", expTinyTowardPositive)
    }

    // exp10(extreme): Intel forgets OVERFLOW/UNDERFLOW
    //
    // 10^(huge positive) obviously overflows and 10^(huge negative) obviously
    // underflows, but Intel only raises INEXACT and forgets the main flag.

    val exp10UnderflowSignal = TestOverride(
        signals = setOf(Signal.INEXACT, Signal.UNDERFLOW),
        reason = "10^(large negative) underflows, UNDERFLOW must fire per section 7.5",
    )
    val exp10OverflowSignal = TestOverride(
        signals = setOf(Signal.INEXACT, Signal.OVERFLOW),
        reason = "10^(large positive) overflows, OVERFLOW must fire per section 7.4",
    )

    for (line in listOf(126756, 126792, 126816, 126831, 126839, 126926)) {
        put("intel:bid128_exp10:$line", exp10UnderflowSignal)
    }
    for (line in listOf(126862, 126877, 126903)) {
        put("intel:bid128_exp10:$line", exp10OverflowSignal)
    }

    // hypot(1, 0.0333...): the result is irrational, but Intel forgets INEXACT.
    put("intel:bid128_hypot:2821", TestOverride(
        signals = setOf(Signal.INEXACT),
        reason = "hypot result is irrational, INEXACT must fire per section 7.6",
    ))

    // pow(-1, -3) = -1 exactly. Intel returns "-1.0" with INEXACT, but
    // there's no rounding here so INEXACT is wrong. The trailing zero
    // (quantum) difference is harmless.
    put("intel:bid128_pow:72489", TestOverride(
        result = "-1",
        signals = emptySet(),
        reason = "pow(-1,-3) = -1 exact, no rounding, no INEXACT",
    ))

    // pow(-0.875, -3): Intel's expected value has only 20 digits.
    // We return the full 34-digit correctly-rounded result.
    put("intel:bid128_pow:72492", TestOverride(
        result = "-1.492711370262390670553935860058309",
        reason = "Intel gives only 20 digits, the 34-digit result is correct",
    ))

    // NaN payload propagation: which NaN's payload wins?
    //
    // The spec says "should" not "shall" (section 6.2.3), so this is up to
    // the implementation. Intel picks the first operand, and in fma the third.
    // We follow GDA: sNaN wins over qNaN because it signals an exceptional
    // condition that shouldn't be silently swallowed. Among same type, first
    // wins.
    //
    // All the overrides below are this same story for different operations.

    put("intel:bid128_pow:94108", TestOverride(
        result = "NaN1284483683340543498125312",
        reason = "NaN payload: we pick sNaN over qNaN per GDA (section 6.2.3 is implementation-defined)",
    ))

    // More NaN payload propagation (same story as pow above).
    // One operand is qNaN, the other is sNaN. Intel picks the first
    // operand's payload (in fma the third's), we pick the sNaN's. Both raise
    // INVALID.

    put("intel:bid128_add:217", TestOverride(
        result = "-NaN",
        reason = "NaN payload: sNaN wins per GDA (section 6.2.3)",
    ))
    put("intel:bid128_fma:2395", TestOverride(
        result = "NaN394159467720810224218189824401504",
        reason = "NaN payload: sNaN wins per GDA (section 6.2.3)",
    ))
    put("intel:bid128_maxnum:10701", TestOverride(
        result = "-NaN623603003579657067362369081421767",
        reason = "NaN payload: sNaN wins per GDA (section 6.2.3)",
    ))
    put("intel:bid128_maxnum_mag:10737", TestOverride(
        result = "-NaN",
        reason = "NaN payload: sNaN wins per GDA (section 6.2.3)",
    ))
    put("intel:bid128_fmod:2605", TestOverride(
        result = "NaN1284483683340543498125312",
        reason = "NaN payload: sNaN wins per GDA (section 6.2.3)",
    ))
    put("intel:bid128_hypot:92759", TestOverride(
        result = "NaN1284483683340543498125312",
        reason = "NaN payload: sNaN wins per GDA (section 6.2.3)",
    ))
    for (line in listOf(
        787,
        91784, 91789, 91794, 91834, 91839,
        91879, 91884, 91889, 91929, 91934,
        91974, 91979, 91984, 92024, 92029,
        92069, 92074, 92079, 92119, 92124,
        92164, 92169, 92174, 92214, 92219,
    )) {
        put("intel:bid128_atan2:$line", TestOverride(
            result = "NaN1284483683340543498125312",
            reason = "NaN payload: sNaN wins per GDA (section 6.2.3)",
        ))
    }

    // maxNumMag and minNumMag of +0 and -0: Intel gets the sign wrong
    //
    // When |x| = |y|, maximumMagnitudeNumber falls back to maximumNumber, and
    // minimumMagnitudeNumber to minimumNumber (section 9.6). Those two count
    // +0 as greater than -0, so maxNumMag(+0, -0) is +0 and minNumMag(+0, -0)
    // is -0, whatever their quanta. Intel returns the other zero in both lines
    // below. We return the zero the standard asks for, with its own quantum.
    // In the second line both operands are non-canonical, so they read as
    // zeros (section 3.5.2): +0E+3316 and -0E+623.
    put("intel:bid128_maxnum_mag:10720", TestOverride(
        result = "0E-4789",
        reason = "section 9.6: maxNumMag(+0, -0) is +0",
    ))
    put("intel:bid128_minnum_mag:10836", TestOverride(
        result = "-0E+623",
        reason = "section 9.6: minNumMag(+0, -0) is -0",
    ))

    // to_string formatting convention
    //
    // Intel's bid128_to_string outputs coefficient+exponent form (e.g.
    // "16E+0", "9999...E-6176"). Our toScientificString follows IEEE 754
    // section 5.12 scientific notation (e.g. "16", "9.999...E-6143"). Both are
    // valid string representations of the same value.

    // 34 digits at the least exponent: coefficient form vs scientific notation
    for (line in listOf(31396, 31410, 31414, 31418, 31423)) {
        put("intel:bid128_to_string:$line", TestOverride(
            result = "9.999999999999999999999995705032703E-6143",
            reason = "Scientific notation for subnormal (section 5.12)",
        ))
    }
    // Integer: we omit the E+0 exponent
    put("intel:bid128_to_string:31398", TestOverride(
        result = "16",
        reason = "Integer form, no trailing E+0 needed",
    ))
    // Trailing-zero coefficient: scientific notation normalizes
    put("intel:bid128_to_string:31407", TestOverride(
        result = "-2.0000000E+100",
        reason = "Scientific notation (section 5.12)",
    ))

    // atan2 multiples of π: Intel ignores the rounding direction
    //
    // For some arguments atan2 gives π, π/2 or 3π/4, which are irrational. In
    // a directed rounding the answer is the decimal next to the true value on
    // that side (section 4.3.2). Intel gives the nearest decimal in every
    // direction, so where that lies on the other side, its last digit is off
    // by one.

    // π rounded toward negative or toward zero goes down to ...502, not
    // Intel's ...503.
    for (line in listOf(
        91855, 91856, 91860, 91861, 91865, 91866,
        92045, 92046, 92050, 92051, 92055, 92056,
    )) {
        put("intel:bid128_atan2:$line", TestOverride(
            result = "3.141592653589793238462643383279502",
            reason = "π toward negative or toward zero: ...502 is the neighbor below π, Intel's ...503 lies above it",
        ))
    }
    for (line in listOf(92005, 92006, 92010, 92011, 92100, 92101, 92105, 92106)) {
        put("intel:bid128_atan2:$line", TestOverride(
            result = "-3.141592653589793238462643383279502",
            reason = "-π toward positive or toward zero: -...502 is the neighbor closer to zero",
        ))
    }

    // π/2 directed rounding: ...752 vs Intel's ...751.
    for (line in listOf(91918, 91920, 91923, 91925)) {
        put("intel:bid128_atan2:$line", TestOverride(
            result = "-1.570796326794896619231321691639752",
            reason = "-π/2 toward-negative: -...752 is away from zero",
        ))
    }
    for (line in listOf(91963, 91965, 91968, 91970)) {
        put("intel:bid128_atan2:$line", TestOverride(
            result = "1.570796326794896619231321691639752",
            reason = "π/2 toward-positive: ...752 is away from zero",
        ))
    }

    // 3π/4 directed rounding.
    for (line in listOf(91921, 91926)) {
        put("intel:bid128_atan2:$line", TestOverride(
            result = "-2.356194490192344928846982537459628",
            reason = "-3π/4 toward-negative: -...628 is correct",
        ))
    }
    for (line in listOf(91966, 91971)) {
        put("intel:bid128_atan2:$line", TestOverride(
            result = "2.356194490192344928846982537459628",
            reason = "3π/4 toward-positive: ...628 is correct",
        ))
    }

    // atan2(±inf, inf) is ±π/4. Intel gives it to only 33 digits, and forgets
    // INEXACT, although π/4 is irrational.
    put("intel:bid128_atan2:95429", TestOverride(
        result = "0.7853981633974483096156608458198757",
        signals = setOf(Signal.INEXACT),
        reason = "π/4: 34 digits, INEXACT because π/4 is irrational",
    ))
    put("intel:bid128_atan2:95430", TestOverride(
        result = "-0.7853981633974483096156608458198757",
        signals = setOf(Signal.INEXACT),
        reason = "π/4: 34 digits, INEXACT because π/4 is irrational",
    ))

    // atan2 INEXACT: results involving π are irrational, INEXACT must
    // fire (section 7.6). Intel returns no flags.
    for (line in listOf(
        95431, 95434, 95436, 95438, 95439, 95440,
        95441, 95442, 95443, 95444, 95445, 95446,
    )) {
        put("intel:bid128_atan2:$line", TestOverride(
            signals = setOf(Signal.INEXACT),
            reason = "atan2 result involves π, INEXACT must fire per section 7.6",
        ))
    }

    // sin, cos, tan, asin and atan of a tiny x: Intel treats the result as exact
    //
    // For a tiny x, sin(x) = x - x^3/6 + ... and atan(x) = x - x^3/3 + ... lie
    // just below x, asin(x) and tan(x) lie just above it, and cos(x) =
    // 1 - x^2/2 + ... lies just below 1. None of them is exact, so INEXACT has
    // to fire (section 7.6), and UNDERFLOW too when the true value is below
    // 1E-6143 (section 7.5). Intel raises neither.
    //
    // Intel also hands back x, or 1 for cos, in every rounding direction. When
    // the direction points away from x, as toward negative does for sin(x) with
    // x > 0, the result has to be the decimal next to x on that side (section
    // 4.3.2). Those are the lines below that come with a result.
    val inexact = setOf(Signal.INEXACT)
    val inexactTiny = setOf(Signal.UNDERFLOW, Signal.INEXACT)
    fun tinyArgument(op: String, line: Int, signals: Set<Signal>, result: String? = null) {
        put("intel:bid128_$op:$line", TestOverride(
            result = result,
            signals = signals,
            reason = "$op of a tiny x is not exact (sections 7.5 and 7.6), and a directed rounding moves off x (section 4.3.2)",
        ))
    }
    for (line in listOf(16824, 16879)) tinyArgument("sin", line, inexact)
    for (line in listOf(16817, 16819, 16820, 16822, 16875, 16876, 16877, 16878)) tinyArgument("sin", line, inexactTiny)
    tinyArgument("sin", 16865, inexactTiny, "0E-6176")
    tinyArgument("sin", 16866, inexactTiny, "2E-6176")
    tinyArgument("sin", 16867, inexactTiny, "3.33333333333333333333333333333332E-6144")
    tinyArgument("sin", 16868, inexactTiny, "9.99999999999999999999999999999999E-6144")
    tinyArgument("sin", 16869, inexact, "2.999999999999999999999999999999999E-6143")
    tinyArgument("sin", 16885, inexactTiny, "0E-6176")
    tinyArgument("sin", 16886, inexactTiny, "2E-6176")
    tinyArgument("sin", 16887, inexactTiny, "3.33333333333333333333333333333333E-6144")
    tinyArgument("sin", 16888, inexactTiny, "9.99999999999999999999999999999999E-6144")
    tinyArgument("sin", 16889, inexact, "2.999999999999999999999999999999999E-6143")
    for (line in listOf(1014, 1016, 1017, 1019, 1021, 1075, 1076, 1077, 1078, 1079)) tinyArgument("cos", line, inexact)
    for (line in listOf(1065, 1066, 1067, 1068, 1069, 1085, 1086, 1087, 1088, 1089)) {
        tinyArgument("cos", line, inexact, "0.9999999999999999999999999999999999")
    }
    for (line in listOf(17504, 17506, 17553, 17554, 17573, 17574)) tinyArgument("tan", line, inexact)
    for (line in listOf(17499, 17501, 17502, 17550, 17551, 17552, 17570, 17571, 17572)) tinyArgument("tan", line, inexactTiny)
    tinyArgument("tan", 17560, inexactTiny, "2E-6176")
    tinyArgument("tan", 17561, inexactTiny, "4E-6176")
    tinyArgument("tan", 17562, inexactTiny, "3.33333333333333333333333333333334E-6144")
    tinyArgument("tan", 17563, inexact, "1.000000000000000000000000000000001E-6143")
    tinyArgument("tan", 17564, inexact, "3.000000000000000000000000000000001E-6143")
    for (line in listOf(597, 599, 632, 633, 654, 655)) tinyArgument("asin", line, inexact)
    for (line in listOf(592, 594, 595, 629, 630, 631, 651, 652, 653)) tinyArgument("asin", line, inexactTiny)
    tinyArgument("asin", 640, inexactTiny, "2E-6176")
    tinyArgument("asin", 641, inexactTiny, "4E-6176")
    tinyArgument("asin", 642, inexactTiny, "3.33333333333333333333333333333334E-6144")
    tinyArgument("asin", 643, inexact, "1.000000000000000000000000000000001E-6143")
    tinyArgument("asin", 644, inexact, "3.000000000000000000000000000000001E-6143")
    for (line in listOf(699, 757)) tinyArgument("atan", line, inexact)
    for (line in listOf(692, 694, 695, 697, 744, 745, 746, 756)) tinyArgument("atan", line, inexactTiny)
    tinyArgument("atan", 726, inexactTiny, "0E-6176")
    tinyArgument("atan", 727, inexactTiny, "2E-6176")
    tinyArgument("atan", 728, inexactTiny, "3.33333333333333333333333333333332E-6144")
    tinyArgument("atan", 729, inexactTiny, "9.99999999999999999999999999999999E-6144")
    tinyArgument("atan", 730, inexact, "2.999999999999999999999999999999999E-6143")
    tinyArgument("atan", 849, inexactTiny, "0E-6176")
    tinyArgument("atan", 850, inexactTiny, "2E-6176")
    tinyArgument("atan", 851, inexactTiny, "3.33333333333333333333333333333333E-6144")
    tinyArgument("atan", 852, inexactTiny, "9.99999999999999999999999999999999E-6144")
    tinyArgument("atan", 853, inexact, "2.999999999999999999999999999999999E-6143")

    // acos(-1) is π, which no decimal holds, so INEXACT must fire (section 7.6).
    put("intel:bid128_acos:58", TestOverride(
        signals = setOf(Signal.INEXACT),
        reason = "acos(-1) is π, INEXACT must fire per section 7.6",
    ))

    // π/2 and acosh(110): Intel rounds up where the nearest decimal is below
    //
    // π/2 is 1.570796326794896619231321691639751 442..., and acosh(110) is
    // 5.393606884554982228425524127832265 447..., so rounding to nearest keeps
    // the 34th digit as it is. Intel raises it by one, for π/2 in acos(±0) and
    // atan(±Inf), and for acosh(110).
    val halfPi = "1.570796326794896619231321691639751"
    for (line in listOf(22, 26, 36, 37, 46, 50, 51)) {
        put("intel:bid128_acos:$line", TestOverride(result = halfPi, reason = "acos(±0) is π/2, which rounds down to nearest"))
    }
    for (line in listOf(708, 709)) {
        put("intel:bid128_atan:$line", TestOverride(result = halfPi, reason = "atan(+Inf) is π/2, which rounds down to nearest"))
    }
    for (line in listOf(720, 721)) {
        put("intel:bid128_atan:$line", TestOverride(result = "-$halfPi", reason = "atan(-Inf) is -π/2, whose magnitude rounds down to nearest"))
    }
    put("intel:bid128_acosh:95448", TestOverride(
        result = "5.393606884554982228425524127832265",
        reason = "acosh(110) rounds down to nearest",
    ))

    // sinh and cosh of a huge x: Intel forgets OVERFLOW
    //
    // sinh(x) and cosh(x) grow like e^|x| / 2, so for x = 1.5E+11 and
    // x = -1.5E+12 they lie far beyond the largest decimal. Rounding to
    // nearest, that gives an infinity with OVERFLOW and INEXACT (section 7.4).
    // Intel gives the infinity but raises nothing.
    for ((op, line) in listOf("sinh" to 95461, "sinh" to 95462, "cosh" to 95471, "cosh" to 95472)) {
        put("intel:bid128_$op:$line", TestOverride(
            signals = setOf(Signal.OVERFLOW, Signal.INEXACT),
            reason = "$op of a huge x overflows, OVERFLOW and INEXACT per section 7.4",
        ))
    }

    // to_binary32/64: tininess before or after rounding
    //
    // Each of these values lies just below the smallest normal float or
    // double, and rounds up to it. Intel expects INEXACT only, and we raise
    // UNDERFLOW and INEXACT.
    //
    // Section 7.5 lets a binary format detect tininess either before or after
    // rounding, as long as every radix-two operation does it the same way.
    // These values are tiny before rounding but no longer after it, so Intel
    // clearly detects it after rounding. We detect it before rounding, like
    // every other operation in this library. Both are valid, and in both
    // the delivered result is the same smallest normal.
    val tinyBeforeRounding = TestOverride(
        signals = setOf(Signal.UNDERFLOW, Signal.INEXACT),
        reason = "to_binary: tiny before rounding, which section 7.5 allows for binary formats",
    )
    for (line in listOf(18378, 18460, 18553, 18599, 18785, 18832, 97541, 97543, 97545, 98253, 98254, 98257)) {
        put("intel:bid128_to_binary32:$line", tinyBeforeRounding)
    }
    for (line in listOf(18910, 19002, 19095, 19141, 19327, 19374, 98918, 98920, 98922, 99560, 99561, 99564)) {
        put("intel:bid128_to_binary64:$line", tinyBeforeRounding)
    }

    // from_string of text that is not a number: we reject it
    //
    // Section 5.12.1 says what "inf", "infinity", "nan" and "snan" must give,
    // in any case and with an optional sign, but leaves other text that is not
    // a number to the language. Intel reads such text as a NaN, or as the
    // number it starts with, so "1.1E-2E" gives 0.011. We reject it, and these
    // lines check that we do.
    for (line in listOf(95197, 95214, 95215, 95216, 95217, 95868, 95871, 95878, 95881, 95884, 95891)) {
        put("intel:bid128_from_string:$line", TestOverride(
            result = "rejected",
            reason = "section 5.12.1 leaves text that is not a number to the language, and we reject it",
        ))
    }

    // strtod of text that is not a number: we reject it
    //
    // bid_strtod128 and bid_wcstod128 are C's strtod and wcstod. They give +0
    // for text without a number, like ff or an empty string. As above, section
    // 5.12.1 leaves such text to the language. We reject it, and these lines
    // check that we do.
    for (line in listOf(126014, 126028, 126035)) {
        put("intel:bid_strtod128:$line", TestOverride(
            result = "rejected",
            reason = "section 5.12.1 leaves text that is not a number to the language, and we reject it",
        ))
    }
    for (line in listOf(126017, 126031, 126038)) {
        put("intel:bid_wcstod128:$line", TestOverride(
            result = "rejected",
            reason = "section 5.12.1 leaves text that is not a number to the language, and we reject it",
        ))
    }
}

/** The ids of every Intel case that has an override. */
val INTEL_OVERRIDE_IDS: Set<String> get() = INTEL_OVERRIDES.keys + SECTION_922_QUANTUM_LINES

/**
 * Resolve the Intel override for [tc]: a hand-listed case from [INTEL_OVERRIDES],
 * otherwise one of the lines where Intel gives an exact result the wrong quantum.
 */
fun intelOverrideFor(tc: TestCase): TestOverride? =
    INTEL_OVERRIDES[tc.id] ?: section922Quantum(tc)

// Exact results at the wrong quantum: section 9.2.2 preferred exponents
//
// An exact result takes the member of its cohort nearest the preferred
// exponent (section 5.2), and section 9.2.2 gives that exponent for the
// section 9.2 functions. On these lines the result is exact, mostly a zero,
// but Intel gives it at another exponent: an operand's, the least one, or 0.
// section922Quantum below holds the preferred exponents. cbrt is not in
// section 9.2, so we treat it as rootn(x, 3), which prefers floor(q/3).
//
// Only the exponent moves; the value and the signals stay Intel's. It is
// worked out here from the operands, not taken from the library, so the
// override checks the library's exponent rather than repeating it.
private val SECTION_922_QUANTUM_LINES: Set<String> = buildSet {
    for (line in listOf(4236, 4238, 4242, 4243, 4252, 4256, 4257)) add("intel:bid128_log1p:$line")
    for (line in listOf(2202, 2204, 2208, 2209, 92245, 92246, 92247)) add("intel:bid128_expm1:$line")
    for (line in listOf(2745, 2770, 2771, 2813, 2814, 2818)) add("intel:bid128_hypot:$line")
    for (line in listOf(94096, 94102, 94103, 94117, 94119)) add("intel:bid128_pow:$line")
    for (line in listOf(
        747, 774, 775, 776, 828, 829, 834, 91758, 91763, 91768, 91813, 91818, 91853, 91858,
        91863, 91908, 91913, 91948, 91953, 91958, 92003, 92008, 92043, 92048, 92053, 92098,
        92103, 92138, 92143, 92148, 92193, 92198, 95433, 95435, 95437,
    )) add("intel:bid128_atan2:$line")
    for (line in listOf(35, 70, 81, 92)) add("intel:bid128_acos:$line")
    for (line in listOf(591, 596, 607, 608, 617, 621, 622)) add("intel:bid128_asin:$line")
    for (line in listOf(662, 664, 668, 669, 678, 683, 684)) add("intel:bid128_asinh:$line")
    for (line in listOf(691, 696, 706, 707, 91755, 91756, 91757)) add("intel:bid128_atan:$line")
    for (line in listOf(859, 861, 864, 865, 874, 878, 879)) add("intel:bid128_atanh:$line")
    for (line in listOf(886, 888, 891, 892, 901, 905, 906)) add("intel:bid128_cbrt:$line")
    for (line in listOf(16816, 16821, 16838, 16839, 92799, 92800, 92801)) add("intel:bid128_sin:$line")
    for (line in listOf(16895, 16897, 16901, 16902, 16909, 16914, 16915)) add("intel:bid128_sinh:$line")
    for (line in listOf(17498, 17503, 17520, 17521, 17530, 17542, 17543)) add("intel:bid128_tan:$line")
    for (line in listOf(17580, 17582, 17586, 17587, 92806, 92807, 92808)) add("intel:bid128_tanh:$line")
}

private fun section922Quantum(tc: TestCase): TestOverride? {
    if (tc.id !in SECTION_922_QUANTUM_LINES) return null
    val expected = (tc.expectedResult.answer as Answer.Decimal).value
    val operands = tc.operands.map { (it as TestOperand.Decimal).value }
    val preferred = when (tc.operation) {
        Operation.HYPOT -> minOf(operands[0].exponent, operands[1].exponent)
        Operation.POW -> {
            // Every pow line here raises a zero to the power 1.0, so
            // floor(y * Q(x)) is just Q(x). The check makes sure of that.
            val y = operands[1]
            check(y.toString().trimEnd('0').trimEnd('.') == "1") { "${tc.id}: expected y = 1, got $y" }
            operands[0].exponent
        }
        Operation.CBRT -> operands[0].exponent.floorDiv(3)
        else -> 0
    }
    return TestOverride(
        result = atExponent(expected, preferred),
        reason = "section 9.2.2: an exact result takes the cohort member nearest the preferred exponent",
    )
}

/** [v] moved along its cohort toward exponent [target], as a decimal string. */
private fun atExponent(v: Decimal128, target: Int): String {
    val sign = if (v.isNegative) "-" else ""
    if (v.isZero) return "${sign}0E${target.coerceIn(-6176, 6111)}"
    var digits = v.internalCoefficient.toString()
    var exp = v.exponent
    while (exp > target && digits.length < 34) { digits += "0"; exp-- }
    while (exp < target && digits.endsWith("0")) { digits = digits.dropLast(1); exp++ }
    return "${sign}${digits}E$exp"
}
