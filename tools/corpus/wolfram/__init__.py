"""
The generator of the Wolfram corpus.

Each case in the corpus is an operation with its operands and a rounding
mode, together with the result and the signals that denary should give.
__main__.py makes the cases in three steps: it draws the inputs, works out
the expected result of each, and writes the case down.

The inputs come from sources.py, and from the hand-picked cases in data/.

The expected result comes from oracle.py. Results that the standard fixes
outright, such as a NaN, an infinity or a pole, need no Wolfram, so
ieee754_engine.py answers those itself. For the rest, the oracle asks the
Wolfram Engine for the value, through wolfram_backend.py and the
expressions in op_map.py. rounding.py rounds that value to 34 digits, and
the oracle then works out the signals and the preferred exponent.

writer.py writes each case in the .d128test format, and model.py holds the
types they all share.
"""
