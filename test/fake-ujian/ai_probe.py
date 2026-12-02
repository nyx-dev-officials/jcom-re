# -*- coding: utf-8 -*-
# Real accuracy check: sends bank questions through the SAME request body as
# JcAiSolver.badan() (models fallback, temperature 0, seed 7, max_tokens 8,
# reasoning disabled). This is the only number that reflects AI correctness.
#
# usage: python ai_probe.py [count] [campur|sulit]
import json, os, re, ssl, sys, time, urllib.error, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
BANK = os.path.join(ROOT, 'test', 'fake-ujian', 'bank.js')

ENDPOINT = 'https://openrouter.ai/api/v1/chat/completions'
REFERER = 'https://jcom-v1.local'
TITLE = 'JCOM v1'
SISTEM = ('You are an Indonesian exam solver. Reply ONLY with a single uppercase letter: '
          'A, B, C, D, or E. No punctuation, no explanation.')
MODEL = [
    'nvidia/nemotron-3.5-super-vl:free',
    'nvidia/nemotron-3-ultra-550b-a55b:free',
    'nvidia/nemotron-3.5-lightning:free',
]
KEY = os.environ.get('OPENROUTER_KEY',
                     'sk-or-v1-ISI_KEY_OPENROUTER_KAMU')

with open(BANK, 'r', encoding='utf-8') as f:
    raw = f.read()
bank = json.loads(raw[raw.index('['):raw.rindex(']') + 1])

n = int(sys.argv[1]) if len(sys.argv) > 1 else 10
mode = sys.argv[2] if len(sys.argv) > 2 else 'campur'
items = [b for b in bank if b.get('d') == 3] if mode == 'sulit' else bank
items = items[:n]


def prompt(item):
    b = ['Soal: ' + re.sub(r'\s+', ' ', item['q']).strip()[:900]]
    for i, o in enumerate(item['o'][:5]):
        b.append('ABCDE'[i] + '. ' + o[:200])
    return '\n'.join(b)


def huruf(txt):
    try:
        j = json.loads(txt)
    except Exception:
        return None, None
    ch = j.get('choices') or []
    if not ch:
        return None, j.get('model')
    content = (ch[0].get('message') or {}).get('content') or ''
    for i, c in enumerate(content):
        x = c.upper()
        if x < 'A' or x > 'E':
            continue
        kiri = i == 0 or not content[i - 1].isalpha()
        kanan = i + 1 >= len(content) or not content[i + 1].isalpha()
        if kiri and kanan:
            return x, j.get('model')
    for c in content:
        if 'A' <= c.upper() <= 'E':
            return c.upper(), j.get('model')
    return None, j.get('model')


def tanya(item):
    body = json.dumps({
        'models': MODEL,
        'model': MODEL[0],
        'route': 'fallback',
        'temperature': 0,
        'seed': 7,
        'max_tokens': 8,
        'reasoning': {'enabled': False},
        'messages': [
            {'role': 'system', 'content': SISTEM},
            {'role': 'user', 'content': prompt(item)},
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
        with urllib.request.urlopen(req, timeout=30, context=ssl.create_default_context()) as r:
            txt = r.read().decode('utf-8', 'replace')
            code = r.status
    except urllib.error.HTTPError as e:
        txt = e.read().decode('utf-8', 'replace')
        code = e.code
    except Exception as e:
        return None, 'ERR ' + type(e).__name__ + ': ' + str(e)[:90], time.time() - t0
    h, model = huruf(txt) if code == 200 else (None, None)
    if code != 200:
        return None, 'HTTP %d %s' % (code, txt[:90].replace('\n', ' ')), time.time() - t0
    return h, model, time.time() - t0


benar = salah = gagal = 0
waktu = []
print('mode=%s  n=%d  models=%s' % (mode, len(items), ', '.join(m.split('/')[1] for m in MODEL)))
print('%-3s %-6s %-6s %-6s %s' % ('#', 'jawab', 'kunci', 'detik', 'model'))
for i, item in enumerate(items):
    h, model, dt = tanya(item)
    kunci = 'ABCDE'[item['k']]
    if h is None:
        gagal += 1
        print('%-3d %-6s %-6s %-6.1f %s' % (i + 1, '-', kunci, dt, model))
        continue
    waktu.append(dt)
    if h == kunci:
        benar += 1
        verdict = 'BENAR'
    else:
        salah += 1
        verdict = 'salah'
    print('%-3d %-6s %-6s %-6.1f %s  %s' % (i + 1, h, kunci, dt, (model or '?')[:38], verdict))
print()
total = len(items)
print('benar %d | salah %d | gagal %d dari %d  =  nilai %.0f' % (
    benar, salah, gagal, total, 100.0 * benar / total if total else 0))
if waktu:
    print('latency rata2 %.2fs (min %.2fs, max %.2fs)' % (
        sum(waktu) / len(waktu), min(waktu), max(waktu)))
