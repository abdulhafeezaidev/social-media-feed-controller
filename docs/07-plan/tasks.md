# Implementation Task Board — Social Media Feed Controller

> **Approved Direction:** Option 2 — Mindful Feed Co-Pilot (Overlay/Nudge default + Creator Memory + Gated Experimental Auto-Skip).  
> **Workflow:** Update checkboxes and `AGENTS.md` after every task so any new chat can pick up immediately.

## Phase 1: Accessibility Diagnostic Spike (Read-Only)
- [x] **`T000`** Technical Discovery & Product Direction Approval
- [x] **`T001`** Project Scaffold & Read-Only Instagram Reels Accessibility Inspector
  - Multi-module Gradle setup (`:app`, `:core-model`, `:feature-accessibility`)
  - Zero `INTERNET` permission, `isAccessibilityTool="false"`, scoped to `com.instagram.android`
  - Prominent in-app disclosure before opening Accessibility Settings
  - Pure-Kotlin `NodeSnapshot` + `InstagramReelsExtractor` with DM/password exclusion
  - Unit tests verifying Reels extraction and DM/password rejection
  - Passing `./gradlew testDebugUnitTest :core-model:test assembleDebug`
- [ ] **`T002`** Empirical Experiment D on Physical Android Device
  - Test 30 Reels (10 Tech/Edu, 10 Entertainment/Meme, 5 Ads, 5 DM/Comment/Profile negative checks)
  - Record capture rate %, latency p95, and false-trigger rate in `docs/01-discovery/experiment-d-results.md`
  - Human Gate **G1**: Go / Pivot decision before Phase 2

## Phase 2: Local Classifier & User Preferences
- [x] **`T003`** Build `:core-classifier` (Hybrid Lexicon + Hashtag Booster + Creator Memory + Strictness Policy) with JUnit suite
- [x] **`T004`** Build `:core-data` (Persistent local preferences, Creator Memory, custom keywords & aggregate stats)
- [x] **`T005`** Build Preferences & Category Selection Compose UI (`Technology`, `Education`, `Programming`, `Podcasts`, `Science`, `Business`, `Entertainment`, strictness levels, Creators tab, Inspector tab)

## Phase 3: Action Layer (Requires Gate G2 Approval)
- [x] **`T006`** Build `:feature-action` Overlay Co-Pilot (non-intrusive floating banner with 1-tap Trust Creator / Dismiss / Pause)
- [ ] **`T007`** (Optional / Sideload Flavor Only) Gated `GestureSkipExecutor` with cooldown, consecutive-skip circuit breaker, and touch cancellation (strictly gated behind on-device Experiment D results & explicit approval)

## Phase 4: Hardening & Release Readiness (Gate G3)
- [ ] **`T008`** Battery/CPU profiling, edge-case hardening, privacy manifest audit, and signed release build setup
