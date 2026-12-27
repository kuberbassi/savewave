# Code signing policy

Windows Authenticode code signing via SignPath Foundation is **planned / pending approval**. Until approved, Windows installers are unsigned and verified via SHA-256 checksums (`checksums-sha256.txt`), optional Ed25519 detached signatures (`checksums-sha256.txt.sig`), and GitHub Artifact Attestations.

Once approved:
Free code signing provided by [SignPath.io](https://about.signpath.io/), certificate by [SignPath Foundation](https://signpath.org/).

## Team roles
- **Committers and reviewers:** [@kuberbassi](https://github.com/kuberbassi) (repository owner; MFA enabled on GitHub and SignPath)
- **Approvers:** [@kuberbassi](https://github.com/kuberbassi) (every signing request requires manual approval)

## Signed vs. upstream binaries
Only first-party Savewave binaries compiled from this repository by GitHub Actions are intended for signing. Bundled or downloaded upstream open-source binaries (such as `yt-dlp` and `ffmpeg`) are not signed with this project's certificate.

## Privacy policy
This program will not transfer any information to other networked systems unless specifically requested by the user or the person installing or operating it.

Network activity is limited to:
- Fetching media from user-submitted URLs and checking/updating `yt-dlp` when requested or enabled.
- Checking `https://api.github.com/repos/kuberbassi/savewave/releases/latest` (and downloading official updates from GitHub Releases) when auto-update or manual update check is enabled.

## Uninstallation
Windows per-user installs can be removed cleanly via **Windows Settings → Apps → Installed apps → Savewave → Uninstall**. Android builds can be uninstalled via standard Android app settings.

For security reporting, see [SECURITY.md](SECURITY.md).
