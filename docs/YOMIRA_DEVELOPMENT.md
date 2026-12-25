# Yomira Development Build

This workflow builds a privately used development APK from the public Yomira source repository. The source repository remains public; GitHub Actions artifacts are available according to repository access and GitHub's artifact access controls.

## Development identity

- Production application ID: `app.yomira`
- Debug application ID: `app.yomira.dev`
- Build variant: `debug`
- Target ABI: `arm64-v8a`

The debug suffix lets Yomira Development coexist with a production Yomira install. The first installation under the new application ID is a fresh Android app identity; Android will not automatically migrate Mihon/Yomira app-private data across application IDs. Back up the library in-app before moving any existing collection.

## One-time signing setup

Every development build must use the same signing certificate. If the signing key changes, Android will reject an in-place update and require uninstalling the previous development app.

Create one keystore on a trusted device and keep a secure offline backup. Never commit the keystore or its passwords to Git.

Example using a JDK `keytool`:

```bash
keytool -genkeypair -v \
  -keystore yomira-debug.keystore \
  -alias yomira-debug \
  -keyalg RSA -keysize 4096 -validity 10000
```

Add these four repository Actions secrets under **Settings → Secrets and variables → Actions**:

| Secret | Value |
|---|---|
| `YOMIRA_DEBUG_KEYSTORE_BASE64` | Base64-encoded contents of `yomira-debug.keystore` |
| `YOMIRA_DEBUG_STORE_PASSWORD` | Keystore password |
| `YOMIRA_DEBUG_KEY_ALIAS` | `yomira-debug` (or the alias chosen during generation) |
| `YOMIRA_DEBUG_KEY_PASSWORD` | Password for the key |

On a GNU coreutils environment, encode the keystore without line breaks using:

```bash
base64 -w 0 yomira-debug.keystore
```

Paste that output as the value of `YOMIRA_DEBUG_KEYSTORE_BASE64`. Do not put the base64 output in an issue, pull request, commit, or chat.

## Run a development build

1. Open **Actions → Yomira Development Build**.
2. Choose the branch to build.
3. Select **Run workflow**.
4. Leave validation checks disabled for a quick iteration, or enable them when a broader verification is needed.
5. When the run succeeds, download the artifact named `yomira-debug-<run>-<commit>`.
6. Extract `yomira-debug-arm64.apk` and install it over the existing Yomira Development app.

The artifact also includes `build-info.txt` and `SHA256SUMS.txt`. Artifacts expire after seven days.

## Update and data safety

An update can preserve app data only when all of the following remain compatible:

- Application ID remains `app.yomira.dev`.
- The signing certificate remains identical.
- The new APK's version code is not lower than the installed version.
- Android accepts the APK as an update.

Do not uninstall the development app between builds. Do not regenerate or rotate the keystore after the first installation. Back up the manga library before testing database migrations or other storage changes.

## Workflow behavior

- Manual trigger only (`workflow_dispatch`).
- Uses the repository's pinned checkout, Java, Gradle, and artifact-upload actions.
- Builds with `assembleDebug -Pdist=ci -Pinclude-telemetry=false`; Gradle-controlled telemetry is disabled while the CI distribution keeps the updater enabled.
- Optional checks: Spotless, debug unit tests, and SQLDelight migration verification.
- Builds the ARM64 debug APK and uploads a seven-day artifact.
- Does not publish a GitHub Release or alter the existing upstream-oriented build/release workflows.
