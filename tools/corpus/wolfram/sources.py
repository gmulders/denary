"""
The inputs of the Wolfram corpus.

Each source yields operations: what to compute, its operands and a
rounding mode. __main__.py runs them through the oracle, and generate()
numbers the cases of each source in order. So a source must keep its
order, or the case ids change. Most sources build on one of these:

    TestSource          the base, with cases() to override
    MatrixSource        every combination of some values, in every rounding mode
    ValueListSource     some values for one operation
    OperandTupleSource  exact operand tuples for one operation
"""

from __future__ import annotations

import sys
from decimal import ROUND_CEILING, Decimal, localcontext
from fractions import Fraction
from pathlib import Path
from typing import Optional, Iterable

from .model import (
    EMAX, ETINY, MAX_COEFF, MIN_NORMAL_COEFF, PRECISION,
    Dec128, RoundingMode, OpKind, Operation, TestCase,
)

_OPKIND_BY_VALUE = {op.value: op for op in OpKind}


class TestSource:
    """The base of every source: cases() yields the operations, and
    generate() numbers them into test cases."""

    name: str = "unnamed"

    def cases(self) -> Iterable[Operation]:
        raise NotImplementedError

    def generate(self) -> Iterable[TestCase]:
        for i, op in enumerate(self.cases(), 1):
            yield TestCase(
                id=f"{self.name}_{i:06d}",
                operation=op,
            )


class MatrixSource(TestSource):
    """Every combination of some values for one operation, in every
    rounding mode. Subclasses give the values. The modes include the two
    of GDA: their cases are never written, but they keep the case ids as
    they were."""

    def __init__(
        self,
        kind: OpKind,
        rounding_modes: Optional[list[RoundingMode]] = None,
        representatives: Optional[list[Dec128]] = None,
    ):
        self.kind = kind
        self.name = f"matrix_{kind.value}"
        self.rounding_modes = rounding_modes or list(RoundingMode)
        self._reps = representatives or self._default_representatives()

    def _default_representatives(self) -> list[Dec128]:
        raise NotImplementedError

    def cases(self) -> Iterable[Operation]:
        reps = self._reps
        arity = self.kind.arity

        if arity == 1:
            combos = [(r,) for r in reps]
        elif arity == 2:
            combos = [(a, b) for a in reps for b in reps]
        elif arity == 3:
            combos = [(a, b, c) for a in reps for b in reps for c in reps]
        else:
            raise ValueError(f"Unknown arity for {self.kind}")

        for rounding in self.rounding_modes:
            for operands in combos:
                yield Operation(
                    kind=self.kind,
                    operands=operands,
                    rounding=rounding,
                )


class RoundToIntegralSource(TestSource):
    """roundToIntegral (section 5.9) of some edge values, in each of the
    five rounding modes of IEEE 754-2019."""

    _MODES = [
        RoundingMode.TIES_TO_EVEN,
        RoundingMode.TIES_TO_AWAY,
        RoundingMode.TOWARD_ZERO,
        RoundingMode.TOWARD_POSITIVE,
        RoundingMode.TOWARD_NEGATIVE,
    ]

    def __init__(self):
        self.name = "roundToIntegral"

    def cases(self) -> Iterable[Operation]:
        reps = [
            Dec128.zero(sign=0),
            Dec128.zero(sign=1),
            Dec128.finite(0, 1234567890123456789012345678901234, -33),
            Dec128.finite(1, 1234567890123456789012345678901234, -33),
            Dec128.finite(0, MAX_COEFF, 0),
            Dec128.finite(1, MAX_COEFF, 0),
            Dec128.max_finite(sign=0),
            Dec128.max_finite(sign=1),
            Dec128.finite(0, 15, -1),
            Dec128.finite(1, 15, -1),
            Dec128.finite(0, 25, -1),
            Dec128.finite(1, 25, -1),
            Dec128.finite(0, 35, -1),
            Dec128.finite(1, 35, -1),
            Dec128.finite(0, 5, -1),
            Dec128.finite(1, 5, -1),
            Dec128.min_normal(sign=0),
            Dec128.min_normal(sign=1),
            Dec128.min_subnormal(sign=0),
            Dec128.min_subnormal(sign=1),
            Dec128.inf(sign=0),
            Dec128.inf(sign=1),
            Dec128.qnan(),
            Dec128.snan(),
        ]
        for mode in self._MODES:
            for operand in reps:
                yield Operation(
                    kind=OpKind.ROUND_TO_INTEGRAL,
                    operands=[operand],
                    rounding=mode,
                )


_EDGE_VALUES = [
    Dec128.zero(sign=0),
    Dec128.zero(sign=1),
    Dec128.finite(0, 1234567890123456789012345678901234, -33),
    Dec128.finite(1, 1234567890123456789012345678901234, -33),
    Dec128.finite(0, MAX_COEFF, 0),
    Dec128.finite(1, MAX_COEFF, 0),
    Dec128.max_finite(sign=0),
    Dec128.max_finite(sign=1),
    Dec128.min_normal(sign=0),
    Dec128.min_normal(sign=1),
    Dec128.finite(0, 5000000, ETINY),
    Dec128.finite(1, 5000000, ETINY),
    Dec128.min_subnormal(sign=0),
    Dec128.min_subnormal(sign=1),
    Dec128.inf(sign=0),
    Dec128.inf(sign=1),
    Dec128.qnan(),
    Dec128.qnan(payload=42),
    Dec128.snan(),
    Dec128.snan(payload=42),
]


class SpecialValueMatrix(MatrixSource):
    """Cross-product of special values: NaN, Inf, zero, subnormal, normal
    boundaries. Tests correct handling of IEEE 754 special cases and
    value-category interactions."""

    def _default_representatives(self) -> list[Dec128]:
        return list(_EDGE_VALUES)


class PrecisionBoundaryMatrix(MatrixSource):
    """A 34-digit coefficient at many exponents, in every combination.

    The exponents sit next to the points where the functions switch
    method, and 34 digits give a fast path the most digits to lose."""

    _COEFF = 1234567890123456789012345678901234  # 34 digits

    # The adjusted exponents. They were picked next to the cutoffs the
    # library had at the time, and they stay as they are, so that the
    # corpus stays the same.
    _ADJUSTED_EXPONENTS = [
        -100, -50, -34, -33, -32, -31, -30, -25, -18, -17, -16, -15, -14,
        -13, -11, -10, -2, -1, 0, 1, 2, 10, 11, 16, 17, 18, 25, 30, 31,
        32, 33, 34, 50, 100,
    ]

    def __init__(self, kind: OpKind):
        reps = []
        for adj in self._ADJUSTED_EXPONENTS:
            exp = adj - 33  # adjustedExp = exp + 34 - 1
            reps.append(Dec128.finite(0, self._COEFF, exp))
        super().__init__(kind, representatives=reps)
        self.name = f"boundary_{kind.value}"


class TopOfDecadeBoundaryMatrix(MatrixSource):
    """The top of each decade, where PrecisionBoundaryMatrix looks at the
    bottom. A coefficient of 34 nines puts the value just below the next
    power of ten, at both signs and the same exponents. A fast path whose
    cutoff is wrong only for the largest values it lets in shows up here."""

    _COEFF = 9999999999999999999999999999999999  # 34 nines: top of the decade

    # A wrong cutoff shows in the value itself, so round to nearest is
    # enough to catch it. Rounding toward each infinity also checks the
    # last digit at the very top of a decade, where it is easy to get wrong.
    _MODES = [
        RoundingMode.TIES_TO_EVEN,
        RoundingMode.TOWARD_POSITIVE,
        RoundingMode.TOWARD_NEGATIVE,
    ]

    def __init__(self, kind: OpKind):
        reps = []
        for adj in PrecisionBoundaryMatrix._ADJUSTED_EXPONENTS:
            exp = adj - 33
            reps.append(Dec128.finite(0, self._COEFF, exp))
            reps.append(Dec128.finite(1, self._COEFF, exp))
        super().__init__(kind, rounding_modes=self._MODES, representatives=reps)
        self.name = f"topdecade_{kind.value}"


class ValueListSource(TestSource):
    """
    Given a list of interesting values and an operation, generates
    test cases. For unary ops, each value is tested alone. For binary ops,
    each value is tested against a set of counterparts.
    """

    kind: OpKind = OpKind.ADD
    rounding_modes: list[RoundingMode] = list(RoundingMode)

    def values(self) -> list[Dec128]:
        raise NotImplementedError

    def counterparts(self) -> Optional[list[Dec128]]:
        return None

    def cases(self) -> Iterable[Operation]:
        vals = self.values()
        arity = self.kind.arity

        if arity == 1:
            for v in vals:
                for r in self.rounding_modes:
                    yield Operation(kind=self.kind, operands=(v,), rounding=r)

        elif arity == 2:
            others = self.counterparts() or vals
            for a in vals:
                for b in others:
                    for r in self.rounding_modes:
                        yield Operation(
                            kind=self.kind, operands=(a, b), rounding=r
                        )

        elif arity == 3:
            others = self.counterparts() or vals
            for a in vals:
                for b in others:
                    for c in others:
                        for r in self.rounding_modes:
                            yield Operation(
                                kind=self.kind, operands=(a, b, c), rounding=r
                            )


class IntExponentSource(TestSource):
    """Each of some values, paired with each of some whole numbers n, for
    compound, pown and rootn, whose n is an integer and not a decimal. The
    default n reach out to the limits of a 32-bit Int."""

    def __init__(
        self,
        kind: OpKind,
        rounding_modes: Optional[list[RoundingMode]] = None,
        representatives: Optional[list[Dec128]] = None,
        exponents: Optional[list[int]] = None,
    ):
        self.kind = kind
        self.name = f"matrix_{kind.value}"
        self.rounding_modes = rounding_modes or list(RoundingMode)
        self._reps = representatives or self._default_representatives()
        self._exponents = exponents or self._default_exponents()

    def _default_representatives(self) -> list[Dec128]:
        return list(_EDGE_VALUES)

    @staticmethod
    def _default_exponents() -> list[int]:
        return [
            0, 1, -1, 2, -2, 3, -3, 10, -10, 100, -100,
            1000, -1000, 2**31 - 1, -(2**31),
        ]

    def cases(self) -> Iterable[Operation]:
        for rounding in self.rounding_modes:
            for x in self._reps:
                for n in self._exponents:
                    yield Operation(
                        kind=self.kind,
                        operands=(x, Dec128.finite(0 if n >= 0 else 1, abs(n), 0)),
                        rounding=rounding,
                    )


class OperandTupleSource(TestSource):
    """Explicit operand combinations for exact control over what is tested."""

    kind: OpKind = OpKind.ADD
    rounding_modes: list[RoundingMode] = list(RoundingMode)

    def tuples(self) -> list[tuple[Dec128, ...]]:
        raise NotImplementedError

    def cases(self) -> Iterable[Operation]:
        for operands in self.tuples():
            for r in self.rounding_modes:
                yield Operation(kind=self.kind, operands=operands, rounding=r)


def load_sectioned_file(path: Path) -> list[TestSource]:
    """One source per [op] section of a .d128in file in data/. Each line
    under a section holds the operands of one case, separated by a tab or a
    comma, and # starts a comment. Sections with the same name are joined
    in the order of the file, so a case added at the end of the last one
    keeps the ids of all the others. A section that names no operation is
    skipped with a warning."""
    modes = list(RoundingMode)
    sections: dict[str, list[tuple[Dec128, ...]]] = {}
    current_op: Optional[str] = None

    with open(path) as f:
        for line in f:
            line = line.strip()
            if not line or line.startswith("#"):
                continue

            if line.startswith("[") and line.endswith("]"):
                current_op = line[1:-1].strip()
                if current_op not in sections:
                    sections[current_op] = []
                continue

            if current_op is None:
                continue

            if "#" in line:
                line = line[:line.index("#")].strip()

            if "\t" in line:
                parts = [p.strip() for p in line.split("\t")]
            elif "," in line:
                parts = [p.strip() for p in line.split(",")]
            else:
                parts = [line]

            operands = tuple(Dec128.parse(p) for p in parts if p)
            sections[current_op].append(operands)

    prefix = path.stem.replace("_inputs", "").replace("-", "_")

    sources = []
    for op_name, tuples in sections.items():
        if op_name not in _OPKIND_BY_VALUE:
            print(f"{path}: skipping unknown operation '{op_name}'", file=sys.stderr)
            continue
        kind = _OPKIND_BY_VALUE[op_name]
        source = _SectionSource(
            name=f"{prefix}_{op_name}",
            kind=kind,
            tuples=tuples,
            rounding_modes=modes,
        )
        sources.append(source)

    return sources


class _SectionSource(TestSource):
    """A source backed by pre-parsed operand tuples from a sectioned file."""

    def __init__(self, name: str, kind: OpKind, tuples: list[tuple[Dec128, ...]],
                 rounding_modes: list[RoundingMode]):
        self.name = name
        self._kind = kind
        self._tuples = tuples
        self._rounding_modes = rounding_modes

    def cases(self) -> Iterable[Operation]:
        for operands in self._tuples:
            for r in self._rounding_modes:
                yield Operation(kind=self._kind, operands=operands, rounding=r)


class PerfectSquares(ValueListSource):
    name = "sqrt_perfect_squares"
    kind = OpKind.SQRT

    def values(self) -> list[Dec128]:
        squares = [1, 4, 9, 16, 25, 36, 49, 64, 81, 100,
                   10000, 1000000, 10**16, 10**32]
        result = []
        for sq in squares:
            result.append(Dec128.finite(0, sq, 0))
            for exp in [-2, -4, -10, -34]:
                result.append(Dec128.finite(0, sq, exp))
        return result


class UnderflowBoundary(OperandTupleSource):
    name = "underflow_boundary"
    kind = OpKind.ADD

    def tuples(self) -> list[tuple[Dec128, ...]]:
        return [
            # The largest subnormal plus the smallest one is the smallest normal number.
            (Dec128.finite(0, MIN_NORMAL_COEFF - 1, ETINY),
             Dec128.finite(0, 1, ETINY)),
            # The smallest normal number minus the smallest subnormal is the largest subnormal.
            (Dec128.min_normal(),
             Dec128.finite(1, 1, ETINY)),
        ]


class MinMaxIEEE2019(OperandTupleSource):
    name = "minmax_ieee2019"

    def tuples(self) -> list[tuple[Dec128, ...]]:
        return [
            (Dec128.zero(0), Dec128.zero(1)),
            (Dec128.qnan(), Dec128.finite(0, 42, 0)),
            (Dec128.finite(0, 42, 0), Dec128.qnan()),
            (Dec128.snan(), Dec128.finite(0, 42, 0)),
            (Dec128.finite(0, 42, 0), Dec128.snan()),
            (Dec128.qnan(), Dec128.snan()),
            (Dec128.snan(), Dec128.qnan()),
            (Dec128.qnan(), Dec128.qnan()),
            (Dec128.snan(), Dec128.snan()),
            (Dec128.qnan(payload=1), Dec128.qnan(payload=2)),
            (Dec128.snan(payload=1), Dec128.finite(0, 99, 0)),
        ]

    def cases(self) -> Iterable[Operation]:
        ops = [
            OpKind.MIN, OpKind.MAX, OpKind.MINIMUM, OpKind.MAXIMUM,
            OpKind.MIN_MAG, OpKind.MAX_MAG, OpKind.MINIMUM_MAG, OpKind.MAXIMUM_MAG,
        ]
        for operands in self.tuples():
            for kind in ops:
                for r in self.rounding_modes:
                    yield Operation(kind=kind, operands=operands, rounding=r)


class QuantizeCohort(OperandTupleSource):
    name = "quantize_cohort"
    kind = OpKind.QUANTIZE

    def tuples(self) -> list[tuple[Dec128, ...]]:
        return [
            (Dec128.finite(0, 30, -1), Dec128.finite(0, 1, -2)),
            (Dec128.finite(0, MAX_COEFF, 0), Dec128.finite(0, 1, -1)),
            (Dec128.zero(exponent=0), Dec128.finite(0, 1, -10)),
            (Dec128.finite(0, 1, 0), Dec128.finite(0, 1, ETINY)),
        ]


class OverflowBoundary(OperandTupleSource):
    name = "overflow_boundary"
    kind = OpKind.ADD

    def tuples(self) -> list[tuple[Dec128, ...]]:
        return [
            (Dec128.max_finite(), Dec128.finite(0, 1, EMAX - 33)),
            (Dec128.max_finite(), Dec128.max_finite()),
            (Dec128.max_finite(), Dec128.zero()),
        ]


class CatastrophicCancellation(OperandTupleSource):
    name = "catastrophic_cancellation"
    kind = OpKind.SUBTRACT

    def tuples(self) -> list[tuple[Dec128, ...]]:
        base = 1234567890123456789012345678901234
        return [
            (Dec128.finite(0, base, 0), Dec128.finite(0, base - 1, 0)),
            (Dec128.finite(0, base, 0), Dec128.finite(0, base, 0)),
            (Dec128.finite(0, 10**34 - 1, 0), Dec128.finite(0, 10**34 - 2, 0)),
        ]


# Short values for each operation, whose padded cohort twin, the same number
# with 34 digits, goes through the operation. Each value lies in the domain
# of its operation, so the answer is a number and not a NaN. Only the twin
# is written, because the short form is covered elsewhere.
_COHORT_UNARY: list[tuple[OpKind, list[str]]] = [
    (OpKind.EXP,     ["0.5", "1.5", "2", "3", "0.007", "70"]),
    (OpKind.EXPM1,   ["0.5", "1.5", "2", "0.007", "70"]),
    (OpKind.SINH,    ["0.5", "1.5", "2", "3", "0.007"]),
    (OpKind.COSH,    ["0.5", "1.5", "2", "3"]),
    (OpKind.TANH,    ["0.5", "1.5", "2", "0.007", "70"]),
    (OpKind.SIN,     ["0.5", "1.5", "2", "3", "0.007", "70"]),
    (OpKind.COS,     ["0.5", "1.5", "2", "3", "0.007", "70"]),
    (OpKind.TAN,     ["0.5", "1.5", "2", "0.007", "70"]),
    (OpKind.ATAN,    ["0.5", "1.5", "2", "3", "0.007", "70"]),
    (OpKind.ATANPI,  ["0.5", "1.5", "2", "3", "0.007", "70"]),
    (OpKind.SINPI,   ["0.5", "1.5", "0.25", "0.007"]),
    (OpKind.COSPI,   ["0.5", "1.5", "0.25", "0.007"]),
    (OpKind.ASINH,   ["0.5", "1.5", "2", "0.007", "70"]),
    (OpKind.LN,      ["0.5", "1.5", "2", "3", "0.007", "70"]),
    (OpKind.LOG10,   ["0.5", "1.5", "2", "3", "0.007", "70"]),
    (OpKind.LOG2,    ["0.5", "1.5", "2", "3", "0.007", "70"]),
    (OpKind.LOGP1,   ["0.5", "1.5", "2", "0.007", "70"]),
    (OpKind.SQRT,    ["0.5", "2", "9", "70", "0.007"]),
    (OpKind.ASIN,    ["0.5", "0.25", "0.8", "0.007"]),
    (OpKind.ACOS,    ["0.5", "0.25", "0.8", "0.007"]),
    (OpKind.ASINPI,  ["0.5", "0.25", "0.8", "0.007"]),
    (OpKind.ACOSPI,  ["0.5", "0.25", "0.8", "0.007"]),
    (OpKind.ATANH,   ["0.5", "0.25", "0.8", "0.007"]),
    (OpKind.ACOSH,   ["1.5", "2", "3", "70"]),
]

# Operations that joined after the corpus was first generated. A source
# numbers its cases in one run across all its operations, so these come last in
# every source that lists them, and the ids of the older cases stay as they are.
# The order here is the order their cases have in the corpus, so add to the end.
_ADDED_LATER: tuple = (OpKind.LOG10P1, OpKind.LOG2P1, OpKind.EXP2M1, OpKind.EXP10M1, OpKind.RSQRT)

_COHORT_UNARY_ADDED_LATER: list[tuple[OpKind, list[str]]] = [
    (OpKind.LOG2P1,  ["0.5", "1.5", "2", "0.007", "70"]),
    (OpKind.LOG10P1, ["0.5", "1.5", "2", "0.007", "70"]),
    (OpKind.EXP2M1,  ["0.5", "1.5", "2", "0.007", "70"]),
    (OpKind.EXP10M1, ["0.5", "1.5", "2", "0.007", "70"]),
    (OpKind.RSQRT,   ["0.5", "2", "9", "70", "0.007", "4", "0.25"]),
]

_COHORT_BINARY: list[tuple[OpKind, list[tuple[str, str]]]] = [
    (OpKind.HYPOT,  [("3", "4"), ("0.5", "1.5"), ("2", "70"), ("0.007", "9")]),
    (OpKind.POW,    [("2", "3"), ("0.5", "2"), ("1.5", "4"), ("9", "0.5"), ("3", "0.007")]),
    (OpKind.ATAN2,  [("3", "4"), ("0.5", "1.5"), ("2", "70")]),
    (OpKind.ATAN2PI,[("3", "4"), ("0.5", "1.5"), ("2", "70")]),
]


class CohortPaddedSource(TestSource):
    """Each value of the lists above in its widest cohort member, with the
    coefficient padded to 34 digits. The operation then sees the same number
    written another way, and code that reads the raw exponent instead of the
    value gives itself away."""

    name = "cohort_padded"

    def cases(self) -> Iterable[Operation]:
        for kind, values in _COHORT_UNARY:
            for v in values:
                yield from self._padded(kind, (Dec128.parse(v),))
        for kind, pairs in _COHORT_BINARY:
            for a, b in pairs:
                yield from self._padded(kind, (Dec128.parse(a), Dec128.parse(b)))
        for kind, values in _COHORT_UNARY_ADDED_LATER:
            for v in values:
                yield from self._padded(kind, (Dec128.parse(v),))

    @staticmethod
    def _padded(kind: OpKind, operands: tuple[Dec128, ...]) -> Iterable[Operation]:
        padded = tuple(o.padded_cohort() or o for o in operands)
        if padded == operands:
            return
        # One rounding mode is enough: a representation bug shows up in the
        # value, independent of the rounding direction.
        yield Operation(kind=kind, operands=padded,
                        rounding=RoundingMode.TIES_TO_EVEN)


class InverseTrigSweep(TestSource):
    """Ordinary arguments for asin, acos, atan and their pi versions.

    Special values and edges are covered elsewhere, so this source fills in
    the middle of the domain, where users start. Each group catches a
    different mistake:

    - short fractions: a general path with too few guard digits;
    - irregular and full-width coefficients: a path that counts on a short
      operand;
    - values creeping up on 1: the near-one cutoff, where the curve is
      steep and a fixed working precision runs out of digits;
    - small values: the tiny-x cutoffs, from both sides.

    Every value comes at both signs, because a negative x often takes
    another path."""

    name = "inverse_trig_sweep"

    _BOUNDED_KINDS = (
        OpKind.ASIN, OpKind.ACOS, OpKind.ATAN,
        OpKind.ASINPI, OpKind.ACOSPI, OpKind.ATANPI,
    )
    _UNBOUNDED_KINDS = (OpKind.ATAN, OpKind.ATANPI)

    _PLAIN = (
        "0.1", "0.2", "0.3", "0.4", "0.5", "0.6", "0.7", "0.8", "0.9",
        "0.15", "0.35", "0.55", "0.75", "0.95", "0.03", "0.07",
        "0.91", "0.93", "0.97", "0.99",
    )

    _IRREGULAR = (
        "0.123456789",
        "0.987654321",
        "0.1234567890123456789012345678901234",
        "0.9876543210987654321098765432109876",
        "0.4999999999999999999999999999999999",
        "0.5000000000000000000000000000000001",
        "0.7071067811865475244008443621048490",
        "0.8660254037844386467637231707529362",
    )

    _NEAR_ONE = tuple(
        f"0.{'9' * k}" for k in range(2, 13)
    ) + (
        "0.999997", "0.99999997", "0.999999999483631750",
        "0.9999999999999999999999999999999999",
        "0.99999999999999999999999999999999",
    )

    _SMALL = (
        "1E-3", "1E-6", "1E-9", "1E-12", "1E-15", "1E-16", "1E-17", "1E-18",
        "1E-20", "1E-34", "3E-17", "7E-18", "9.999999999999999E-17",
    )

    # atan and atanPi are the only ones defined past 1, and large arguments
    # send them through the reciprocal identity.
    _LARGE = ("1", "1.5", "2", "10", "1E+6", "1E+17", "1E+34")

    def _bounded_values(self) -> Iterable[str]:
        for group in (self._PLAIN, self._IRREGULAR, self._NEAR_ONE, self._SMALL):
            yield from group

    def cases(self) -> Iterable[Operation]:
        for text in self._bounded_values():
            for sign in ("", "-"):
                v = Dec128.parse(f"{sign}{text}")
                for kind in self._BOUNDED_KINDS:
                    for r in RoundingMode:
                        yield Operation(kind=kind, operands=(v,), rounding=r)

        for text in self._LARGE:
            for sign in ("", "-"):
                v = Dec128.parse(f"{sign}{text}")
                for kind in self._UNBOUNDED_KINDS:
                    for r in RoundingMode:
                        yield Operation(kind=kind, operands=(v,), rounding=r)


class _DomainSweep(TestSource):
    """What the sweeps of ordinary arguments share. A subclass gives the
    values for each operation, and the signs each one takes."""

    values_by_kind: dict = {}
    signs_by_kind: dict = {}

    def cases(self) -> Iterable[Operation]:
        for kind, groups in self.values_by_kind.items():
            signs = self.signs_by_kind.get(kind, ("", "-"))
            for text in groups:
                for sign in signs:
                    v = Dec128.parse(f"{sign}{text}")
                    for r in RoundingMode:
                        yield Operation(kind=kind, operands=(v,), rounding=r)


# Short arguments with a handful of digits.
_PLAIN_FRACTIONS = (
    "0.1", "0.3", "0.5", "0.7", "0.9", "0.25", "0.75", "0.03", "0.97",
)
_PLAIN_MIDDLING = ("1", "1.5", "2", "3", "7", "9.9", "10", "10.1", "20")

# Irregular and full-width coefficients: a path that works for short operands
# can still drop digits once all 34 are in play.
_IRREGULAR = (
    "0.123456789",
    "1.234567890123456789012345678901234",
    "0.9876543210987654321098765432109876",
    "2.718281828459045235360287471352662",
    "0.4999999999999999999999999999999999",
)

# Small arguments, which cross the tiny-x cutoffs from both sides. 1.8E-14
# once caught sinh dropping a term of its series.
_SMALL = (
    "1E-3", "1E-6", "1E-9", "1E-12", "1E-15", "1E-16", "1E-17", "1E-18",
    "1E-20", "1E-34", "3E-17", "7E-18", "1.8E-14", "9.999999999999999E-17",
)

# Arguments closing in on 1 from below, where a logarithm has to fight
# cancellation and atanh runs off to infinity.
_APPROACHING_ONE = tuple(f"0.{'9' * k}" for k in range(2, 13)) + (
    "0.999997", "0.99999997", "0.9999999999999999999999999999999999",
)

# Arguments just above 1, where ln cancels and acosh's sqrt(x^2 - 1) does too.
_JUST_ABOVE_ONE = (
    "1.1", "1.01", "1.001", "1.000001", "1.000000001", "1.000000000001",
    "1.0000000000000001", "1.000000000000000000000000000000001",
)


class ExpLogSweep(_DomainSweep):
    """Ordinary arguments for the exp and log functions:

    - short and irregular arguments, for the middle of the domain;
    - small ones, across the tiny-x cutoffs, where exp comes down to 1 + x
      and logp1 to x;
    - arguments close to 1, where the logarithms cancel;
    - a few large ones for each function, inside its own overflow edge,
      because exp, exp2 and exp10 run out of room at very different x."""

    name = "exp_log_sweep"

    _EXP_SHARED = _PLAIN_FRACTIONS + _PLAIN_MIDDLING + _IRREGULAR + _SMALL
    _LOG_SHARED = (
        _PLAIN_FRACTIONS + _PLAIN_MIDDLING + _IRREGULAR + _SMALL
        + _APPROACHING_ONE + _JUST_ABOVE_ONE
    )

    values_by_kind = {
        OpKind.EXP: _EXP_SHARED + ("100", "700", "14000"),
        OpKind.EXPM1: _EXP_SHARED + ("100", "700", "14000"),
        OpKind.EXP2: _EXP_SHARED + ("100", "1000", "20000"),
        OpKind.EXP10: _EXP_SHARED + ("100", "1000", "6000"),
        OpKind.LN: _LOG_SHARED + ("100", "1E+100", "1E+1000", "9.99E+6144"),
        OpKind.LOG10: _LOG_SHARED + ("100", "1E+100", "1E+1000", "9.99E+6144"),
        OpKind.LOG2: _LOG_SHARED + ("100", "1E+100", "1E+1000", "9.99E+6144"),
        # logp1 takes anything above -1, so the negative side is the
        # interesting half: it is where 1 + x cancels.
        OpKind.LOGP1: _PLAIN_FRACTIONS + _SMALL + _APPROACHING_ONE,
        OpKind.LOG2P1: _PLAIN_FRACTIONS + _SMALL + _APPROACHING_ONE,
        OpKind.LOG10P1: _PLAIN_FRACTIONS + _SMALL + _APPROACHING_ONE,
        OpKind.EXP2M1: _EXP_SHARED + ("100.5", "1000.5", "20000.5"),
        OpKind.EXP10M1: _EXP_SHARED + ("100.5", "1000.5", "6000.5"),
    }

    # The logarithms are undefined at or below zero, and their negative
    # arguments are covered as domain errors by the special-case files.
    signs_by_kind = {
        OpKind.LN: ("",),
        OpKind.LOG10: ("",),
        OpKind.LOG2: ("",),
    }


class HyperbolicSweep(_DomainSweep):
    """
    Ordinary arguments for sinh, cosh, tanh, asinh, acosh and atanh.

    sinh, cosh and tanh change algorithm twice, at the tiny-x cutoff and again
    where they hand over to exp around 10, so the sweep walks both edges as
    well as the middle. asinh behaves like them. acosh only exists from 1
    upward and its sqrt(x^2 - 1) cancels as x approaches 1, which is where the
    digits go. atanh lives inside (-1, 1) and runs off to infinity at the ends,
    so its interesting half is the approach to 1.
    """

    name = "hyperbolic_sweep"

    _REAL_LINE = _PLAIN_FRACTIONS + _PLAIN_MIDDLING + _IRREGULAR + _SMALL

    values_by_kind = {
        OpKind.SINH: _REAL_LINE + ("40", "42", "100", "700", "14000"),
        OpKind.COSH: _REAL_LINE + ("40", "42", "100", "700", "14000"),
        # Between 39 and 40, 1 - tanh(x) falls below the last digit, so these
        # values sit where tanh starts to round to 1.
        OpKind.TANH: _REAL_LINE + ("38.5", "39", "39.5", "39.9", "40", "100", "1000"),
        OpKind.ASINH: _REAL_LINE + ("100", "1E+17", "1E+34", "9.99E+6144"),
        # acosh needs arguments from 1 up, and atanh needs them strictly
        # inside (-1, 1), so each picks the irregular coefficients that land
        # in its own domain. Out-of-domain arguments are covered as domain
        # errors by the special-case files, and mixing them in here would only
        # blur what this sweep is for.
        OpKind.ACOSH: _JUST_ABOVE_ONE + _PLAIN_MIDDLING
        + ("1.234567890123456789012345678901234", "2.718281828459045235360287471352662")
        + ("100", "1E+17", "1E+34", "9.99E+6144"),
        OpKind.ATANH: _PLAIN_FRACTIONS + _SMALL + _APPROACHING_ONE
        + ("0.123456789", "0.9876543210987654321098765432109876",
           "0.4999999999999999999999999999999999"),
    }

    # acosh is undefined below 1, so only the positive side is swept here.
    signs_by_kind = {OpKind.ACOSH: ("",)}


def _offset_literal(base: str, exponent: int, add: bool) -> str:
    """base + 10^-exponent, or base - 10^-exponent, written out in digits,
    so that the tables can say "a hair above 1" instead of spelling it out."""
    with localcontext() as ctx:
        ctx.prec = 45
        delta = Decimal(1).scaleb(-exponent)
        value = Decimal(base) + delta if add else Decimal(base) - delta
        return str(value)


class PowerFamilySweep(TestSource):
    """pow and powr over base and exponent together, and sqrt, cbrt and
    rSqrt over their own values.

    For a power it is the pair that matters: the size of the result is about
    the base's exponent times the exponent, so what overflows, underflows or
    comes out exact depends on both. The pairs are:

    - ordinary bases with ordinary exponents, the middle;
    - bases a hair from 1 with large exponents, where ln(base) cancels and
      the exponent magnifies the error;
    - exponents a hair from zero, where the answer closes on 1;
    - perfect powers, which must come out exact;
    - negative bases, for pow only, since powr starts at zero, with whole
      exponents for the sign rule and fractional ones that are invalid."""

    name = "power_family_sweep"

    _ORDINARY_BASES = (
        "0.1", "0.5", "0.7", "2", "3", "7", "9.9",
        "1.234567890123456789012345678901234",
        "9.876543210987654321098765432109876",
    )
    _ORDINARY_EXPONENTS = (
        "0.5", "0.25", "1.5", "2", "3", "7.25", "-0.5", "-2", "-7.25",
        "0.3333333333333333333333333333333333",
        "2.718281828459045235360287471352662",
    )

    # Bases a hair from 1, where ln(base) cancels, crossed with exponents big
    # enough to magnify whatever that costs.
    _NEAR_ONE_BASES = tuple(
        _offset_literal("1", k, add) for add in (True, False) for k in (3, 10, 17, 25, 33)
    )
    # Large exponents have to stay modest here, and the reason is worth
    # knowing before adding more. The oracle hands Wolfram an exact rational
    # base, and Wolfram evaluates the power exactly before N can ask for a
    # numeric answer, so what costs is a big numerator over a small
    # denominator: power(1.0000000001, 1E+9) sets it building a number with
    # billions of digits, and 1000000.5 is 2000001/2, which is the same work
    # followed by a square root. Both hang the generator. An exponent of a few
    # hundred keeps the exact value a few tens of thousands of digits wide,
    # which is instant, and still magnifies a cancelling ln enough to see.
    # A 34-digit exponent is safe for the opposite reason: its denominator is
    # so large that Wolfram gives up on an exact form and goes numeric.
    _LARGE_EXPONENTS = ("10", "100", "-100", "1000", "-1000")

    # Exponents a hair from zero, where the answer closes on 1.
    _TINY_EXPONENTS = ("1E-3", "1E-10", "1E-20", "1E-33", "-1E-3", "-1E-20", "-1E-33")

    # Pairs whose value is exactly representable, so nothing may be flagged
    # inexact and nothing may drift.
    _EXACT_PAIRS = (
        ("2", "10"), ("10", "3"), ("4", "0.5"), ("8", "0.3333333333333333333333333333333333"),
        ("1000000", "0.5"), ("2", "-3"), ("10", "-5"), ("1.21", "0.5"), ("0.25", "0.5"),
    )

    _NEGATIVE_BASES = ("-2", "-0.5", "-9.876543210987654321098765432109876")
    _NEGATIVE_BASE_EXPONENTS = ("3", "-3", "2", "0.5", "1.5")

    _SQRT_CBRT_VALUES = (
        "0.1", "0.5", "2", "3", "7", "9.9", "100", "1E+6",
        "1.234567890123456789012345678901234",
        "9.876543210987654321098765432109876",
        "1E-6", "1E-20", "1E-33", "1E+33",
        # exact squares and cubes, which must stay exact
        "4", "9", "1024", "0.25", "1.21", "8", "27", "1000", "0.008",
        # the far ends of the format
        "9.999999999999999999999999999999999E+6144", "1E-6176",
        "1.000000000000000000000000000000000E-6143",
    )

    def _pairs(self) -> Iterable[tuple[str, str, bool]]:
        """Yield (base, exponent, baseMayBeNegative) for the two-operand ops."""
        for b in self._ORDINARY_BASES:
            for e in self._ORDINARY_EXPONENTS:
                yield b, e, False
        for b in self._NEAR_ONE_BASES:
            for e in self._LARGE_EXPONENTS:
                yield b, e, False
        for b in self._ORDINARY_BASES[:5]:
            for e in self._TINY_EXPONENTS:
                yield b, e, False
        for b, e in self._EXACT_PAIRS:
            yield b, e, False
        for b in self._NEGATIVE_BASES:
            for e in self._NEGATIVE_BASE_EXPONENTS:
                yield b, e, True

    def cases(self) -> Iterable[Operation]:
        for base, exponent, negativeBase in self._pairs():
            b = Dec128.parse(base)
            e = Dec128.parse(exponent)
            kinds = [OpKind.POW] if negativeBase else [OpKind.POW, OpKind.POWR]
            for kind in kinds:
                for r in RoundingMode:
                    yield Operation(kind=kind, operands=(b, e), rounding=r)

        for text in self._SQRT_CBRT_VALUES:
            v = Dec128.parse(text)
            for r in RoundingMode:
                yield Operation(kind=OpKind.SQRT, operands=(v,), rounding=r)
                yield Operation(kind=OpKind.CBRT, operands=(v,), rounding=r)
            # cbrt also takes a negative x, which sqrt cannot.
            neg = Dec128.parse(f"-{text}")
            for r in RoundingMode:
                yield Operation(kind=OpKind.CBRT, operands=(neg,), rounding=r)

        # rSqrt joined later, so it walks the same values in a loop of its own
        # at the end, which leaves the older ids alone.
        for text in self._SQRT_CBRT_VALUES:
            v = Dec128.parse(text)
            for r in RoundingMode:
                yield Operation(kind=OpKind.RSQRT, operands=(v,), rounding=r)


class TrigSweep(_DomainSweep):
    """Ordinary arguments for sin, cos, tan and their pi versions.

    The poles of the radian functions come from NearPoleConvergentSource,
    and this source fills in the middle. The pi versions have their own
    special points: sinPi is zero at every integer, cosPi at every
    half-integer, and tanPi is zero at the first and has a pole at the
    second. The special-case files sit on those points, and this source
    closes in on them from several decades out.

    Small values cross the tiny-x cutoffs, and the adjusted exponents from
    -38 to -35 get more of them, because sinPi and tanPi switch method
    there.

    For the pi versions, reducing a large x modulo 2 is exact, so their
    large values are whole numbers with a fraction: the whole part must
    drop out cleanly and leave the fraction."""

    name = "trig_sweep"

    _RADIAN_PLAIN = (
        "0.1", "0.3", "0.5", "0.7", "0.9", "0.25", "0.75",
        "1", "1.5", "2", "3", "5", "7", "10",
    )
    _RADIAN_IRREGULAR = (
        "0.123456789",
        "1.234567890123456789012345678901234",
        "0.9876543210987654321098765432109876",
        # π and π/2 to 34 digits, where sin and cos come out tiny from a
        # cancellation rather than from a small argument.
        "3.141592653589793238462643383279503",
        "1.570796326794896619231321691639751",
    )
    _RADIAN_LARGE = ("100", "1E+6", "1E+17", "1E+33")

    # Small arguments crossing the tiny-x cutoffs, with the band from 1E-38
    # to 1E-35 sampled several times over.
    _SMALL = (
        "1E-3", "1E-6", "1E-12", "1E-16", "1E-17", "1E-18", "1E-20", "1E-30",
        "1E-34", "1E-35", "3.5E-36", "9.999999999999999999999999999999999E-36",
        "1E-37", "9.99E-38", "1E-38", "7E-39", "1E-40",
    )

    # Fractions of a half-revolution, which is the pi-scaled functions' own
    # natural middle.
    _PI_PLAIN = (
        "0.1", "0.2", "0.3", "0.4", "0.6", "0.7", "0.8", "0.9",
        "0.125", "0.375", "0.625", "0.875",
        "0.123456789", "0.9876543210987654321098765432109876",
        "0.3333333333333333333333333333333333",
    )

    # Creeping up on an integer, where sinPi is zero and tanPi is too, and on a
    # half-integer, where cosPi is zero and tanPi runs off.
    _PI_NEAR_INTEGER = tuple(
        _offset_literal(base, k, add)
        for base in ("1", "2") for add in (True, False) for k in (1, 6, 17, 25, 33)
    )
    _PI_NEAR_HALF = tuple(
        _offset_literal(base, k, add)
        for base in ("0.5", "1.5") for add in (True, False) for k in (1, 6, 17, 25, 33)
    )

    # Large arguments whose integer part has to reduce away exactly, leaving
    # only the fraction.
    _PI_LARGE = (
        "1000000000000000000000.5",
        "99999999999999999999999999999999.5",
        "1000000000000000000000.25",
        "1E+33",
        "1E+34",
    )

    def __init__(self):
        radians = self._RADIAN_PLAIN + self._RADIAN_IRREGULAR + self._SMALL + self._RADIAN_LARGE
        near = self._PI_NEAR_INTEGER + self._PI_NEAR_HALF
        piscaled = self._PI_PLAIN + self._SMALL + near + self._PI_LARGE
        self.values_by_kind = {
            OpKind.SIN: radians,
            OpKind.COS: radians,
            OpKind.TAN: radians,
            OpKind.SINPI: piscaled,
            OpKind.COSPI: piscaled,
            OpKind.TANPI: piscaled,
        }
        self.signs_by_kind = {}


class TwoArgRatioSweep(TestSource):
    """atan2, atan2Pi and hypot over the ratio of their two arguments.

    For these functions it is the ratio y/x that decides the path, not the
    size of either operand. So the sweep walks the ratio from 1E-34 to
    1E+34, on both sides of 1, with two kinds of coefficients: short ones,
    where the quotient can come out exact, and full-width ones, where it
    never does.

    atan2 gets all four sign combinations, because the sign of x decides
    whether the answer lies near zero or near π. hypot ignores signs, so it
    gets the size of its operands instead, which decides whether a square
    would overflow or underflow."""

    name = "two_arg_ratio_sweep"

    # Powers of ten for the ratio, on both sides of 1 and of the points
    # where atan2 changes method.
    _RATIO_EXPONENTS = (
        -34, -30, -24, -19, -18, -17, -12, -6, -5, -2, -1, 0, 1, 2, 5, 6, 12, 17, 18, 24, 30, 34,
    )

    _SHAPES = (
        ("1", "1"),
        ("3", "7"),
        ("1234567", "9876543"),
        ("1.234567890123456789012345678901234", "9.876543210987654321098765432109876"),
        ("9.999999999999999999999999999999999", "1.000000000000000000000000000000001"),
    )

    def cases(self) -> Iterable[Operation]:
        # x stays near 1 and y carries the ratio, so y/x lands about
        # 10^ratio_exp without either operand drifting out of the format.
        for ratio_exp in self._RATIO_EXPONENTS:
            for yc, xc in self._SHAPES:
                for ySign in ("", "-"):
                    for xSign in ("", "-"):
                        yy = Dec128.parse(f"{ySign}{yc}E{ratio_exp}")
                        xx = Dec128.parse(f"{xSign}{xc}")
                        for kind in (OpKind.ATAN2, OpKind.ATAN2PI):
                            for r in RoundingMode:
                                yield Operation(kind=kind, operands=(yy, xx), rounding=r)
                        # hypot ignores the signs of its arguments, so one
                        # sign pair is enough for this ratio.
                        if ySign == "" and xSign == "":
                            for r in RoundingMode:
                                yield Operation(kind=OpKind.HYPOT, operands=(yy, xx), rounding=r)

        # hypot's own dimension: where the pair sits on the number line, which
        # decides whether squaring either operand would leave the format.
        for mag in (-6100, -3000, -200, 0, 200, 3000, 6100):
            for yc, xc in self._SHAPES[:4]:
                for ratio_exp in (-34, -17, -1, 0, 1, 17, 34):
                    yy = Dec128.parse(f"{yc}E{mag + ratio_exp}")
                    xx = Dec128.parse(f"{xc}E{mag}")
                    for r in RoundingMode:
                        yield Operation(kind=OpKind.HYPOT, operands=(yy, xx), rounding=r)


class NearPoleConvergentSource(TestSource):
    """sin, cos and tan of whole numbers that lie very close to a multiple
    of π/2.

    If p/q is a convergent of the continued fraction of 2/π, then q is close
    to p times π/2. When p is odd, q lies next to an odd multiple of π/2,
    where cos(q) is nearly zero and tan(q) is huge. When p is even, q lies
    next to a multiple of π, where sin(q) is nearly zero. Either way one of
    the three is on a knife edge, and the argument reduction needs many
    digits of π/2 to get it right. Random inputs almost never land there.

    The source takes every such q from 10 up to 10^34, and two values
    with a fraction that lie just as close."""

    name = "near_pole"
    _kinds = (OpKind.SIN, OpKind.COS, OpKind.TAN)

    # 2/π to 132 decimals. A value cut off there still gives the true
    # convergents up to a denominator of about 10^66, far beyond the 10^34
    # we need.
    _TWO_OVER_PI = (
        "636619772367581343075535053490057448137838582961825794990669376235587"
        "190536906140360455211065012343824291370907031832147571647384458"
    )

    # Two 34-digit numbers with a fraction, each within 1E-33 of an odd
    # multiple of π/2, so cos is nearly zero there.
    _WITNESSES = (
        "1043072920988677064537135720540002E-13",
        "3129218762966031193611407161620006E-13",
    )

    def _convergents(self) -> Iterable[str]:
        # The continued fraction of 2/π, from the value above. Only the
        # denominators are needed, so the numerators are not tracked.
        x = Fraction(int(self._TWO_OVER_PI), 10 ** len(self._TWO_OVER_PI))
        km2, km1 = 1, 0
        for _ in range(200):
            a = x.numerator // x.denominator
            k = a * km1 + km2
            if k >= 10 ** 34:
                break
            if k >= 10:
                yield str(k)
            km2, km1 = km1, k
            rem = x - a
            if rem == 0:
                break
            x = 1 / rem

    def cases(self) -> Iterable[Operation]:
        values = list(self._convergents()) + list(self._WITNESSES)
        for s in values:
            v = Dec128.parse(s)
            for kind in self._kinds:
                for r in RoundingMode:
                    yield Operation(kind=kind, operands=(v,), rounding=r)


# A 34-digit coefficient with no pattern in its digits, so that each side
# of a cutoff also gets an ordinary value, and not only all nines or a
# power of ten.
_PI_COEFF = 3141592653589793238462643383279503
_ALL_NINES = 10 ** PRECISION - 1


def _finite_or_none(sign: int, coeff: int, exp: int) -> Optional[Dec128]:
    if not (ETINY <= exp <= EMAX) or not (0 <= coeff <= MAX_COEFF):
        return None
    return Dec128.finite(sign, coeff, exp)


def _decade_cutoff_values(k: int) -> list[Dec128]:
    """Values on both sides of the line between adjusted exponents k and
    k + 1, where the library often switches method:

    - 9.99...9E k, the largest value below the line, and the one just under it;
    - 1E k+1, the smallest value above the line, both short and padded to 34
      digits, because a test for a power of ten may see the two differently;
    - the one just above 1E k+1;
    - a 34-digit value with no pattern in each of the two decades.

    A value outside the format is left out."""
    candidates = [
        (_ALL_NINES, k - 33),
        (_ALL_NINES - 1, k - 33),
        (1, k + 1),
        (10 ** 33, k - 32),
        (10 ** 33 + 1, k - 32),
        (_PI_COEFF, k - 33),
        (_PI_COEFF, k - 32),
    ]
    out = []
    for coeff, exp in candidates:
        v = _finite_or_none(0, coeff, exp)
        if v is not None:
            out.append(v)
    return out


def _value_cutoff_values(text: str) -> list[Dec128]:
    """A cutoff value, and its neighbours at 34 digits.

    The value comes back as written and padded to 34 digits, together with
    the numbers just below and just above it. Below a power of ten the
    spacing is ten times finer, so the number just below is all nines with
    an exponent one lower."""
    v = Dec128.parse(text)
    padded = v.padded_cohort() or v
    coeff, exp = padded.coefficient, padded.exponent
    out = [v]
    if padded is not v:
        out.append(padded)
    if coeff == 10 ** (PRECISION - 1):
        below = _finite_or_none(0, _ALL_NINES, exp - 1)
    else:
        below = _finite_or_none(0, coeff - 1, exp)
    if coeff == _ALL_NINES:
        above = _finite_or_none(0, 10 ** (PRECISION - 1), exp + 1)
    else:
        above = _finite_or_none(0, coeff + 1, exp)
    out.extend(x for x in (below, above) if x is not None)
    return out


def _as_fraction(v: Dec128) -> Fraction:
    f = Fraction(v.coefficient) * Fraction(10) ** v.exponent
    return -f if v.sign else f


# The points where the one-operand functions switch method by the adjusted
# exponent a of x, each as the line between decade k and decade k + 1. Each
# comment writes the switch as the Kotlin code does, so that a change there
# has an obvious row to update here. Rows that came later are in the lists
# further down. Some rows no longer sit on a switch, because the code moved,
# but they stay, so that the case ids after them keep their numbers.
_DECADE_CUTOFFS: dict = {
    # exp: a < -36 rounds to 1 outright. Nothing switches at -15 any more.
    OpKind.EXP: (-37, -15),
    # expm1: a >= 0 goes through exp, and a >= 5 overflows or gives -1.
    # Nothing switches at -18 any more.
    OpKind.EXPM1: (-18, -1, 4),
    # logp1: a < -1 is the polynomial. Nothing switches at -18 or -1 any more.
    OpKind.LOGP1: (-18, -2, -1),
    # log2p1 and log10p1 share logp1's paths, and its rows with them. log10p1
    # also treats a power of ten apart once a passes 34.
    OpKind.LOG2P1: (-18, -2, -1),
    OpKind.LOG10P1: (-18, -2, -1, 34),
    # exp2m1 and exp10m1 pick their path by the size of x * ln(b), so each
    # line of expm1 falls inside a decade of x, and the decade lines on both
    # sides of it are walked. Nothing switches at -19 or -18 any more.
    OpKind.EXP2M1: (-19, -18, -2, -1, 0, 4),
    OpKind.EXP10M1: (-19, -18, -2, -1, 0, 4),
    # ln: the near-one path only looks at a of -1 and 0, so these are the
    # 0.1 and 10 lines.
    OpKind.LN: (-2, 0),
    # log10 and log2 go through ln, so they share its lines. log10 of a power
    # of ten is an exact whole number, and the rows hold 1E k both short and
    # padded, so it sees both forms.
    OpKind.LOG10: (-2, 0, 5),
    OpKind.LOG2: (-2, 0),
    # sin/cos/tan: a < -17 is the tiny path, a < -1 skips reduction, a > 36
    # goes straight to Payne-Hanek.
    OpKind.SIN: (-18, -2, 36),
    OpKind.COS: (-18, -2, 36),
    OpKind.TAN: (-18, -2, 36),
    # atan: a < -17 tiny, a < -12 the series, a < -1 the polynomial, a > 36
    # is π/2. atanPi has the same lines without the tiny one, so nothing
    # switches at -18 for it any more.
    OpKind.ATAN: (-18, -13, -2, 36),
    OpKind.ATANPI: (-18, -2, 36),
    # asin: a < -17 tiny, a < -1 the polynomial. asinPi has no tiny path, so
    # nothing switches at -18 for it any more. acos rounds as π/2 when
    # a < -35, and acosPi as 0.5 when a < -34.
    OpKind.ASIN: (-18, -2),
    OpKind.ASINPI: (-18, -2),
    OpKind.ACOS: (-36, -2),
    OpKind.ACOSPI: (-35, -2),
    # sinh: a < -17 tiny, a < -10 the series, a <= 0 the polynomial, a >= 5
    # overflows before exp is even tried.
    OpKind.SINH: (-18, -11, 0, 4),
    # cosh: a <= 0 is the polynomial, and a >= 5 overflows, as in sinh.
    # Nothing switches at -33 any more.
    OpKind.COSH: (-33, 0, 4),
    # tanh: a < -17 tiny, a <= 0 the ratio, a >= 2 is 1 with a nudge.
    OpKind.TANH: (-18, 0, 1),
    # asinh and atanh: a < -17 tiny, then the polynomial below a == -1, so
    # 0.1 itself takes the general path in both its short and padded forms.
    # acosh only looks near 1 when a is 0. asinh and acosh switch to ln(2x)
    # past a > 17. Nothing switches at -34 for asinh any more.
    OpKind.ASINH: (-34, -2, 17),
    OpKind.ACOSH: (0, 17),
    OpKind.ATANH: (-18, -2),
    # sinPi and tanPi: a <= -39 is π times x. Nothing switches at -18 any
    # more. cosPi rounds to 1 when a < -18.
    OpKind.SINPI: (-39, -18),
    OpKind.TANPI: (-39, -18),
    OpKind.COSPI: (-19,),
}

# Values the code compares x against, each with the numbers just below and
# just above it. Each comment names the switch it probes, and rows that no
# longer sit on one stay for the same reason as in the table above.
_VALUE_CUTOFFS: dict = {
    # ln: the near-one path takes |x - 1| under 0.1. Nothing switches near
    # 1 + 1E-31 any more. ln hands x - 1 on to logp1 when |x - 1| < 1E-12.
    OpKind.LN: (
        "1", "0.9", "1.1",
        "1.0000000000000000000000000000001", "1.000000000000000000000000000000099",
        "1.00000000000000000000000000000001",
        "0.9999999999999999999999999999999", "0.999999999999999999999999999999901",
        "0.99999999999999999999999999999999",
    ),
    # Exact powers of two, including the widest that still fit 34 digits.
    OpKind.LOG2: ("1024", str(2 ** 112), f"{5 ** 48}E-48", "2", "0.5"),
    OpKind.LOG10: ("1", "10"),
    # 2^n is exact for integer n in -48..112.
    OpKind.EXP2: ("112", "113", "-48", "-49"),
    OpKind.EXP10: ("6144", "6145", "-6176", "-6177", "-6143"),
    # logp1: the pole at -1, 10 and 1E+1, which form 1 + x in different
    # ways, and 1E+76, from where it takes ln(x).
    OpKind.LOGP1: ("-0.9999999999999999999999999999999999", "-0.9", "1", "10", "1E+1", "1E+75", "1E+76"),
    # Arguments where 1 + x is a whole power of the base, and their neighbours.
    OpKind.LOG2P1: (
        "-0.9999999999999999999999999999999999", "-0.5", "-0.75", "1", "3", "7",
        str(2 ** 112 - 1), f"-{10 ** 34 - 5 ** 34}E-34", "1E+75", "1E+76",
    ),
    OpKind.LOG10P1: (
        "-0.9999999999999999999999999999999999", "-0.9", "-0.99", "9", "99",
        "9999999999999999999999999999999999", "1E+34", "1E+35", "1E+36", "1E+75", "1E+76",
    ),
    # Whole numbers, where the result is rational: the last exact ones, the
    # first that need rounding, and the ends of the whole-number paths.
    OpKind.EXP2M1: ("1", "3", "112", "113", "250", "251", "-1", "-34", "-35", "-76", "-77", "20413", "20414"),
    OpKind.EXP10M1: ("1", "2", "34", "35", "36", "37", "6144", "6145", "-1", "-34", "-35", "-36", "-37"),
    # Arguments whose reciprocal root ends. rSqrt(2^2d) is 5^d over 10^d,
    # which is exact up to d = 48. At d = 49 and 50, 5^d has 35 digits and
    # ends in 5, so the result lies exactly halfway between two neighbours.
    # Some values have an even and some an odd exponent, because rSqrt
    # halves it.
    OpKind.RSQRT: (
        "1", "4", "0.25", "1E+2", "1E+1", "1E-2", "1E-1", "625", "6.25",
        str(2 ** 96), str(2 ** 98), str(2 ** 100), f"{2 ** 100}E-1", str(2 ** 102), str(2 ** 112),
        str(5 ** 48),
    ),
    # The reciprocal switch at |x| = 1.
    OpKind.ATAN: ("1",),
    OpKind.ATANPI: ("1",),
    # The near-one path wants 1 - x under 1E-9, and 0.999999999 sits
    # exactly on that line.
    OpKind.ASIN: ("1", "0.999999999"),
    OpKind.ACOS: ("1", "0.999999999"),
    OpKind.ASINPI: ("1", "0.999999999"),
    OpKind.ACOSPI: ("1", "0.999999999"),
    # acosh takes x - 1 under 0.1 to the polynomial.
    OpKind.ACOSH: ("1", "1.1"),
    OpKind.ATANH: ("1",),
    # sinPi peaks at a half-integer, and the near-peak path wants 0.5 - x
    # under 1E-18, so 0.49999999999999999 sits a decade off that line. The
    # reduction modulo 2 sends 10 and 1E+1 different ways, by their exponent.
    OpKind.SINPI: ("0.5", "0.49999999999999999", "1", "1.5", "2", "2.5", "10", "1E+1"),
    OpKind.COSPI: ("0.5", "1", "1.5", "2", "2.5", "10", "1E+1"),
    OpKind.TANPI: ("0.5", "1", "1.5", "2", "2.5", "10", "1E+1"),
    # sinh, cosh and tanh go through exp from 10 on.
    OpKind.TANH: ("10",),
    OpKind.SINH: ("10",),
    OpKind.COSH: ("10",),
}

def _first_at_or_above_over_ln(base: int, k: int) -> str:
    """The smallest 34-digit value at or above 10^k / ln(base)."""
    with localcontext() as ctx:
        ctx.prec = 60
        line = Decimal(10) ** k / Decimal(base).ln()
        ctx.prec = PRECISION
        ctx.rounding = ROUND_CEILING
        return str(+line)


# Rows found missing after the cutoff cases were first generated. They come
# after the two tables above and the first two-argument rows, so that the
# cases before them keep their ids. Each entry is (operation, decade
# cutoffs, value cutoffs), read as in the two tables above.
_CUTOFFS_ADDED_LATER: list[tuple[OpKind, tuple, tuple]] = [
    # exp: a >= 5 overflows, or underflows, before anything is computed.
    (OpKind.EXP, (4,), ()),
    # expm1 and logp1: a < -36 gives x itself, or its neighbour.
    (OpKind.EXPM1, (-37,), ()),
    (OpKind.LOGP1, (-37,), ()),
    # exp2m1 and exp10m1 choose their path by y = x * ln(b): the series below
    # 1E-12, exp from 1 on, and overflow or -1 from 1E+5 on. In x these lines
    # sit at 10^k / ln(b), inside a decade, so the decade rows miss them.
    # Nothing switches at 10^-17 / ln(b) any more.
    (OpKind.EXP2M1, (), tuple(_first_at_or_above_over_ln(2, k) for k in (-17, 0, 5))),
    (OpKind.EXP10M1, (), tuple(_first_at_or_above_over_ln(10, k) for k in (-17, 0, 5))),
    # log2p1 and log10p1 only look for an exact result when x has no positive
    # exponent, and they form 1 + x differently on the two sides.
    (OpKind.LOG2P1, (), ("10", "1E+1")),
    (OpKind.LOG10P1, (), ("10", "1E+1")),
    # ln: these rows walk the old line at 1E-17, where nothing switches any
    # more.
    (OpKind.LN, (), ("1.00000000000000001", "0.99999999999999999")),
    # log10 and log2 take ln's near-one path for 0.9 < x < 1.1.
    (OpKind.LOG10, (), ("0.9", "1.1")),
    (OpKind.LOG2, (), ("0.9", "1.1")),
]

# Rows found missing after the two-argument rows of
# _two_arg_cutoff_pairs_added_later. They come after those, so that every
# case before them keeps its id.
_CUTOFFS_ADDED_LAST: list[tuple[OpKind, tuple, tuple]] = [
    # asin: a < -12 is the series, as in atan.
    (OpKind.ASIN, (-13,), ()),
    # sin, tan, asinh and atanh: a < -12 is the series, and for tanh a < -10.
    (OpKind.SIN, (-13,), ()),
    (OpKind.TAN, (-13,), ()),
    (OpKind.TANH, (-11,), ()),
    (OpKind.ASINH, (-13,), ()),
    (OpKind.ATANH, (-13,), ()),
    # cosh and asinh: a < -17 is tiny, as in sinh, tanh and atanh.
    (OpKind.COSH, (-18,), ()),
    (OpKind.ASINH, (-18,), ()),
    # exp: nothing switches at -18 any more.
    (OpKind.EXP, (-18,), ()),
    # cos and cosh: a < -10 is the series between bounds, as in sinh.
    (OpKind.COS, (-11,), ()),
    (OpKind.COSH, (-11,), ()),
    # acosh: below x - 1 = 1E-9 it takes the root in decimal and adds up the
    # series, and from there on it uses the polynomial.
    (OpKind.ACOSH, (), ("1.000000001",)),
    # sinPi: the near-peak path takes 0.5 - x under 1E-18, so
    # 0.499999999999999999 is the last value that misses it.
    (OpKind.SINPI, (), ("0.499999999999999999",)),
]

# The series lines that moved from 1E-17 to 1E-12. They come after every other
# row, the two-argument ones included, so that the cases before them keep
# their ids. Each entry is read as in _CUTOFFS_ADDED_LATER.
_CUTOFFS_MOVED_TO_1E_MINUS_12: list[tuple[OpKind, tuple, tuple]] = [
    # exp, expm1, logp1, log2p1 and log10p1: a <= -13 is the series.
    (OpKind.EXP, (-13,), ()),
    (OpKind.EXPM1, (-13,), ()),
    (OpKind.LOGP1, (-13,), ()),
    (OpKind.LOG2P1, (-13,), ()),
    (OpKind.LOG10P1, (-13,), ()),
    # exp2m1 and exp10m1: the series below y = x * ln(b) = 1E-12.
    (OpKind.EXP2M1, (), (_first_at_or_above_over_ln(2, -12),)),
    (OpKind.EXP10M1, (), (_first_at_or_above_over_ln(10, -12),)),
    # ln hands x - 1 on to logp1 when |x - 1| < 1E-12.
    (OpKind.LN, (), ("1.000000000001", "0.999999999999")),
    # sinPi and tanPi: a <= -13 is the small-angle series. asinPi and atanPi:
    # a < -12 is the series.
    (OpKind.SINPI, (-13,), ()),
    (OpKind.TANPI, (-13,), ()),
    (OpKind.ASINPI, (-13,), ()),
    (OpKind.ATANPI, (-13,), ()),
]

_POSITIVE_ONLY = {OpKind.LN, OpKind.LOG10, OpKind.LOG2, OpKind.ACOSH, OpKind.RSQRT}

# Domain limits, so the generator does not spend oracle time on NaN rows the
# special-value matrix already has.
_DOMAIN: dict = {
    OpKind.ASIN: lambda f: abs(f) <= 1,
    OpKind.ACOS: lambda f: abs(f) <= 1,
    OpKind.ASINPI: lambda f: abs(f) <= 1,
    OpKind.ACOSPI: lambda f: abs(f) <= 1,
    OpKind.ATANH: lambda f: abs(f) <= 1,
    OpKind.ACOSH: lambda f: f >= 1,
    OpKind.LOGP1: lambda f: f >= -1,
    OpKind.LOG2P1: lambda f: f >= -1,
    OpKind.LOG10P1: lambda f: f >= -1,
}


def _pair(a: str, b: str) -> tuple[Dec128, Dec128]:
    return Dec128.parse(a), Dec128.parse(b)


def _ratio_pairs(kind: OpKind, k: int) -> list[tuple[Dec128, Dec128]]:
    """(y, x) pairs whose ratio lies on both sides of the line between ratio
    decades k and k + 1. With x = 1 the ratio is y itself, x = 3 makes the
    division do some work, and both signs of x reach the paths that only
    one of them takes."""
    ys_over_one = _decade_cutoff_values(k)
    pairs = []
    for sx in ("", "-"):
        x1 = Dec128.parse(f"{sx}1")
        for y in ys_over_one:
            pairs.append((y, x1))
        x3 = Dec128.parse(f"{sx}3")
        for y in (f"3E{k:+d}", f"3E{k + 1:+d}", f"2.999999999999999999999999999999999E{k:+d}",
                  f"3.000000000000000000000000000000001E{k:+d}"):
            pairs.append((Dec128.parse(y), x3))
    return pairs


def _two_arg_cutoff_pairs() -> dict:
    """Operand pairs for the two-argument cutoffs."""
    pairs: dict = {}

    # atan2 splits on the ratio decade: > 36 is π/2, and > -7 the general
    # path. Nothing switches at -20 any more. The lines at 1E-35 and 1E-36
    # are in _two_arg_cutoff_pairs_added_last.
    pairs[OpKind.ATAN2] = [p for k in (-20, -7, 36) for p in _ratio_pairs(OpKind.ATAN2, k)]
    # atan2Pi: a ratio < -6 against a positive x is the series. Nothing
    # switches at -18, 17 or 36 any more. The lines at 1E-34 and 1E+35 are
    # in _two_arg_cutoff_pairs_added_last.
    pairs[OpKind.ATAN2PI] = [p for k in (-18, -7, 17, 36) for p in _ratio_pairs(OpKind.ATAN2PI, k)]

    # hypot returns the larger leg once the decades differ by more than 36,
    # and its exact path has to notice when the root has 35 or 36 digits. The
    # 3-4-5 triples scale by m: 5m with 34 digits is exact, 5m with 35 digits
    # and an odd last digit must round, and a trailing zero on the legs makes
    # a 36-digit root that re-grades back to 34.
    m_exact = 2 * 10 ** 32
    m_odd = 2 * 10 ** 33 + 1
    pairs[OpKind.HYPOT] = [
        _pair("1", "1E+36"), _pair("1", "1E+37"),
        _pair("1", "9.999999999999999999999999999999999E+36"),
        _pair("1.000000000000000000000000000000001", "1E+37"),
        _pair("1.000000000000000000000000000000001", "1E+36"),
        _pair(str(3 * m_exact), str(4 * m_exact)),
        _pair(str(3 * m_odd), str(4 * m_odd)),
        _pair(f"{3 * m_odd}E+1", f"{4 * m_odd}E+1"),
        _pair(f"{3 * m_exact}E-30", f"{4 * m_exact}E-30"),
    ]

    # pow: a base between 0.1 and 10 with an exponent above 1000 gets a
    # quick estimate in log10, to see whether the result overflows. A
    # negative base gets its sign from whether the exponent is odd or even,
    # also when the exponent is huge: 999...9 is odd and 1E+18 is even. These
    # overflow or underflow, so the oracle decides them itself, without
    # asking Wolfram. A fraction p/q can land on an exact root. And 1 to any
    # power is 1, while the number just above 1 isn't.
    #
    # Nothing switches at 100 or 101 any more, here or for pown.
    full = "1.234567890123456789012345678901234"
    pairs[OpKind.POW] = [
        *(_pair(full, n) for n in ("100", "101", "-100", "-101")),
        *(_pair(b, n) for b in ("0.5", "5", "9.999999999999999999999999999999999") for n in ("1000", "1001")),
        *(_pair(b, n) for b in ("-1.5", "-0.5")
          for n in ("1E+18", "1E+19", "999999999999999999", "1000000000000000000")),
        _pair("4", "0.5"), _pair("4", "0.5000000000000000000000000000000001"), _pair("8", "0.3333333333333333333333333333333333"),
        _pair("1", "1E+5"), _pair("1.000000000000000000000000000000001", "1E+5"),
    ]
    pairs[OpKind.POWN] = [
        *(_pair(full, n) for n in ("101", "-101", "1001", "-1001")),
        *(_pair(b, n) for b in ("0.5", "5", "9.999999999999999999999999999999999") for n in ("1000", "1001")),
    ]

    # compound switches on the adjusted exponent of n*x: at -36 or below it
    # rounds to 1, and at -18 or below it sums the binomial series. nDigits(n)
    # is 3 for n = 100 and 1 for n = 7, so the lines in x sit at -39/-21 and
    # -37/-19. When 1 + x is exact, compound hands it to pown, and otherwise
    # it uses repeated squaring at 76 digits. From 1E+76 on, the + 1 falls
    # below those 76 digits.
    pairs[OpKind.COMPOUND] = [
        *((x, Dec128.parse("100")) for k in (-39, -21) for x in _decade_cutoff_values(k)),
        *((x, Dec128.parse("7")) for k in (-37, -19) for x in _decade_cutoff_values(k)),
        _pair("0.5", "7"), _pair("0.5000000000000000000000000000000001", "7"),
        _pair("10", "5"), _pair("1E+1", "5"), _pair("1E+75", "2"), _pair("1E+76", "2"),
    ]

    # rootn and cbrt check a candidate root exactly, so a perfect power and
    # the numbers next to it take different paths.
    pairs[OpKind.ROOTN] = [
        _pair("27", "3"), _pair("27.00000000000000000000000000000001", "3"), _pair("26.99999999999999999999999999999999", "3"),
        _pair("8E+3", "3"), _pair("1E+33", "3"), _pair("1E+34", "3"), _pair("1024", "10"), _pair("1024", "-10"),
        _pair(str(2 ** 112), "112"), _pair(str(2 ** 112), "56"), _pair(str(2 ** 112), "113"),
    ]
    return pairs


def _two_arg_cutoff_pairs_added_later() -> dict:
    """Operand pairs for the two-argument cutoffs found missing later. They
    come after _CUTOFFS_ADDED_LATER, so that the cases before them keep
    their ids."""
    pairs: dict = {}

    # pow uses repeated squaring for a whole exponent that fits in an Int, and
    # exp(y * ln(x)) above that. The cases on both sides of that line need a
    # base next to 1, so that the result stays finite, and then the exact
    # power that Wolfram computes first has billions of digits. So those
    # cases are in PowerTest.kt instead, with results from mpmath.

    # pow and pown take a shortcut for an exact whole power of at most 35
    # digits, and only up to n = 116, because 2^117 already has 36. Each pair
    # has a power that takes the shortcut and one that just misses it. 5^50
    # has 35 digits and ends in 5, so it lies exactly halfway between two
    # numbers of 34 digits, and so does 2^-50, which is 5^50 * 10^-50.
    whole = (("2", "116"), ("2", "117"), ("5", "50"), ("5", "51"),
             ("2", "-50"), ("2", "-51"), ("5", "-116"), ("5", "-117"))

    # For y = p/q, pow's shortcut takes q up to 112 and p from -116 to 116.
    # (2^100)^0.01 = 2 has the largest q that can give an exact result.
    # 32^23.2 = 2^116 and 3125^-23.2 = 5^-116 are on the limit of p, and
    # 32^23.4 and 3125^-23.4 just past it. 625^12.5 = 5^50 lies halfway again,
    # and 625^12.75 = 5^51 has one digit too many.
    fraction = ((str(2 ** 100), "0.01"), (str(2 ** 100), "-0.01"),
                ("32", "23.2"), ("32", "23.4"), ("3125", "-23.2"), ("3125", "-23.4"),
                ("625", "12.5"), ("625", "12.75"))

    pairs[OpKind.POW] = [_pair(x, y) for x, y in whole + fraction]
    pairs[OpKind.POWN] = [_pair(x, n) for x, n in whole]
    return pairs


def _two_arg_cutoff_pairs_added_last() -> dict:
    """Operand pairs for the two-argument cutoffs found missing after
    _CUTOFFS_ADDED_LAST. They come after those rows, so that every case
    before them keeps its id."""
    pairs: dict = {}

    # atan2 with a positive x adds up the series from a ratio of 1E-35 on.
    # Below that it rounds the quotient itself, and only needs to know
    # whether the true value lies above or below it. With a negative x it
    # takes the general path down to a ratio of 1E-36, and below that the
    # result is π.
    pairs[OpKind.ATAN2] = [p for k in (-36, -37) for p in _ratio_pairs(OpKind.ATAN2, k)]
    # atan2Pi is 1 with a nudge once |x| is more than 34 decades above |y|
    # and x is negative, and 0.5 with a nudge once |y| is more than 34
    # decades above |x|.
    pairs[OpKind.ATAN2PI] = [p for k in (-35, 34) for p in _ratio_pairs(OpKind.ATAN2PI, k)]
    return pairs


class DispatchCutoffSource(TestSource):
    """Arguments on both sides of every point where a transcendental switches
    method, read off the tables above.

    Each function picks its path from the adjusted exponent of x, or by
    comparing x with a fixed value, and the paths carry different numbers
    of guard digits. A switch that sits a decade off shows up at the last
    value one path takes and the first value the next one takes, so those
    are the values this source tries. Two-argument operations get pairs on
    both sides of their lines."""

    name = "cutoff"

    def _unary_cases(self, kind, decades, texts) -> Iterable[Operation]:
        values: list[Dec128] = []
        for k in decades:
            values.extend(_decade_cutoff_values(k))
        for text in texts:
            values.extend(_value_cutoff_values(text))
        signs = (0,) if kind in _POSITIVE_ONLY else (0, 1)
        in_domain = _DOMAIN.get(kind, lambda f: True)
        seen = set()
        for v in values:
            for sign in signs:
                sv = Dec128.finite(sign, v.coefficient, v.exponent)
                key = (sign, sv.coefficient, sv.exponent)
                if key in seen or not in_domain(_as_fraction(sv)):
                    continue
                seen.add(key)
                for r in RoundingMode:
                    yield Operation(kind=kind, operands=(sv,), rounding=r)

    def _unary(self, kinds) -> Iterable[Operation]:
        for kind in kinds:
            yield from self._unary_cases(kind, _DECADE_CUTOFFS.get(kind, ()), _VALUE_CUTOFFS.get(kind, ()))

    def _binary(self, pairs_by_kind: dict) -> Iterable[Operation]:
        for kind, pairs in pairs_by_kind.items():
            for a, b in pairs:
                for r in RoundingMode:
                    yield Operation(kind=kind, operands=(a, b), rounding=r)

    def cases(self) -> Iterable[Operation]:
        # Each group comes after everything that was there before it, so
        # that the ids of the older cases stay as they are.
        kinds = sorted(set(_DECADE_CUTOFFS) | set(_VALUE_CUTOFFS), key=lambda k: k.name)
        yield from self._unary([k for k in kinds if k not in _ADDED_LATER])
        yield from self._binary(_two_arg_cutoff_pairs())
        yield from self._unary([k for k in _ADDED_LATER if k in kinds])
        for kind, decades, texts in _CUTOFFS_ADDED_LATER:
            yield from self._unary_cases(kind, decades, texts)
        yield from self._binary(_two_arg_cutoff_pairs_added_later())
        for kind, decades, texts in _CUTOFFS_ADDED_LAST:
            yield from self._unary_cases(kind, decades, texts)
        yield from self._binary(_two_arg_cutoff_pairs_added_last())
        for kind, decades, texts in _CUTOFFS_MOVED_TO_1E_MINUS_12:
            yield from self._unary_cases(kind, decades, texts)


# The decades a magnitude sweep visits: every one around the working range,
# then wider steps out to the format's edges, where most functions have long
# since saturated and the engine decides without the oracle.
_SWEEP_DECADES: tuple = tuple(range(-40, 41)) + tuple(
    s * d for d in (50, 60, 70, 80, 90, 100, 200, 500, 1000, 2000, 5000) for s in (1, -1)
) + (6144, -6143, -6150, -6176)


def _sweep_coefficient(seed: int, digits: int) -> int:
    """A fixed pseudo-random coefficient with [digits] digits and a nonzero last one.

    A linear congruential step on the seed, so the value is reproducible from
    the operation and decade alone and carries no pattern the code could
    happen to like, unlike all nines or a power of ten.
    """
    state = (seed * 6364136223846793005 + 1442695040888963407) % 2 ** 64
    coeff = 0
    for _ in range(digits):
        state = (state * 6364136223846793005 + 1442695040888963407) % 2 ** 64
        coeff = coeff * 10 + (state >> 33) % 10
    lo = 10 ** (digits - 1)
    if coeff < lo:
        coeff += lo
    if coeff % 10 == 0:
        coeff += 1
    return coeff


class MagnitudeSweep(TestSource):
    """One full-width argument per decade, for every one-operand
    transcendental.

    The other sources visit fixed exponents, the middle of each domain and
    the switch points, which leaves decades that no case touches. A method
    that loses a digit per decade only shows there, as a slow drift. So
    each operation walks every decade from 1E-40 to 1E+40, and then wider
    steps out to the edges of the format, with a pseudo-random 34-digit
    coefficient per decade (fewer digits where the subnormals run out of
    room). Both signs come where the domain allows, in roundTiesToEven,
    roundTowardPositive and roundTowardNegative."""

    name = "magnitude"
    _kinds = (
        OpKind.EXP, OpKind.EXPM1, OpKind.EXP2, OpKind.EXP10,
        OpKind.LN, OpKind.LOGP1, OpKind.LOG10, OpKind.LOG2,
        OpKind.SIN, OpKind.COS, OpKind.TAN, OpKind.ASIN, OpKind.ACOS, OpKind.ATAN,
        OpKind.SINH, OpKind.COSH, OpKind.TANH, OpKind.ASINH, OpKind.ACOSH, OpKind.ATANH,
        OpKind.SINPI, OpKind.COSPI, OpKind.TANPI, OpKind.ASINPI, OpKind.ACOSPI, OpKind.ATANPI,
        OpKind.SQRT, OpKind.CBRT,
        OpKind.LOG2P1, OpKind.LOG10P1, OpKind.EXP2M1, OpKind.EXP10M1,
        OpKind.RSQRT,
    )
    _modes = (RoundingMode.TIES_TO_EVEN, RoundingMode.TOWARD_POSITIVE, RoundingMode.TOWARD_NEGATIVE)

    def cases(self) -> Iterable[Operation]:
        for index, kind in enumerate(self._kinds):
            signs = (0,) if kind in _POSITIVE_ONLY or kind == OpKind.SQRT else (0, 1)
            in_domain = _DOMAIN.get(kind, lambda f: True)
            for a in _SWEEP_DECADES:
                digits = min(PRECISION, a - ETINY + 1)
                coeff = _sweep_coefficient(index * 100003 + a, digits)
                v = _finite_or_none(0, coeff, a - digits + 1)
                if v is None:
                    continue
                for sign in signs:
                    sv = Dec128.finite(sign, v.coefficient, v.exponent)
                    if not in_domain(_as_fraction(sv)):
                        continue
                    for r in self._modes:
                        yield Operation(kind=kind, operands=(sv,), rounding=r)


# Bases for compound, pown and rootn well inside the small decades, paired
# with n in the hundreds and thousands, so that n*x is small but far from
# negligible, as in (1 + 1.2E-10)^6000. The bases of IntExponentSource sit
# near 1 or at the edges of the format, and miss this. The padded values
# give tiny numbers whose 34-digit coefficient ends in zeros.
_STRATIFIED_BASES: tuple = (
    "1.234567890123456789012345678901234E-2",
    "1.234567890123456789012345678901234E-5",
    "1.234567890123456789012345678901234E-10",
    "1.234567890123456789012345678901234E-20",
    "1.234567890123456789012345678901234E-30",
    "9.876543210987654321098765432109876E-3",
    "9.876543210987654321098765432109876E-12",
)
_STRATIFIED_PADDED: tuple = ("1E-45", "1E-20", "7E-35", "3E-8")
_STRATIFIED_EXPONENTS: tuple = (200, 500, 1000, 2000, 6000, -200, -500, -1000, -2000, -6000)


def stratified_int_exponent_sources() -> list:
    """One IntExponentSource each for compound, pown and rootn, over the
    bases above at both signs."""
    reps = []
    for text in _STRATIFIED_BASES:
        v = Dec128.parse(text)
        reps.append(v)
        reps.append(Dec128.finite(1, v.coefficient, v.exponent))
    for text in _STRATIFIED_PADDED:
        v = Dec128.parse(text).padded_cohort()
        reps.append(v)
        reps.append(Dec128.finite(1, v.coefficient, v.exponent))
    out = []
    for kind in (OpKind.COMPOUND, OpKind.POWN, OpKind.ROOTN):
        src = IntExponentSource(kind, representatives=reps, exponents=list(_STRATIFIED_EXPONENTS))
        src.name = f"stratified_{kind.value}"
        out.append(src)
    return out
