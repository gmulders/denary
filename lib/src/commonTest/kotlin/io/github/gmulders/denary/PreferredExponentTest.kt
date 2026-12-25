package io.github.gmulders.denary

import io.github.gmulders.denary.comparison.compareTotal
import io.github.gmulders.denary.exp.*
import io.github.gmulders.denary.log.*
import io.github.gmulders.denary.power.*
import io.github.gmulders.denary.trig.*
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Check that the exact results of the clause 9.2 functions have their
 * preferred exponent, zeros included.
 *
 * For most of the functions that exponent is 0. hypot, the roots, compound and
 * the powers each have their own rule.
 */
class PreferredExponentTest {
    private fun d(s: String) = Decimal128.parse(s)
    private val failures = mutableListOf<String>()

    // compareTotal tells cohort members apart, so it checks sign, value and
    // quantum in one go.
    private fun chk(name: String, want: String, got: Decimal128) {
        if (compareTotal(d(want), got) != 0) failures += "$name: want $want, got $got"
    }

    @Test fun exactResultsSitAtThePreferredExponent() {
        val z = listOf("0E-5", "-0E+3")
        for (x in z) {
            val sign = if (x.startsWith("-")) "-" else ""
            val zero = "${sign}0"
            chk("sin($x)", zero, sin(d(x))); chk("tan($x)", zero, tan(d(x)))
            chk("asin($x)", zero, asin(d(x))); chk("atan($x)", zero, atan(d(x)))
            chk("sinh($x)", zero, sinh(d(x))); chk("tanh($x)", zero, tanh(d(x)))
            chk("asinh($x)", zero, asinh(d(x))); chk("atanh($x)", zero, atanh(d(x)))
            chk("sinPi($x)", zero, sinPi(d(x))); chk("tanPi($x)", zero, tanPi(d(x)))
            chk("asinPi($x)", zero, asinPi(d(x))); chk("atanPi($x)", zero, atanPi(d(x)))
            chk("expm1($x)", zero, expm1(d(x))); chk("logp1($x)", zero, logp1(d(x)))
            chk("exp($x)", "1", exp(d(x))); chk("cos($x)", "1", cos(d(x))); chk("cosh($x)", "1", cosh(d(x)))
            chk("exp2($x)", "1", exp2(d(x))); chk("exp10($x)", "1", exp10(d(x))); chk("cosPi($x)", "1", cosPi(d(x)))
        }
        chk("cbrt(0E-7)", "0E-3", cbrt(d("0E-7"))); chk("cbrt(27.000)", "3.0", cbrt(d("27.000")))
        chk("rootn(0E-7,3)", "0E-3", rootn(d("0E-7"), 3)); chk("rootn(8.000,3)", "2.0", rootn(d("8.000"), 3))
        chk("exp2(3.00)", "8", exp2(d("3.00"))); chk("exp10(2.00)", "100", exp10(d("2.00")))
        chk("exp10(-2)", "0.01", exp10(d("-2")))
        chk("ln(1.00)", "0", ln(d("1.00"))); chk("log2(8.00)", "3", log2(d("8.00"))); chk("log2(0.125)", "-3", log2(d("0.125")))
        chk("log10(100.0)", "2", log10(d("100.0"))); chk("log10(0.001)", "-3", log10(d("0.001")))
        chk("log2(1.0)", "0", log2(d("1.0"))); chk("log10(1.000)", "0", log10(d("1.000")))
        chk("acos(1.00)", "0", acos(d("1.00"))); chk("acosh(1.00)", "0", acosh(d("1.00")))
        chk("atanPi(1.00)", "0.25", atanPi(d("1.00"))); chk("asinPi(1.0)", "0.5", asinPi(d("1.0")))
        chk("acosPi(-1.00)", "1", acosPi(d("-1.00"))); chk("acosPi(1.00)", "0", acosPi(d("1.00")))
        chk("acosPi(0E-3)", "0.5", acosPi(d("0E-3")))
        chk("cosPi(0.500)", "0", cosPi(d("0.500"))); chk("sinPi(2.00)", "0", sinPi(d("2.00")))
        chk("cosPi(1.00)", "-1", cosPi(d("1.00"))); chk("sinPi(0.5000)", "1", sinPi(d("0.5000")))
        chk("tanPi(0.250)", "1", tanPi(d("0.250"))); chk("tanPi(1.00)", "-0", tanPi(d("1.00")))
        chk("sinPi(-1.0)", "-0", sinPi(d("-1.0"))); chk("cosPi(1.5)", "0", cosPi(d("1.5")))
        chk("atan2(0E-5,2.0)", "0", atan2(d("0E-5"), d("2.0"))); chk("atan2(-0E-5,2.0)", "-0", atan2(d("-0E-5"), d("2.0")))
        chk("atan2(1,Inf)", "0", atan2(d("1"), Decimal128.POSITIVE_INFINITY))
        chk("atan2Pi(1.0,1.0)", "0.25", atan2Pi(d("1.0"), d("1.0"))); chk("atan2Pi(0E-3,-2)", "1", atan2Pi(d("0E-3"), d("-2")))
        chk("atan2Pi(0E-3,2)", "0", atan2Pi(d("0E-3"), d("2"))); chk("atan2Pi(2.0,0E-3)", "0.5", atan2Pi(d("2.0"), d("0E-3")))
        chk("hypot(3.0,4.00)", "5.00", hypot(d("3.0"), d("4.00"))); chk("hypot(0E-5,3)", "3.00000", hypot(d("0E-5"), d("3")))
        chk("hypot(0E-3,0E-7)", "0E-7", hypot(d("0E-3"), d("0E-7"))); chk("hypot(3E+2,0E+5)", "3E+2", hypot(d("3E+2"), d("0E+5")))
        chk("compound(0E-5,3)", "1.000000000000000", compound(d("0E-5"), 3)); chk("compound(1.0,2)", "4.00", compound(d("1.0"), 2))
        chk("compound(0.5,-1)", "0.6666666666666666666666666666666667", compound(d("0.5"), -1))
        chk("pown(0E-3,2)", "0E-6", pown(d("0E-3"), 2)); chk("pow(0E-3,2)", "0E-6", pow(d("0E-3"), d("2")))
        chk("powr(0E-3,2)", "0E-6", powr(d("0E-3"), d("2"))); chk("pow(0E-3,0.5)", "0E-2", pow(d("0E-3"), d("0.5")))
        chk("pow(2.0,0)", "1", pow(d("2.0"), d("0"))); chk("pow(4.0,-1)", "0.25", pow(d("4.0"), d("-1")))
        chk("pown(4.0,-1)", "0.25", pown(d("4.0"), -1)); chk("pown(-2.0,3)", "-8.000", pown(d("-2.0"), 3))
        val padded1E200 = "1.000000000000000000000000000000000E+200"
        chk("pow(10,200)", padded1E200, pow(d("10"), d("200")))
        chk("pown(10,200)", padded1E200, pown(d("10"), 200))
        chk("pow(1E+1,200)", "1E+200", pow(d("1E+1"), d("200")))
        chk("exp10(40)", "1.000000000000000000000000000000000E+40", exp10(d("40")))
        chk("exp10(33)", "1000000000000000000000000000000000", exp10(d("33")))
        chk("tanPi(1)", "-0", tanPi(d("1"))); chk("tanPi(3)", "-0", tanPi(d("3")))
        chk("tanPi(-1)", "0", tanPi(d("-1"))); chk("tanPi(-2)", "-0", tanPi(d("-2")))
        chk("tanPi(2)", "0", tanPi(d("2")))
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    // A zero power is exact, with preferred exponent floor(n * Q(x)). Here that
    // is -9000, far below the range, so the zero gets the lowest exponent there
    // is and CLAMPED is raised.
    @Test fun aZeroPowerBelowTheRangeIsClamped() {
        val status = Decimal128Status()
        val result = pown(d("0E-3000"), 3, Decimal128Context.DEFAULT, status)
        assertTrue(compareTotal(d("0E-6176"), result) == 0, "got $result")
        assertTrue(status.isRaised(Signal.CLAMPED))
    }
}
