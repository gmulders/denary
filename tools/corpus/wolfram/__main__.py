"""
CLI entry point: uv run python -m tools.corpus.wolfram [--operation <op>]

Runs all registered test sources through the Wolfram oracle pipeline and
writes .d128test format to stdout. Progress goes to stderr.
"""

from __future__ import annotations

import argparse
import sys

from pathlib import Path

from .model import OpKind, Dec128, RoundingMode
from .sources import (
    SpecialValueMatrix,
    PrecisionBoundaryMatrix,
    IntExponentSource,
    PerfectSquares,
    UnderflowBoundary,
    MinMaxIEEE2019,
    QuantizeCohort,
    OverflowBoundary,
    CatastrophicCancellation,
    RoundToIntegralSource,
    CohortPaddedSource,
    TopOfDecadeBoundaryMatrix,
    NearPoleConvergentSource,
    DispatchCutoffSource,
    MagnitudeSweep,
    stratified_int_exponent_sources,
    InverseTrigSweep,
    ExpLogSweep,
    HyperbolicSweep,
    TwoArgRatioSweep,
    TrigSweep,
    PowerFamilySweep,
    load_sectioned_file,
)

# For these functions denary picks its method by the exponent of x, as for
# a tiny x. Such a cutoff falls between 9.99...9E+k and 1E+(k+1), so besides
# the bottom of each decade, which PrecisionBoundaryMatrix gives every op,
# these also get the top.
_TOP_OF_DECADE_OPS = [
    OpKind.EXP, OpKind.EXPM1, OpKind.EXP2, OpKind.EXP10,
    OpKind.LN, OpKind.LOGP1, OpKind.LOG10, OpKind.LOG2,
    OpKind.LOG2P1, OpKind.LOG10P1, OpKind.EXP2M1, OpKind.EXP10M1,
    OpKind.SIN, OpKind.COS, OpKind.TAN,
    OpKind.ASIN, OpKind.ACOS, OpKind.ATAN,
    OpKind.SINH, OpKind.COSH, OpKind.TANH,
    OpKind.ASINH, OpKind.ACOSH, OpKind.ATANH,
    OpKind.SINPI, OpKind.COSPI, OpKind.TANPI,
    OpKind.ASINPI, OpKind.ACOSPI, OpKind.ATANPI,
    OpKind.SQRT,
    OpKind.RSQRT,
]

_INT_EXPONENT_OPS = (OpKind.COMPOUND, OpKind.POWN, OpKind.ROOTN)

# The matrices pair decimals with decimals, but compound, pown and rootn take
# a whole number, so IntExponentSource covers those.
_SKIP_MATRIX = set(_INT_EXPONENT_OPS)

# Over three operands the precision matrix would give fma 275,128 cases, as
# many as the whole corpus.
_SKIP_PRECISION_MATRIX = {OpKind.FMA}

MATRIX_OPS = [op for op in OpKind if op not in _SKIP_MATRIX]

# denary has neither the GDA rounding modes nor divideint, so their cases
# are not written. The sources still produce them, and they are held back
# only just before the oracle runs, so that leaving them out does not change
# the numbers of the other cases.
_NOT_IN_DENARY_MODES = {RoundingMode.TIES_TO_ZERO, RoundingMode.AWAY_FROM_ZERO}
_NOT_IN_DENARY_OPS = {OpKind.DIVIDEINT}


def _in_denary(case) -> bool:
    op = case.operation
    return op.kind not in _NOT_IN_DENARY_OPS and op.rounding not in _NOT_IN_DENARY_MODES


def gather_sources():
    """Build the list of test sources."""
    sources = []

    for op in MATRIX_OPS:
        sources.append(SpecialValueMatrix(op))
    for op in MATRIX_OPS:
        if op not in _SKIP_PRECISION_MATRIX:
            sources.append(PrecisionBoundaryMatrix(op))
    for op in _INT_EXPONENT_OPS:
        sources.append(IntExponentSource(op))
    # Squares and cubes far down the range, so that some roots come out exact.
    rootn_extreme = IntExponentSource(
        OpKind.ROOTN,
        representatives=[
            Dec128.finite(0, 4, -6000),
            Dec128.finite(0, 25, -100),
            Dec128.finite(0, 8, -300),
            Dec128.finite(0, 27, -300),
            Dec128.finite(0, 4, -6176),
        ],
        exponents=[-2, 2, -3, 3],
    )
    rootn_extreme.name = "rootn_extreme"
    sources.append(rootn_extreme)
    sources.append(PerfectSquares())
    sources.append(UnderflowBoundary())
    sources.append(MinMaxIEEE2019())
    sources.append(QuantizeCohort())
    sources.append(OverflowBoundary())
    sources.append(CatastrophicCancellation())
    sources.append(RoundToIntegralSource())
    sources.append(CohortPaddedSource())
    sources.append(NearPoleConvergentSource())
    sources.append(InverseTrigSweep())
    sources.append(ExpLogSweep())
    sources.append(HyperbolicSweep())
    sources.append(TwoArgRatioSweep())
    sources.append(TrigSweep())
    sources.append(PowerFamilySweep())
    sources.append(DispatchCutoffSource())
    sources.append(MagnitudeSweep())
    sources.extend(stratified_int_exponent_sources())
    for op in _TOP_OF_DECADE_OPS:
        sources.append(TopOfDecadeBoundaryMatrix(op))
    data_dir = Path(__file__).resolve().parent / "data"
    for input_file in sorted(data_dir.glob("*.d128in")):
        for source in load_sectioned_file(input_file):
            sources.append(source)

    return sources


def main():
    from .oracle import WolframOracle
    from .wolfram_backend import WolframBackend
    from .writer import write_header, write_test

    parser = argparse.ArgumentParser(
        description="Decimal128 test corpus generator (Wolfram oracle)"
    )
    parser.add_argument(
        "--operation", "-o",
        type=str,
        default=None,
        help="Filter output to a single operation (e.g. 'add', 'sqrt')",
    )
    args = parser.parse_args()

    op_filter = None
    if args.operation:
        try:
            op_filter = OpKind(args.operation)
        except ValueError:
            valid = ", ".join(op.value for op in OpKind)
            print(f"Unknown operation '{args.operation}'. Valid: {valid}",
                  file=sys.stderr)
            sys.exit(1)

    print("Initializing Wolfram oracle...", file=sys.stderr)
    backend = WolframBackend()
    oracle = WolframOracle(backend=backend)

    all_cases = []
    for source in gather_sources():
        all_cases.extend(source.generate())
    all_cases = [c for c in all_cases if _in_denary(c)]

    if op_filter:
        all_cases = [c for c in all_cases if c.operation.kind == op_filter]

    total = len(all_cases)
    print(f"Processing {total} cases with Wolfram oracle...", file=sys.stderr)

    write_header(sys.stdout)
    success = 0
    errors = 0

    for i, case in enumerate(all_cases):
        done = i + 1
        eval_result = oracle.evaluate(case.operation)
        if eval_result is not None:
            result, annotations = eval_result
            write_test(
                sys.stdout,
                test_id=case.id,
                op=case.operation.kind,
                rounding=case.operation.rounding,
                operands=case.operation.operands,
                result=result.value,
                signals=result.signals,
                annotations=annotations,
            )
            success += 1
        else:
            errors += 1

        print(
            f"  {done}/{total} ({100*done//total}%) {case.id} "
            f"[{case.operation.kind.value}] {'ok' if eval_result is not None else 'ERR'}",
            file=sys.stderr, flush=True,
        )

    oracle.close()
    stats = oracle.stats
    print(f"\nCache: {stats['hits']} hits, {stats['misses']} misses", file=sys.stderr)
    print(f"Done: {success} generated, {errors} errors", file=sys.stderr)


if __name__ == "__main__":
    main()
