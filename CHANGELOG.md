# Changelog

All notable releases of **RecruitTape** are documented here. Copy any version section directly into a **GitHub Release** alongside your exported `.apk`.

---

## [v2.4] — Polish, Light-First Editorial UX & OpenRouter Model Browser

### Highlights
- **Light Theme by Default**: Fresh installations now launch directly into crisp Archival Daylight mode with zero dark-flash on cold startup, while preserving full Light / Dark / System switching in Settings.
- **Global Dark-Mode Contrast Fix**: Resolved black text visibility issues on translucent cards and Onboarding Slide 3 model names across Light and Dark themes.
- **Upgraded Onboarding Experience**:
  - Redesigned **Slide 1 ("Capture to Clarity")** with minimal harmonic Bezier audio ribbons converging through a glowing prism node into structured speaker-separated notes.
  - Redesigned **Slide 2 ("Every Question. Every Answer.")** with a smooth rotating two-beat Hiring Manager Q&A flow and Bezier signal arc.
  - Balanced full-viewport layouts across tall and compact screens with zero empty bottom voids.
  - Reorganized **Slide 3 ("Set up your AI engines")** with tighter, better-aligned model cards and vertically centered action buttons.
- **Live OpenRouter Model Browser & Cleaner Cloud BYO**:
  - Added **Get Models** for OpenRouter (`GET /api/v1/models`) with an instant search bar—type any model name or type `free` to filter free models, complete with `FREE` and context-size badges.
  - Kept all 4 quick presets (**OpenRouter · OpenAI · Groq · Local**) on a single horizontal line.
  - Upgraded **Voice (STT)** and **LLM** selectors into centered, tactile selectable option cards.
  - Hid Base URL inputs by default (auto-configured by presets) under an optional collapsible **Custom Base URL** toggle.
- **Locked-Step `%`-Only Progress Bar**: Removed the mismatched timer countdown and upgraded to a cleaner, taller (`14dp`) animated progress bar whose fill and `%` readout stay in exact 1:1 sync.
- **Top-Bar Template Editor**: Pinned **Cancel** and **Save** to the top header of the template creation/edit drawer so they stay easily accessible even while typing or dismissing the keyboard.

---

## [v2.3] — Smart Auto Hiring Manager Q&A, Global Processing Indicator & Soft Dark Dock

### Highlights
- **Smart Auto Default Summaries**: Generates clean section-wise summaries without forcing a rigid template, automatically identifying the Hiring Manager and organizing team questions with their answers.
- **Global Processing Status**: Added a minimal floating top pill with live mini progress ring + `%` across all tabs, plus persistent Android status-bar progress notifications with tap-to-open deep linking.
- **Fluid Non-Stalling Progress Engine**: Smooth continuous progress pacing during transcript reading and summary generation.
- **Softened Dark Navigation Rim**: Refined the floating bottom navigation dock border in dark mode to a subtle warm charcoal-grey rim.

---

## [v2.2] — Optimized Meetily-Inspired Summarization & Zero-Flicker Navigation

### Highlights
- Upgraded local & cloud streaming summary pipeline with cleaner prompts, speed calibration, and fast single-pass synthesis.
- Eliminated top-bar flickering during screen transitions and edge-to-edge system bar updates.
