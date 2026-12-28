# Releasing Savewave

Savewave uses a single automated release pipeline in [`.github/workflows/release.yml`](../.github/workflows/release.yml) covering Windows (Tauri NSIS) and Android (universal signed APK).

## How it works

1. **Trigger**: Every push to `main` (ignoring `docs/**`, `*.md`, `site/**`, `.github/release-notes/**`, and commits containing `[skip ci]` or `chore(release)`) runs the release workflow.
2. **Prepare**: `scripts/release/next-version.mjs` finds the highest `vX.Y.Z` tag and increments the patch version (e.g. `2.0.4` → `2.0.5`). If `HEAD` is already tagged on a push event, the workflow skips releasing.
3. **Parallel builds**: The `windows` and `android` jobs run in parallel, each stamping versions via `scripts/release/set-version.mjs <version>` and producing:
   - `Savewave-X.Y.Z-windows-x64-setup.exe` (per-user NSIS installer)
   - `Savewave-X.Y.Z-android-universal.apk` (universal release-signed APK, verified with `apksigner`)
4. **Release**: Only after **both** builds pass does the `release` job generate `checksums-sha256.txt`, create tag `vX.Y.Z` and publish the GitHub Release via `softprops/action-gh-release@v2` (`generate_release_notes: true`), and commit the stamped version files back to `main` with `chore(release): vX.Y.Z [skip ci]`.

Existing `ci.yml` and `deploy-pages.yml` workflows continue to run independently.

## Forcing a minor or major bump

1. Open **Actions → Release → Run workflow** on GitHub.
2. Select `bump`: `patch` (default), `minor`, or `major`.
3. Run the workflow.

## Required repository secrets

Configure these under **Settings → Secrets and variables → Actions** for signed Android releases (the build fails clearly if any secret is missing):

| Secret | Description |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded release keystore (`.jks`) |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore store password |
| `ANDROID_KEY_ALIAS` | Signing key alias inside the keystore |
| `ANDROID_KEY_PASSWORD` | Signing key password |

> **Note:** Previous workflow versions used `ANDROID_STORE_PASSWORD`. Rename or copy that value to `ANDROID_KEYSTORE_PASSWORD` so both Android signing and future updates use the same stable keystore.

## Auto-updates

- **Desktop (Windows)**: Queries `https://api.github.com/repos/kuberbassi/savewave/releases/latest` 10s after launch and every 6h while the app is open, selects `*-windows-x64-setup.exe`, verifies the release download URL allowlist and SHA-256 digest, downloads to `app_data_dir/updates/`, runs the per-user NSIS installer silently (`/S /UPDATE /R`), and cleans up `updates/` on next start. Enabled by default (`autoUpdate: true`).
- **Android**: Checks GitHub latest release on app start and every 6h via WorkManager (plus rescheduling on boot), selects `*-android-universal.apk`, verifies SHA-256, and installs through a `PackageInstaller` session with `USER_ACTION_NOT_REQUIRED` on Android 12+ (falling back to the system install prompt on older Android).


## Ed25519 Checksum Signing Public Key
Releases automatically sign `checksums-sha256.txt` → `checksums-sha256.txt.sig` using the repository's `UPDATE_SIGNING_PRIVATE_KEY` secret. Verify with:
```sh
node scripts/release/sign-checksums.mjs --verify checksums-sha256.txt checksums-sha256.txt.sig MCowBQYDK2VwAyEASdO9y0w4N66P58C2CGnsgov3EvK5/cUUpYkQpHUP26Q=
```
