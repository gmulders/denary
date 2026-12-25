"""
Core data model: Dec128 values, signals, rounding modes, operations, test cases.
"""

from __future__ import annotations

import enum
from dataclasses import dataclass
from decimal import Decimal
from typing import Optional


PRECISION = 34
EMAX = 6144
EMIN = -6143
ETINY = EMIN - PRECISION + 1  # -6176
MAX_COEFF = 10**34 - 1
MIN_NORMAL_COEFF = 10**33


class Signal(enum.Flag):
    """
    The five signals of IEEE 754-2019, the three that denary adds (rounded,
    clamped and subnormal), and GDA's sub-conditions of invalid. It is a
    Flag, so signals combine into a set with | and &.
    """
    INVALID_OPERATION  = enum.auto()
    DIVISION_BY_ZERO   = enum.auto()
    OVERFLOW           = enum.auto()
    UNDERFLOW          = enum.auto()
    INEXACT            = enum.auto()
    ROUNDED            = enum.auto()
    CLAMPED            = enum.auto()
    SUBNORMAL          = enum.auto()
    DIVISION_UNDEFINED = enum.auto()


class SpecialValue(enum.Enum):
    POSITIVE_INFINITY = "+Inf"
    NEGATIVE_INFINITY = "-Inf"
    QUIET_NAN         = "qNaN"
    SIGNALING_NAN     = "sNaN"


@dataclass(frozen=True)
class Dec128:
    """
    An abstract decimal128 value, independent of any library representation.
    Construction is explicit: nothing is normalized or rounded on the way.
    """
    sign: int
    coefficient: Optional[int] = None
    exponent: Optional[int] = None
    special: Optional[SpecialValue] = None
    payload: Optional[int] = None

    def __post_init__(self):
        if self.special is None:
            assert self.coefficient is not None and self.exponent is not None
            assert 0 <= self.coefficient <= MAX_COEFF
            assert ETINY <= self.exponent <= EMAX
        else:
            assert self.coefficient is None and self.exponent is None
            if self.payload is not None:
                assert self.special in (SpecialValue.QUIET_NAN,
                                        SpecialValue.SIGNALING_NAN)

    @classmethod
    def finite(cls, sign: int, coefficient: int, exponent: int) -> Dec128:
        return cls(sign=sign, coefficient=coefficient, exponent=exponent)

    @classmethod
    def zero(cls, sign: int = 0, exponent: int = 0) -> Dec128:
        return cls(sign=sign, coefficient=0, exponent=exponent)

    @classmethod
    def inf(cls, sign: int = 0) -> Dec128:
        sv = SpecialValue.NEGATIVE_INFINITY if sign else SpecialValue.POSITIVE_INFINITY
        return cls(sign=sign, special=sv)

    @classmethod
    def qnan(cls, sign: int = 0, payload: Optional[int] = None) -> Dec128:
        return cls(sign=sign, special=SpecialValue.QUIET_NAN, payload=payload)

    @classmethod
    def snan(cls, sign: int = 0, payload: Optional[int] = None) -> Dec128:
        return cls(sign=sign, special=SpecialValue.SIGNALING_NAN, payload=payload)

    @classmethod
    def max_finite(cls, sign: int = 0) -> Dec128:
        return cls.finite(sign, MAX_COEFF, EMAX - PRECISION + 1)

    @classmethod
    def min_normal(cls, sign: int = 0) -> Dec128:
        return cls.finite(sign, MIN_NORMAL_COEFF, ETINY)

    @classmethod
    def min_subnormal(cls, sign: int = 0) -> Dec128:
        return cls.finite(sign, 1, ETINY)

    @classmethod
    def parse(cls, s: str) -> Dec128:
        """Parse a decTest-style operand string into a Dec128."""
        s = s.strip()
        sign = 0
        if s.startswith("-"):
            sign = 1
            s = s[1:]
        elif s.startswith("+"):
            s = s[1:]

        s_lower = s.lower()

        if s_lower in ("infinity", "inf"):
            return cls.inf(sign)

        if s_lower.startswith("snan"):
            payload_str = s[4:]
            payload = int(payload_str) if payload_str else None
            return cls.snan(sign, payload)

        if s_lower.startswith("nan"):
            payload_str = s[3:]
            payload = int(payload_str) if payload_str else None
            return cls.qnan(sign, payload)

        d = Decimal(("-" if sign else "") + s)
        dt = d.as_tuple()
        coefficient = int("".join(str(digit) for digit in dt.digits))
        exponent = dt.exponent
        return cls.finite(sign, coefficient, exponent)

    @property
    def is_finite(self) -> bool:
        return self.special is None

    @property
    def is_zero(self) -> bool:
        return self.is_finite and self.coefficient == 0

    @property
    def is_subnormal(self) -> bool:
        if not self.is_finite or self.is_zero:
            return False
        adjusted_exponent = self.exponent + len(str(self.coefficient)) - 1
        return adjusted_exponent < EMIN

    def padded_cohort(self) -> Optional[Dec128]:
        """The widest cohort member of this value.

        Same number, but with the coefficient padded with trailing zeros to 34
        digits (or until the exponent reaches ETINY). So 1E+3 comes back as
        1000000000000000000000000000000000E-30, a different representation of
        the same value. Returns None when the value cannot be widened (it is
        non-finite, zero, or already at full width).
        """
        if not self.is_finite or self.coefficient == 0:
            return None
        pad = min(PRECISION - len(str(self.coefficient)),
                  self.exponent - ETINY)
        if pad <= 0:
            return None
        return Dec128.finite(self.sign, self.coefficient * 10 ** pad,
                             self.exponent - pad)


class RoundingMode(enum.Enum):
    """
    The five rounding modes of IEEE 754-2019, and two of GDA's that denary
    does not have. The sources still make cases in those two, but they are
    never written.
    """
    TIES_TO_EVEN    = "roundTiesToEven"
    TIES_TO_AWAY    = "roundTiesToAway"
    TOWARD_POSITIVE = "roundTowardPositive"
    TOWARD_NEGATIVE = "roundTowardNegative"
    TOWARD_ZERO     = "roundTowardZero"
    TIES_TO_ZERO    = "roundTiesToZero"
    AWAY_FROM_ZERO  = "roundAwayFromZero"

    def to_mpdecimal(self) -> str:
        import decimal as _d
        return {
            RoundingMode.TIES_TO_EVEN:    _d.ROUND_HALF_EVEN,
            RoundingMode.TIES_TO_AWAY:    _d.ROUND_HALF_UP,
            RoundingMode.TOWARD_POSITIVE: _d.ROUND_CEILING,
            RoundingMode.TOWARD_NEGATIVE: _d.ROUND_FLOOR,
            RoundingMode.TOWARD_ZERO:     _d.ROUND_DOWN,
            RoundingMode.TIES_TO_ZERO:    _d.ROUND_HALF_DOWN,
            RoundingMode.AWAY_FROM_ZERO:  _d.ROUND_UP,
        }[self]


class OpKind(enum.Enum):
    # Arithmetic
    ADD        = "add"
    SUBTRACT   = "subtract"
    MULTIPLY   = "multiply"
    DIVIDE     = "divide"
    DIVIDEINT  = "divideint"
    SQRT       = "sqrt"
    RSQRT      = "rSqrt"
    QUANTIZE   = "quantize"

    MIN        = "minimumNumber"
    MAX        = "maximumNumber"
    MINIMUM    = "minimum"
    MAXIMUM    = "maximum"
    MIN_MAG           = "minimumMagnitudeNumber"
    MAX_MAG           = "maximumMagnitudeNumber"
    MINIMUM_MAG       = "minimumMagnitude"
    MAXIMUM_MAG       = "maximumMagnitude"
    FMA        = "fma"
    ABS        = "abs"
    NEGATE     = "negate"

    # Transcendental, one operand
    EXP        = "exp"
    EXPM1      = "expm1"
    EXP2M1     = "exp2m1"
    EXP10M1    = "exp10m1"
    EXP2       = "exp2"
    EXP10      = "exp10"
    LN         = "ln"
    LOGP1      = "logp1"
    LOG2P1     = "log2p1"
    LOG10P1    = "log10p1"
    LOG10      = "log10"
    LOG2       = "log2"
    SIN        = "sin"
    COS        = "cos"
    TAN        = "tan"
    ASIN       = "asin"
    ACOS       = "acos"
    ATAN       = "atan"
    SINH       = "sinh"
    COSH       = "cosh"
    TANH       = "tanh"
    ASINH      = "asinh"
    ACOSH      = "acosh"
    ATANH      = "atanh"
    SINPI      = "sinPi"
    COSPI      = "cosPi"
    TANPI      = "tanPi"
    ASINPI     = "asinPi"
    ACOSPI     = "acosPi"
    ATANPI     = "atanPi"

    # Two operands, apart from cbrt
    ATAN2      = "atan2"
    ATAN2PI    = "atan2Pi"
    HYPOT      = "hypot"
    POWR       = "powr"
    POWN       = "pown"
    ROOTN      = "rootn"
    CBRT       = "cbrt"
    COMPOUND   = "compound"
    POW        = "pow"

    # Rounding / quantum
    TRIM       = "trim"
    ROUND_TO_INTEGRAL = "roundToIntegral"

    @property
    def arity(self) -> int:
        if self.value in _UNARY_OPS:
            return 1
        if self == OpKind.FMA:
            return 3
        return 2


_UNARY_OPS = frozenset({
    "sqrt", "rSqrt", "cbrt", "abs", "negate",
    "exp", "expm1", "exp2m1", "exp10m1", "exp2", "exp10",
    "ln", "logp1", "log2p1", "log10p1", "log10", "log2",
    "sin", "cos", "tan", "asin", "acos", "atan",
    "sinh", "cosh", "tanh", "asinh", "acosh", "atanh",
    "sinPi", "cosPi", "tanPi", "asinPi", "acosPi", "atanPi",
    "trim", "roundToIntegral",
})


@dataclass(frozen=True)
class Operation:
    kind: OpKind
    operands: tuple[Dec128, ...]
    rounding: RoundingMode = RoundingMode.TIES_TO_EVEN


@dataclass(frozen=True)
class OracleResult:
    value: Dec128
    signals: Signal
    raw: Optional[str] = None


@dataclass
class TestCase:
    id: str
    operation: Operation
