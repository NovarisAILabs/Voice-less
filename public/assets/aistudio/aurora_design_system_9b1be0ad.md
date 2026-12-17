---
name: "AURORA — Personal Intelligence"
description: "High-contrast, conversation-first design system for Novaris AI Labs' multi-model AI assistant and adaptive generative UI workspace."
---

## Overview

AURORA — Personal Intelligence embodies calm, authoritative clarity. Built for deep thinking, structured synthesis, and rapid creation, the interface places conversation first while surfacing rich interactive tools—charts, data tables, flashcards, media grids, and split-screen artifacts—only when the query calls for them.

The aesthetic blends **Minimalism** with subtle **Glassmorphism** accents: deep slate/obsidian surfaces in Dark Mode (default) and crisp alabaster surfaces in Light Mode, paired with hairline low-contrast borders, high-contrast typography, and disciplined micro-interactions.

## Colors

The palette anchors on **Arctic Cobalt** (`#2563EB`) for primary actions, active routing pills, and focus rings, paired with cool slate-obsidian neutrals (`#11131B` surface, `#191B23` sidebar/container-low, `#1D1F27` card/container) in Dark Mode and crisp off-white neutrals (`#FAF8FF` surface, `#FFFFFF` container-lowest) in Light Mode.

- **Primary:** Arctic Cobalt drives primary actions, send buttons, and active model indicators.
- **Secondary & Tertiary:** Slate-indigo and warm amber-terracotta differentiate multi-model provider badges, chart series, and study progress states.
- **Semantic Status:** Emerald (`success`) and amber (`warning`) communicate flashcard mastery, live model routing, and fallback notices.

```yaml
colors:
  light:
    primary: "#004AC6"
    on-primary: "#FFFFFF"
    primary-container: "#2563EB"
    on-primary-container: "#EEEFFF"
    secondary: "#495C95"
    on-secondary: "#FFFFFF"
    secondary-container: "#ACBFFF"
    on-secondary-container: "#394C84"
    tertiary: "#943700"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#BC4800"
    on-tertiary-container: "#FFEDE6"
    error: "#BA1A1A"
    on-error: "#FFFFFF"
    error-container: "#FFDAD6"
    on-error-container: "#93000A"
    success: "#0F766E"
    on-success: "#FFFFFF"
    success-container: "#CCFBF1"
    on-success-container: "#134E4A"
    warning: "#B45309"
    on-warning: "#FFFFFF"
    warning-container: "#FEF3C7"
    on-warning-container: "#78350F"
    background: "#FAF8FF"
    on-background: "#191B23"
    surface: "#FAF8FF"
    surface-dim: "#D9D9E5"
    surface-bright: "#FAF8FF"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#F3F3FE"
    surface-container: "#EDEDF9"
    surface-container-high: "#E7E7F3"
    surface-container-highest: "#E1E2ED"
    on-surface: "#191B23"
    surface-variant: "#DFE1F4"
    on-surface-variant: "#434655"
    outline: "#737686"
    outline-variant: "#C3C6D7"
    inverse-surface: "#2E3039"
    inverse-on-surface: "#F0F0FB"
    inverse-primary: "#B4C5FF"
  dark:
    primary: "#B4C5FF"
    on-primary: "#002A78"
    primary-container: "#2563EB"
    on-primary-container: "#EEEFFF"
    secondary: "#B4C5FF"
    on-secondary: "#182D63"
    secondary-container: "#33467E"
    on-secondary-container: "#A4B6F5"
    tertiary: "#FFB596"
    on-tertiary: "#581E00"
    tertiary-container: "#BC4800"
    on-tertiary-container: "#FFEDE6"
    error: "#FFB4AB"
    on-error: "#690005"
    error-container: "#93000A"
    on-error-container: "#FFDAD6"
    success: "#5EEAD4"
    on-success: "#042F2E"
    success-container: "#115E59"
    on-success-container: "#CCFBF1"
    warning: "#FCD34D"
    on-warning: "#451A03"
    warning-container: "#78350F"
    on-warning-container: "#FEF3C7"
    background: "#11131B"
    on-background: "#E1E2ED"
    surface: "#11131B"
    surface-dim: "#11131B"
    surface-bright: "#373942"
    surface-container-lowest: "#0C0E16"
    surface-container-low: "#191B23"
    surface-container: "#1D1F27"
    surface-container-high: "#282A32"
    surface-container-highest: "#32343D"
    on-surface: "#E1E2ED"
    surface-variant: "#434655"
    on-surface-variant: "#C3C6D7"
    outline: "#8D90A0"
    outline-variant: "#434655"
    inverse-surface: "#E1E2ED"
    inverse-on-surface: "#2E3039"
    inverse-primary: "#0053DB"
```

## Typography

AURORA pairs **Red Hat Text** for crisp geometric headlines and the AURORA wordmark, **Instrument Sans** for highly legible conversational prose and UI controls, and **Red Hat Mono** for code blocks, tabular numbers, and slash commands.

Icons: Lucide

```yaml
typography:
  display-lg:
    fontFamily: "Red Hat Text"
    fontSize: 40px
    fontWeight: 600
    lineHeight: 46px
    letterSpacing: -0.75px
  display-lg-mobile:
    fontFamily: "Red Hat Text"
    fontSize: 30px
    fontWeight: 600
    lineHeight: 36px
    letterSpacing: -0.5px
  headline-lg:
    fontFamily: "Red Hat Text"
    fontSize: 28px
    fontWeight: 600
    lineHeight: 34px
    letterSpacing: -0.4px
  headline-md:
    fontFamily: "Red Hat Text"
    fontSize: 20px
    fontWeight: 600
    lineHeight: 26px
    letterSpacing: -0.2px
  title-md:
    fontFamily: "Red Hat Text"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: -0.1px
  body-lg:
    fontFamily: "Instrument Sans"
    fontSize: 15px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0px
  body-md:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 21px
    letterSpacing: 0px
  label-lg:
    fontFamily: "Instrument Sans"
    fontSize: 13px
    fontWeight: 500
    lineHeight: 18px
    letterSpacing: 0.1px
  label-sm:
    fontFamily: "Instrument Sans"
    fontSize: 11px
    fontWeight: 500
    lineHeight: 15px
    letterSpacing: 0.25px
  mono-md:
    fontFamily: "Red Hat Mono"
    fontSize: 13px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
```

## Layout & Spacing

The workspace uses an **App Shell** with a collapsible 268px left sidebar, a fluid centered conversation column (`max-w-3xl` / `768px` prose measure), and an optional resizable right-side Split-Screen Artifact Drawer (`42%`–`50%` width on desktop, full overlay on mobile). Spacing follows a strict 4px/8px base rhythm.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 16px
  gutter-lg: 24px
  gutter-xl: 32px
  section: 48px
  page-margin: 24px
```

## Elevation & Depth

Hierarchy relies on **tonal surface layering** (`surface` → `surface-container-low` → `surface-container` → `surface-container-high`) paired with subtle `1px` `outline-variant` borders. Floating surfaces—such as the bottom composer dock, slash-command popover, and model switcher menu—use subtle **glassmorphism** (`backdrop-blur-md` with semi-transparent container surfaces) and soft ambient shadows.

## Shapes

Corners are crisp and modern: pills (`full`) for model switchers, starter chips, and status badges; `16px` (`lg`) for generative UI cards, flashcards, and the composer bar; `12px` (`md`) for sidebar items and code blocks.

```yaml
rounded:
  sm: 6px
  DEFAULT: 8px
  md: 12px
  lg: 16px
  xl: 24px
  full: 9999px
```

## Motion & Micro-interaction

Interactions feel immediate and fluid. Hover/focus states resolve in `120ms`, panel slides and flashcard 3D flips decelerate smoothly over `260ms`, and streaming tokens appear without layout jitter. All animations respect `prefers-reduced-motion`.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 240ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
  card-flip:
    duration: 360ms
    delay: 0ms
    timingFunction: cubic-bezier(0.22, 1, 0.36, 1)
```

## Voice & Content Strategy

- **Tone of voice:** Clear, composed, and structured—never breathless or overly chatty.
- **Capitalisation:** Sentence case for all UI labels, starter chips, and headings; uppercase only for the `AURORA` wordmark and short model/provider tags.
- **Action labels:** Concrete verb phrases (`Export CSV`, `Copy code`, `Know`, `Still learning`, `New chat`).
- **Empty & routing states:** Informative, transparent routing pills (`Routing via Auto-Route → Claude 3.7 Sonnet`) and actionable fallback banners.

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Chip** → `@components/chip.html` — `chip-action`, `chip-input`, `chip-with-icon`
- **Input Field** → `@components/input-field.html` — `input-field-text`, `input-field-icon`
- **Table** → `@components/table.html` — `table-standard`, `table-interactive`, `table-selectable`
