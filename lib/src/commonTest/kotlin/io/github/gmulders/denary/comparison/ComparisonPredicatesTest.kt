package io.github.gmulders.denary.comparison

import io.github.gmulders.denary.*

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComparisonPredicatesTest {

    private val one = Decimal128.fromInt(1)
    private val two = Decimal128.fromInt(2)
    private val zero = Decimal128.ZERO
    private val negZero = Decimal128.NEGATIVE_ZERO
    private val qNaN = Decimal128.NaN
    private val sNaN = Decimal128.SIGNALING_NAN
    private val posInf = Decimal128.POSITIVE_INFINITY
    private val negInf = Decimal128.NEGATIVE_INFINITY

    @Test fun quietEqual_equal() = assertTrue(one.compareQuietEqual(one))
    @Test fun quietEqual_notEqual() = assertFalse(one.compareQuietEqual(two))
    @Test fun quietEqual_posZeroNegZero() = assertTrue(zero.compareQuietEqual(negZero))
    @Test fun quietEqual_qNaN() = assertFalse(one.compareQuietEqual(qNaN))
    @Test fun quietEqual_qNaNBoth() = assertFalse(qNaN.compareQuietEqual(qNaN))

    @Test fun quietEqual_sNaN_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(one.compareQuietEqual(sNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietEqual_sNaN_this_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(sNaN.compareQuietEqual(one, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietEqual_qNaN_noSignal() {
        val s = Decimal128Status()
        assertFalse(one.compareQuietEqual(qNaN, status = s))
        assertFalse(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietNotEqual_equal() = assertFalse(one.compareQuietNotEqual(one))
    @Test fun quietNotEqual_notEqual() = assertTrue(one.compareQuietNotEqual(two))
    @Test fun quietNotEqual_qNaN() = assertTrue(one.compareQuietNotEqual(qNaN))
    @Test fun quietNotEqual_qNaNBoth() = assertTrue(qNaN.compareQuietNotEqual(qNaN))

    @Test fun quietGreater_true() = assertTrue(two.compareQuietGreater(one))
    @Test fun quietGreater_false() = assertFalse(one.compareQuietGreater(two))
    @Test fun quietGreater_equal() = assertFalse(one.compareQuietGreater(one))
    @Test fun quietGreater_qNaN() = assertFalse(one.compareQuietGreater(qNaN))
    @Test fun quietGreater_posInf() = assertTrue(posInf.compareQuietGreater(one))
    @Test fun quietGreater_negInf() = assertFalse(negInf.compareQuietGreater(one))

    @Test fun quietGreater_sNaN_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(one.compareQuietGreater(sNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietGreater_sNaN_this_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(sNaN.compareQuietGreater(one, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietGE_greater() = assertTrue(two.compareQuietGreaterEqual(one))
    @Test fun quietGE_equal() = assertTrue(one.compareQuietGreaterEqual(one))
    @Test fun quietGE_less() = assertFalse(one.compareQuietGreaterEqual(two))
    @Test fun quietGE_qNaN() = assertFalse(one.compareQuietGreaterEqual(qNaN))

    @Test fun quietGE_sNaN_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(one.compareQuietGreaterEqual(sNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietGE_sNaN_this_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(sNaN.compareQuietGreaterEqual(one, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietLess_true() = assertTrue(one.compareQuietLess(two))
    @Test fun quietLess_false() = assertFalse(two.compareQuietLess(one))
    @Test fun quietLess_equal() = assertFalse(one.compareQuietLess(one))
    @Test fun quietLess_qNaN() = assertFalse(one.compareQuietLess(qNaN))

    @Test fun quietLess_sNaN_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(one.compareQuietLess(sNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietLess_sNaN_this_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(sNaN.compareQuietLess(one, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietLE_less() = assertTrue(one.compareQuietLessEqual(two))
    @Test fun quietLE_equal() = assertTrue(one.compareQuietLessEqual(one))
    @Test fun quietLE_greater() = assertFalse(two.compareQuietLessEqual(one))
    @Test fun quietLE_qNaN() = assertFalse(one.compareQuietLessEqual(qNaN))

    @Test fun quietLE_sNaN_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(one.compareQuietLessEqual(sNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietLE_sNaN_this_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(sNaN.compareQuietLessEqual(one, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietUnordered_qNaN() = assertTrue(one.compareQuietUnordered(qNaN))
    @Test fun quietUnordered_bothQNaN() = assertTrue(qNaN.compareQuietUnordered(qNaN))
    @Test fun quietUnordered_finite() = assertFalse(one.compareQuietUnordered(two))
    @Test fun quietOrdered_finite() = assertTrue(one.compareQuietOrdered(two))
    @Test fun quietOrdered_qNaN() = assertFalse(one.compareQuietOrdered(qNaN))

    @Test fun quietUnordered_sNaN_raisesInvalid() {
        val s = Decimal128Status()
        assertTrue(one.compareQuietUnordered(sNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietUnordered_sNaN_this_raisesInvalid() {
        val s = Decimal128Status()
        assertTrue(sNaN.compareQuietUnordered(one, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietGU_greater() = assertTrue(two.compareQuietGreaterUnordered(one))
    @Test fun quietGU_less() = assertFalse(one.compareQuietGreaterUnordered(two))
    @Test fun quietGU_qNaN() = assertTrue(one.compareQuietGreaterUnordered(qNaN))
    @Test fun quietGU_equal() = assertFalse(one.compareQuietGreaterUnordered(one))

    @Test fun quietGU_sNaN_raisesInvalid() {
        val s = Decimal128Status()
        assertTrue(one.compareQuietGreaterUnordered(sNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietGU_sNaN_this_raisesInvalid() {
        val s = Decimal128Status()
        assertTrue(sNaN.compareQuietGreaterUnordered(one, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietLU_less() = assertTrue(one.compareQuietLessUnordered(two))
    @Test fun quietLU_greater() = assertFalse(two.compareQuietLessUnordered(one))
    @Test fun quietLU_qNaN() = assertTrue(one.compareQuietLessUnordered(qNaN))
    @Test fun quietLU_equal() = assertFalse(one.compareQuietLessUnordered(one))

    @Test fun quietLU_sNaN_raisesInvalid() {
        val s = Decimal128Status()
        assertTrue(one.compareQuietLessUnordered(sNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietLU_sNaN_this_raisesInvalid() {
        val s = Decimal128Status()
        assertTrue(sNaN.compareQuietLessUnordered(one, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietNotLess_greater() = assertTrue(two.compareQuietNotLess(one))
    @Test fun quietNotLess_equal() = assertTrue(one.compareQuietNotLess(one))
    @Test fun quietNotLess_less() = assertFalse(one.compareQuietNotLess(two))
    @Test fun quietNotLess_qNaN() = assertTrue(one.compareQuietNotLess(qNaN))

    @Test fun quietNotGreater_less() = assertTrue(one.compareQuietNotGreater(two))
    @Test fun quietNotGreater_equal() = assertTrue(one.compareQuietNotGreater(one))
    @Test fun quietNotGreater_greater() = assertFalse(two.compareQuietNotGreater(one))
    @Test fun quietNotGreater_qNaN() = assertTrue(one.compareQuietNotGreater(qNaN))

    @Test fun sigEqual_equal() = assertTrue(one.compareSignalingEqual(one))
    @Test fun sigEqual_notEqual() = assertFalse(one.compareSignalingEqual(two))

    @Test fun sigEqual_qNaN_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(one.compareSignalingEqual(qNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun sigEqual_sNaN_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(one.compareSignalingEqual(sNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun sigNotEqual_equal() = assertFalse(one.compareSignalingNotEqual(one))
    @Test fun sigNotEqual_notEqual() = assertTrue(one.compareSignalingNotEqual(two))

    @Test fun sigNotEqual_qNaN_raisesAndTrue() {
        val s = Decimal128Status()
        assertTrue(one.compareSignalingNotEqual(qNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun sigGreater_true() = assertTrue(two.compareSignalingGreater(one))
    @Test fun sigGreater_false() = assertFalse(one.compareSignalingGreater(two))

    @Test fun sigGreater_qNaN_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(one.compareSignalingGreater(qNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun sigGE_greater() = assertTrue(two.compareSignalingGreaterEqual(one))
    @Test fun sigGE_equal() = assertTrue(one.compareSignalingGreaterEqual(one))
    @Test fun sigGE_less() = assertFalse(one.compareSignalingGreaterEqual(two))

    @Test fun sigGE_qNaN_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(one.compareSignalingGreaterEqual(qNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun sigLess_true() = assertTrue(one.compareSignalingLess(two))
    @Test fun sigLess_false() = assertFalse(two.compareSignalingLess(one))

    @Test fun sigLE_less() = assertTrue(one.compareSignalingLessEqual(two))
    @Test fun sigLE_equal() = assertTrue(one.compareSignalingLessEqual(one))
    @Test fun sigLE_greater() = assertFalse(two.compareSignalingLessEqual(one))

    @Test fun sigLE_qNaN_raisesInvalid() {
        val s = Decimal128Status()
        assertFalse(one.compareSignalingLessEqual(qNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun sigNotLess_greater() = assertTrue(two.compareSignalingNotLess(one))
    @Test fun sigNotLess_equal() = assertTrue(one.compareSignalingNotLess(one))
    @Test fun sigNotLess_less() = assertFalse(one.compareSignalingNotLess(two))

    @Test fun sigNotLess_qNaN_raisesAndTrue() {
        val s = Decimal128Status()
        assertTrue(one.compareSignalingNotLess(qNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun sigNotGreater_less() = assertTrue(one.compareSignalingNotGreater(two))
    @Test fun sigNotGreater_equal() = assertTrue(one.compareSignalingNotGreater(one))
    @Test fun sigNotGreater_greater() = assertFalse(two.compareSignalingNotGreater(one))

    @Test fun sigNotGreater_qNaN_raisesAndTrue() {
        val s = Decimal128Status()
        assertTrue(one.compareSignalingNotGreater(qNaN, status = s))
        assertTrue(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun quietGreater_posInfVsNegInf() = assertTrue(posInf.compareQuietGreater(negInf))
    @Test fun quietLess_negInfVsPosInf() = assertTrue(negInf.compareQuietLess(posInf))
    @Test fun quietEqual_posInfSelf() = assertTrue(posInf.compareQuietEqual(posInf))
    @Test fun quietEqual_negInfSelf() = assertTrue(negInf.compareQuietEqual(negInf))

    @Test fun quietLess_negZeroVsZero() = assertFalse(negZero.compareQuietLess(zero))

    @Test fun nanConsistency_quiet() {
        val s = Decimal128Status()
        assertFalse(qNaN.compareQuietEqual(one, status = s))
        assertFalse(qNaN.compareQuietGreater(one, status = s))
        assertFalse(qNaN.compareQuietLess(one, status = s))
        assertFalse(qNaN.compareQuietGreaterEqual(one, status = s))
        assertFalse(qNaN.compareQuietLessEqual(one, status = s))
        assertTrue(qNaN.compareQuietUnordered(one, status = s))
        assertTrue(qNaN.compareQuietNotEqual(one, status = s))
        assertTrue(qNaN.compareQuietGreaterUnordered(one, status = s))
        assertTrue(qNaN.compareQuietLessUnordered(one, status = s))
        assertTrue(qNaN.compareQuietNotLess(one, status = s))
        assertTrue(qNaN.compareQuietNotGreater(one, status = s))
        assertFalse(s.isRaised(Signal.INVALID_OPERATION))
    }

    @Test fun nanConsistency_signaling() {
        val predicates: List<Pair<String, (Decimal128Status) -> Boolean>> = listOf(
            "equal" to { s -> qNaN.compareSignalingEqual(one, status = s) },
            "greater" to { s -> qNaN.compareSignalingGreater(one, status = s) },
            "greaterEqual" to { s -> qNaN.compareSignalingGreaterEqual(one, status = s) },
            "less" to { s -> qNaN.compareSignalingLess(one, status = s) },
            "lessEqual" to { s -> qNaN.compareSignalingLessEqual(one, status = s) },
        )
        for ((name, pred) in predicates) {
            val s = Decimal128Status()
            assertFalse(pred(s), "compareSignaling$name with qNaN should return false")
            assertTrue(s.isRaised(Signal.INVALID_OPERATION), "compareSignaling$name with qNaN should raise INVALID_OPERATION")
        }
    }

    // NotEqual, NotLess and NotGreater are negations, so they are true for a
    // NaN.
    @Test fun nanConsistency_signalingNot() {
        val predicates: List<Pair<String, (Decimal128Status) -> Boolean>> = listOf(
            "notEqual" to { s -> qNaN.compareSignalingNotEqual(one, status = s) },
            "notLess" to { s -> qNaN.compareSignalingNotLess(one, status = s) },
            "notGreater" to { s -> qNaN.compareSignalingNotGreater(one, status = s) },
        )
        for ((name, pred) in predicates) {
            val s = Decimal128Status()
            assertTrue(pred(s), "compareSignaling${name} with qNaN should return true")
            assertTrue(s.isRaised(Signal.INVALID_OPERATION), "compareSignaling${name} with qNaN should raise INVALID_OPERATION")
        }
    }

    @Test fun signalingUnorderedWithDefaults() {
        val one = Decimal128.ONE
        val two = Decimal128.parse("2")
        assertTrue(two.compareSignalingGreaterUnordered(one))
        assertFalse(one.compareSignalingGreaterUnordered(two))
        assertTrue(one.compareSignalingLessUnordered(two))
        assertTrue(one.compareSignalingLessUnordered(Decimal128.NaN))
    }
}
