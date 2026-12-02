#!/usr/bin/env bash
# One release: bump versionCode, build + sign both AI APKs, refresh the checksum table,
# commit, tag, push and upload the assets.
#
#   bash build/jc-ai/release.sh v32.0-r1
#
# The tag's leading number MUST equal versionCode: the in-app updater compares
# PackageInfo.versionCode with the numeric part of the GitHub release tag, so a tag that
# never moves means no update is ever offered on the phone.
set -e
REPO="/c/Users/bian/jcom-re"
WORK="/tmp/jcom"
TAG="${1:?usage: release.sh v<versionCode>.0-r1}"
CODE="$(printf '%s' "$TAG" | sed -E 's/^v?([0-9]+).*/\1/')"
case "$CODE" in ''|*[!0-9]*) echo "bad tag: $TAG" >&2; exit 1;; esac
NAME="$CODE.0"

cd "$REPO"

echo "== bump versionCode $CODE ($NAME) =="
python build/jc-ai/bump_version.py "$WORK/base2" "$CODE" "$NAME"
if [ -d "$WORK/base2clone" ]; then
  python build/jc-ai/bump_version.py "$WORK/base2clone" "$CODE" "$NAME"
fi

echo "== builds =="
bash build/jc-ai/build_v1_ai.sh
bash build/jc-ai/build_v1_ai_clone.sh

echo "== checksums =="
python - <<'PY'
import hashlib, io, re
files = ['build/jcom-v1-ai-signed.apk', 'build/jcom-v1-ai-clone-signed.apk']
h = {f: hashlib.md5(open(f, 'rb').read()).hexdigest() for f in files}
p = 'docs/06-verification.md'
s = io.open(p, encoding='utf-8').read()
for f, md5 in h.items():
    s = re.sub(r'(\| `' + re.escape(f) + r'` \| [\d,]+ \| `)[0-9a-f]{32}(` \|)',
               r'\g<1>' + md5 + r'\2', s)
io.open(p, 'w', encoding='utf-8', newline='\n').write(s)
for f, md5 in h.items():
    print(md5, f)
PY

echo "== commit / tag / push =="
git add -A
git -c user.name="nyx-dev-officials" -c user.email="nyx-dev-officials@users.noreply.github.com" \
  commit -q -m "release: $TAG" || echo "(nothing to commit)"
git tag -f "$TAG"
git push origin master
git push -f origin "$TAG"

echo "== release =="
if gh release view "$TAG" >/dev/null 2>&1; then
  gh release upload --clobber "$TAG" build/jcom-v1-ai-signed.apk build/jcom-v1-ai-clone-signed.apk
else
  gh release create "$TAG" --title "JCom rebuild $TAG" --notes-file RELEASE_NOTES.md \
     build/jcom-v1-ai-signed.apk build/jcom-v1-ai-clone-signed.apk
fi
gh release view "$TAG" --json assets | python -c "import json,sys;d=json.load(sys.stdin);[print(a['name'],a['size'],a.get('digest','')[7:23]) for a in d['assets']]"
