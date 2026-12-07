# AGENTS.md — Persistent Project Context & Multi-Chat Handoff

> **Purpose:** This file makes this repository 100% independent of any single AI chat session.
> Whenever you start a **new chat** (on this PC or after cloning from GitHub), simply tell your AI assistant:
> **"Read `AGENTS.md` and `docs/07-plan/tasks.md`, then continue from the next pending task."**

---

## 1. Product Vision & Approved Direction

- **Project:** Social Media Feed Controller (**Mindful Feed Co-Pilot** — Approach #2)
- **Platform:** Android (Kotlin + Jetpack Compose, minSdk 26, targetSdk 35, compileSdk 35)
- **Supported Targets:** Instagram Reels (`com.instagram.android`), Facebook Reels (`com.facebook.katana`, `com.facebook.lite`), YouTube Shorts (`com.google.android.youtube`) — isolated behind `FeedPlatformExtractor` & `PlatformExtractorRegistry`.
- **Core Strategy (Approved):**
  1. **Phase 1 (Current):** Build a **strictly read-only** Instagram Reels Accessibility Inspector to empirically validate caption/hashtag/creator accessibility on a real Android device.
  2. **Phase 2:** Build a 100% local, zero-network **Hybrid Lexicon + Hashtag + Creator Memory Classifier** (`:core-classifier`) and Preferences UI (`:core-data`).
  3. **Phase 3:** Build **Overlay / Soft-Nudge Co-Pilot** (default, Google Play safer) + optional gated **Auto-Skip Executor** (strictly for sideloaded/GitHub/F-Droid builds, never enabled until Phase 1 experiment passes).

---

## 2. Hard Engineering & Privacy Laws (Never Violate)

1. **Zero Network Permission in MVP:** `android.permission.INTERNET` MUST NOT appear in `AndroidManifest.xml`.
2. **No Screen Recording / No Keystroke Logging:** Never use `MediaProjection`, never listen to `TYPE_VIEW_TEXT_CHANGED`, never read `EditText` or password nodes.
3. **DM & Private Screen Exclusion:** `ScreenContextDetector` must detect and immediately discard text from Direct Messages, Search, Comments, and Profile screens.
4. **Play Policy Honesty:** `android:isAccessibilityTool="false"` always. Always present a Prominent Disclosure before directing users to Android Accessibility Settings.
5. **No Automated Scrolling Yet:** Do NOT implement `dispatchGesture` or automated skipping until Phase 1 (`T001` + Experiment D) is verified on a physical device and human-approved.

---

## 3. Repository Architecture

```text
D:\social-media-feed-controller\
├── app/                     # Compose Material 3 UI (Filter, Creators, Inspector tabs + Disclosure)
├── core-model/              # Pure Kotlin JVM models (ReelMetadata, ClassificationResult, FilterDecision, UserFilterPreferences)
├── core-classifier/         # Pure Kotlin LocalTopicClassifier + FilterPolicyEngine (100% JVM unit-tested)
├── core-data/               # Local SharedPreferences + StateFlow repository (prefs, Creator Memory, aggregate stats)
├── feature-action/          # CoPilotOverlayController (non-intrusive floating off-topic nudge banner)
├── feature-accessibility/   # FeedAccessibilityService, NodeSnapshot, InstagramReelsExtractor, DiagnosticRepository
├── docs/
│   └── 07-plan/tasks.md     # Living task board & acceptance criteria
├── .github/workflows/       # GitHub Actions CI (unit tests + debug APK cloud artifact)
├── AGENTS.md                # This handoff file (update after every completed task!)
└── README.md                # Developer setup & daily GitHub workflow
```

---

## 4. Current Status & Handoff Log

- **Current Phase:** `v2.0.0` MasteryFeed (Direction 1 — Native TikTok-for-Mastery Engine) — OLED Obsidian Studio UI (`DESIGN.md`), official YouTube Atom RSS Topic Graph fetcher, on-device Dwell-Time & Progression Ranker (`MasteryFeedRanker`), isolated single-video `VerticalPager` embed player, Insights Vault, and lightweight Reels/Shorts Redirect Shield. All Stage 4 Read-Only Code Review findings remediated.
- **Completed:**
  - `T000`: Technical Discovery Report & Product Direction Approval (Option 2: Mindful Feed Co-Pilot)
  - `T001`: Project Scaffold & Read-Only Instagram Reels Accessibility Inspector
  - `T003`: `:core-classifier` — Hybrid Lexicon + Hashtag Booster + Creator Memory + Strictness Policy (6 unit tests)
  - `T004`: `:core-data` — Persistent local preferences, Creator Memory, custom keywords, aggregate-only stats
  - `T005`: `:app` — Full 3-tab Jetpack Compose UI (`Filter`, `Creators`, `Inspector`) + Prominent Disclosure
  - `T006`: `:feature-action` — Mindful Co-Pilot floating overlay banner wired to live AccessibilityService pipeline
  - **Verification:** `.\gradlew.bat testDebugUnitTest :core-model:test :core-classifier:test assembleDebug --no-daemon` -> **BUILD SUCCESSFUL**
- **Next Task:** `T002` — Install `app/build/outputs/apk/debug/app-debug.apk` on a physical Android phone, test on 30 Instagram Reels, and tune `InstagramReelsExtractor` / `CategoryLexicon` based on real-device observations.

---

## 5. Build, Test & Low-Storage Cleanup Commands

```powershell
# Run all JVM unit tests
.\gradlew.bat testDebugUnitTest :core-model:test

# Build debug APK
.\gradlew.bat assembleDebug

# Free local disk space after pushing to GitHub (removes build outputs only)
.\gradlew.bat clean
```

> **Agent Rule:** After completing any task, always update Section 4 of `AGENTS.md` and `docs/07-plan/tasks.md` before finishing.
