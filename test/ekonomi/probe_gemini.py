# -*- coding: utf-8 -*-
"""Measure the 20 ekonomi PGK questions on Gemini, mirroring JcAiSolver.

Same prompts, temperature 0, thinking disabled. Two passes in `app` mode: answer,
then audit the letter set (exactly what the APK does).

usage: python probe_gemini.py KEY [models] [mode] [count]
  models: comma list, default gemini-3-flash-preview,gemini-2.5-flash,gemini-2.5-flash-lite
  mode:   single (1 pass) | app (2 passes, default)
Handles 429 with backoff instead of stopping.
"""
import json, os, re, ssl, sys, time, urllib.error, urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
BASE = 'https://generativelanguage.googleapis.com/v1beta/models/'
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

if len(sys.argv) < 2:
    sys.exit(__doc__)
KEY = sys.argv[1]
MODELS = (sys.argv[2] if len(sys.argv) > 2 else
          'gemini-3-flash-preview,gemini-2.5-flash,gemini-2.5-flash-lite').split(',')
MODE = sys.argv[3] if len(sys.argv) > 3 else 'app'
N = int(sys.argv[4]) if len(sys.argv) > 4 else 20

with open(os.path.join(HERE, 'soal.js'), 'r', encoding='utf-8') as f:
    raw = f.read()
SOAL = json.loads(raw[raw.index('['):raw.rindex(']') + 1])[:N]


def prompt(item):
    b = ['Soal: ' + re.sub(r'\s+', ' ', item['q']).strip()[:900]]
    for i, o in enumerate(item['o'][:5]):
        b.append('ABCDE'[i] + '. ' + o[:200])
    return '\n'.join(b)


def call(model, sistem, user, max_tok=20, no_think=True):
    body = {
        'contents': [{'role': 'user', 'parts': [{'text': sistem + '\n\n' + user}]}],
        'generationConfig': {'temperature': 0, 'maxOutputTokens': max_tok},
    }
    if no_think:
        body['generationConfig']['thinkingConfig'] = {'thinkingBudget': 0}
    data = json.dumps(body).encode()
    url = BASE + model + ':generateContent?key=' + KEY
    t0 = time.time()
    for attempt in range(5):
        req = urllib.request.Request(url, data=data, method='POST')
        req.add_header('Content-Type', 'application/json')
        try:
            with urllib.request.urlopen(req, timeout=60, context=ssl.create_default_context()) as r:
                j = json.load(r)
            txt = ''
            cands = j.get('candidates') or []
            if cands:
                for p in ((cands[0].get('content') or {}).get('parts') or []):
                    if not p.get('thought'):
                        txt += p.get('text', '')
            return txt, time.time() - t0, None
        except urllib.error.HTTPError as e:
            msg = e.read().decode('utf-8', 'replace')
            if e.code == 429 or e.code == 503:
                time.sleep(2 + attempt * 3)
                continue
            if e.code == 400 and no_think:
                return call(model, sistem, user, max_tok, False)
            return None, time.time() - t0, 'HTTP %d %s' % (e.code, msg[:110].replace('\n', ' '))
        except Exception as ex:
            return None, time.time() - t0, 'ERR ' + type(ex).__name__
    return None, time.time() - t0, 'HTTP 429 after retries'


def letters(txt):
    out = set()
    for i, c in enumerate(txt or ''):
        x = c.upper()
        if x < 'A' or x > 'E':
            continue
        kiri = i == 0 or not txt[i - 1].isalpha()
        kanan = i + 1 >= len(txt) or not txt[i + 1].isalpha()
        if kiri and kanan:
            out.add(x)
    if not out:
        out = {c.upper() for c in (txt or '') if 'A' <= c.upper() <= 'E'}
    return ''.join(sorted(out))


def key_of(item):
    return ''.join('ABCDE'[i] for i in item['k'])


for model in MODELS:
    print('\n=== %s (%s pass) ===' % (model, '2' if MODE == 'app' else '1'))
    tepat = parsial = salah = gagal = 0
    waktu = []
    for i, item in enumerate(SOAL):
        kunci = key_of(item)
        pr = prompt(item)
        txt, dt, err = call(model, SISTEM, pr)
        ans = letters(txt)
        if MODE == 'app' and ans:
            txt2, dt2, err2 = call(model, SISTEM_VERIF, pr + '\nProposed answer: ' + ans)
            a2 = letters(txt2)
            if a2:
                ans = a2
            dt += dt2
        if err or not ans:
            gagal += 1
            print('%-3d %-7s %-7s %-5s %s' % (i + 1, ans or '-', kunci, '-', err))
            continue
        waktu.append(dt)
        if ans == kunci:
            tepat += 1
            v = 'TEPAT'
        elif set(ans) <= set(kunci):
            parsial += 1
            v = 'sebagian'
        else:
            salah += 1
            v = 'salah'
        print('%-3d %-7s %-7s %-5.1f %s' % (i + 1, ans, kunci, dt, v))
    tot = len(SOAL)
    avg = (sum(waktu) / len(waktu)) if waktu else 0
    print('tepat %d/%d (%.0f%%) | sebagian %d | salah %d | gagal %d | avg %.1fs' % (
        tepat, tot, 100.0 * tepat / tot, parsial, salah, gagal, avg))
