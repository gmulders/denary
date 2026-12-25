"""
The .d128test format, which all four corpus generators write.

A file starts with a header line, and every line after it is one case:

    <id> <op> <rounding> <operand>... -> <result> [<signal>...]  @ <key>=<value>...
"""

from __future__ import annotations

from decimal import (
    Context, InvalidOperation, DivisionByZero, Overflow, Underflow, Inexact, Rounded, Clamped, Subnormal,
    ROUND_HALF_EVEN, ROUND_HALF_UP, ROUND_CEILING, ROUND_FLOOR, ROUND_DOWN, ROUND_HALF_DOWN, ROUND_UP,
)
from typing import Collection, Iterable, TextIO

HEADER = "# decimal128-corpus v1\n"

MODES = {
    "tiesToEven": ROUND_HALF_EVEN,
    "tiesToAway": ROUND_HALF_UP,
    "towardPositive": ROUND_CEILING,
    "towardNegative": ROUND_FLOOR,
    "towardZero": ROUND_DOWN,
}

GDA_MODES = {
    "tiesToZero": ROUND_HALF_DOWN,
    "awayFromZero": ROUND_UP,
}

SIGNAL_NAMES = [
    (InvalidOperation, "invalid"), (DivisionByZero, "divisionByZero"), (Overflow, "overflow"),
    (Underflow, "underflow"), (Inexact, "inexact"), (Rounded, "rounded"), (Clamped, "clamped"),
    (Subnormal, "subnormal"),
]

SIGNAL_ORDER = [name for _, name in SIGNAL_NAMES] + ["divisionUndefined"]


def context(mode: str) -> Context:
    """A context that rounds to decimal128: 34 digits, its exponent range, and no traps."""
    return Context(prec=34, Emin=-6143, Emax=6144, clamp=1, traps=[], rounding={**MODES, **GDA_MODES}[mode])


def flags(c: Context) -> set:
    """The names of the signals that were raised in c."""
    return {name for cls, name in SIGNAL_NAMES if c.flags[cls]}


def write_case(out: TextIO, ident: str, op: str, mode: str, operands: Iterable[str], result: str,
               signals: Collection[str], annotations: dict | None = None):
    """Write one case. The operands and the result come as text already."""
    unknown = set(signals) - set(SIGNAL_ORDER)
    if unknown:
        raise ValueError(f"{ident}: unknown signals {sorted(unknown)}")
    parts = [ident, op, mode, *operands, "->", result]
    parts += [name for name in SIGNAL_ORDER if name in signals]
    line = " ".join(parts)
    if annotations:
        line += "  @ " + " ".join(f"{k}={v}" for k, v in annotations.items())
    out.write(line + "\n")
