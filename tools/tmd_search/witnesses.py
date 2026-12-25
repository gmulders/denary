"""Append witnesses to a sectioned `.d128in` file.

A new witness goes at the end of the last section for its operation, or in a
new section at the end of the file. The order of the lines fixes the case
ids of the Wolfram corpus, so that way no old case changes its id.
"""

from __future__ import annotations

from pathlib import Path


def append_witnesses(path: Path, op: str, lines: list[str], note: str | None = None) -> None:
    text = path.read_text()
    body = text.split("\n")
    header = f"[{op}]"
    last = max((i for i, line in enumerate(body) if line.strip() == header), default=None)
    block = ([f"# {note}"] if note else []) + lines
    if last is None:
        while body and body[-1] == "":
            body.pop()
        body += ["", header] + block
    else:
        end = last + 1
        while end < len(body) and not body[end].startswith("["):
            end += 1
        # Step back over the blank lines and the comments that lead into the
        # next section, so that the witnesses follow the last case of ours.
        while end > last + 1 and (body[end - 1].strip() == "" or body[end - 1].startswith("#")):
            end -= 1
        body[end:end] = block
    if body[-1] != "":
        body.append("")
    path.write_text("\n".join(body))
