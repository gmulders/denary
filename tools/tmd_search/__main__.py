"""Command line for the worst-case search.

    uv run python -m tools.tmd_search exp --domain 1 10 --points 1e15 --threshold 1e-47
    uv run python -m tools.tmd_search pown --second 7 --domain 1 10 --points 1e15

The report goes to stdout, with the witnesses in `.d128in` form at its end.
--out writes them to a file instead, and --append adds them to the end of the
last section for the operation in a `.d128in` file such as special_cases.d128in.
"""

from __future__ import annotations

import argparse
import itertools
import multiprocessing
import os
import sys
import time

from pathlib import Path

from .functions import FUNCTIONS, TWO_ARGUMENTS, function_for
from .search import Candidate, decades, search_one
from .witnesses import append_witnesses


def main(argv=None) -> int:
    p = argparse.ArgumentParser(prog="python -m tools.tmd_search", description=__doc__,
                                formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("op", choices=sorted(FUNCTIONS) + sorted(TWO_ARGUMENTS), nargs="?", help="function to search")
    p.add_argument("--second", help="the second argument of pown, rootn, compound, pow, atan2 or atan2Pi, held fixed for the run")
    p.add_argument("--domain", nargs=2, metavar=("LO", "HI"), help="half-open argument range [LO, HI), on one side of zero")
    p.add_argument("--points", type=float, default=1e13, help="how many arguments to cover (default 1e13)")
    p.add_argument("--threshold", type=float, default=1e-45,
                   help="report results closer than this to a breakpoint, relative to the result, "
                        "and up to ten times further for the smaller results of a decade (default 1e-45)")
    p.add_argument("--max-interval", type=float, default=1e10, help="longest run of consecutive arguments per lattice solve")
    p.add_argument("--emit", type=int, default=20, help="how many of the hardest cases to write out (default 20)")
    p.add_argument("--out", help="write the witnesses to this file instead of stdout")
    p.add_argument("--append", metavar="D128IN",
                   help="append the witnesses to the last [op] section of this .d128in file, such as "
                        "tools/corpus/wolfram/data/special_cases.d128in")
    p.add_argument("--seed", type=int, default=2026)
    p.add_argument("--jobs", type=int, default=os.cpu_count() or 1)
    p.add_argument("--selftest", action="store_true", help="check the lattice walk against brute force and exit")
    a = p.parse_args(argv)

    if a.selftest:
        from .lattice import selftest
        selftest()
        return 0
    if not a.op or not a.domain:
        p.error("an operation and --domain are required")
    try:
        function_for(a.op, a.second)
    except ValueError as e:
        p.error(str(e))

    decs = decades(*a.domain)
    if not decs:
        p.error("the domain holds no Decimal128 arguments")
    tasks = ((a.op, a.second, decs, a.seed * 1_000_003 + i, int(a.max_interval), a.threshold) for i in itertools.count())

    start = time.time()
    covered = 0
    intervals = 0
    found: list[Candidate] = []
    empty = 0
    with multiprocessing.Pool(a.jobs) as pool:
        for n, cands in pool.imap(search_one, tasks, chunksize=16):
            covered += n
            intervals += 1
            found.extend(cands)
            # A run must be short enough that the result is still almost a
            # straight line over it. Where the curve bends too much over just a
            # couple of steps, as for sin at 1E+20, no run fits, and every
            # interval comes back empty. Then we stop and say so, instead of
            # spinning forever.
            empty = empty + 1 if n == 0 else 0
            if empty >= 1000:
                pool.terminate()
                p.error("no run of arguments fits on this domain: the result bends too much over a couple of steps")
            if covered >= a.points:
                pool.terminate()
                break
    elapsed = time.time() - start

    # An exact result is no hard case, because the library finds those exactly.
    exact = [c for c in found if c.exact]
    found = [c for c in found if not c.exact]
    found.sort(key=lambda c: c.relative)
    ties = [c for c in found if c.tie]
    grid = [c for c in found if not c.tie]
    with_second = f" with second argument {a.second}" if a.second is not None else ""
    print(f"{a.op}{with_second} on [{a.domain[0]}, {a.domain[1]}): "
          f"{covered:.3E} arguments in {intervals} intervals, {elapsed:.0f} s")
    if exact:
        print(f"{len(exact)} arguments with an exact result left out")
    print(f"threshold {a.threshold:.0E}: {len(found)} cases, {len(ties)} at a tie, {len(grid)} at a representable")
    if found:
        print(f"hardest: {found[0].text}  {found[0].comment}")
        if ties and grid:
            other = grid[0] if found[0].tie else ties[0]
            print(f"hardest of the other kind: {other.text}  {other.comment}")
    else:
        print("nothing below the threshold; the expected closest approach is about 1/(4 * arguments) ulp")

    witnesses = [f"{c.text}  # {c.comment}" for c in found[:a.emit]]
    lines = [f"[{a.op}]"] + witnesses
    if a.out:
        with open(a.out, "w") as f:
            f.write("\n".join(lines) + "\n")
        print(f"{len(witnesses)} witnesses written to {a.out}")
    if a.append and witnesses:
        note = (f"tmd_search: hardest of {covered:.0E} arguments in [{a.domain[0]}, {a.domain[1]}){with_second}, "
                f"seed {a.seed}, {time.strftime('%Y-%m-%d')}")
        append_witnesses(Path(a.append), a.op, witnesses, note)
        print(f"{len(witnesses)} witnesses appended to {a.append}")
    if not a.out and not a.append and found:
        print()
        print("\n".join(lines))
    return 0


if __name__ == "__main__":
    sys.exit(main())
