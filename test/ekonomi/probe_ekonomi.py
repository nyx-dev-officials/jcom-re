# -*- coding: utf-8 -*-
"""Headless run of the ekonomi question set through the app's exact request.

Mirrors JcAiSolver: same system prompt, temperature 0, reasoning off, 3-model
OpenRouter fallback. Modes:

  app     (default) two passes like the app: answer, then audit the letter set
  single  one letter only (the old behaviour, for comparison)

usage: python probe_ekonomi.py [app|single] [count]
Key: OPENROUTER_KEY, or build/jc-ai/openrouter.key
"""
import json, os, re, ssl, sys, time, urllib.error, urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
ENDPOINT = 'https://openrouter.ai/api/v1/chat/completions'
REFERER = 'https://jcom-v1.local'
TITLE = 'JCOM v1'
SISTEM = ('You are an Indonesian exam solver for SMA. Read the question and options carefully. '
          'If the question asks for one answer, reply with exactly ONE uppercase letter (A-E). '
          'If it asks which statements are correct and more than one can be, reply with ALL '
          'correct letters, comma separated, ascending, for example A,C,D. Never explain, never '
          'add words.')
SISTEM_VERIF = ('You are a meticulous Indonesian exam checker. Read the question, the options and '
                'a proposed answer. Check every proposed letter against the question and add any '
                'correct option that was missed, remove any that are wrong. Reply ONLY with the '
                'final correct letters, comma separated, ascending, for example A,C,D. If exactly '
                'one option is correct, reply with one letter.')
SISTEM_SINGLE = ('You are an Indonesian exam solver. Reply ONLY with a single uppercase letter: '
                 'A, B, C, D, or E. No punctuation, no explanation.')
MODEL = [
    'nvidia/nemotron-3.5-super-vl:free',
    'nvidia/nemotron-3-ultra-550b-a55b:free',
    'nvidia/nemotron-3.5-lightning:free',
]
KEY = os.environ.get('OPENROUTER_KEY', '')
if not KEY:
    kf = os.path.join(os.path.dirname(os.path.dirname(HERE)), 'build', 'jc-ai', 'openrouter.key')
    if os.path.exists(kf):
        KEY = open(kf).read().strip()
if not KEY:
    sys.exit('set OPENROUTER_KEY or build/jc-ai/openrouter.key')

with open(os.path.join(HERE, 'soal.js'), 'r', encoding='utf-8') as f:
    raw = f.read()
SOAL = json.loads(raw[raw.index('['):raw.rindex(']') + 1])

mode = sys.argv[1] if len(sys.argv) > 1 else 'app'
n = int(sys.argv[2]) if len(sys.argv) > 2 else len(SOAL)
items = SOAL[:n]


def prompt(item):
    b = ['Soal: ' + re.sub(r'\s+', ' ', item['q']).strip()[:900]]
    for i, o in enumerate(item['o'][:5]):
        b.append('ABCDE'[i] + '. ' + o[:200])
    return '\n'.join(b)


def letters(txt):
    try:
        j = json.loads(txt)
    except Exception:
        return ''
    ch = (j.get('choices') or [{}])[0]
    content = ((ch.get('message') or {}).get('content') or '')
    out = set()
    for i, c in enumerate(content):
        x = c.upper()
        if x < 'A' or x > 'E':
            continue
        kiri = i == 0 or not content[i - 1].isalpha()
        kanan = i + 1 >= len(content) or not content[i + 1].isalpha()
        if kiri and kanan:
            out.add(x)
    if not out:
        out = {c.upper() for c in content if 'A' <= c.upper() <= 'E'}
    return ''.join(sorted(out))


def tanya(sistem, user, max_tok):
    body = json.dumps({
        'models': MODEL, 'model': MODEL[0], 'route': 'fallback',
        'temperature': 0, 'seed': 7, 'max_tokens': max_tok,
        'reasoning': {'enabled': False},
        'messages': [
            {'role': 'system', 'content': sistem},
            {'role': 'user', 'content': user},
        ],
    }).encode('utf-8')
    req = urllib.request.Request(ENDPOINT, data=body, method='POST')
    req.add_header('Content-Type', 'application/json')
    req.add_header('Accept', 'application/json')
    req.add_header('Authorization', 'Bearer ' + KEY)
    req.add_header('HTTP-Referer', REFERER)
    req.add_header('X-Title', TITLE)
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=45, context=ssl.create_default_context()) as r:
            return letters(r.read().decode('utf-8', 'replace')), time.time() - t0
    except urllib.error.HTTPError as e:
        msg = e.read().decode('utf-8', 'replace')[:90].replace('\n', ' ')
        return None, 'HTTP %d %s' % (e.code, msg)
    except Exception as e:
        return None, 'ERR ' + type(e).__name__ + ': ' + str(e)[:90]


def key_letters(item):
    return ''.join('ABCDE'[i] for i in item['k'])


tepat = parsial = salah = gagal = 0
waktu = []
print('mode=%s  n=%d  model=%s' % (mode, len(items), MODEL[0]))
print('%-3s %-7s %-7s %-6s %s' % ('#', 'jawab', 'kunci', 'detik', 'hasil'))
for i, item in enumerate(items):
    kunci = key_letters(item)
    pr = prompt(item)
    sistem = SISTEM_SINGLE if mode == 'single' else SISTEM
    h, dt = tanya(sistem, pr, 8 if mode == 'single' else 20)
    if h is not None and mode == 'app' and h:
        h2, dt2 = tanya(SISTEM_VERIF, pr + '\nProposed answer: ' + h, 20)
        if h2:
            h = h2
        dt = dt + dt2 if isinstance(dt2, float) else dt
    if h is None:
        gagal += 1
        print('%-3d %-7s %-7s %-6s %s' % (i + 1, '-', kunci, '-', dt))
        continue
    waktu.append(dt)
    if h == kunci:
        tepat += 1
        hasil = 'TEPAT'
    elif mode == 'single' and h in kunci:
        parsial += 1
        hasil = 'cocok sebagian'
    elif set(h) <= set(kunci):
        parsial += 1
        hasil = 'sebagian'
    else:
        salah += 1
        hasil = 'salah'
    print('%-3d %-7s %-7s %-6.1f %s' % (i + 1, h or '-', kunci, dt, hasil))

print()
print('tepat %d | sebagian %d | salah %d | gagal %d dari %d = %.0f%%' % (
    tepat, parsial, salah, gagal, len(items), 100.0 * tepat / len(items)))
if waktu:
    print('latency rata2 %.2fs (min %.2fs, max %.2fs)' % (
        sum(waktu) / len(waktu), min(waktu), max(waktu)))
