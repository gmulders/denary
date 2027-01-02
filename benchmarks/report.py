"""Turn the latest benchmark results into docs/BENCHMARKS.md and its plots.

Run the benchmarks first, see README.md. Needs only Python itself.
"""

import json
import platform
import re
import subprocess
import sys
from datetime import date
from pathlib import Path

HERE = Path(__file__).resolve().parent
RESULTS = HERE / "build/reports/benchmarks/main"
MEMORY = HERE / "build/reports/memory"
SOURCES = HERE / "src/commonMain/kotlin/io/github/gmulders/denary/benchmarks"
OUTPUT = HERE.parent / "docs/BENCHMARKS.md"
PLOTS = HERE.parent / "docs/benchmarks"

# Start of the class names -> name, link, and Maven coordinates without the version.
LIBRARIES = {
    "Denary": ("denary", None, "io.github.gmulders:denary"),
    "Bignum": ("bignum", "https://github.com/ionspin/kotlin-multiplatform-bignum", "com.ionspin.kotlin:bignum"),
    "Kormium": ("kormium/decimal", "https://github.com/kormium/decimal", "io.github.kormium:decimal"),
    "BignumKt": ("bignum-kt", "https://github.com/ArtificialPB/bignum-kt", "io.github.artificialpb:bignum"),
    "Deci": ("Deci", "https://github.com/Kimplify/Deci", "org.kimplify:deci"),
}
OPERATIONS = {
    "add": "Add",
    "multiply": "Multiply",
    "divide": "Divide",
    "round": "Round",
    "compare": "Compare",
    "parse": "Parse",
    "parseAndPrint": "Parse and print",
}
FUNCTIONS = {
    "compound": "`compound`",
    "pow": "`pow`",
    "ln": "`ln`",
    "exp": "`exp`",
    "sin": "`sin`",
}
PLATFORMS = {
    "jvm": "JVM",
    "js": "JavaScript",
    "linuxX64": "Linux native",
    "macosArm64": "macOS native",
}

# Every table has these rows, as groups of (operation, kind of number, label).
INVOICE = [("invoice", None, "Invoice line")]
SHORT = [(operation, "short", label) for operation, label in OPERATIONS.items()] + [("sqrt", None, "`sqrt`")]
LONG = [(operation, "long", label) for operation, label in OPERATIONS.items()]
COMPARED = {None: INVOICE, "Short numbers": SHORT, "Long numbers": LONG}

NOTES = """\
- **Invoice line**: price times quantity, plus tax rounded to cents, added to a total.
- **Add** and **multiply**: exact in kormium/decimal, and in Deci on the JVM. The others
  round to 34 digits.
- **Divide**: about the same number of digits for each library. kormium/decimal and Deci
  are faster when you ask for fewer.
- **Deci** drops digits from long numbers on JavaScript, so we left those times out.
- **bignum-kt** is `java.math.BigDecimal` on the JVM. It doesn't run on Linux native, and
  neither does Deci."""

# In the plots denary's bar always has this length. A bar that would be more than
# CUT times as long becomes an arrow.
UNIT = 50
CUT = 4


def latest(target):
    """Read the newest result of a target, or None when there is none."""
    files = sorted(RESULTS.glob(f"*/{target}.json"), key=lambda file: file.stat().st_mtime)
    return json.loads(files[-1].read_text()) if files else None


def key_of(result):
    """The library, the operation, and the kind of number of a result."""
    class_name, operation = result["benchmark"].split(".")[-2:]
    library = class_name.removesuffix("Benchmark").removesuffix("Invoice").removesuffix("Functions")
    return library, operation, (result.get("params") or {}).get("numbers")


def scores(results, count):
    """Map (library, operation, kind) to nanoseconds for one operation."""
    table = {}
    for result in results:
        if result["mode"] != "avgt" or result["primaryMetric"]["scoreUnit"] != "ns/op":
            sys.exit("Expected average times in ns/op. Did you change the configuration?")
        table[key_of(result)] = result["primaryMetric"]["score"] / count
    return table


def cell(value, in_bytes=False):
    if value is None:
        return "–"
    # A decimal only says something for a small time, not for a number of bytes.
    return f"{value:,.1f}" if value < 10 and not in_bytes else f"{value:,.0f}"


def render(columns, groups, value_of, in_bytes=False):
    """A Markdown table. Columns, rows and groups without any value are left out."""
    rows = [(name, kind) for group in groups.values() for name, kind, _ in group]
    columns = {
        key: title
        for key, title in columns.items()
        if any(value_of(key, name, kind) is not None for name, kind in rows)
    }
    lines = ["| | " + " | ".join(columns.values()) + " |", "|---" + "|--:" * len(columns) + "|"]
    for title, group in groups.items():
        group_lines = []
        for name, kind, label in group:
            values = [value_of(key, name, kind) for key in columns]
            if any(value is not None for value in values):
                group_lines.append(f"| {label} | " + " | ".join(cell(value, in_bytes) for value in values) + " |")
        if title and group_lines:
            lines.append(f"| **{title}** |" + " |" * len(columns))
        lines += group_lines
    return "\n".join(lines)


def library_columns():
    return {library: f"**{name}**" if library == "Denary" else name for library, (name, _, _) in LIBRARIES.items()}


def render_speed(table):
    return render(library_columns(), COMPARED, lambda library, name, kind: table.get((library, name, kind)))


def render_denary(tables):
    """Only denary, with one column for each platform we measured."""
    functions = [(name, None, label) for name, label in FUNCTIONS.items()]
    return render(
        {target: PLATFORMS[target] for target in tables},
        COMPARED | {"Other functions, short numbers": functions},
        lambda target, name, kind: tables[target].get(("Denary", name, kind)),
    )


def render_memory(sizes, table):
    def value_of(library, name, kind):
        return sizes.get(f"{library} {kind}") if name == "size" else table.get((library, name, kind))

    groups = {
        None: INVOICE,
        "Short numbers": [("size", "short", "Size of one number")] + SHORT,
        "Long numbers": [("size", "long", "Size of one number")] + LONG,
    }
    return render(library_columns(), groups, value_of, in_bytes=True)


def draw_bars(x, y, title, times):
    """The bars of one operation, with a name on the left and a time on the right."""
    denary = times["Denary"]
    parts = [f'<text class="title" x="{x}" y="{y + 12}">{title}</text>']
    for row, (library, time) in enumerate(times.items()):
        top = y + 22 + row * 20
        ratio = time / denary
        bar = x + 112
        style = "denary" if library == "Denary" else "other"
        label = cell(time)
        if ratio > CUT:
            end = bar + CUT * UNIT
            shape = f"M{bar},{top + 2}H{end}V{top - 1}L{end + 11},{top + 8}L{end},{top + 17}V{top + 14}H{bar}Z"
            label += f" ({cell(ratio)}×)"
            end += 11
        else:
            end = bar + max(1, ratio * UNIT)
            shape = f"M{bar},{top + 2}H{end:.1f}V{top + 14}H{bar}Z"
        parts += [
            f'<text class="{style}-text" x="{bar - 8}" y="{top + 12}" text-anchor="end">{LIBRARIES[library][0]}</text>',
            f'<path class="{style}" d="{shape}"/>',
            f'<text class="{style}-text" x="{end + 6:.1f}" y="{top + 12}">{label}</text>',
        ]
    return parts


def draw_plot(target, table):
    """An SVG with the bars of every operation on short numbers, in two columns."""
    plots = []
    for name, kind, label in INVOICE + SHORT:
        times = {library: table[library, name, kind] for library in LIBRARIES if (library, name, kind) in table}
        if len(times) > 1:
            plots.append((label.strip("`"), times))
    height = 22 + 20 * max(len(times) for _, times in plots) + 20
    parts = []
    for index, (title, times) in enumerate(plots):
        parts += draw_bars(16 + index % 2 * 452, 16 + index // 2 * height, title, times)
    height = (len(plots) + 1) // 2 * height + 12
    return "\n".join([
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 920 {height}">',
        f"<title>Time for one operation on {PLATFORMS[target]}, in nanoseconds</title>",
        "<style>",
        "text { font: 12px -apple-system, 'Segoe UI', Helvetica, Arial, sans-serif; fill: #666666 }",
        ".title { font-size: 14px; font-weight: 600; fill: #191919 }",
        ".denary-text { font-weight: 600; fill: #191919 }",
        ".denary { fill: #257de0 }",
        ".other { fill: #a6a6a6 }",
        ".background { fill: #ffffff }",
        "@media (prefers-color-scheme: dark) {",
        "  text { fill: #9c9c9c }",
        "  .title, .denary-text { fill: #efefef }",
        "  .denary { fill: #338ced }",
        "  .other { fill: #6e6e6e }",
        "  .background { fill: #191919 }",
        "}",
        "</style>",
        f'<rect class="background" width="920" height="{height}" rx="6"/>',
        *parts,
        "</svg>",
    ]) + "\n"


def memory_section(count):
    """The memory table, or nothing when memory wasn't measured."""
    files = [MEMORY / "allocations.json", MEMORY / "sizes.json"]
    if not all(file.exists() for file in files):
        print("No memory results, so the page has no memory table.")
        return []
    results, sizes = (json.loads(file.read_text()) for file in files)
    table = {}
    for result in results:
        # Older versions of JMH put a dot in front of this name.
        allocated = next(
            metric["score"]
            for name, metric in result["secondaryMetrics"].items()
            if name.endswith("gc.alloc.rate.norm")
        )
        table[key_of(result)] = allocated / count
    return [
        "## Memory on the JVM",
        "The bytes that one operation allocates.",
        render_memory(sizes, table),
    ]


def versions():
    build = (HERE / "build.gradle.kts").read_text()
    denary = re.search(r"^denaryVersion=(\S+)", (HERE / "gradle.properties").read_text(), re.M).group(1)
    if len(sys.argv) > 1:
        denary = sys.argv[1]
    lines = []
    for name, link, coordinates in LIBRARIES.values():
        version = denary if name == "denary" else re.search(re.escape(coordinates) + r":([^\"]+)\"", build).group(1)
        lines.append(f"- {f'[{name}]({link})' if link else name} {version}")
    kotlin = re.search(r'kotlin\("multiplatform"\) version "([^"]+)"', build).group(1)
    return "\n".join(lines), kotlin


def processor():
    if sys.platform == "darwin":
        command = ["sysctl", "-n", "machdep.cpu.brand_string"]
        return subprocess.run(command, capture_output=True, text=True).stdout.strip()
    if sys.platform == "linux":
        found = re.search(r"^model name\s*:\s*(.+)$", Path("/proc/cpuinfo").read_text(), re.M)
        if found:
            return found.group(1)
    return platform.processor() or platform.machine()


def main():
    count = int(re.search(r"const val COUNT = (\d+)", (SOURCES / "Numbers.kt").read_text()).group(1))
    results = {target: latest(target) for target in PLATFORMS}
    results = {target: result for target, result in results.items() if result}
    missing = [target for target in ("jvm", "js") if target not in results]
    if missing:
        sys.exit(f"No results for {', '.join(missing)}. Run the benchmarks first.")
    tables = {target: scores(result, count) for target, result in results.items()}
    # Deci drops digits from long numbers on JavaScript, so those times aren't fair.
    tables["js"] = {key: time for key, time in tables["js"].items() if key[0] != "Deci" or key[2] != "long"}

    libraries, kotlin = versions()
    java = results["jvm"][0].get("jdkVersion", "unknown")
    parts = [
        "# Benchmarks",
        "The time for one operation in nanoseconds, so lower is better. Short numbers have at\n"
        "most 11 digits, and long numbers have 34. The [notes](#notes) say more about some of\n"
        "the rows.",
        "The plots are for short numbers. denary's bar always has the same length, and an arrow\n"
        f"means more than {CUT} times slower than denary.",
    ]
    PLOTS.mkdir(exist_ok=True)
    for target, table in tables.items():
        (PLOTS / f"{target}.svg").write_text(draw_plot(target, table), encoding="utf-8")
        name = PLATFORMS[target]
        parts += [
            f"## {name}",
            f"![Speed of the libraries: {name}]({PLOTS.name}/{target}.svg)",
            render_speed(table),
        ]
    parts += memory_section(count)
    parts += [
        "## denary on each platform",
        render_denary(tables),
    ]
    parts += [
        "## Notes",
        NOTES,
        "## Versions",
        libraries,
        f"Measured on {date.today().isoformat()} on {processor()}, with Kotlin {kotlin}, Java {java} and Node.js.\n"
        "Your own machine will give other numbers. [Run the benchmarks yourself](../benchmarks/README.md).",
    ]
    OUTPUT.write_text("\n\n".join(parts) + "\n", encoding="utf-8")
    print(f"Wrote {OUTPUT} and the plots in {PLOTS}")


if __name__ == "__main__":
    main()
