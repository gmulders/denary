"""
Writes the cases of the Wolfram corpus: the model's values, rounding modes and
signals as the text of the .d128test format.
"""

from __future__ import annotations

from decimal import Decimal
from typing import TextIO

from ..d128test_format import HEADER, write_case
from .model import Dec128, Signal, OpKind, RoundingMode, SpecialValue


def dec128_to_dectest(v: Dec128) -> str:
    """v in the scientific notation of decTest, which is what str() gives for
    a Python Decimal. Only a zero is written differently, as 0E-2 and not
    0.00, so that the corpus stays the same."""
    sign = "-" if v.sign else ""
    if v.special in (SpecialValue.POSITIVE_INFINITY, SpecialValue.NEGATIVE_INFINITY):
        return f"{sign}Infinity"
    if v.special is not None:
        name = "sNaN" if v.special == SpecialValue.SIGNALING_NAN else "NaN"
        return f"{sign}{name}{v.payload or ''}"
    if v.coefficient == 0:
        return f"{sign}0E{v.exponent}" if v.exponent != 0 else f"{sign}0"
    return str(Decimal(f"{sign}{v.coefficient}E{v.exponent}"))


_SIGNAL_NAMES = {
    Signal.INVALID_OPERATION:  "invalid",
    Signal.DIVISION_BY_ZERO:   "divisionByZero",
    Signal.OVERFLOW:           "overflow",
    Signal.UNDERFLOW:          "underflow",
    Signal.INEXACT:            "inexact",
    Signal.ROUNDED:            "rounded",
    Signal.CLAMPED:            "clamped",
    Signal.SUBNORMAL:          "subnormal",
    Signal.DIVISION_UNDEFINED: "divisionUndefined",
}

_ROUNDING_NAMES = {
    RoundingMode.TIES_TO_EVEN:    "tiesToEven",
    RoundingMode.TIES_TO_AWAY:    "tiesToAway",
    RoundingMode.TOWARD_POSITIVE: "towardPositive",
    RoundingMode.TOWARD_NEGATIVE: "towardNegative",
    RoundingMode.TOWARD_ZERO:     "towardZero",
    RoundingMode.TIES_TO_ZERO:    "tiesToZero",
    RoundingMode.AWAY_FROM_ZERO:  "awayFromZero",
}


def write_header(out: TextIO):
    out.write(HEADER)


def write_test(
    out: TextIO,
    test_id: str,
    op: OpKind,
    rounding: RoundingMode,
    operands: tuple[Dec128, ...],
    result: Dec128,
    signals: Signal,
    annotations: dict[str, str] | None = None,
):
    names = {name for s, name in _SIGNAL_NAMES.items() if s in signals}
    write_case(out, test_id, op.value, _ROUNDING_NAMES[rounding], [dec128_to_dectest(o) for o in operands],
               dec128_to_dectest(result), names, annotations)
