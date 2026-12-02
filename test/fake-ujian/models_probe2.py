# -*- coding: utf-8 -*-
# For every :free model currently listed: does it answer "B" and how fast?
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


def post(model, max_tokens, models=None):
    body = {'temperature': 0, 'max_tokens': max_tokens,
            'messages': [{'role': 'system', 'content': SISTEM},
                         {'role': 'user', 'content': USER}]}
    if models:
        body['models'] = models
        body['route'] = 'fallback'
        body['model'] = models[0]
    else:
        body['model'] = model
    req = urllib.request.Request(ENDPOINT, data=json.dumps(body).encode('utf-8'), method='POST')
    req.add_header('Content-Type', 'application/json')
    req.add_header('Authorization', 'Bearer ' + KEY)
    req.add_header('HTTP-Referer', 'https://jcom-v1.local')
    req.add_header('X-Title', 'JCOM v1')
    t0 = time.time()
    try:
        with urllib.request.urlopen(req, timeout=60, context=CTX) as r:
            j = json.loads(r.read().decode('utf-8'))
    except urllib.error.HTTPError as e:
        return None, 'HTTP %d' % e.code, time.time() - t0, None
    except Exception as e:
        return None, 'ERR ' + type(e).__name__, time.time() - t0, None
    ch = (j.get('choices') or [{}])[0]
    content = ((ch.get('message') or {}).get('content') or '')
    fin = ch.get('finish_reason')
    h = None
    for i, c in enumerate(content):
        x = c.upper()
        if x < 'A' or x > 'E':
            continue
        kiri = i == 0 or not content[i - 1].isalpha()
        kanan = i + 1 >= len(content) or not content[i + 1].isalpha()
        if kiri and kanan:
            h = x
            break
    return h, (repr(content)[:26] + ' ' + str(fin)), time.time() - t0, j.get('model')


def models_list():
    req = urllib.request.Request(MODELS_URL)
    req.add_header('Authorization', 'Bearer ' + KEY)
    with urllib.request.urlopen(req, timeout=30, context=CTX) as r:
        d = json.loads(r.read().decode('utf-8'))
    return [m['id'] for m in d.get('data', []) if str(m.get('id', '')).endswith(':free')]


free = models_list()
print('free models:', len(free))
ok = []
for m in free:
    h2, info2, dt2, _ = post(m, 2)
    if h2:
        print('%-46s mt=2  %5.1fs %s' % (m, dt2, h2))
        ok.append((m, dt2, 2, h2))
        continue
    h8, info8, dt8, _ = post(m, 8)
    print('%-46s mt=2 %s | mt=8 %5.1fs %s' % (m, info2, dt8, (h8 or info8)))
    if h8:
        ok.append((m, dt8, 8, h8))

print()
print('== usable (letter returned) ==')
for m, dt, mt, h in sorted(ok, key=lambda x: x[1]):
    print('  %-46s %5.2fs mt=%d -> %s' % (m, dt, mt, h))

if ok:
    ids = [m for m, _, _, _ in sorted(ok, key=lambda x: x[1])]
    print()
    print('== fallback array test (models[3], route=fallback) ==')
    h, info, dt, used = post(None, 2, ids[:3])
    print('  ->', h, info, '%.1fs' % dt, 'served_by=', used)
