# -*- coding: utf-8 -*-
"""Headless run of the ekonomi question set through JcAiSolver's exact request.

Same endpoint, models-fallback array, temperature 0, seed 7, max_tokens 8,
reasoning disabled, same system prompt as JcAiSolver.SISTEM.

Two modes:
  huruf   (default) one letter A-E, exactly what the app does
  multi   asks for every correct letter ("A,C,D"); measures whether the model
          can handle PGK at all, which the app cannot consume

usage: OPENROUTER_KEY=sk-or-v1-... python probe_ekonomi.py [huruf|multi] [count]
"""
import json, os, re, ssl, sys, time, urllib.error, urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
ENDPOINT = 'https://openrouter.ai/api/v1/chat/completions'
REFERER = 'https://jcom-v1.local'
TITLE = 'JCOM v1'
SISTEM = ('You are an Indonesian exam solver. Reply ONLY with a single uppercase letter: '
          'A, B, C, D, or E. No punctuation, no explanation.')
SISTEM_MULTI = ('You are an Indonesian exam solver. The question may have more than one correct '
                'option. Reply ONLY with the correct letters, comma separated, e.g. A,C,D. '
                'No explanation.')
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

mode = sys.argv[1] if len(sys.argv) > 1 else 'huruf'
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
        return None, None
    ch = j.get('choices') or []
    if not ch:
        return None, j.get('model')
    content = (ch[0].get('message') or {}).get('content') or ''
    return ''.join(sorted(set(c.upper() for c in content if 'A' <= c.upper() <= 'E'))), j.get('model')


def tanya(item):
    body = json.dumps({
        'models': MODEL,
        'model': MODEL[0],
        'route': 'fallback',
        'temperature': 0,
        'seed': 7,
        'max_tokens': 8 if mode == 'huruf' else 24,
        'reasoning': {'enabled': False},
        'messages': [
            {'role': 'system', 'content': SISTEM if mode == 'huruf' else SISTEM_MULTI},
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
        with urllib.request.urlopen(req, timeout=45, context=ssl.create_default_context()) as r:
            txt, code = r.read().decode('utf-8', 'replace'), r.status
    except urllib.error.HTTPError as e:
        txt, code = e.read().decode('utf-8', 'replace'), e.code
    except Exception as e:
        return None, 'ERR ' + type(e).__name__ + ': ' + str(e)[:90], time.time() - t0
    if code != 200:
        return None, 'HTTP %d %s' % (code, txt[:120].replace('\n', ' ')), time.time() - t0
    return letters(txt) + (time.time() - t0,)


def key_letters(item):
    return ''.join('ABCDE'[i] for i in item['k'])


hitung, eksak, parsial, gagal = 0, 0, 0, 0
waktu = []
print('mode=%s  n=%d  model=%s' % (mode, len(items), MODEL[0]))
print('%-3s %-7s %-7s %-6s %s' % ('#', 'jawab', 'kunci', 'detik', 'model'))
for i, item in enumerate(items):
    ans, model, dt = tanya(item)
    kunci = key_letters(item)
    if ans is None:
        gagal += 1
        print('%-3d %-7s %-7s %-6.1f %s' % (i + 1, '-', kunci, dt, model))
        continue
    waktu.append(dt)
    if mode == 'huruf':
        ok = ans in kunci
        if ok:
            hitung += 1
        hasil = 'cocok' if ok else 'salah'
    else:
        if ans == kunci:
            eksak += 1
            hasil = 'TEPAT'
        elif ans and set(ans) <= set(kunci):
            parsial += 1
            hasil = 'sebagian'
        else:
            hasil = 'salah'
    print('%-3d %-7s %-7s %-6.1f %s  %s' % (i + 1, ans, kunci, dt, (model or '?').split('/')[-1][:24], hasil))

print()
if mode == 'huruf':
    print('pilihan AI termasuk kunci: %d/%d = %.0f%%  (gagal %d)' % (
        hitung, len(items), 100.0 * hitung / len(items), gagal))
else:
    print('tepat semua: %d/%d = %.0f%% | sebagian: %d | gagal %d' % (
        eksak, len(items), 100.0 * eksak / len(items), parsial, gagal))
if waktu:
    print('latency rata2 %.2fs (min %.2fs, max %.2fs)' % (
        sum(waktu) / len(waktu), min(waktu), max(waktu)))
