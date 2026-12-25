"""
The cases that need no Wolfram.

The standard fixes many results outright: a NaN goes through, an infinity
or a zero gives a set answer, a domain error is invalid, a pole is an
infinity with divisionByZero, and some values are exact, such as exp(0)
or sqrt(4). An operand far out of range gives a result that is sure to
overflow or underflow. Each operation has a handler that answers these
cases, and a few operations, such as quantize and the min and max family,
it answers in full. For the rest a handler returns None, and the case goes
to Wolfram.
"""

from __future__ import annotations

import math
from decimal import Decimal as _Decimal, Context as _Context, localcontext
from decimal import InvalidOperation, Inexact, Overflow, Rounded, ROUND_CEILING, ROUND_FLOOR
from fractions import Fraction
from typing import Optional

from .model import (
    PRECISION, EMAX, EMIN, ETINY,
    Signal, SpecialValue, Dec128, OpKind, Operation, OracleResult, RoundingMode,
)
from .rounding import decimal_to_dec128

def _overflow_value(sign: int, rounding: RoundingMode) -> Dec128:
    """The result of an overflow in each rounding mode (IEEE 754-2019 section 7.4)."""
    if rounding in (RoundingMode.TIES_TO_EVEN, RoundingMode.TIES_TO_AWAY,
                    RoundingMode.TIES_TO_ZERO, RoundingMode.AWAY_FROM_ZERO):
        return Dec128.inf(sign)
    if rounding == RoundingMode.TOWARD_ZERO:
        return Dec128.max_finite(sign)
    if rounding == RoundingMode.TOWARD_POSITIVE:
        return Dec128.inf(0) if sign == 0 else Dec128.max_finite(1)
    if rounding == RoundingMode.TOWARD_NEGATIVE:
        return Dec128.max_finite(0) if sign == 0 else Dec128.inf(1)
    return Dec128.inf(sign)


def _underflow_value(sign: int, rounding: RoundingMode) -> Dec128:
    """The result of an underflow far below the smallest subnormal, in each
    rounding mode (IEEE 754-2019 section 7.5)."""
    if rounding in (RoundingMode.TIES_TO_EVEN, RoundingMode.TIES_TO_AWAY,
                    RoundingMode.TIES_TO_ZERO, RoundingMode.TOWARD_ZERO):
        return Dec128.zero(sign, ETINY)
    if rounding == RoundingMode.AWAY_FROM_ZERO:
        return Dec128.min_subnormal(sign)
    if rounding == RoundingMode.TOWARD_POSITIVE:
        return Dec128.min_subnormal(0) if sign == 0 else Dec128.zero(1, ETINY)
    if rounding == RoundingMode.TOWARD_NEGATIVE:
        return Dec128.zero(0, ETINY) if sign == 0 else Dec128.min_subnormal(1)
    return Dec128.zero(sign, ETINY)


_PI_HP        = _Decimal('3.14159265358979323846264338327950288419716939937510582097494459')
_HALFPI_HP    = _Decimal('1.57079632679489661923132169163975144209858469968755291048747230')
_QUARTERPI_HP = _Decimal('0.78539816339744830961566084581987572104929234984377645524373615')
_3QUARTERPI_HP= _Decimal('2.35619449019234492884698253745962716314787704953132936573120844')

_CONSTANT_MARGINS: dict[int, tuple[float, float, float]] = {
    # How far each constant lies from its lower neighbour, its upper neighbour
    # and the tie between them, in units of the last place.
    # π
    id(_PI_HP):         (0.15926535897932384626, 0.84073464102067615374, 0.34073464102067615374),
    # π/2
    id(_HALFPI_HP):     (0.44209858469968755291, 0.55790141530031244709, 0.05790141530031244709),
    # π/4
    id(_QUARTERPI_HP):  (0.72104929234984377646, 0.27895070765015622354, 0.22104929234984377646),
    # 3π/4
    id(_3QUARTERPI_HP): (0.16314787704953132937, 0.83685212295046867063, 0.33685212295046867063),
}


def _pick_margin(margins: tuple[float, float, float], rounding: RoundingMode) -> float:
    """How close the constant lies to where its rounded result would change.
    In a ties mode that is the tie. In a directed mode it is either neighbour."""
    lo, hi, tie = margins
    if rounding in (RoundingMode.TIES_TO_EVEN, RoundingMode.TIES_TO_AWAY):
        return tie
    return min(lo, hi)


def _round_constant(value: _Decimal, sign: int, rounding: RoundingMode) -> Dec128:
    """Round a high-precision positive constant to Dec128 with correct rounding."""
    py_rounding = rounding.to_mpdecimal()
    if sign:
        # Flip directed rounding for negative values
        if py_rounding == ROUND_CEILING:
            py_rounding = ROUND_FLOOR
        elif py_rounding == ROUND_FLOOR:
            py_rounding = ROUND_CEILING
    ctx = _Context(prec=PRECISION, rounding=py_rounding)
    rounded = ctx.add(value, _Decimal(0))
    _, digits, exp = rounded.as_tuple()
    coeff = int(''.join(str(d) for d in digits))
    return Dec128.finite(sign, coeff, exp)


class IEEE754Engine:
    """Pure-Python IEEE 754-2019 special-case dispatch."""

    def __init__(self):
        self._dispatch = {
            # Arithmetic
            OpKind.ADD:      self._handle_add,
            OpKind.SUBTRACT: self._handle_subtract,
            OpKind.MULTIPLY: self._handle_multiply,
            OpKind.DIVIDE:   self._handle_divide,
            OpKind.FMA:      self._handle_fma,
            OpKind.ABS:      self._handle_abs,
            OpKind.NEGATE:   self._handle_negate,
            # The min and max family of section 9.6. The ones with Number in
            # their name drop a quiet NaN, and the others pass it on.
            OpKind.MIN:      self._handle_min,
            OpKind.MAX:      self._handle_max,
            OpKind.MINIMUM:  self._handle_minimum,
            OpKind.MAXIMUM:  self._handle_maximum,
            OpKind.MIN_MAG:      self._handle_min_mag,
            OpKind.MAX_MAG:      self._handle_max_mag,
            OpKind.MINIMUM_MAG:  self._handle_minimum_mag,
            OpKind.MAXIMUM_MAG:  self._handle_maximum_mag,
            # Quantum and rounding
            OpKind.QUANTIZE:   self._handle_quantize,
            OpKind.TRIM:       self._handle_trim,
            OpKind.ROUND_TO_INTEGRAL: self._handle_round_to_integral,
            # Exponential / logarithmic
            OpKind.EXP:      self._handle_exp,
            OpKind.EXPM1:    self._handle_expm1,
            OpKind.EXP2M1:   self._handle_exp_base_m1,
            OpKind.EXP10M1:  self._handle_exp_base_m1,
            OpKind.EXP2:     self._handle_exp2,
            OpKind.EXP10:    self._handle_exp10,
            OpKind.LN:       self._handle_ln,
            OpKind.LOGP1:    self._handle_logp1,
            OpKind.LOG2P1:   self._handle_log2p1,
            OpKind.LOG10P1:  self._handle_log10p1,
            OpKind.LOG10:    self._handle_log10,
            OpKind.LOG2:     self._handle_log2,
            # Trigonometric
            OpKind.SIN:      self._handle_sin,
            OpKind.COS:      self._handle_cos,
            OpKind.TAN:      self._handle_tan,
            OpKind.ASIN:     self._handle_asin,
            OpKind.ACOS:     self._handle_acos,
            OpKind.ATAN:     self._handle_atan,
            # Hyperbolic
            OpKind.SINH:     self._handle_sinh,
            OpKind.COSH:     self._handle_cosh,
            OpKind.TANH:     self._handle_tanh,
            OpKind.ASINH:    self._handle_asinh,
            OpKind.ACOSH:    self._handle_acosh,
            OpKind.ATANH:    self._handle_atanh,
            # Pi-scaled
            OpKind.SINPI:    self._handle_sinpi,
            OpKind.COSPI:    self._handle_cospi,
            OpKind.TANPI:    self._handle_tanpi,
            OpKind.ASINPI:   self._handle_asinpi,
            OpKind.ACOSPI:   self._handle_acospi,
            OpKind.ATANPI:   self._handle_atanpi,
            # Binary transcendental
            OpKind.ATAN2:    self._handle_atan2,
            OpKind.ATAN2PI:  self._handle_atan2pi,
            OpKind.HYPOT:    self._handle_hypot,
            OpKind.POW:      self._handle_pow,
            OpKind.POWR:     self._handle_powr,
            OpKind.POWN:     self._handle_pown,
            OpKind.ROOTN:    self._handle_rootn,
            OpKind.COMPOUND: self._handle_compound,
            OpKind.SQRT:     self._handle_sqrt,
            OpKind.RSQRT:    self._handle_rsqrt,
            OpKind.CBRT:     self._handle_cbrt,
        }

    def dispatch(self, op: Operation) -> Optional[tuple[OracleResult, dict[str, str]]]:
        """Returns (OracleResult, annotations) for special cases, None for general computation."""
        handler = self._dispatch.get(op.kind)
        if handler is None:
            return None
        result = handler(op)
        if result is None:
            return None
        return result, self._make_annotations(result, op)

    @staticmethod
    def _nan_propagation_unary(op: Operation) -> Optional[OracleResult]:
        """A NaN operand: a quiet NaN goes through, and a signaling NaN comes
        out quiet and raises invalid (IEEE 754-2019 section 6.2)."""
        x = op.operands[0]
        if x.special == SpecialValue.SIGNALING_NAN:
            return OracleResult(
                value=Dec128.qnan(x.sign, x.payload),
                signals=Signal.INVALID_OPERATION,
                raw="sNaN propagation",
            )
        if x.special == SpecialValue.QUIET_NAN:
            return OracleResult(
                value=x, signals=Signal(0), raw="qNaN propagation",
            )
        return None

    @staticmethod
    def _nan_propagation_binary(op: Operation) -> Optional[OracleResult]:
        """As for one operand. With two NaNs the first signaling one wins,
        and otherwise the first quiet one."""
        a, b = op.operands[0], op.operands[1]
        # sNaN takes priority
        for v in (a, b):
            if v.special == SpecialValue.SIGNALING_NAN:
                return OracleResult(
                    value=Dec128.qnan(v.sign, v.payload),
                    signals=Signal.INVALID_OPERATION,
                    raw="sNaN propagation",
                )
        # Then qNaN
        for v in (a, b):
            if v.special == SpecialValue.QUIET_NAN:
                return OracleResult(
                    value=v, signals=Signal(0), raw="qNaN propagation",
                )
        return None

    @staticmethod
    def _is_zero(v: Dec128) -> bool:
        return v.special is None and v.coefficient == 0

    @staticmethod
    def _is_finite_nonzero(v: Dec128) -> bool:
        return v.special is None and v.coefficient is not None and v.coefficient > 0

    @staticmethod
    def _is_positive_inf(v: Dec128) -> bool:
        return v.special == SpecialValue.POSITIVE_INFINITY

    @staticmethod
    def _is_negative_inf(v: Dec128) -> bool:
        return v.special == SpecialValue.NEGATIVE_INFINITY

    @staticmethod
    def _is_inf(v: Dec128) -> bool:
        return v.special in (SpecialValue.POSITIVE_INFINITY, SpecialValue.NEGATIVE_INFINITY)

    @staticmethod
    def _invalid() -> OracleResult:
        return OracleResult(value=Dec128.qnan(), signals=Signal.INVALID_OPERATION,
                            raw="domain error")

    @staticmethod
    def _exact(value: Dec128) -> OracleResult:
        return OracleResult(value=value, signals=Signal(0), raw="exact")

    @staticmethod
    def _exact_with_subnormal(value: Dec128) -> OracleResult:
        signals = Signal.SUBNORMAL if value.is_subnormal else Signal(0)
        return OracleResult(value=value, signals=signals, raw="exact")

    @staticmethod
    def _pole(sign: int = 0) -> OracleResult:
        return OracleResult(value=Dec128.inf(sign), signals=Signal.DIVISION_BY_ZERO,
                            raw="pole")

    @staticmethod
    def _inexact_constant(value: _Decimal, sign: int, op: Operation) -> OracleResult:
        """Round a known irrational constant (like π, π/2) to Dec128."""
        rounded = _round_constant(value, sign, op.rounding)
        return OracleResult(value=rounded, signals=Signal.INEXACT | Signal.ROUNDED,
                            raw=f"ieee754:constant:{id(value)}")

    def _make_annotations(self, result: OracleResult, op: Operation) -> dict[str, str]:
        """Build annotations dict from an IEEE754Engine result."""
        ann: dict[str, str] = {"oracle": "ieee754"}
        if not (result.signals & Signal.INEXACT):
            ann["exact"] = "true"
            return ann
        ann["exact"] = "false"
        if result.raw and result.raw.startswith("ieee754:constant:"):
            const_id = int(result.raw.split(":")[2])
            margins = _CONSTANT_MARGINS.get(const_id)
            if margins:
                ann["margin"] = f"{_pick_margin(margins, op.rounding):.6e}"
                return ann
        # The engine works out no margin for its other rounded results, such as
        # an overflow or a rounded quantize, so they get the smallest one, as if
        # they were as hard as can be.
        ann["margin"] = "1.000000e-36"
        return ann

    @staticmethod
    def _overflow(sign: int, rounding: RoundingMode) -> OracleResult:
        """The overflow result in this rounding mode, with its signals."""
        value = _overflow_value(sign, rounding)
        return OracleResult(value=value,
                            signals=Signal.OVERFLOW | Signal.INEXACT | Signal.ROUNDED,
                            raw="overflow (extreme operand)")

    @staticmethod
    def _underflow(sign: int, rounding: RoundingMode) -> OracleResult:
        """The underflow result in this rounding mode, with its signals."""
        value = _underflow_value(sign, rounding)
        signals = Signal.UNDERFLOW | Signal.INEXACT | Signal.ROUNDED | Signal.SUBNORMAL
        if value.is_zero:
            signals |= Signal.CLAMPED
        return OracleResult(value=value, signals=signals,
                            raw="underflow (extreme operand)")

    @staticmethod
    def _is_one(x: Dec128) -> bool:
        """True for a magnitude of exactly 1 in any cohort: 1, 1.0 and
        1.000...0 all count."""
        return (x.special is None and x.exponent <= 0
                and x.coefficient == 10 ** (-x.exponent))

    @staticmethod
    def _integer_parity(v: Dec128) -> Optional[str]:
        """Returns 'odd', 'even', or None (not integer)."""
        if v.special is not None or v.coefficient is None:
            return None
        c = v.coefficient
        exp = v.exponent
        if exp >= 1:
            return 'even'  # c * 10^exp is always even for exp >= 1
        if exp == 0:
            return 'odd' if c % 2 != 0 else 'even'
        # exp < 0: check fractional digits
        for _ in range(-exp):
            c, r = divmod(c, 10)
            if r != 0:
                return None
        return 'odd' if c % 2 != 0 else 'even'

    @staticmethod
    def _integer_value(v: Dec128) -> Optional[int]:
        """If v is an integer, return its value. Otherwise None."""
        if v.special is not None or v.coefficient is None:
            return None
        c = v.coefficient
        exp = v.exponent
        if exp >= 0:
            result = c * (10 ** exp)
        else:
            for _ in range(-exp):
                c, r = divmod(c, 10)
                if r != 0:
                    return None
            result = c
        return -result if v.sign else result

    @staticmethod
    def _exact_log10(v: Dec128) -> Optional[int]:
        """If v is an exact power of 10, return the exponent. Otherwise None."""
        if v.special is not None or v.coefficient is None or v.sign:
            return None
        c = v.coefficient
        if c == 1:
            return v.exponent
        # coefficient might be 10, 100, etc.
        n = v.exponent
        while c > 1:
            c, r = divmod(c, 10)
            if r != 0:
                return None
            n += 1
        return n if c == 1 else None

    @staticmethod
    def _exact_log2(v: Dec128) -> Optional[int]:
        """If v is an exact power of 2, return the exponent. Otherwise None.

        v = coefficient * 10^exponent = coefficient * 2^exponent * 5^exponent.
        For this to equal 2^n, all factors of 5 must cancel. We multiply or
        divide by 5s to reduce the problem to a pure power-of-2 check."""
        if v.special is not None or v.coefficient is None or v.sign:
            return None
        c = v.coefficient
        exp = v.exponent
        # Remove factors of 5 from the exponent by absorbing them into c.
        # Positive exponent: c * 10^exp = c * 2^exp * 5^exp. Multiply c by 5^exp.
        # Negative exponent: c * 10^exp = c / (2^(-exp) * 5^(-exp)). Divide c by 5^(-exp).
        if exp > 0:
            c *= 5 ** exp
        elif exp < 0:
            d = 5 ** (-exp)
            c, r = divmod(c, d)
            if r != 0:
                return None
        # Now c * 2^exp should equal 2^n, so c must be a power of 2.
        if c <= 0 or (c & (c - 1)) != 0:
            return None
        return (c.bit_length() - 1) + exp

    @staticmethod
    def _fractional_part(v: Dec128) -> Optional[_Decimal]:
        """Returns the absolute fractional part, or None if not finite."""
        if v.special is not None or v.coefficient is None:
            return None
        if v.exponent >= 0:
            return _Decimal(0)  # integer, no fractional part
        c = v.coefficient
        exp = v.exponent  # negative
        # The value is c * 10^exp. The fractional part is (c % 10^(-exp)) * 10^exp.
        scale = 10 ** (-exp)
        frac_digits = c % scale
        ctx = _Context(prec=50)
        return ctx.multiply(_Decimal(frac_digits), _Decimal(10) ** exp)

    @staticmethod
    def _adjusted_exp(v: Dec128) -> int:
        """Adjusted exponent for a finite nonzero Dec128."""
        digits = len(str(v.coefficient))
        return v.exponent + digits - 1

    @staticmethod
    def _magnitude(v: Dec128) -> _Decimal:
        """|v| of a finite v, as an exact Decimal."""
        return _Decimal(f"{v.coefficient}E{v.exponent}")

    @staticmethod
    def _near_one_result(op: Operation, deviation_positive: bool, sign: int = 0) -> OracleResult:
        """The result when the value is 1 or -1 plus or minus an ε too small
        to show in 34 digits. sign picks 1 or -1, and deviation_positive says
        the value lies above it: above 1, or between -1 and 0."""
        _COEFF_ONE = 10**33        # 1.000000000000000000000000000000000
        _COEFF_ONE_UP = 10**33 + 1 # 1.000000000000000000000000000000001
        _COEFF_ONE_DN = 10**34 - 1 # 0.9999999999999999999999999999999999

        if sign == 0:
            # Near +1
            if deviation_positive:
                # 1 + ε: only rounding up gives 1.000...001
                if op.rounding in (RoundingMode.TOWARD_POSITIVE, RoundingMode.AWAY_FROM_ZERO):
                    value = Dec128.finite(0, _COEFF_ONE_UP, -33)
                else:
                    value = Dec128.finite(0, _COEFF_ONE, -33)
            else:
                # 1 - ε: only rounding down gives 0.999...9
                if op.rounding in (RoundingMode.TOWARD_NEGATIVE, RoundingMode.TOWARD_ZERO):
                    value = Dec128.finite(0, _COEFF_ONE_DN, -34)
                else:
                    value = Dec128.finite(0, _COEFF_ONE, -33)
        else:
            # Near -1, where lying above -1 means lying closer to 0.
            if deviation_positive:
                # -1 + ε: only rounding toward zero gives -0.999...9
                if op.rounding in (RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_ZERO):
                    value = Dec128.finite(1, _COEFF_ONE_DN, -34)
                else:
                    value = Dec128.finite(1, _COEFF_ONE, -33)
            else:
                # -1 - ε: only rounding away from zero gives -1.000...001
                if op.rounding in (RoundingMode.TOWARD_NEGATIVE, RoundingMode.AWAY_FROM_ZERO):
                    value = Dec128.finite(1, _COEFF_ONE_UP, -33)
                else:
                    value = Dec128.finite(1, _COEFF_ONE, -33)

        return OracleResult(
            value=value,
            signals=Signal.INEXACT | Signal.ROUNDED,
            raw="near-1 (deviation below precision)",
        )

    @staticmethod
    def _nan_propagation_ternary(op: Operation) -> Optional[OracleResult]:
        """As for two operands, over all three."""
        a, b, c = op.operands[0], op.operands[1], op.operands[2]
        for v in (a, b, c):
            if v.special == SpecialValue.SIGNALING_NAN:
                return OracleResult(
                    value=Dec128.qnan(v.sign, v.payload),
                    signals=Signal.INVALID_OPERATION,
                    raw="sNaN propagation",
                )
        for v in (a, b, c):
            if v.special == SpecialValue.QUIET_NAN:
                return OracleResult(
                    value=v, signals=Signal(0), raw="qNaN propagation",
                )
        return None

    def _handle_add(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 5.4.1: addition."""
        nan = self._nan_propagation_binary(op)
        if nan:
            return nan
        a, b = op.operands
        # Infinities of opposite signs cancel, which is invalid.
        if self._is_inf(a) and self._is_inf(b):
            if a.sign != b.sign:
                return self._invalid()
            return self._exact(a)
        if self._is_inf(a):
            return self._exact(a)
        if self._is_inf(b):
            return self._exact(b)
        return None  # finite: defer to Wolfram

    def _handle_subtract(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 5.4.1: subtraction."""
        nan = self._nan_propagation_binary(op)
        if nan:
            return nan
        a, b = op.operands
        # Subtracting an infinity from one of the same sign is invalid.
        if self._is_inf(a) and self._is_inf(b):
            if a.sign == b.sign:
                return self._invalid()
            return self._exact(a)
        if self._is_inf(a):
            return self._exact(a)
        if self._is_inf(b):
            return self._exact(Dec128.inf(1 - b.sign))
        return None  # finite: defer to Wolfram

    def _handle_multiply(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 5.4.1: multiplication."""
        nan = self._nan_propagation_binary(op)
        if nan:
            return nan
        a, b = op.operands
        result_sign = a.sign ^ b.sign
        # Infinity times zero is invalid.
        if self._is_inf(a) and self._is_zero(b):
            return self._invalid()
        if self._is_zero(a) and self._is_inf(b):
            return self._invalid()
        if self._is_inf(a) or self._is_inf(b):
            return self._exact(Dec128.inf(result_sign))
        return None  # finite: defer to Wolfram

    def _handle_divide(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 5.4.1: division."""
        nan = self._nan_propagation_binary(op)
        if nan:
            return nan
        a, b = op.operands
        result_sign = a.sign ^ b.sign
        # Infinity over infinity is invalid.
        if self._is_inf(a) and self._is_inf(b):
            return self._invalid()
        # Zero over zero is invalid, and GDA's divisionUndefined says why.
        if self._is_zero(a) and self._is_zero(b):
            return OracleResult(
                value=Dec128.qnan(0),
                signals=Signal.INVALID_OPERATION | Signal.DIVISION_UNDEFINED,
                raw="0/0",
            )
        # Infinity over a finite number is infinity, without a signal, even
        # over zero.
        if self._is_inf(a):
            return self._exact(Dec128.inf(result_sign))
        # A finite nonzero number over zero is a pole (section 7.3).
        if self._is_zero(b):
            return OracleResult(
                value=Dec128.inf(result_sign),
                signals=Signal.DIVISION_BY_ZERO,
                raw="finite/zero",
            )
        # A finite number over infinity is zero. Its preferred exponent counts
        # as minus infinity, so it is clamped to the bottom.
        if self._is_inf(b):
            return OracleResult(
                value=Dec128.zero(result_sign, ETINY),
                signals=Signal.CLAMPED,
                raw="finite/Inf",
            )
        return None  # finite: defer to Wolfram

    def _handle_fma(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 5.4.1: fused multiply-add (x*y + z)."""
        nan = self._nan_propagation_ternary(op)
        if nan:
            return nan
        x, y, z = op.operands
        xy_sign = x.sign ^ y.sign
        # Infinity times zero is invalid, whatever z is. A NaN z was handled
        # above, and for a quiet one the standard lets us choose whether it
        # still raises invalid (section 7.2). We let it go.
        if self._is_inf(x) and self._is_zero(y):
            return self._invalid()
        if self._is_zero(x) and self._is_inf(y):
            return self._invalid()
        # x*y produces Inf
        if self._is_inf(x) or self._is_inf(y):
            # Infinities of opposite signs cancel, which is invalid.
            if self._is_inf(z) and z.sign != xy_sign:
                return self._invalid()
            if self._is_inf(z):
                return self._exact(z)
            return self._exact(Dec128.inf(xy_sign))
        # x*y is finite, z is Inf
        if self._is_inf(z):
            return self._exact(z)
        return None  # all finite: defer to Wolfram

    def _handle_abs(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 5.5.1: abs is a non-computational operation (no signals)."""
        x = op.operands[0]
        if x.special == SpecialValue.SIGNALING_NAN:
            return self._exact(Dec128.snan(0, x.payload))
        if x.special == SpecialValue.QUIET_NAN:
            return self._exact(Dec128.qnan(0, x.payload))
        if self._is_inf(x):
            return self._exact(Dec128.inf(0))
        # Finite: clear sign
        return self._exact(Dec128.finite(0, x.coefficient, x.exponent))

    def _handle_negate(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 5.5.1: negate is a non-computational operation (no signals)."""
        x = op.operands[0]
        flipped = 1 - x.sign
        if x.special == SpecialValue.SIGNALING_NAN:
            return self._exact(Dec128.snan(flipped, x.payload))
        if x.special == SpecialValue.QUIET_NAN:
            return self._exact(Dec128.qnan(flipped, x.payload))
        if self._is_inf(x):
            return self._exact(Dec128.inf(flipped))
        return self._exact(Dec128.finite(flipped, x.coefficient, x.exponent))

    def _handle_exp(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: exp(x) = e^x."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.inf(0))
        if self._is_negative_inf(x): return self._exact(Dec128.zero(0))
        if self._is_zero(x): return self._exact(Dec128.finite(0, 1, 0))
        if self._is_finite_nonzero(x) and self._adjusted_exp(x) > 4:
            if not x.sign:
                return self._overflow(0, op.rounding)
            return self._underflow(0, op.rounding)
        return None

    def _handle_expm1(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: expm1(x) = e^x - 1."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.inf(0))
        if self._is_negative_inf(x): return self._exact(Dec128.finite(1, 1, 0))  # -1
        if self._is_zero(x): return self._exact(x)  # ±0
        if self._is_finite_nonzero(x) and self._adjusted_exp(x) > 4:
            if not x.sign:
                return self._overflow(0, op.rounding)
            # exp(x) ~= 0 for large negative x, so expm1 ~= -1
            return self._near_one_result(op, deviation_positive=True, sign=1)
        return None

    def _handle_exp_base_m1(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: exp2m1(x) = 2^x - 1 and exp10m1(x) = 10^x - 1.
        Same special values as expm1.

        At a whole number the value is rational, so it is worked out exactly
        here and rounded once. That covers the exact results, and 10^n - 1,
        which sits one unit under a round number at any size."""
        special = self._handle_expm1(op)
        if special: return special
        x = op.operands[0]
        n = self._integer_value(x) if self._is_finite_nonzero(x) else None
        if n is None or abs(n) > 7000:
            return None
        base = 2 if op.kind == OpKind.EXP2M1 else 10
        exact = Fraction(base) ** n - 1
        ctx = _Context(prec=PRECISION, Emax=EMAX, Emin=EMIN, clamp=1, traps=[],
                       rounding=op.rounding.to_mpdecimal())
        rounded = ctx.divide(_Decimal(exact.numerator), _Decimal(exact.denominator))
        signals = Signal(0)
        if ctx.flags[Inexact]: signals |= Signal.INEXACT
        if ctx.flags[Rounded]: signals |= Signal.ROUNDED
        if ctx.flags[Overflow]: signals |= Signal.OVERFLOW
        return OracleResult(value=decimal_to_dec128(rounded), signals=signals,
                            raw="exact rational, rounded once")

    def _handle_exp2(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: exp2(x) = 2^x.
        exp2(n) = 2^n exactly when 2^n is representable."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.inf(0))
        if self._is_negative_inf(x): return self._exact(Dec128.zero(0))
        if self._is_zero(x): return self._exact(Dec128.finite(0, 1, 0))
        if self._is_finite_nonzero(x) and self._adjusted_exp(x) > 4:
            if not x.sign:
                return self._overflow(0, op.rounding)
            return self._underflow(0, op.rounding)
        n = self._integer_value(x)
        if n is not None:
            # 2^n is exact when its digits fit. For a negative n = -m that is
            # 5^m * 10^-m, so the digits are those of 5^m.
            coefficient, exponent = (2 ** n, 0) if n >= 0 else (5 ** -n, n)
            if coefficient < 10 ** PRECISION:
                return self._exact(Dec128.finite(0, coefficient, exponent))
        return None

    def _handle_exp10(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: exp10(x) = 10^x.
        exp10(n) = 10^n exactly when n is a small integer."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.inf(0))
        if self._is_negative_inf(x): return self._exact(Dec128.zero(0))
        if self._is_zero(x): return self._exact(Dec128.finite(0, 1, 0))
        if self._is_finite_nonzero(x) and self._adjusted_exp(x) > 3:
            if not x.sign:
                return self._overflow(0, op.rounding)
            return self._underflow(0, op.rounding)
        n = self._integer_value(x)
        if n is not None and -EMAX <= n <= EMAX:
            return self._exact_with_subnormal(Dec128.finite(0, 1, n))
        return None

    def _handle_ln(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: log(x), the natural logarithm."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.inf(0))
        if self._is_negative_inf(x): return self._invalid()
        if self._is_zero(x): return self._pole(1)  # -Inf
        if self._is_finite_nonzero(x) and x.sign:
            return self._invalid()
        if self._is_one(x):
            return self._exact(Dec128.zero(0))
        return None

    def _handle_logp1(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: logp1(x) = log(1+x)."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.inf(0))
        if self._is_negative_inf(x): return self._invalid()
        if self._is_zero(x): return self._exact(x)  # ±0
        if self._is_finite_nonzero(x) and x.sign:
            # At -1 there is a pole, and below -1 the log is undefined.
            if self._is_one(x):
                return self._pole(1)
            if self._adjusted_exp(x) >= 0:
                return self._invalid()
        return None

    @staticmethod
    def _exact_log_of_one_plus(x: Dec128, base: int) -> Optional[int]:
        """n when 1 + x is exactly base^n, otherwise None."""
        value = 1 + Fraction(-x.coefficient if x.sign else x.coefficient) * Fraction(10) ** x.exponent
        if value <= 0:
            return None
        whole, sign = (value, 1) if value >= 1 else (1 / value, -1)
        if whole.denominator != 1:
            return None
        n, power = 0, 1
        while power < whole.numerator:
            power *= base
            n += 1
        return sign * n if power == whole.numerator else None

    def _handle_log2p1(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: log2p1(x) = log2(1+x). Same domain as logp1.
        Exact when 1 + x is a power of two."""
        special = self._handle_logp1(op)
        if special: return special
        x = op.operands[0]
        if self._is_finite_nonzero(x) and abs(self._adjusted_exp(x)) < 2 * PRECISION:
            n = self._exact_log_of_one_plus(x, 2)
            if n is not None:
                return self._exact(Dec128.finite(1 if n < 0 else 0, abs(n), 0))
        return None

    def _handle_log10p1(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: log10p1(x) = log10(1+x). Same domain as logp1.
        Exact when 1 + x is a power of ten.

        For x = 10^n with n above the precision, the true value is
        n + 10^-n / ln(10) - ..., a hair above n that no evaluation at a fixed
        number of digits can see. So the result is n, but inexact: one unit
        in the last place up when rounding toward positive, and n itself
        otherwise."""
        special = self._handle_logp1(op)
        if special: return special
        x = op.operands[0]
        if self._is_finite_nonzero(x) and abs(self._adjusted_exp(x)) < 2 * PRECISION:
            n = self._exact_log_of_one_plus(x, 10)
            if n is not None:
                return self._exact(Dec128.finite(1 if n < 0 else 0, abs(n), 0))
        if self._is_finite_nonzero(x) and not x.sign and self._adjusted_exp(x) > PRECISION:
            if x.coefficient == 10 ** (len(str(x.coefficient)) - 1):
                n = self._adjusted_exp(x)
                digits = len(str(n))
                coefficient = n * 10 ** (PRECISION - digits)
                if op.rounding in (RoundingMode.TOWARD_POSITIVE, RoundingMode.AWAY_FROM_ZERO):
                    coefficient += 1
                return OracleResult(
                    value=Dec128.finite(0, coefficient, digits - PRECISION),
                    signals=Signal.INEXACT | Signal.ROUNDED,
                    raw="n and a hair (log10p1 of a large power of ten)",
                )
        return None

    def _handle_log10(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: log10(x). Same domain as ln.
        log10(10^n) = n exactly for integer n."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.inf(0))
        if self._is_negative_inf(x): return self._invalid()
        if self._is_zero(x): return self._pole(1)
        if self._is_finite_nonzero(x) and x.sign: return self._invalid()
        if self._is_finite_nonzero(x):
            n = self._exact_log10(x)
            if n is not None:
                sign = 1 if n < 0 else 0
                return self._exact(Dec128.finite(sign, abs(n), 0))
        return None

    def _handle_log2(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: log2(x). Same domain as ln.
        log2(2^n) = n exactly for integer n."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.inf(0))
        if self._is_negative_inf(x): return self._invalid()
        if self._is_zero(x): return self._pole(1)
        if self._is_finite_nonzero(x) and x.sign: return self._invalid()
        if self._is_finite_nonzero(x):
            n = self._exact_log2(x)
            if n is not None:
                sign = 1 if n < 0 else 0
                return self._exact(Dec128.finite(sign, abs(n), 0))
        return None

    def _handle_sin(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: sin(x)."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_inf(x): return self._invalid()
        if self._is_zero(x): return self._exact(x)  # preserves sign
        return None

    def _handle_cos(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: cos(x)."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_inf(x): return self._invalid()
        if self._is_zero(x): return self._exact(Dec128.finite(0, 1, 0))
        return None

    def _handle_tan(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: tan(x)."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_inf(x): return self._invalid()
        if self._is_zero(x): return self._exact(x)
        return None

    def _handle_asin(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: asin(x). Domain: [-1, 1]. asin(±0)=±0."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_inf(x): return self._invalid()
        if self._is_zero(x): return self._exact(x)
        if self._magnitude(x) > 1: return self._invalid()
        return None

    def _handle_acos(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: acos(x). Domain: [-1, 1]."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_inf(x): return self._invalid()
        if self._magnitude(x) > 1: return self._invalid()
        if self._is_one(x) and not x.sign:
            return self._exact(Dec128.zero(0))
        return None

    def _handle_atan(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: atan(x)."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_zero(x): return self._exact(x)
        if self._is_inf(x):
            return self._inexact_constant(_HALFPI_HP, x.sign, op)
        # For a huge x, atan(x) = ±(π/2 - 1/x + ...), and from 1E+40 on 1/x is
        # far too small to change how π/2 rounds.
        if self._is_finite_nonzero(x) and self._adjusted_exp(x) > 39:
            return self._inexact_constant(_HALFPI_HP, x.sign, op)
        return None

    def _handle_sinh(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: sinh(x)."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.inf(0))
        if self._is_negative_inf(x): return self._exact(Dec128.inf(1))
        if self._is_zero(x): return self._exact(x)
        if self._is_finite_nonzero(x) and self._adjusted_exp(x) > 4:
            return self._overflow(x.sign, op.rounding)
        return None

    def _handle_cosh(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: cosh(x)."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_inf(x): return self._exact(Dec128.inf(0))
        if self._is_zero(x): return self._exact(Dec128.finite(0, 1, 0))
        if self._is_finite_nonzero(x) and self._adjusted_exp(x) > 4:
            return self._overflow(0, op.rounding)
        return None

    def _handle_tanh(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: tanh(x)."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.finite(0, 1, 0))
        if self._is_negative_inf(x): return self._exact(Dec128.finite(1, 1, 0))
        if self._is_zero(x): return self._exact(x)
        # From |x| = 100 on, tanh(x) is within 1E-86 of ±1, far below the last
        # digit. It is always a hair closer to zero: just below 1 for a positive
        # x, and just above -1 for a negative one.
        if self._is_finite_nonzero(x) and self._adjusted_exp(x) >= 2:
            return self._near_one_result(op, deviation_positive=(x.sign != 0), sign=x.sign)
        return None

    def _handle_asinh(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: asinh(x)."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.inf(0))
        if self._is_negative_inf(x): return self._exact(Dec128.inf(1))
        if self._is_zero(x): return self._exact(x)
        return None

    def _handle_acosh(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: acosh(x)."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.inf(0))
        if self._is_negative_inf(x): return self._invalid()
        if self._is_zero(x): return self._invalid()
        if x.sign or self._magnitude(x) < 1: return self._invalid()
        if self._is_one(x): return self._exact(Dec128.zero(0))
        return None

    def _handle_atanh(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: atanh(x). Domain: (-1, 1).
        |x|=1: pole. |x|>1: invalid."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_inf(x): return self._invalid()
        if self._is_zero(x): return self._exact(x)
        if self._is_one(x): return self._pole(x.sign)
        if self._magnitude(x) > 1: return self._invalid()
        return None

    def _handle_sinpi(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: sinpi(x) = sin(πx)."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_inf(x): return self._invalid()
        if self._is_zero(x): return self._exact(x)
        if self._integer_parity(x) is not None:
            # sinpi(n) is +0 for a positive n and -0 for a negative one.
            return self._exact(Dec128.zero(x.sign))
        # sinpi(k + 0.5) is 1 for an even k and -1 for an odd one, and
        # sinpi(-x) = -sinpi(x), so a negative x flips the sign.
        if self._fractional_part(x) == _Decimal("0.5"):
            whole = x.coefficient // 10 ** (-x.exponent)
            return self._exact(Dec128.finite(x.sign ^ (whole % 2), 1, 0))
        return None

    def _handle_cospi(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: cospi(x) = cos(πx)."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_inf(x): return self._invalid()
        if self._is_zero(x): return self._exact(Dec128.finite(0, 1, 0))
        parity = self._integer_parity(x)
        if parity is not None:
            # cospi(n) is 1 for an even n and -1 for an odd one.
            return self._exact(Dec128.finite(1 if parity == 'odd' else 0, 1, 0))
        # cospi(k + 0.5) is +0 for every k (section 9.2.1).
        if self._fractional_part(x) == _Decimal("0.5"):
            return self._exact(Dec128.zero(0))
        return None

    def _handle_tanpi(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: tanpi(x) = tan(πx)."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_inf(x): return self._invalid()
        if self._is_zero(x): return self._exact(x)
        if self._is_finite_nonzero(x):
            # Section 9.2.1: tanpi of an odd integer is -0 above zero and +0
            # below it, so an odd integer takes the sign opposite to x, and an
            # even one keeps it.
            parity = self._integer_parity(x)
            if parity is not None:
                return self._exact(Dec128.zero(x.sign if parity == 'even' else 1 - x.sign))
            # tanpi(n+0.25) = ±1, tanpi(n+0.75) = -/+1
            frac = self._fractional_part(x)
            if frac is not None:
                if frac == _Decimal("0.25"):
                    return self._exact(Dec128.finite(x.sign, 1, 0))
                if frac == _Decimal("0.75"):
                    return self._exact(Dec128.finite(1 - x.sign, 1, 0))
                # A half-integer is a pole, with divideByZero. Section 9.2.1
                # gives the infinity the sign that sinpi has there: +Inf at 0.5,
                # 2.5 and so on, -Inf at 1.5, 3.5 and so on, and the other way
                # round for a negative x. Wolfram would only say ComplexInfinity,
                # without a sign, so the answer has to come from here.
                if frac == _Decimal("0.5"):
                    whole = x.coefficient // 10 ** (-x.exponent)
                    return self._pole(x.sign if whole % 2 == 0 else 1 - x.sign)
        return None

    def _handle_asinpi(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: asinpi(x) = asin(x)/π. Domain: [-1, 1].
        asinpi(±0)=±0. asinpi(±1)=±0.5."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_inf(x): return self._invalid()
        if self._is_zero(x): return self._exact(x)
        if self._magnitude(x) > 1: return self._invalid()
        if self._is_one(x): return self._exact(Dec128.finite(x.sign, 5, -1))
        return None

    def _handle_acospi(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: acospi(x) = acos(x)/π. Domain: [-1, 1].
        acospi(1)=0. acospi(-1)=1. acospi(0)=0.5."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_inf(x): return self._invalid()
        if self._is_zero(x): return self._exact(Dec128.finite(0, 5, -1))
        if self._magnitude(x) > 1: return self._invalid()
        if self._is_one(x) and not x.sign: return self._exact(Dec128.zero(0))
        if self._is_one(x): return self._exact(Dec128.finite(0, 1, 0))
        return None

    def _handle_atanpi(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: atanpi(x) = atan(x)/π."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.finite(0, 5, -1))
        if self._is_negative_inf(x): return self._exact(Dec128.finite(1, 5, -1))
        if self._is_zero(x): return self._exact(x)
        if self._is_one(x):
            return self._exact(Dec128.finite(x.sign, 25, -2))  # ±0.25
        return None

    def _handle_sqrt(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 5.4.1: squareRoot."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.inf(0))
        if self._is_negative_inf(x): return self._invalid()
        # A zero keeps its sign, and its exponent is halved and rounded down.
        if self._is_zero(x): return self._exact(Dec128.finite(x.sign, 0, x.exponent // 2))
        if self._is_finite_nonzero(x) and x.sign: return self._invalid()
        return None

    def _handle_rsqrt(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: rSqrt(x) = 1/sqrt(x)."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_positive_inf(x): return self._exact(Dec128.zero(0))
        if self._is_negative_inf(x): return self._invalid()
        if self._is_zero(x): return self._pole(x.sign)
        if self._is_finite_nonzero(x) and x.sign: return self._invalid()
        return None

    def _handle_cbrt(self, op: Operation) -> Optional[OracleResult]:
        """cbrt is not in the standard, so these rules are our own. They follow
        from cbrt(-x) = -cbrt(x): a zero or an infinity keeps its sign, and a
        negative x is fine, unlike in sqrt."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan: return nan
        if self._is_inf(x): return self._exact(Dec128.inf(x.sign))
        if self._is_zero(x): return self._exact(x)
        return None

    def _handle_atan2(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: atan2(y, x)."""
        return self._atan2_common(op, pi_scaled=False)

    def _handle_atan2pi(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: atan2pi(y, x) = atan2(y,x)/π."""
        return self._atan2_common(op, pi_scaled=True)

    def _atan2_common(self, op: Operation, pi_scaled: bool) -> Optional[OracleResult]:
        """The special values of atan2 and atan2pi (section 9.2.1). Each one is
        a multiple of π/4 with the sign of y: exact for atan2pi, and a rounded
        constant for atan2."""
        y, x = op.operands
        nan = self._nan_propagation_binary(op)
        if nan: return nan

        def quarters(k: int) -> OracleResult:
            if k == 0:
                return self._exact(Dec128.zero(y.sign))
            if pi_scaled:
                coefficient, exponent = {1: (25, -2), 2: (5, -1), 3: (75, -2), 4: (1, 0)}[k]
                return self._exact(Dec128.finite(y.sign, coefficient, exponent))
            constant = {1: _QUARTERPI_HP, 2: _HALFPI_HP, 3: _3QUARTERPI_HP, 4: _PI_HP}[k]
            return self._inexact_constant(constant, y.sign, op)

        if self._is_inf(y):
            if self._is_inf(x):
                return quarters(3 if x.sign else 1)
            return quarters(2)
        if self._is_inf(x) or self._is_zero(y):
            return quarters(4 if x.sign else 0)
        if self._is_zero(x):
            return quarters(2)
        if self._magnitude(y) == self._magnitude(x):
            return quarters(3 if x.sign else 1)
        return None

    def _handle_hypot(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: hypot(x, y) = sqrt(x^2 + y^2).

        An infinity wins even over a quiet NaN (section 9.2.1), but a
        signaling NaN still raises invalid and gives a quiet NaN."""
        x, y = op.operands[0], op.operands[1]
        # sNaN takes priority over everything
        for v in (x, y):
            if v.special == SpecialValue.SIGNALING_NAN:
                return OracleResult(
                    value=Dec128.qnan(v.sign, v.payload),
                    signals=Signal.INVALID_OPERATION,
                    raw="hypot: sNaN",
                )
        # Inf dominates qNaN
        if self._is_inf(x) or self._is_inf(y):
            return self._exact(Dec128.inf(0))
        nan = self._nan_propagation_binary(op)
        if nan: return nan
        # hypot(x, 0) = |x| and hypot(0, y) = |y|, exactly.
        if self._is_zero(y): return self._exact_with_subnormal(Dec128.finite(0, x.coefficient, x.exponent))
        if self._is_zero(x): return self._exact_with_subnormal(Dec128.finite(0, y.coefficient, y.exponent))
        return None

    def _pow_common(self, op: Operation) -> Optional[OracleResult]:
        """x^y for the cases pow, powr and pown have in common.

        Each of them first answers the special cases where it differs from
        the others, and then comes here."""
        x, y = op.operands[0], op.operands[1]

        # sNaN must raise INVALID_OPERATION before any shortcut (section 6.2).
        if x.special == SpecialValue.SIGNALING_NAN or y.special == SpecialValue.SIGNALING_NAN:
            nan = self._nan_propagation_binary(op)
            if nan: return nan

        # x^0 = 1 for any x including qNaN (section 9.2.1)
        if self._is_zero(y):
            return self._exact(Dec128.finite(0, 1, 0))

        nan = self._nan_propagation_binary(op)
        if nan: return nan

        # 1^y = 1 for any y
        if self._is_one(x) and not x.sign:
            return self._exact(Dec128.finite(0, 1, 0))

        x_neg = bool(x.sign)

        # x = +Inf
        if self._is_positive_inf(x):
            if y.sign:
                return self._exact(Dec128.zero(0))
            return self._exact(Dec128.inf(0))

        # x = -Inf
        if self._is_negative_inf(x):
            parity = self._integer_parity(y)
            sign = 1 if parity == 'odd' else 0
            if y.sign:
                return self._exact(Dec128.zero(sign))
            return self._exact(Dec128.inf(sign))

        # y = +Inf
        if self._is_positive_inf(y):
            if self._is_zero(x): return self._exact(Dec128.zero(0))
            if self._is_finite_nonzero(x):
                ax = self._magnitude(x)
                if ax == 1: return self._exact(Dec128.finite(0, 1, 0))
                if ax > 1: return self._exact(Dec128.inf(0))
                return self._exact(Dec128.zero(0))

        # y = -Inf
        if self._is_negative_inf(y):
            if self._is_zero(x): return self._exact(Dec128.inf(0))
            if self._is_finite_nonzero(x):
                ax = self._magnitude(x)
                if ax == 1: return self._exact(Dec128.finite(0, 1, 0))
                if ax > 1: return self._exact(Dec128.zero(0))
                return self._exact(Dec128.inf(0))

        # x = ±0, y finite nonzero
        if self._is_zero(x):
            parity = self._integer_parity(y)
            sign = 1 if (x_neg and parity == 'odd') else 0
            if y.sign:
                return self._pole(sign)
            return self._exact(Dec128.zero(sign))

        # A negative x needs a whole number y.
        if x_neg and self._integer_parity(y) is None:
            return self._invalid()

        # A power of ten to a whole power n is again a power of ten, 10^(k*n),
        # and exact.
        if self._is_finite_nonzero(x):
            k = self._exact_log10(Dec128.finite(0, x.coefficient, x.exponent))
            n_int = self._integer_value(y)
            if k is not None and n_int is not None:
                result_exp = k * n_int
                if EMIN <= result_exp <= EMAX:
                    parity = self._integer_parity(y)
                    sign = x.sign if parity == 'odd' else 0
                    # The result is exact, so it takes the cohort member
                    # nearest the preferred exponent Q(x) * n (section 9.2.2):
                    # padded toward it as far as 34 digits and Etiny allow.
                    preferred = x.exponent * n_int
                    pad = max(0, min(result_exp - preferred, PRECISION - 1, result_exp - ETINY))
                    exp = result_exp - pad
                    signals = Signal(0)
                    raw = "exact"
                    # Above the largest encodable exponent (ETOP) the value
                    # folds down: the exponent drops to ETOP and zeros are
                    # appended. That is clamping, so we raise CLAMPED.
                    etop = EMAX - PRECISION + 1
                    if exp > etop:
                        exp = etop
                        signals |= Signal.CLAMPED
                        raw = "exact (clamped)"
                    # When 34 digits can't reach the preferred exponent, zeros
                    # of the exact result were dropped, so we raise ROUNDED.
                    if exp > preferred:
                        signals |= Signal.ROUNDED
                    return OracleResult(value=Dec128.finite(sign, 10 ** (result_exp - exp), exp),
                                        signals=signals, raw=raw)

        # Overflow/underflow detection for extreme exponents.
        # If |x| != 1 and |y| is huge, the result overflows or underflows
        # without needing Wolfram to compute it.
        if self._is_finite_nonzero(x) and self._is_finite_nonzero(y):
            result = self._power_overflow_underflow(op, x, y)
            if result is not None:
                return result

        return None

    def _power_overflow_underflow(self, op: Operation, x: Dec128, y: Dec128) -> Optional[OracleResult]:
        """The overflow or underflow of x^y, when |y| is so big that the result
        is sure to lie outside the range. The result has about y * log10(|x|)
        digits before the point, and floats are good enough to tell."""
        y_value = float(self._magnitude(y))
        if y_value < 100:
            return None
        if y.sign:
            y_value = -y_value
        log10_result = y_value * float(self._magnitude(x).log10())
        # A margin of 40 powers of ten keeps the float's error out of it.
        sign = 1 if x.sign and self._integer_parity(y) == 'odd' else 0
        if log10_result > EMAX + 40:
            return self._overflow(sign, op.rounding)
        if log10_result < ETINY - 40:
            return self._underflow(sign, op.rounding)
        return None

    def _handle_pow(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: pow(x, y) = x^y.

        Unlike powr, pow(+1, y) is 1 for any y, even a quiet NaN, so that
        comes before the NaNs are passed on."""
        x, y = op.operands
        if self._is_one(x) and not x.sign and y.special != SpecialValue.SIGNALING_NAN:
            return self._exact(Dec128.finite(0, 1, 0))
        return self._pow_common(op)

    def _handle_powr(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: powr(x, y) = exp(y * log(x)).

        It is pow for x >= 0 only, and the three forms 0^0, Inf^0 and 1^Inf,
        which pow calls 1, are invalid here (section 9.2.1)."""
        x, y = op.operands
        nan = self._nan_propagation_binary(op)
        if nan: return nan
        # A negative x, apart from -0, is outside the domain.
        if x.sign and not self._is_zero(x):
            return self._invalid()
        if self._is_zero(y) and (self._is_zero(x) or self._is_inf(x)):
            return self._invalid()
        if self._is_inf(y) and self._is_one(x):
            return self._invalid()
        # powr takes no notice of the sign of a zero x.
        if self._is_zero(x) and x.sign:
            op = Operation(kind=op.kind, operands=(Dec128.zero(0), y), rounding=op.rounding)
        return self._pow_common(op)

    def _handle_pown(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: pown(x, n) = x^n for a whole number n."""
        return self._pow_common(op)

    def _handle_rootn(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2, Table 9.1: rootn(x, n) = x^(1/n).
        n=0: invalid. x<0 and n even: invalid. x=0 and n<0: pole."""
        x, n_op = op.operands
        nan = self._nan_propagation_binary(op)
        if nan: return nan

        n = self._integer_value(n_op)
        if n is None or n == 0:
            return self._invalid()
        odd = n % 2 != 0
        x_neg = bool(x.sign)

        # rootn(x, 1) = x
        if n == 1:
            return self._exact_with_subnormal(x)

        # rootn(±Inf, n)
        if self._is_inf(x):
            if x_neg and not odd:
                return self._invalid()  # even root of -Inf
            sign = 1 if (x_neg and odd) else 0
            if n < 0:
                return self._exact(Dec128.zero(sign))
            return self._exact(Dec128.inf(sign))

        # rootn(±0, n)
        if self._is_zero(x):
            sign = 1 if (x_neg and odd) else 0
            if n < 0:
                return self._pole(sign)
            return self._exact(Dec128.zero(sign))

        # x < 0 and n even: invalid
        if x_neg and not odd:
            return self._invalid()

        return None  # general case

    def _handle_compound(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.2: compound(x, n) = (1+x)^n.

        The rule compound(x, 0) = 1 of section 9.2.1 only covers x >= -1 and a
        quiet NaN, so x < -1 is invalid for every n, even 0."""
        x, n_op = op.operands
        n = self._integer_value(n_op)

        # sNaN must raise INVALID_OPERATION before any shortcut (section 6.2).
        if x.special == SpecialValue.SIGNALING_NAN:
            nan = self._nan_propagation_binary(op)
            if nan: return nan

        # x < -1 (including -Inf) is outside the domain for every n, even 0,
        # so this rejection runs before the n == 0 shortcut.
        if self._is_negative_inf(x):
            return self._invalid()
        if self._is_finite_nonzero(x) and x.sign and self._magnitude(x) > 1:
            return self._invalid()

        # compound(x, 0) = 1 for x >= -1 or a quiet NaN
        if n == 0:
            return self._exact(Dec128.finite(0, 1, 0))

        nan = self._nan_propagation_binary(op)
        if nan: return nan
        if n is None:
            return self._invalid()

        # At x = -1, 1 + x is 0, so a negative n gives a pole.
        if self._is_one(x) and x.sign:
            if n < 0:
                return self._pole(0)
            return self._exact(Dec128.zero(0))

        # x = +Inf
        if self._is_positive_inf(x):
            if n < 0:
                return self._exact(Dec128.zero(0))
            return self._exact(Dec128.inf(0))

        if self._is_finite_nonzero(x) and abs(n) > 100:
            return self._compound_magnitude(op, x, n)
        return None

    def _compound_magnitude(self, op: Operation, x: Dec128, n: int) -> Optional[OracleResult]:
        """The overflow or underflow of compound(x, n) for a big |n|, or a
        result so close to 1 that it rounds next to 1. The result has about
        n * ln(1+x) / ln(10) digits before the point, and floats are good
        enough to tell."""
        with localcontext(_Context(prec=60)):
            xd = _Decimal(f"{'-' if x.sign else ''}{x.coefficient}E{x.exponent}")
            # For a tiny x, ln(1+x) = x - x^2/2 + ..., and x alone is plenty.
            ln_base = xd if self._adjusted_exp(x) < -20 else (1 + xd).ln()
            log10_result = float(n * ln_base) / math.log(10)
        # A margin of 40 powers of ten keeps the float's error out of it.
        if log10_result > EMAX + 40:
            return self._overflow(0, op.rounding)
        if log10_result < ETINY - 40:
            return self._underflow(0, op.rounding)
        # Below 1E-35 the result lies closer to 1 than its last digit. Its side
        # of 1 follows from the signs, because a float that small can be 0.
        if abs(log10_result) < 1e-35:
            return self._near_one_result(op, deviation_positive=(n > 0) != bool(x.sign))
        return None

    def _minmax_nan(self, a: Dec128, b: Dec128) -> Optional[OracleResult]:
        """NaNs in the min and max operations with Number in their name
        (section 9.6). A lone NaN gives way to the number, and a signaling one
        only raises invalid on the way. The result is a quiet NaN only when
        both operands are NaNs."""
        a_snan = a.special == SpecialValue.SIGNALING_NAN
        b_snan = b.special == SpecialValue.SIGNALING_NAN
        a_nan = a.special in (SpecialValue.SIGNALING_NAN, SpecialValue.QUIET_NAN)
        b_nan = b.special in (SpecialValue.SIGNALING_NAN, SpecialValue.QUIET_NAN)
        if not a_nan and not b_nan:
            return None
        if a_nan and b_nan:
            winner = a if a_snan else (b if b_snan else a)
            sig = Signal.INVALID_OPERATION if (a_snan or b_snan) else Signal(0)
            return OracleResult(value=Dec128.qnan(winner.sign, winner.payload),
                                signals=sig, raw="both NaN")
        number = b if a_nan else a
        nan_signaling = a_snan if a_nan else b_snan
        base = self._exact_with_subnormal(number)
        sig = base.signals | Signal.INVALID_OPERATION if nan_signaling else base.signals
        return OracleResult(value=base.value, signals=sig, raw="lone NaN")

    @staticmethod
    def _value(v: Dec128) -> _Decimal:
        """The value of a v that is not a NaN, as an exact Decimal."""
        if not v.is_finite:
            return _Decimal("-Inf") if v.sign else _Decimal("Inf")
        return _Decimal(f"{'-' if v.sign else ''}{v.coefficient}E{v.exponent}")

    def _sorts_first(self, a: Dec128, b: Dec128) -> bool:
        """True when a comes before b in totalOrder (section 5.10), for two
        operands that are not NaNs. That orders by value, puts -0 before +0,
        and orders equal values by exponent: the larger exponent first when
        they are negative, and the smaller first when they are positive.
        Section 9.6 lets min and max return either of two equal values, and
        this is the choice denary makes."""
        av, bv = self._value(a), self._value(b)
        if av != bv:
            return av < bv
        if a.sign != b.sign:
            return bool(a.sign)
        if not a.is_finite:
            return True
        return a.exponent >= b.exponent if a.sign else a.exponent <= b.exponent

    def _handle_min(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.6: minimumNumber."""
        a, b = op.operands
        nan = self._minmax_nan(a, b)
        if nan is not None:
            return nan
        return self._exact_with_subnormal(a if self._sorts_first(a, b) else b)

    def _handle_max(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.6: maximumNumber."""
        a, b = op.operands
        nan = self._minmax_nan(a, b)
        if nan is not None:
            return nan
        return self._exact_with_subnormal(b if self._sorts_first(a, b) else a)

    def _handle_minimum(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.6: minimum, which passes a NaN on."""
        nan = self._nan_propagation_binary(op)
        if nan: return nan
        return self._handle_min(op)

    def _handle_maximum(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.6: maximum, which passes a NaN on."""
        nan = self._nan_propagation_binary(op)
        if nan: return nan
        return self._handle_max(op)

    def _mag_compare(self, op: Operation) -> int:
        """-1, 0 or 1 as |a| is below, equal to or above |b|, for two operands
        that are not NaNs."""
        a, b = op.operands
        am = _Decimal("Inf") if self._is_inf(a) else self._magnitude(a)
        bm = _Decimal("Inf") if self._is_inf(b) else self._magnitude(b)
        return (am > bm) - (am < bm)

    def _handle_min_mag(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.6: minimumMagnitudeNumber. Equal magnitudes
        go to minimumNumber."""
        a, b = op.operands
        nan = self._minmax_nan(a, b)
        if nan is not None:
            return nan
        cmp = self._mag_compare(op)
        if cmp < 0:
            return self._exact_with_subnormal(a)
        if cmp > 0:
            return self._exact_with_subnormal(b)
        return self._handle_min(op)

    def _handle_max_mag(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.6: maximumMagnitudeNumber. Equal magnitudes
        go to maximumNumber."""
        a, b = op.operands
        nan = self._minmax_nan(a, b)
        if nan is not None:
            return nan
        cmp = self._mag_compare(op)
        if cmp > 0:
            return self._exact_with_subnormal(a)
        if cmp < 0:
            return self._exact_with_subnormal(b)
        return self._handle_max(op)

    def _handle_minimum_mag(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.6: minimumMagnitude, which passes a NaN on."""
        nan = self._nan_propagation_binary(op)
        if nan: return nan
        return self._handle_min_mag(op)

    def _handle_maximum_mag(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 9.6: maximumMagnitude, which passes a NaN on."""
        nan = self._nan_propagation_binary(op)
        if nan: return nan
        return self._handle_max_mag(op)

    def _handle_quantize(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 5.3.2: quantize(x, y), which rounds x to the
        quantum of y. Python's decimal does the same for finite operands."""
        x, y = op.operands
        nan = self._nan_propagation_binary(op)
        if nan:
            return nan
        if self._is_inf(x):
            if self._is_inf(y):
                return self._exact(x)
            return self._invalid()
        if self._is_inf(y):
            return self._invalid()
        ctx = _Context(prec=PRECISION, Emax=EMAX, Emin=EMIN, clamp=1, traps=[],
                       rounding=op.rounding.to_mpdecimal())
        result = ctx.quantize(self._value(x), self._value(y))
        if ctx.flags[InvalidOperation]:
            return self._invalid()
        signals = Signal(0)
        if ctx.flags[Inexact]: signals |= Signal.INEXACT
        if ctx.flags[Rounded]: signals |= Signal.ROUNDED
        value = decimal_to_dec128(result)
        if value.is_subnormal: signals |= Signal.SUBNORMAL
        return OracleResult(value=value, signals=signals, raw="quantize")

    def _handle_trim(self, op: Operation) -> Optional[OracleResult]:
        """trim is denary's own, so this follows its definition: it strips
        the trailing zeros after the decimal point. So 1.200 becomes 1.2 and
        1200 stays 1200, but 1.0E+3 has a zero after the point and becomes
        1E+3. A zero becomes 0 with exponent 0."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan:
            return nan
        if self._is_inf(x):
            return self._exact(x)
        if self._is_zero(x):
            return self._exact(Dec128.zero(x.sign))
        if x.exponent == 0:
            return self._exact(x)
        c, exp = x.coefficient, x.exponent
        limit = 0 if exp < 0 else EMAX - PRECISION + 1
        while exp < limit and c % 10 == 0:
            c //= 10
            exp += 1
        return self._exact(Dec128.finite(x.sign, c, exp))

    def _handle_round_to_integral(self, op: Operation) -> Optional[OracleResult]:
        """IEEE 754-2019 section 5.9: roundToIntegral, in the case's rounding
        mode. It raises no inexact, so the only signal is invalid for a
        signaling NaN."""
        x = op.operands[0]
        nan = self._nan_propagation_unary(op)
        if nan:
            return nan
        if self._is_inf(x) or x.exponent >= 0:
            return self._exact(x)
        ctx = _Context(prec=PRECISION, Emax=EMAX, Emin=EMIN, clamp=1, traps=[],
                       rounding=op.rounding.to_mpdecimal())
        return self._exact(decimal_to_dec128(ctx.to_integral_value(self._value(x))))
