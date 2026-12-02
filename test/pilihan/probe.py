# -*- coding: utf-8 -*-
"""Measure the single-answer (pilihan ganda biasa) set with the app's exact request.

The app now forces one letter: SISTEM says one letter only, maxOutputTokens 12, and the
parser keeps the first letter of the reply. This probe does the same, and also reports
how often the model tried to return more than one letter (the old multi-answer behaviour).

usage: python probe.py KEY [count]
Key: first argument, or OPENROUTER_KEY, or build/jc-ai/openrouter.key (first line).

Gemini is primary; OpenRouter is the fallback when the reply fails or the key is sk-or-.
"""
import json, os, re, ssl, sys, time, urllib.error, urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(os.path.dirname(HERE))
GBASE = 'https://generativelanguage.googleapis.com/v1beta/models/'
GMODEL = ['gemini-flash-lite-latest', 'gemini-3.5-flash-lite', 'gemini-3.1-flash-lite',
          'gemini-2.5-flash-lite', 'gemini-flash-latest', 'gemini-3.5-flash']
OR_ENDPOINT = 'https://openrouter.ai/api/v1/chat/completions'
ORMODEL = ['nvidia/nemotron-3.5-super-vl:free']

SISTEM = ('You are an Indonesian SMA exam solver. The question has exactly ONE correct option. '
          'Reply with exactly one uppercase letter A, B, C, D or E and nothing else: no second '
          'letter, no punctuation, no explanation, no restating the question.')

_args = sys.argv[1:]
if _args and _args[0].isdigit():
    _args = [''] + _args
KEY = _args[0] if len(_args) > 0 else ''
if not KEY:
    KEY = os.environ.get('OPENROUTER_KEY', '')
if not KEY:
    kf = os.path.join(ROOT, 'build', 'jc-ai', 'openrouter.key')
    if os.path.exists(kf):
        KEY = open(kf).read().split()[0]
if not KEY:
    sys.exit('pass a key as argv[1] or set OPENROUTER_KEY')

with open(os.path.join(HERE, 'soal.js'), 'r', encoding='utf-8') as f:
    raw = f.read()
SOAL = json.loads(raw[raw.index('['):raw.rindex(']') + 1])
N = int(sys.argv[2]) if len(sys.argv) > 2 else len(SOAL)
SOAL = SOAL[:N]


def prompt(item):
    b = ['Soal: ' + re.sub(r'\s+', ' ', item['q']).strip()[:900]]
    for i, o in enumerate(item['o'][:5]):
        b.append('ABCDE'[i] + '. ' + o[:200])
    return '\n'.join(b)


def all_letters(txt):
    """Same rule as JcAiSolver.semuaHuruf: standalone letters first, then a bare run."""
    out = set()
    for i, c in enumerate(txt or ''):
        x = c.upper()
        if x < 'A' or x > 'E':
            continue
        kiri = i == 0 or not (txt[i - 1].isalpha())
        kanan = i + 1 >= len(txt) or not (txt[i + 1].isalpha())
        if kiri and kanan:
            out.add(x)
    if not out:
        out = {c.upper() for c in (txt or '') if 'A' <= c.upper() <= 'E'}
    return ''.join(sorted(out))


def gemini(model, user):
    body = {
        'contents': [{'role': 'user', 'parts': [{'text': SISTEM + '\n\n' + user}]}],
        # No thinkingConfig: current lite models reject it with HTTP 400.
        'generationConfig': {'temperature': 0, 'maxOutputTokens': 12},
    }
    data = json.dumps(body).encode()
    url = GBASE + model + ':generateContent?key=' + KEY
    req = urllib.request.Request(url, data=data, method='POST')
    req.add_header('Content-Type', 'application/json')
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=45, context=ssl.create_default_context()) as r:
            j = json.load(r)
        txt = ''
        for c in (j.get('candidates') or [])[:1]:
            for p in ((c.get('content') or {}).get('parts') or []):
                if not p.get('thought'):
                    txt += p.get('text', '')
        return txt, time.time() - t0, None
    except urllib.error.HTTPError as e:
        return None, time.time() - t0, 'HTTP %d' % e.code
    except Exception as e:
        return None, time.time() - t0, 'ERR ' + type(e).__name__


def openrouter(user):
    body = json.dumps({
        'models': ORMODEL, 'model': ORMODEL[0], 'route': 'fallback',
        'temperature': 0, 'seed': 7, 'max_tokens': 12,
        'reasoning': {'enabled': False},
        'messages': [
            {'role': 'system', 'content': SISTEM},
            {'role': 'user', 'content': user},
        ],
    }).encode()
    req = urllib.request.Request(OR_ENDPOINT, data=body, method='POST')
    req.add_header('Content-Type', 'application/json')
    req.add_header('Authorization', 'Bearer ' + KEY)
    req.add_header('HTTP-Referer', 'https://jcom-v1.local')
    req.add_header('X-Title', 'JCOM v1')
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=45, context=ssl.create_default_context()) as r:
            j = json.load(r)
        c = ((j.get('choices') or [{}])[0].get('message') or {}).get('content') or ''
        return c, time.time() - t0, None
    except urllib.error.HTTPError as e:
        return None, time.time() - t0, 'HTTP %d' % e.code
    except Exception as e:
        return None, time.time() - t0, 'ERR ' + type(e).__name__


def tanya(user):
    if KEY.startswith('sk-or-'):
        return openrouter(user)
    err = None
    for m in GMODEL:
        txt, dt, e = gemini(m, user)
        if txt:
            return txt, dt, None
        err = e or err
    return None, 0.0, err


def kunci(item):
    return 'ABCDE'[item['k'][0]]


tepat = salah = gagal = multi = 0
waktu = []
print('n=%d model=%s key=%s' % (len(SOAL), GMODEL[0], KEY[:7] + '…'))
print('%-3s %-6s %-6s %-6s %s' % ('#', 'jawab', 'kunci', 'detik', 'hasil'))
for i, item in enumerate(SOAL):
    k = kunci(item)
    txt, dt, err = tanya(prompt(item))
    if not txt:
        gagal += 1
        print('%-3d %-6s %-6s %-6s %s' % (i + 1, '-', k, '-', err))
        continue
    letters = all_letters(txt)
    jawab = letters[:1]
    if len(letters) > 1:
        multi += 1
    waktu.append(dt)
    if jawab == k:
        tepat += 1
        v = 'TEPAT'
    else:
        salah += 1
        v = 'SALAH  raw=%r' % txt.strip()[:40]
    print('%-3d %-6s %-6s %-6.1f %s' % (i + 1, jawab or '-', k, dt, v))

n = len(SOAL)
avg = (sum(waktu) / len(waktu)) if waktu else 0
print()
print('tepat %d/%d (%.0f%%) | salah %d | gagal %d | model balas >1 huruf: %d | avg %.1fs' % (
    tepat, n, 100.0 * tepat / n, salah, gagal, multi, avg))
