# DESIGN.md — MasteryFeed (Direction 1: Native 1-Topic Mastery Engine)

## 1. Visual Identity & Surface Mode
- **Surface Mode:** `Experience` (Full-bleed immersive OLED vertical swipe canvas) + `Operate` (precision mastery HUD & saved insights vault).
- **Aesthetic Direction:** **OLED Obsidian Studio** — ultra-dark, distraction-free, high-contrast typography, subtle hairline glass borders, zero stock Material 3 clutter.

## 2. Color Tokens
| Token | Hex | Role |
| :--- | :--- | :--- |
| `Canvas` | `#07090E` | Primary OLED black-obsidian background |
| `SurfaceElevated` | `#111622` | Floating cards, bottom sheet, topic selector tiles |
| `SurfaceGlass` | `#CC111622` | Translucent floating HUD pills over video canvas |
| `Hairline` | `#232B3E` | Crisp `1dp` structural borders |
| `AccentPrimary` | `#7C6BFF` | Active topic lock, mastery ring, primary CTA |
| `AccentEmerald` | `#22D3A6` | Streak, completed mastery, saved insight confirmation |
| `AccentAmber` | `#F59E0B` | Quick-skip / focus warning indicator |
| `TextPrimary` | `#F8FAFC` | Headlines, video titles, active labels |
| `TextSecondary` | `#94A3B8` | Channel names, metadata, subtitles |
| `TextMuted` | `#64748B` | Captions, timestamps |

## 3. Core Screen Architecture (3 Focused Surfaces)
1. **Feed (`VerticalPager` Full-Bleed Canvas):**
   - Full-screen vertical snap pager (`edge-to-edge`) — each page is either a **Mastery Video Card** (native embedded single-video player with zero YouTube home/shorts/comments chrome) or a **Recall Card** (every 5th card from saved insights).
   - **Top Floating Pill:** `[● AI Engineering · 3/10]` (tap to switch topic smoothly) + `[Level: Fundamentals / Deep]`.
   - **Right Vertical Action Rail (Glassmorphic Pills):**
     - `Save` (1-tap bookmark + quick 1-line insight note)
     - `Deeper` (boosts this creator & sub-topic in the Dwell-Time Ranker)
     - `Mute` (downranks this creator immediately)
   - **Bottom Metadata Overlay:** Creator badge, crisp 2-line video title, mastery signal chip (`"Ranked #1 · High affinity"` or `"Fundamentals"`).
2. **Topics (`1-Topic Mastery Selector`):**
   - Custom OLED grid of curated Mastery Tracks (*AI Engineering*, *Android & Kotlin*, *System Design*, *Science & Space*, *Startups & Finance*, *Islamic Knowledge*) showing live **Mastery Progress %**, watched count, and channel count.
3. **Vault (`Saved Insights & Behavioral Stats`):**
   - Your saved video takeaways (searchable, tap to jump back) + real **Dwell-Time Analytics** (`Focus Minutes`, `Completion Rate %`, `Top Creators Learned From`, `Redirects Saved`).
