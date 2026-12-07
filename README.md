# Social Media Feed Controller (Mindful Feed Co-Pilot)

An Android privacy-first personal content-filtering layer for short-form feeds (starting with Instagram Reels), built in Kotlin & Jetpack Compose using disciplined Spec-Driven Engineering.

## Key Principles
- **100% On-Device:** Zero `INTERNET` permission in MVP, zero telemetry, zero screen recording, zero keystroke logging.
- **Modular Architecture:** Strict separation between UI (`:app`), domain models (`:core-model`), accessibility extraction (`:feature-accessibility`), and upcoming local classification (`:core-classifier`) & action policy (`:feature-action`).
- **Chat-Independent Workflow:** Full engineering context lives in [`AGENTS.md`](AGENTS.md) and [`docs/07-plan/tasks.md`](docs/07-plan/tasks.md) so you can resume work in any new chat or on any machine.

## Daily GitHub Workflow (Keep Local Storage Light)

```powershell
# 1. Check status and commit your daily progress
git status
git add .
git commit -m "feat: <short summary>"
git push origin main

# 2. Optional: clean heavy local build outputs after pushing (GitHub Actions also builds the APK in the cloud)
.\gradlew.bat clean
```

## First-Time GitHub Remote Setup

```powershell
# Create an empty repository on GitHub (e.g., social-media-feed-controller), then:
git remote add origin https://github.com/<your-username>/social-media-feed-controller.git
git branch -M main
git push -u origin main
```

## Build & Test Locally

Requires JDK 17 and Android SDK 35 (`local.properties` sets `sdk.dir`, ignored by Git).

```powershell
.\gradlew.bat testDebugUnitTest :core-model:test
.\gradlew.bat assembleDebug
```
