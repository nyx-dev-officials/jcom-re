# -*- coding: utf-8 -*-
# The free tier is now all reasoning models: a 2-token budget gives empty content.
# Try bigger budgets and OpenRouter's reasoning controls.
import json, ssl, time, urllib.error, urllib.request

ENDPOINT = 'https://openrouter.ai/api/v1/chat/completions'
KEY = 'sk-or-v1-ISI_KEY_OPENROUTER_KAMU'
CTX = ssl.create_default_context()

SISTEM = ('You are an Indonesian exam solver. Reply ONLY with a single uppercase letter: '
          'A, B, C, D, or E. No punctuation, no explanation.')
USER = ('Soal: Dikarenakan teks laporan hasil observasi merupakan laporan, maka harus '
        'menggunakan istilah ilmiah. Hal ini dilakukan untuk....\n'
        'A. Meyakinkan pembaca tentang fakta\n'
        'B. Meyakinkan pembaca bahwa tulisan tersebut dibuat dengan menyertakan ilmu pengetahuan\n'
        'C. Menyakinkan kepada pembaca jika karya tersebut salah.\n'
        'D. Penggunaan aspek kebahasaan yang tepat\n'
        'E. Menilai suatu karya ilmiah\n')

MODELS = ['nvidia/nemotron-3.5-lightning:free',
          'nvidia/nemotron-3-ultra-550b-a55b:free',
          'recursive/flint-v1.0:free',
          'google/gemma-4-26b-a4b-it:free']


def call(model, extra):
    body = {'model': model, 'temperature': 0,
            'messages': [{'role': 'system', 'content': SISTEM},
                         {'role': 'user', 'content': USER}]}
    body.update(extra)
    req = urllib.request.Request(ENDPOINT, data=json.dumps(body).encode('utf-8'), method='POST')
    req.add_header('Content-Type', 'application/json')
    req.add_header('Authorization', 'Bearer ' + KEY)
    req.add_header('HTTP-Referer', 'https://jcom-v1.local')
    req.add_header('X-Title', 'JCOM v1')
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=90, context=CTX) as r:
            j = json.loads(r.read().decode('utf-8'))
    except urllib.error.HTTPError as e:
        return 'HTTP %d' % e.code, time.time() - t0
    except Exception as e:
        return 'ERR ' + type(e).__name__, time.time() - t0
    ch = (j.get('choices') or [{}])[0]
    content = ((ch.get('message') or {}).get('content') or '')
    u = j.get('usage') or {}
    det = u.get('completion_tokens_details') or {}
    return '%r fin=%s tok=%s reas=%s' % (content[:20], ch.get('finish_reason'),
                                         u.get('completion_tokens'),
                                         det.get('reasoning_tokens')), time.time() - t0


CFG = [
    ('mt=64', {'max_tokens': 64}),
    ('mt=256', {'max_tokens': 256}),
    ('no-think mt=4', {'max_tokens': 4, 'reasoning': {'enabled': False}}),
    ('effort-lite mt=8', {'max_tokens': 8, 'reasoning': {'effort': 'minimal', 'exclude': True}}),
]

for m in MODELS:
    print('---', m)
    for name, extra in CFG:
        out, dt = call(m, extra)
        print('   %-16s %5.1fs %s' % (name, dt, out))
