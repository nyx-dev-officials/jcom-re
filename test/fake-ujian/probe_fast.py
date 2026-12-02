# -*- coding: utf-8 -*-
# Pick a fast + correct free model for JcAiSolver.
# Same system prompt / prompt shape as the app; varies max_tokens and reasoning controls.
import json, os, re, ssl, time, urllib.error, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
BANK = os.path.join(ROOT, 'test', 'fake-ujian', 'bank.js')
ENDPOINT = 'https://openrouter.ai/api/v1/chat/completions'
KEY = 'sk-or-v1-ISI_KEY_OPENROUTER_KAMU'
SISTEM = ('You are an Indonesian exam solver. Reply ONLY with a single uppercase letter: '
          'A, B, C, D, or E. No punctuation, no explanation.')
CTX = ssl.create_default_context()

MODELS = ['scaledown/toolcall:free', 'baidu/ernie-5.5-flash-preview:free',
          'liquid/lfm-3-1.7b:free', 'recursive/flint-v1.0:free',
          'nvidia/nemotron-3.5-lightning:free', 'nvidia/nemotron-3-ultra-550b-a55b:free',
          'google/gemma-4-26b-a4b-it:free', 'google/gemma-4-31b-it:free']

CFGS = [
    ('mt=8', {'max_tokens': 8}),
    ('mt=8 no-think', {'max_tokens': 8, 'reasoning': {'enabled': False}}),
    ('mt=32 exclude', {'max_tokens': 32, 'reasoning': {'effort': 'minimal', 'exclude': True}}),
]

with open(BANK, 'r', encoding='utf-8') as f:
    raw = f.read()
bank = json.loads(raw[raw.index('['):raw.rindex(']') + 1])


def prompt(item):
    b = ['Soal: ' + re.sub(r'\s+', ' ', item['q']).strip()[:900]]
    for i, o in enumerate(item['o'][:5]):
        b.append('ABCDE'[i] + '. ' + o[:200])
    return '\n'.join(b)


def huruf(content):
    for i, c in enumerate(content):
        x = c.upper()
        if 'A' <= x <= 'E':
            kiri = i == 0 or not content[i - 1].isalpha()
            kanan = i + 1 >= len(content) or not content[i + 1].isalpha()
            if kiri and kanan:
                return x
    return None


def call(model, extra, item):
    body = {'model': model, 'temperature': 0,
            'messages': [{'role': 'system', 'content': SISTEM},
                         {'role': 'user', 'content': prompt(item)}]}
    body.update(extra)
    req = urllib.request.Request(ENDPOINT, data=json.dumps(body).encode('utf-8'), method='POST')
    req.add_header('Content-Type', 'application/json')
    req.add_header('Authorization', 'Bearer ' + KEY)
    req.add_header('HTTP-Referer', 'https://jcom-v1.local')
    req.add_header('X-Title', 'JCOM v1')
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=45, context=CTX) as r:
            j = json.loads(r.read().decode('utf-8'))
    except urllib.error.HTTPError as e:
        return None, 'HTTP %d' % e.code, time.time() - t0
    except Exception as e:
        return None, 'ERR ' + type(e).__name__, time.time() - t0
    ch = (j.get('choices') or [{}])[0]
    content = ((ch.get('message') or {}).get('content') or '')
    u = j.get('usage') or {}
    det = u.get('completion_tokens_details') or {}
    return huruf(content), 'fin=%s reas=%s' % (ch.get('finish_reason'),
                                               det.get('reasoning_tokens')), time.time() - t0


results = {}
for m in MODELS:
    print('---', m, flush=True)
    for name, extra in CFGS:
        ok = 0
        times = []
        notes = []
        for item in bank[:3]:
            h, note, dt = call(m, extra, item)
            times.append(dt)
            if h is not None and h == 'ABCDE'[item['k']]:
                ok += 1
            notes.append('%s/%s' % (h or '-', note))
        avg = sum(times) / len(times)
        print('   %-14s %5.1fs ok=%d/3  %s' % (name, avg, ok, ' | '.join(notes)), flush=True)
        results[(m, name)] = (avg, ok)

print()
ranked = sorted(results.items(), key=lambda kv: (-kv[1][1], kv[1][0]))
print('BEST (correct first, then fastest):')
for (m, name), (avg, ok) in ranked[:6]:
    print('  %-45s %-14s %5.2fs ok=%d/3' % (m, name, avg, ok))
