# -*- coding: utf-8 -*-
# Which :free models actually answer with a single letter, how fast, and at what max_tokens.
import json, ssl, time, urllib.error, urllib.request

ENDPOINT = 'https://openrouter.ai/api/v1/chat/completions'
MODELS_URL = 'https://openrouter.ai/api/v1/models'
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


def get(url):
    req = urllib.request.Request(url)
    req.add_header('Authorization', 'Bearer ' + KEY)
    with urllib.request.urlopen(req, timeout=30, context=CTX) as r:
        return json.loads(r.read().decode('utf-8'))


def call(model, max_tokens):
    body = json.dumps({
        'model': model,
        'temperature': 0,
        'max_tokens': max_tokens,
        'messages': [{'role': 'system', 'content': SISTEM},
                     {'role': 'user', 'content': USER}],
    }).encode('utf-8')
    req = urllib.request.Request(ENDPOINT, data=body, method='POST')
    req.add_header('Content-Type', 'application/json')
    req.add_header('Authorization', 'Bearer ' + KEY)
    req.add_header('HTTP-Referer', 'https://jcom-v1.local')
    req.add_header('X-Title', 'JCOM v1')
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=45, context=CTX) as r:
            j = json.loads(r.read().decode('utf-8'))
    except urllib.error.HTTPError as e:
        return 'HTTP %d' % e.code, time.time() - t0, ''
    except Exception as e:
        return 'ERR ' + type(e).__name__, time.time() - t0, ''
    ch = (j.get('choices') or [{}])[0]
    msg = ch.get('message') or {}
    content = (msg.get('content') or '')
    fin = ch.get('finish_reason')
    used = (j.get('usage') or {}).get('completion_tokens')
    return repr(content)[:34] + ' fin=' + str(fin) + ' tok=' + str(used), time.time() - t0, model


print('== free models currently listed ==')
try:
    data = get(MODELS_URL)
    free = [m['id'] for m in data.get('data', []) if str(m.get('id', '')).endswith(':free')]
    print('count:', len(free))
    for f in free:
        print('  ', f)
except Exception as e:
    print('models list failed:', e)
    free = []

CANDS = ['meta-llama/llama-3.3-70b-instruct:free',
         'google/gemma-3-27b-it:free',
         'openrouter/free']

print()
print('== explicit calls ==')
for m in CANDS:
    for mt in (2, 8, 16):
        out, dt, _ = call(m, mt)
        print('%-45s max_tokens=%-3d %5.1fs %s' % (m, mt, dt, out))
