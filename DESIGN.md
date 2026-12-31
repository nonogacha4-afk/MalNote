# DESIGN.md — 말노트 (MalNote) Apple Design System

Adapted from Apple WWDC *Designing Fluid Interfaces* (2018), *The Details of UI Typography* (2020), and *Principles of Great Design* (2026) (`emilkowalski-skills/apple-design`).

## 1. Visual Foundations & Color Tokens

### Light Theme (Primary)
| Token | Hex | Role |
| :--- | :--- | :--- |
| `canvas` | `#F5F5F7` | Main viewport background |
| `surface` | `#FFFFFF` | Cards, grouped lists, modal sheets |
| `surfaceElevated` | `#FFFFFF` (alpha `0.86f`) | Floating translucent dock / chrome |
| `surfaceSecondary` | `#ECECF0` | Search field, filter chips (unselected), segmented tracks |
| `hairline` | `#D8D8DC` | Subtle 0.5–1dp separators only when needed |
| `inkPrimary` | `#1D1D1F` | Primary headlines & transcript body |
| `inkSecondary` | `#6E6E73` | Metadata, dates, place subtitles |
| `inkTertiary` | `#8E8E93` | Empty states & placeholders |
| `accentRecord` | `#FF3B30` | Primary Record button & active recording pulse |
| `accentInteractive` | `#007AFF` | Active tab, selected chips, tappable timestamp jump links |
| `accentInteractiveSoft` | `#E5F1FF` | Selected filter chip background & matched segment highlight |

### Dark Theme
| Token | Hex | Role |
| :--- | :--- | :--- |
| `canvas` | `#000000` | True OLED black viewport |
| `surface` | `#1C1C1E` | Cards & sheets |
| `surfaceElevated` | `#2C2C2E` (alpha `0.82f`) | Floating translucent dock |
| `surfaceSecondary` | `#2C2C2E` | Search field & unselected chips |
| `hairline` | `#38383A` | Subtle separator |
| `inkPrimary` | `#F5F5F7` | Primary text |
| `inkSecondary` | `#98989D` | Secondary text |
| `inkTertiary` | `#636366` | Placeholders |
| `accentRecord` | `#FF453A` | Record button |
| `accentInteractive` | `#0A84FF` | Active links & timestamp highlights |
| `accentInteractiveSoft` | `#0A2948` | Selected chip tint |

## 2. Physics & Motion Rules

- **Critically Damped by Default**: All standard UI transitions (tab selection, filter toggle, modal appear) use `dampingRatio = 1.0f`, `stiffness = 450f` (response ≈ `0.3s`, zero overshoot).
- **Momentum / Flick Bounce**: Reserve slight bounce (`dampingRatio = 0.8f`, `stiffness = 420f`) strictly for momentum-driven sheet releases and drag interactions.
- **Instant Pointer-Down Feedback**: Every interactive button/card scales smoothly to `0.97f` on `pointer-down` (not waiting for `onClick`) and emits a matching haptic tick on the same frame.
- **Interruptible & Redirectable**: Never lock out input during sheet open/close. Springs animate from the current live value so users can grab and reverse mid-flight.
- **Spatial Consistency**: Recording sheet enters from the bottom dock CTA and exits back into the bottom dock along the same vertical axis.
- **Reduced Motion**: Respect OS animator scale (`LocalReducedMotion` / system settings) by substituting cross-fades for slides/springs when reduced motion is active.

## 3. Translucent Materials & Hierarchy

- **Floating Bottom Dock**: Semi-transparent elevated material (`alpha = 0.86f` light / `0.82f` dark) with a crisp 1dp top light-catching rim (`Color.White.copy(alpha = 0.6f)` light) hovering over scrolling note lists.
- **No Stacked Light Translucent Layers**: Place chips and solid text labels directly on opaque or elevated surfaces — never stack translucent glass on glass.
- **Soft Scroll Edges**: Prefer spacing and subtle shadow elevation over heavy opaque divider bars.

## 4. Optical Typography & Tabular Numerals

- **Display / Screen Titles**: `28sp`, `Bold`, tight tracking `-0.5sp` (`-0.02em`), tight leading `32sp`.
- **Section Headings**: `18sp`, `SemiBold`, tracking `-0.2sp`, leading `24sp`.
- **Body / Transcript**: `15.5sp`, `Normal`, tracking `0sp`, comfortable leading `24sp`.
- **Metadata / Chips**: `12.5sp`–`13sp`, `Medium`, slightly open tracking `+0.1sp` for small-size legibility.
- **Timestamps & Recording Timer**: Always apply `fontFeatureSettings = "tnum"` (tabular numerals) so digits never jitter horizontally as time ticks.

## 5. Multimodal Feedback & Wayfinding

- **Causality & Same-Frame Harmony**: Haptic feedback (`TextHandleMove` / `LongPress` / `GestureThresholdActivate`) fires on the exact frame the Record CTA engages, a filter chip toggles, or a transcript timestamp jumps audio playback.
- **Direct Navigation Labels**: Use specific nouns — `노트`, `달력`, `장소` — never vague labels like `홈`.
- **Corner Radii**: Cards `20dp`, sheets `28dp` top corners, search bar `14dp`, filter chips `999dp` pill, floating dock `28dp` pill.
