"""
List the operations that no corpus runs.

Each corpus test writes a coverage file to lib/build/, with how many cases
of each operation ran. This script adds those up for the four corpora. Run
the corpus tests first.

Usage:
    uv run python tools/corpus_coverage.py
"""

import sys
from pathlib import Path

BUILD = Path(__file__).resolve().parent.parent / "lib" / "build"
PREFIXES = ("d128test", "dectest", "fptest", "intel")


def main() -> int:
    ran: dict[str, int] = {}
    for prefix in PREFIXES:
        path = BUILD / f"{prefix}-coverage.txt"
        if not path.exists():
            print(f"{path.name} is missing, so the {prefix} corpus is not counted.", file=sys.stderr)
            continue
        for line in path.read_text().splitlines():
            name, count, _passed = line.split("\t")
            ran[name] = ran.get(name, 0) + int(count)
    if not ran:
        print("No coverage files found. Run the corpus tests first.", file=sys.stderr)
        return 1

    nothing = [name for name, count in ran.items() if count == 0]
    print(f"{len(nothing)} of {len(ran)} operations have no case that runs.")
    for name in nothing:
        print("  " + name)
    return 0


if __name__ == "__main__":
    sys.exit(main())
