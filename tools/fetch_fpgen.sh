#!/bin/sh
# Download the IBM FPgen decimal test vectors into the test resources.
#
# IBM published these files without a licence, so this repository does not
# carry them, and each developer fetches a copy for local testing. The files
# come from a fixed commit of a public mirror, and each one is checked
# against a known checksum, so a change to the mirror cannot slip in.
#
#     sh tools/fetch_fpgen.sh
set -eu

MIRROR="https://raw.githubusercontent.com/sergev/ieee754-test-suite/12e883a0c7b826976a8f1243318ac4b7626a0ffc"
TARGET="$(cd "$(dirname "$0")/.." && pwd)/lib/src/commonTest/resources/corpora/ibm-fpgen"

mkdir -p "$TARGET"

# Git Bash on Windows has no shasum, only sha256sum.
if command -v shasum >/dev/null 2>&1; then
    sha256() { shasum -a 256 "$1" | cut -d' ' -f1; }
else
    sha256() { sha256sum "$1" | cut -d' ' -f1; }
fi

while read -r sum name; do
    curl -fsSL -o "$TARGET/$name.part" "$MIRROR/$name"
    actual=$(sha256 "$TARGET/$name.part")
    if [ "$actual" != "$sum" ]; then
        rm -f "$TARGET/$name.part"
        echo "checksum mismatch for $name" >&2
        exit 1
    fi
    mv "$TARGET/$name.part" "$TARGET/$name"
    echo "ok $name"
done <<'SUMS'
fd5387ad23fc6a55905e66a012af66fc12e2a5b33f9b079e7b986ff60766ddc2 Decimal-Basic-Types-Inputs.fptest
9a6b5ef20a74e281cc0bc838988f111b92ef16b9c5570225061a4260e7a6bcd5 Decimal-Basic-Types-Intermediate.fptest
daf9a6acd4cc0214e60cbda4d62c6d9236b1e90acd1deb4a78f1923bea3fbd2e Decimal-Clamping.fptest
73abaeb33b301017d4d45e09e934d6720c45922f8753d8c701db11955a341b8b Decimal-Mul-Trailing-Zeros.fptest
7f653f9bcb13be3aaf8ccfbb9d60a1275ef99e2d15d4a719e6c60b8c88c415c0 Decimal-Overflow.fptest
1505836ad0442245b33dd338b3a6d93b7058f58d88e1372fd6080a06b67a87e5 Decimal-Rounding.fptest
fb4e6be9ea2e45ea71f63d10d8cc331d8c2f4997518f30e6d920a05d2369afc2 Decimal-Trailing-And-Leading-Zeros-Input.fptest
7224d8cb16cc856f8413742817f3d9846ed0b466bf1e0e360d06baf18388509c Decimal-Trailing-And-Leading-Zeros-Result.fptest
680ca9a8b3e915157a22f50e7358cf3852948f70f229b724b213fe409752c4f5 Decimal-Underflow.fptest
2d7038d8a742dc0dca529d87bfad71ed9df24b46d7fbac5d52833dd33289bfe8 syntax.txt
SUMS
