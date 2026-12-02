# -*- coding: utf-8 -*-
# Accuracy + latency on 10 real bank questions with reasoning disabled.
import json, os, re, ssl, time, urllib.error, urllib.request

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


def call(model, item):
    body = {'model': model, 'temperature': 0, 'seed': 7, 'max_tokens': 8,
            'reasoning': {'enabled': False},
            'messages': [{'role': 'system', 'content': SISTEM},
                         {'role': 'user', 'content': prompt(item)}]}
    req = urllib.request.Request(ENDPOINT, data=json.dumps(body).encode('utf-8'), method='POST')
    req.add_header('Content-Type', 'application/json')
    req.add_header('Authorization', 'Bearer ' + KEY)
    req.add_header('HTTP-Referer', 'https://jcom-v1.local')
    req.add_header('X-Title', 'JCOM v1')
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=25, context=CTX) as r:
            j = json.loads(r.read().decode('utf-8'))
    except urllib.error.HTTPError as e:
        return None, 'HTTP %d' % e.code, time.time() - t0
    except Exception as e:
        return None, 'ERR ' + type(e).__name__, time.time() - t0
    ch = (j.get('choices') or [{}])[0]
    content = ((ch.get('message') or {}).get('content') or '')
    return huruf(content), (ch.get('finish_reason') or '?'), time.time() - t0


MODELS = ['nvidia/nemotron-3-ultra-550b-a55b:free',
          'nvidia/nemotron-3.5-lightning:free',
          'nvidia/nemotron-3.5-super-vl:free',
          'nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free']

for m in MODELS:
    ok = gagal = 0
    times = []
    salah = []
    for i, item in enumerate(bank[:10]):
        h, note, dt = call(m, item)
        times.append(dt)
        if h is None:
            gagal += 1
        elif h == 'ABCDE'[item['k']]:
            ok += 1
        else:
            salah.append('%d:%s!=%s' % (i + 1, h, 'ABCDE'[item['k']]))
    print('%-52s ok=%2d/10 gagal=%d avg=%.1fs max=%.1fs %s' % (
        m, ok, gagal, sum(times) / len(times), max(times), ' '.join(salah)), flush=True)
