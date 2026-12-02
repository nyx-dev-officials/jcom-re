# -*- coding: utf-8 -*-
# Fast probe: short timeout, only the models that may still work.
import json, os, re, ssl, time, urllib.error, urllib.request
from concurrent.futures import ThreadPoolExecutor

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
BANK = os.path.join(ROOT, 'test', 'fake-ujian', 'bank.js')
ENDPOINT = 'https://openrouter.ai/api/v1/chat/completions'
KEY = 'sk-or-v1-ISI_KEY_OPENROUTER_KAMU'
SISTEM = ('You are an Indonesian exam solver. Reply ONLY with a single uppercase letter: '
          'A, B, C, D, or E. No punctuation, no explanation.')
CTX = ssl.create_default_context()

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
    body = {'model': model, 'temperature': 0, 'seed': 7,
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
        with urllib.request.urlopen(req, timeout=20, context=CTX) as r:
            j = json.loads(r.read().decode('utf-8'))
    except urllib.error.HTTPError as e:
        return None, 'HTTP %d' % e.code, time.time() - t0
    except Exception as e:
        return None, 'ERR ' + type(e).__name__, time.time() - t0
    ch = (j.get('choices') or [{}])[0]
    content = ((ch.get('message') or {}).get('content') or '')
    u = j.get('usage') or {}
    det = u.get('completion_tokens_details') or {}
    return huruf(content), 'fin=%s reas=%s tok=%s' % (ch.get('finish_reason'),
                                                      det.get('reasoning_tokens'),
                                                      u.get('completion_tokens')), time.time() - t0


MODELS = ['recursive/flint-v1.0:free', 'nvidia/nemotron-3.5-lightning:free',
          'nvidia/nemotron-3-ultra-550b-a55b:free', 'google/gemma-4-26b-a4b-it:free',
          'google/gemma-4-31b-it:free']
CFGS = [('mt=8', {'max_tokens': 8}), ('mt=64', {'max_tokens': 64}),
        ('mt=8 nothink', {'max_tokens': 8, 'reasoning': {'enabled': False}})]


def job(args):
    m, name, extra, item = args
    h, note, dt = call(m, extra, item)
    return m, name, h, note, dt, item['k']


tasks = [(m, n, e, it) for m in MODELS for n, e in CFGS for it in bank[:3]]
out = {}
with ThreadPoolExecutor(max_workers=6) as ex:
    for m, name, h, note, dt, k in ex.map(job, tasks):
        out.setdefault((m, name), []).append((h, note, dt, k))

for (m, name), rows in out.items():
    ok = sum(1 for h, note, dt, k in rows if h == 'ABCDE'[k])
    avg = sum(r[2] for r in rows) / len(rows)
    print('%-45s %-13s %5.1fs ok=%d/3  %s' % (
        m, name, avg, ok, ' | '.join('%s %s' % (h or '-', n.split()[0]) for h, n, _, _ in rows)), flush=True)
