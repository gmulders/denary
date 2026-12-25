"""
Works out the expected result of one case.

The engine in ieee754_engine.py comes first. It answers the cases that the
standard fixes outright, such as a NaN, an infinity, a pole or an exact
result. Every other case goes to Wolfram, through wolfram_backend.py, which
gives the first 35 digits of the value and the facts about where it lies.
With those the oracle picks the rounded result and sets the signals. Then
_post_process fixes the sign and exponent of a zero, gives an exact result
its preferred exponent, and adds underflow and subnormal.
"""

from __future__ import annotations

import math
import sys
from fractions import Fraction
from typing import Optional

from .model import (
    PRECISION, EMAX, EMIN, MAX_COEFF,
    Signal, Dec128, OpKind, Operation, OracleResult, RoundingMode,
)
from .ieee754_engine import IEEE754Engine, _overflow_value
from .wolfram_backend import BackendResult, WolframBackend, WolframError
from .rounding import DecimalRounder


_ETOP = EMAX - PRECISION + 1
_ETINY = EMIN - PRECISION + 1


def _value_str_adjusted_exp(value_str: str) -> int:
    """Parse the adjusted exponent from a value_str like '-12345E-6170'."""
    s = value_str.lstrip('-')
    if 'E' in s:
        coeff_str, exp_str = s.split('E')
        return len(coeff_str) - 1 + int(exp_str)
    return len(s) - 1


def _next_magnitude(v: Dec128) -> Dec128:
    """Next representable Dec128 value with larger magnitude (same sign)."""
    if v.is_zero:
        return Dec128.finite(v.sign, 1, _ETINY)
    coeff = v.coefficient + 1
    exp = v.exponent
    if coeff > MAX_COEFF:
        coeff //= 10
        exp += 1
    if exp > _ETOP:
        return Dec128.inf(v.sign)
    return Dec128.finite(v.sign, coeff, exp)


def _select_margin(br: BackendResult, rounding: RoundingMode) -> float:
    """How close the value lies to where its rounded result would change. In a
    ties mode that is the tie. In a directed mode it is either neighbour."""
    if rounding in (RoundingMode.TIES_TO_EVEN, RoundingMode.TIES_TO_AWAY):
        return br.margin_tie
    return min(br.margin_lo, br.margin_hi)


def _int_value(d: Dec128) -> Optional[int]:
    """Extract the integer value from a Dec128 operand, or None.

    A negative exponent is fine as long as the value is still whole. A padded
    cohort member like 3.000...0 (coefficient 3e33, exponent -33) is the integer
    3, so we accept it; a genuine fraction like 3.5 is not, so we return None.
    """
    if d.coefficient is None or d.exponent is None:
        return None
    if d.exponent >= 0:
        val = d.coefficient * 10 ** d.exponent
    else:
        scale = 10 ** (-d.exponent)
        if d.coefficient % scale != 0:
            return None
        val = d.coefficient // scale
    return -val if d.sign else val


def _preferred_exponent(op: Operation) -> Optional[int]:
    """The preferred exponent of an exact result, for the operations of
    clause 5 and for five of those in section 9.2.2: rSqrt, pown, rootn,
    compound and hypot. Returns None for anything else, and when an
    operand is not finite."""
    kind = op.kind
    operands = op.operands
    if any(o.exponent is None for o in operands):
        return None
    if kind in (OpKind.ADD, OpKind.SUBTRACT):
        return min(operands[0].exponent, operands[1].exponent)
    if kind == OpKind.MULTIPLY:
        return operands[0].exponent + operands[1].exponent
    if kind == OpKind.DIVIDE:
        return operands[0].exponent - operands[1].exponent
    if kind == OpKind.FMA:
        return min(operands[0].exponent + operands[1].exponent, operands[2].exponent)
    if kind == OpKind.SQRT:
        return operands[0].exponent // 2
    if kind == OpKind.RSQRT:
        # IEEE 754-2019 section 9.2.2: Q(rSqrt(x)) is -floor(Q(x) / 2).
        return -(operands[0].exponent // 2)
    if kind == OpKind.QUANTIZE:
        return operands[1].exponent
    if kind == OpKind.POWN:
        n = _int_value(operands[1])
        if n is None:
            return None
        return operands[0].exponent * n
    if kind == OpKind.ROOTN:
        n = _int_value(operands[1])
        if n is None or n == 0:
            return None
        return operands[0].exponent // n
    if kind == OpKind.COMPOUND:
        n = _int_value(operands[1])
        if n is None:
            return None
        return min(0, operands[0].exponent) * n
    if kind == OpKind.HYPOT:
        return min(operands[0].exponent, operands[1].exponent)
    return None


# IEEE 754-2019 section 9.2.2: an exact result of a section 9.2 operation
# prefers exponent 0, apart from the few listed there with their own rule.
_SECTION_9_2_ZERO_PREFERRED = frozenset({
    OpKind.EXP, OpKind.EXPM1, OpKind.EXP2, OpKind.EXP10,
    OpKind.LN, OpKind.LOGP1, OpKind.LOG10, OpKind.LOG2,
    OpKind.LOG2P1, OpKind.LOG10P1, OpKind.EXP2M1, OpKind.EXP10M1,
    OpKind.SIN, OpKind.COS, OpKind.TAN, OpKind.ASIN, OpKind.ACOS, OpKind.ATAN,
    OpKind.SINH, OpKind.COSH, OpKind.TANH, OpKind.ASINH, OpKind.ACOSH, OpKind.ATANH,
    OpKind.SINPI, OpKind.COSPI, OpKind.TANPI, OpKind.ASINPI, OpKind.ACOSPI, OpKind.ATANPI,
    OpKind.ATAN2, OpKind.ATAN2PI,
})


def _ieee_quantum_exponent(op: Operation) -> Optional[int]:
    """Preferred exponent of an exact result under IEEE 754-2019 section 9.2.2.

    pow and powr prefer floor(y * Q(x)), cbrt is rootn(x, 3) so it prefers
    floor(Q(x) / 3), and the rest of section 9.2 prefers 0.
    pown, rootn, compound and hypot have their rule in _preferred_exponent.
    _post_process applies that one to Wolfram's results, and we return it here
    so the engine's exact results get it too: compound(-1.00, 2) is 0E-4.
    Returns None when no rule applies."""
    kind = op.kind
    operands = op.operands
    if any(o.exponent is None for o in operands):
        return None
    if kind in (OpKind.POWN, OpKind.ROOTN, OpKind.COMPOUND, OpKind.HYPOT):
        return _preferred_exponent(op)
    if kind in (OpKind.POW, OpKind.POWR):
        x, y = operands
        y_value = Fraction(y.coefficient) * Fraction(10) ** y.exponent
        if y.sign:
            y_value = -y_value
        return math.floor(y_value * x.exponent)
    if kind == OpKind.CBRT:
        return operands[0].exponent // 3
    if kind in _SECTION_9_2_ZERO_PREFERRED:
        return 0
    return None


def _apply_ieee_quantum(value: Dec128, signals, original_signals, op: Operation):
    """Move an exact finite result to the IEEE section 9.2.2 exponent.

    That can mean padding as well as stripping: pow(2.000, 3) keeps
    8.000000000, and exp10(1) is 10, not 1E+1. When 34 digits can't reach
    the exponent, as for exp10(100), the result raises ROUNDED. An exact
    zero takes the preferred exponent, clamped to the range, which raises
    CLAMPED: sin(0E-5) is 0, pow(0E-3, 0.5) is 0E-2. Inexact results, zeros
    included, keep the exponent rounding gave them. Returns the (value,
    signals) pair, unchanged when no rule applies."""
    ieee_pref = _ieee_quantum_exponent(op)
    if ieee_pref is None or not value.is_finite or value.coefficient is None:
        return value, signals
    if original_signals & Signal.INEXACT:
        return value, signals
    if value.coefficient == 0:
        clamped_exp = max(_ETINY, min(ieee_pref, _ETOP))
        if clamped_exp != ieee_pref:
            signals |= Signal.CLAMPED
        if value.exponent != clamped_exp:
            value = Dec128.finite(value.sign, 0, clamped_exp)
        return value, signals
    c, e = value.coefficient, value.exponent
    while e > ieee_pref and e > _ETINY and len(str(c)) < PRECISION:
        c *= 10
        e -= 1
    while e < ieee_pref and e < _ETOP and c % 10 == 0:
        c //= 10
        e += 1
    if (c, e) != (value.coefficient, value.exponent):
        value = Dec128.finite(value.sign, c, e)
    # When 34 digits can't reach the preferred exponent, zeros of the exact
    # result were dropped, so we raise ROUNDED, as every other operation does.
    if e > ieee_pref:
        signals |= Signal.ROUNDED
    return value, signals


def _zero_sign(op: Operation) -> Optional[int]:
    """The sign of an exact zero result, by IEEE 754-2019 section 6.3.

    A product or quotient takes the exclusive or of the two signs. A sum that
    comes out exactly zero is +0, or -0 when rounding toward negative, but
    two zeros of the same sign keep that sign. A difference is a sum with the
    second sign flipped, and fma sums the product and the third operand.
    Returns None for the other operations."""
    x = op.operands
    if op.kind in (OpKind.MULTIPLY, OpKind.DIVIDE):
        return x[0].sign ^ x[1].sign
    if op.kind == OpKind.ADD:
        a, b = x[0].sign, x[1].sign
    elif op.kind == OpKind.SUBTRACT:
        a, b = x[0].sign, 1 - x[1].sign
    elif op.kind == OpKind.FMA:
        a, b = x[0].sign ^ x[1].sign, x[2].sign
    else:
        return None
    # Two terms of the same sign only sum to zero when both are zero.
    if a == b:
        return a
    return 1 if op.rounding == RoundingMode.TOWARD_NEGATIVE else 0


def _post_process(result: OracleResult, op: Operation,
                  is_subnormal: bool) -> OracleResult:
    """Finish a result from Wolfram: the sign and exponent of an exact zero,
    the preferred exponent of an exact result and the signals that go with
    them, and then underflow and subnormal.

    is_subnormal says whether the value, before rounding, lies below
    1E-6143. Decimal formats detect tininess before rounding (IEEE 754-2019
    section 7.5), so that is the fact to go by.
    """
    if not result.value.is_finite or result.value.coefficient is None:
        return result

    value = result.value
    signals = result.signals
    pref = _preferred_exponent(op)

    # Wolfram doesn't know signed zeros, so an exact zero gets its sign from
    # the rules of section 6.3. An inexact zero already has the sign of the
    # value it came from.
    if value.coefficient == 0 and not (signals & Signal.INEXACT):
        correct_sign = _zero_sign(op)
        if correct_sign is not None and value.sign != correct_sign:
            value = Dec128.finite(correct_sign, 0, value.exponent)

    # An exact zero takes the preferred exponent, clamped to the range. An
    # inexact zero keeps the exponent rounding gave it.
    if value.coefficient == 0 and pref is not None and not (signals & Signal.INEXACT):
        clamped_exp = max(_ETINY, min(pref, _ETOP))
        if pref < _ETINY or pref > _ETOP:
            signals |= Signal.CLAMPED
        if value.exponent != clamped_exp:
            value = Dec128.finite(value.sign, 0, clamped_exp)

    # An exact nonzero result drops trailing zeros until it reaches the
    # preferred exponent. An inexact one keeps the exponent rounding gave it.
    if value.coefficient != 0 and pref is not None:
        if not (result.signals & Signal.INEXACT):
            c, e = value.coefficient, value.exponent
            while e < pref and e < _ETOP and c > 0 and c % 10 == 0:
                c //= 10
                e += 1
            if c != value.coefficient:
                value = Dec128.finite(value.sign, c, e)

    # The operations of section 9.2 that have no rule above get theirs here.
    if pref is None:
        value, signals = _apply_ieee_quantum(value, signals, result.signals, op)

    # ROUNDED when the exponent had to stay above the preferred one, so that
    # digits were dropped.
    if value.coefficient != 0 and pref is not None and value.exponent > pref:
        signals |= Signal.ROUNDED

    if is_subnormal:
        signals |= Signal.SUBNORMAL
        if signals & Signal.INEXACT:
            signals |= Signal.UNDERFLOW
            if value.coefficient == 0:
                signals |= Signal.CLAMPED

    if signals == result.signals and value is result.value:
        return result
    return OracleResult(value=value, signals=signals, raw=result.raw)


class WolframOracle:
    """Single oracle combining IEEE 754 dispatch, Wolfram computation, and rounding."""

    def __init__(self, backend: Optional[WolframBackend] = None):
        self._engine = IEEE754Engine()
        self._backend = backend or WolframBackend()
        self._rounder = DecimalRounder()
        self._errors = 0

    def evaluate(self, op: Operation) -> Optional[tuple[OracleResult, dict[str, str]]]:
        """Compute the result of an operation.

        Returns (OracleResult, annotations) on success, or None if the
        operation cannot be evaluated.
        """
        # The engine goes first, for what the standard fixes outright.
        dispatch_result = self._engine.dispatch(op)
        if dispatch_result is not None:
            # The engine's special cases skip _post_process, so they get the
            # section 9.2.2 quantum here: exp10(1) is exact and prefers 10.
            result, annotations = dispatch_result
            value, signals = _apply_ieee_quantum(result.value, result.signals, result.signals, op)
            if value is not result.value or signals != result.signals:
                result = OracleResult(value=value, signals=signals, raw=result.raw)
            return result, annotations

        try:
            br = self._backend.evaluate(op)
        except (ValueError, WolframError) as e:
            print(f"  [wolfram] evaluation failed: {e}", file=sys.stderr)
            self._errors += 1
            return None

        value_str = br.value_str

        is_exact = br.is_exact
        exact_sign = 1 if value_str.startswith('-') else 0

        adj_exp = _value_str_adjusted_exp(value_str)
        if adj_exp > EMAX:
            value = _overflow_value(exact_sign, op.rounding)
            signals = Signal.OVERFLOW | Signal.INEXACT | Signal.ROUNDED
            result = OracleResult(value=value, signals=signals, raw=f"wolfram:{value_str[:50]}")
            result = _post_process(result, op, br.is_subnormal)
            return result, {"oracle": "wolfram", "exact": "false",
                            "margin": f"{_select_margin(br, op.rounding):.6e}"}

        if br.overflows:
            is_exact = False

        # The digits are cut off, so rounding them toward zero and away from
        # zero gives the two decimal128 numbers around the value. The facts
        # from Wolfram then pick one of the two.
        lo, lo_clamped = self._rounder.round(value_str, RoundingMode.TOWARD_ZERO)
        hi, hi_clamped = self._rounder.round(value_str, RoundingMode.AWAY_FROM_ZERO)

        if not is_exact and lo == hi:
            hi = _next_magnitude(lo)

        midpoint_sign = br.midpoint_sign

        _TIES_MODES = (RoundingMode.TIES_TO_EVEN, RoundingMode.TIES_TO_AWAY,
                       RoundingMode.TIES_TO_ZERO)

        clamped = False
        if is_exact:
            value = lo
            clamped = lo_clamped
        elif midpoint_sign == 0:
            value, clamped = self._rounder.round(value_str, op.rounding)
        elif op.rounding in _TIES_MODES:
            value = hi if midpoint_sign > 0 else lo
            clamped = hi_clamped if midpoint_sign > 0 else lo_clamped
        elif op.rounding == RoundingMode.TOWARD_ZERO:
            value = lo; clamped = lo_clamped
        elif op.rounding == RoundingMode.AWAY_FROM_ZERO:
            value = hi; clamped = hi_clamped
        elif op.rounding == RoundingMode.TOWARD_POSITIVE:
            value = hi if exact_sign == 0 else lo
            clamped = hi_clamped if exact_sign == 0 else lo_clamped
        elif op.rounding == RoundingMode.TOWARD_NEGATIVE:
            value = lo if exact_sign == 0 else hi
            clamped = lo_clamped if exact_sign == 0 else hi_clamped
        else:
            value = lo; clamped = lo_clamped

        signals = Signal(0)
        if not value.is_finite:
            signals |= Signal.OVERFLOW | Signal.INEXACT | Signal.ROUNDED
        elif not is_exact:
            signals |= Signal.INEXACT | Signal.ROUNDED
        if clamped and not (signals & Signal.OVERFLOW):
            signals |= Signal.CLAMPED
        # Python's decimal fills all 34 digits, so it never has to clamp an
        # exact result. But the result goes to its preferred exponent, and when
        # both that exponent and the result's shortest form lie above the top,
        # it has to be padded back down to fit, which is clamping: 1/1E-6143
        # is 1E+6143.
        pref = _preferred_exponent(op)
        if pref is None:
            pref = _ieee_quantum_exponent(op)
        if is_exact and value.is_finite and value.coefficient:
            c, e = value.coefficient, value.exponent
            while c % 10 == 0:
                c //= 10
                e += 1
            if min(e, pref if pref is not None else e) > _ETOP:
                signals |= Signal.CLAMPED

        result = OracleResult(value=value, signals=signals, raw=f"wolfram:{value_str[:50]}")
        result = _post_process(result, op, br.is_subnormal)

        annotations: dict[str, str] = {"oracle": "wolfram"}
        if is_exact:
            annotations["exact"] = "true"
        else:
            annotations["exact"] = "false"
            if midpoint_sign == 0:
                annotations["tie"] = "true"
            else:
                annotations["margin"] = f"{_select_margin(br, op.rounding):.6e}"

        return result, annotations

    def close(self):
        """Shut down the backend."""
        self._backend.close()

    @property
    def stats(self) -> dict:
        return {
            **self._backend.stats,
            "errors": self._errors,
        }
