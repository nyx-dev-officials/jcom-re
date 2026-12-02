# 08 — Release procedure

Releases are GitHub Releases on
<https://github.com/nyx-dev-officials/jcom-re/releases>. One release per rebuild batch;
tag format `v<versionName>-r<n>` (e.g. `v31.0-r1`).

## Before tagging

1. Rebuild whatever changed (`docs/03-build.md`).
2. Recompute checksums and update `docs/06-verification.md`:

   ```bash
   python -c "import hashlib;print(hashlib.md5(open('build/jcom-v1-ai-clone-signed.apk','rb').read()).hexdigest())"
   ```

3. Verify package ID, label and signature on every APK:

   ```bash
   "$LOCALAPPDATA/Android/Sdk/build-tools/36.0.0/aapt2.exe" dump badging build/<apk>.apk | head -3
   "$LOCALAPPDATA/Android/Sdk/build-tools/36.0.0/apksigner.bat" verify --print-certs build/<apk>.apk
   ```

4. Update `RELEASE_NOTES.md` (asset table + what changed + known limits).
5. Commit and push `master`.

## Tag and publish

```bash
git tag -a v31.0-r1 -m "JCom Droid Sekolah rebuild v31.0-r1"
git push origin v31.0-r1

gh release create v31.0-r1 \
  build/jcom-v1-ai-signed.apk \
  build/jcom-v1-ai-clone-signed.apk \
  build/jcom-v1-ai-fakeexam-signed.apk \
  build/jcom-v1-locked-signed.apk \
  build/jcom-final-signed.apk \
  --title "JCom Droid Sekolah rebuild v31.0-r1" \
  --notes-file RELEASE_NOTES.md
```

Do **not** attach `jcom-original.apk` to a release (it is Play-signed third-party code and
already in the repo for reference only). Do not attach `.idsig` files.

## After publishing

- Check the release page renders the asset table.
- Keep `v31.0-r1` immutable. Fix-forward with `v31.0-r2`; never replace assets in place.
