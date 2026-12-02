# -*- coding: utf-8 -*-
# Adds a difficulty field and appends 20 harder (HOTS) questions to bank.js.
import json, io, re

path = 'test/fake-ujian/bank.js'
raw = open(path, encoding='utf-8').read()
bank = json.loads(raw[raw.index('['):raw.rindex(']') + 1])

for b in bank:
    b['d'] = 2

hard = [
    {'q': 'Diketahui f(x) = 2x + 3 dan g(x) = x² − 1. Rumus komposisi (g ∘ f)(x) adalah ...',
     'o': ['4x² + 12x + 8', '4x² + 12x + 10', '4x² + 6x + 8', '2x² + 3', '4x² + 9x − 1'], 'k': 0},
    {'q': 'Suku ke-10 dari barisan aritmetika 3, 7, 11, 15, ... adalah ...',
     'o': ['35', '37', '38', '39', '43'], 'k': 3},
    {'q': 'Dua buah dadu dilempar sekali bersama-sama. Peluang muncul jumlah mata dadu paling sedikit 10 adalah ...',
     'o': ['1/9', '5/36', '1/12', '1/18', '1/6'], 'k': 4},
    {'q': 'Sebuah benda bermassa 2 kg dijatuhkan dari ketinggian 20 m tanpa kecepatan awal. Jika g = 10 m/s², energi kinetik benda tepat sebelum menyentuh tanah adalah ...',
     'o': ['200 J', '300 J', '350 J', '400 J', '500 J'], 'k': 3},
    {'q': 'pH larutan NaOH 0,001 M pada suhu 25 °C adalah ...',
     'o': ['3', '9', '10', '11', '13'], 'k': 3},
    {'q': 'Organel sel yang berperan sebagai tempat sintesis protein adalah ...',
     'o': ['Mitokondria', 'Lisosom', 'Ribosom', 'Badan Golgi', 'Retikulum endoplasma kasar'], 'k': 2},
    {'q': 'Artikel berjudul "Een Eereschuld" (Hutang Kehormatan) yang menjadi dasar Politik Etis Belanda ditulis oleh ...',
     'o': ['Douwes Dekker', 'Conrad Theodore van Deventer', 'Van den Bosch', 'Snouck Hurgronje', 'Multatuli'], 'k': 1},
    {'q': 'Hubungan makna konjungsi "agar" pada kalimat "Ia bekerja keras agar keluarganya sejahtera" adalah ...',
     'o': ['sebab', 'tujuan', 'akibat', 'syarat', 'pertentangan'], 'k': 1},
    {'q': 'Majas pada ungkapan "wajahnya bulan" dalam puisi tersebut adalah ...',
     'o': ['personifikasi', 'simile', 'metafora', 'hiperbola', 'litotes'], 'k': 2},
    {'q': 'The report ___ by the committee before the deadline yesterday.',
     'o': ['submit', 'submitted', 'was submitted', 'submits', 'is submitting'], 'k': 2},
    {'q': 'Had I known you were coming, I ___ the cake myself.',
     'o': ['will bake', 'would bake', 'would have baked', 'had baked', 'baked'], 'k': 2},
    {'q': 'Nilai dari ²log 8 + ²log 4 adalah ...',
     'o': ['2', '3', '6', '7', '5'], 'k': 4},
    {'q': 'Jumlah akar-akar persamaan kuadrat x² + 4x − 12 = 0 adalah ...',
     'o': ['4', '12', '−12', '−4', '3'], 'k': 3},
    {'q': 'Dua resistor 6 Ω dan 3 Ω dirangkai paralel. Hambatan penggantinya adalah ...',
     'o': ['9 Ω', '4,5 Ω', '2 Ω', '1,5 Ω', '2,5 Ω'], 'k': 2},
    {'q': 'Jumlah atom hidrogen dalam 1 mol CH₄ adalah ... (L = 6,02 × 10²³)',
     'o': ['6,02 × 10²³', '1,204 × 10²⁴', '1,806 × 10²⁴', '6,02 × 10²⁴', '2,408 × 10²⁴'], 'k': 4},
    {'q': 'Alat pembayaran non-tunai berbasis kartu yang saldonya harus diisi ulang terlebih dahulu disebut ...',
     'o': ['kartu kredit', 'e-money', 'cek', 'giro', 'transfer antarbank'], 'k': 1},
    {'q': 'Perubahan sosial yang berlangsung cepat dan mendasar dalam kehidupan masyarakat disebut ...',
     'o': ['evolusi', 'difusi', 'akulturasi', 'revolusi', 'asimilasi'], 'k': 3},
    {'q': 'Berhembusnya angin muson barat di Indonesia menyebabkan terjadinya ...',
     'o': ['musim kemarau', 'musim hujan', 'cuaca panas ekstrem', 'angin puting beliung', 'gelombang tinggi di pantai utara'], 'k': 1},
    {'q': 'Amandemen pertama UUD 1945 dilakukan pada tahun ...',
     'o': ['1998', '2000', '1999', '2001', '2002'], 'k': 2},
    {'q': 'Pada paragraf deduktif, kalimat utama terletak di ...',
     'o': ['awal paragraf', 'akhir paragraf', 'tengah paragraf', 'awal dan akhir paragraf', 'seluruh paragraf'], 'k': 0},
]

for h in hard:
    h['d'] = 3
    bank.append(h)

body = 'window.BANK = ' + json.dumps(bank, ensure_ascii=False, indent=2) + ';\n'
with io.open(path, 'w', encoding='utf-8', newline='\n') as f:
    f.write(body)
print('wrote', len(bank), 'items')
print('difficulty', {d: sum(1 for b in bank if b['d'] == d) for d in (2, 3)})
print('keys', {k: sum(1 for b in bank if b['k'] == k) for k in range(5)})
