"""Build app/src/main/assets/words.txt (most frequent first).

Order:
  1. wordlist/common.txt and wordlist/everyday.txt (hand-ordered everyday words)
  2. dictionary words ranked by how often they appear in English text found on this machine
  3. the rest of the dictionary, shortest first

Needs the hunspell en_US dictionary (Ubuntu: sudo apt-get install -y hunspell-en-us).
Usage: python3 tools/make_words.py app/src/main/assets/words.txt
"""
import collections, glob, os, re, sys

out_path = sys.argv[1]
here = os.path.dirname(os.path.abspath(__file__))
root = os.path.dirname(here)

# ---- dictionary vocabulary (hunspell, with suffix/prefix forms expanded) ----
sfx = collections.defaultdict(list)
pfx = collections.defaultdict(list)
for line in open('/usr/share/hunspell/en_US.aff', encoding='utf-8', errors='ignore'):
    p = line.split()
    if len(p) >= 5 and p[0] in ('SFX', 'PFX'):
        strip = '' if p[2] == '0' else p[2]
        add = '' if p[3] == '0' else p[3].split('/')[0]
        rx = None if p[4] == '.' else re.compile(p[4] + '$' if p[0] == 'SFX' else '^' + p[4])
        (sfx if p[0] == 'SFX' else pfx)[p[1]].append((strip, add, rx))

vocab = set()
for line in open('/usr/share/hunspell/en_US.dic', encoding='utf-8', errors='ignore').read().splitlines()[1:]:
    w, _, flags = line.partition('/')
    forms = {w}
    for f in flags:
        for strip, add, rx in sfx.get(f, []):
            if (rx and not rx.search(w)) or (strip and not w.endswith(strip)):
                continue
            forms.add((w[:-len(strip)] if strip else w) + add)
        for strip, add, rx in pfx.get(f, []):
            if rx and not rx.search(w):
                continue
            forms.add(add + w[len(strip):])
    for x in forms:
        if re.fullmatch(r"[a-z]+", x):
            vocab.add(x)
print('dictionary words:', len(vocab))

# ---- word counts from English prose on this machine ----
counts = collections.Counter()
tok = re.compile(r"[A-Za-z]+")
roots = ['/usr/share/doc'] + glob.glob('/usr/lib/python3*') + ['/usr/local/lib', '/opt']
files = 0
budget = 6_000_000  # tokens
for r in roots:
    for dp, dn, fn in os.walk(r):
        for f in fn:
            if not (f.endswith(('.md', '.txt', '.rst', '.html'))
                    or f.upper().startswith(('README', 'LICENSE', 'COPYING', 'CHANGELOG'))):
                continue
            try:
                t = open(os.path.join(dp, f), encoding='utf-8', errors='ignore').read(2_000_000)
            except Exception:
                continue
            if f.endswith('.html'):
                t = re.sub(r'<[^>]+>', ' ', t)
            files += 1
            for m in tok.findall(t):
                if m[1:] != m[1:].lower():  # skip camelCase / ALLCAPS
                    continue
                counts[m.lower()] += 1
                budget -= 1
            if budget <= 0:
                break
        if budget <= 0:
            break
    if budget <= 0:
        break
print('scanned files:', files)

# ---- assemble ----
out, seen = [], set()
def add(w):
    if w and w not in seen:
        seen.add(w)
        out.append(w)

for name in ('common.txt', 'everyday.txt'):
    for w in open(os.path.join(root, 'wordlist', name), encoding='utf-8').read().split():
        add(w.lower())
hand = len(out)
for w, c in counts.most_common():
    if c >= 3 and w in vocab:
        add(w)
ranked = len(out)
for w in sorted(vocab, key=lambda w: (len(w), w)):
    if len(w) >= 4 and re.search('[aeiouy]', w):
        add(w)

os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
with open(out_path, 'w', encoding='utf-8') as fh:
    fh.write('\n'.join(out) + '\n')
print(f'hand-ordered {hand}, ranked {ranked - hand}, rest {len(out) - ranked}, total {len(out)}')
