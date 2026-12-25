"""
Rounds the digits from Wolfram to a decimal128, with Python's decimal module.

The digits are cut off after 35, so rounding them alone is not always
right: a value just above a tie or just above a decimal128 number can have
the same 35 digits as the tie or the number itself. So oracle.py rounds the
digits only toward zero and away from zero, which gives the two decimal128
numbers around the value, and picks one with the facts from
wolfram_backend.py. Only for an exact tie does it round in the mode itself,
because then the digits tell the whole story.
"""

from __future__ import annotations

from decimal import Clamped, Context, Decimal, localcontext

from .model import (
    PRECISION, EMAX, EMIN,
    Dec128, RoundingMode,
)


def decimal_to_dec128(d: Decimal) -> Dec128:
    """A Python Decimal, finite or infinite, as a Dec128, digit for digit."""
    sign = 1 if d.is_signed() else 0
    if d.is_infinite():
        return Dec128.inf(sign)
    t = d.as_tuple()
    return Dec128.finite(sign, int("".join(map(str, t.digits))), t.exponent)


class DecimalRounder:
    """Rounds the digits from Wolfram to a decimal128."""

    def __init__(self):
        self._ctx = Context(prec=PRECISION, Emax=EMAX, Emin=EMIN, clamp=1, traps=[])

    def round(
        self,
        value_str: str,
        rounding: RoundingMode,
    ) -> tuple[Dec128, bool]:
        """Round the digits in the given mode. Returns the result, and whether
        the exponent had to be clamped to fit."""
        with localcontext(self._ctx) as ctx:
            ctx.clear_flags()
            ctx.rounding = rounding.to_mpdecimal()
            d = ctx.create_decimal(value_str)
            clamped = bool(ctx.flags[Clamped])

        return decimal_to_dec128(d), clamped
