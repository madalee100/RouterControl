# HANDOFF.md — Project Status & Operational Handoff

Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.  
Repository: `https://github.com/madalee100/RouterControl`

---

## 1. Current Status — `v1.0.0` Ready ✅
- **Local Toolchain Installed & Verified:**
  - Eclipse Temurin **JDK 17** (`JAVA_HOME`)
  - **Android SDK API 35** (`platforms;android-35`, `build-tools;35.0.0`, `platform-tools`, `ANDROID_HOME`)
  - **Gradle Wrapper 8.11.1** (`gradlew` / `gradlew.bat`)
- **Build & Test Verification:**
  - `.\gradlew.bat testDebugUnitTest` — **All 6 test suites PASSED** ✅
  - `.\gradlew.bat lintVitalRelease` — **PASSED** ✅
  - `app\build\outputs\apk\debug\app-debug.apk` — **22.39 MB** ✅
  - `app\build\outputs\apk\release\app-release.apk` — **3.46 MB (R8 minified & resource-shrunk)** ✅
- **GitHub Repository & CI/CD:**
  - Pushed to `https://github.com/madalee100/RouterControl` (`main` + tag `v1.0.0`).
  - `.github/workflows/ci.yml` runs tests, lint, and debug builds on every push/PR.
  - `.github/workflows/release.yml` automatically builds, signs, generates `.sha256`, and publishes `RouterControl-<tag>.apk` to **GitHub Releases** whenever a `v*` tag is pushed.

---

## 2. Important Note for Seamless Live In-App Updates (Release Keystore)

> [!IMPORTANT]
> For Android to perform **in-place live updates** from GitHub Releases without forcing users to uninstall the previous version, **every public release APK MUST be signed with the exact same Release Keystore** and have a strictly higher `versionCode`.

### Generate Your Permanent Release Keystore Once (Keep Private — Never Commit!)
```powershell
keytool -genkey -v -keystore routercontrol-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias routercontrol
```
Then add these 4 secrets to `https://github.com/madalee100/RouterControl/settings/secrets/actions`:
1. `KEYSTORE_BASE64`:
   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("routercontrol-release.jks")) | Set-Clipboard
   ```
2. `KEYSTORE_PASSWORD`
3. `KEY_ALIAS` (`routercontrol`)
4. `KEY_PASSWORD`

### Publishing Future Live Updates (`v1.0.1`, `v1.1.0`, ...)
1. Increment `versionCode` and `versionName` in `app/build.gradle.kts` and document changes in `CHANGELOG.md`.
2. Commit and push with a new tag:
   ```powershell
   git add -A
   git commit -m "release: v1.0.1"
   git tag v1.0.1
   git push origin main --tags
   ```
3. GitHub Actions builds and publishes `RouterControl-v1.0.1.apk` + `.sha256` to **GitHub Releases**.
4. Inside **Router Control → Settings → Live Updates (GitHub Releases)**, users tap **Check for Updates → Download & Update** to upgrade in-place with all saved routers, AP credentials, and schedules preserved.

---

## 3. Local Build Tip (Windows `D:\APK`)
Use `--project-cache-dir "$env:LOCALAPPDATA\RouterControlGradleCache"` if Windows blocks creating `.gradle` subdirectories directly under `D:\APK`:
```powershell
.\gradlew.bat testDebugUnitTest assembleRelease --project-cache-dir "$env:LOCALAPPDATA\RouterControlGradleCache"
```
