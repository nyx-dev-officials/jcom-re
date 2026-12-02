# -*- coding: utf-8 -*-
"""Compile-time key injection for JcAiSolver.

The live OpenRouter key is never stored in the tracked source (GitHub push
protection rejects it, and the repo is public). It lives in the git-ignored
file `build/jc-ai/openrouter.key`. Before javac runs, this script copies
JcAiSolver.java to the build directory with the `KUNCI` array replaced by the
real key(s), so the shipped dex works with no runtime setup.

No key file -> the placeholder array is kept and the app asks for a key on
first use (JcAiSolver.kunci() ignores placeholder entries).

usage: python inject_key.py <JcAiSolver.java> <out.java> [keyfile]
"""
import io
import os
import re
import sys

DEFAULT_KEY = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'openrouter.key')
PLACEHOLDER = 'sk-or-v1-ISI_KEY_OPENROUTER_KAMU'


def read_keys(path):
    if not os.path.exists(path):
        return []
    with io.open(path, 'r', encoding='utf-8') as f:
        raw = f.read()
    keys = [k.strip() for k in re.split(r'[,\s]+', raw) if k.strip()]
    # OpenRouter (sk-or-v1-...) and Gemini (AQ. / AIza...) keys are both valid here.
    return [k for k in keys if len(k) > 20 and k != PLACEHOLDER]


def main():
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    src, out = sys.argv[1], sys.argv[2]
    keyfile = sys.argv[3] if len(sys.argv) > 3 else DEFAULT_KEY

    with io.open(src, 'r', encoding='utf-8') as f:
        text = f.read()

    keys = read_keys(keyfile)
    body = ',\n'.join('            "%s"' % k for k in keys) if keys else '            "%s"' % PLACEHOLDER
    block = 'private static final String[] KUNCI = {\n%s\n    };' % body
    new, n = re.subn(r'private static final String\[\] KUNCI = \{.*?\};', block, text, count=1, flags=re.S)
    if n != 1:
        sys.exit('KUNCI array not found in %s' % src)

    d = os.path.dirname(out)
    if d and not os.path.isdir(d):
        os.makedirs(d)
    with io.open(out, 'w', encoding='utf-8') as f:
        f.write(new)
    print('injected %d key(s) -> %s' % (len(keys), out))


if __name__ == '__main__':
    main()
