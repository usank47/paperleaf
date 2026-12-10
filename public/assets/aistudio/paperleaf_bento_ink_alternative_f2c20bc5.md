---
name: "Paperleaf — Bento Ink"
description: "Cool alabaster and ink-black bento card alternative design system for Paperleaf, inspired by modern modular utility dashboards."
---

## Overview

Paperleaf Bento Ink reimagines the offline PDF workspace with a crisp, modular bento-card layout on a cool alabaster canvas (`#F5F5F7`). Pure white cards with hairline borders, ink-black (`#111216`) active pill navigation, and soft indigo/emerald status accents give documents and tools an airy, high-contrast utility feel.

## Colors

- **Ink Primary:** `#111216` for active navigation pills, primary CTAs, and selected states.
- **Alabaster Surface & White Cards:** `#F5F5F7` canvas behind `#FFFFFF` bento cards with `#E4E4E7` hairline borders.
- **Indigo & Emerald Accents:** Used for reading progress gauges, storage metrics, and positive status indicators.

```yaml
colors:
  accent-indigo: "#5B5CE6"
  accent-emerald: "#15803D"
  accent-coral: "#DC2626"
  light:
    primary: "#111216"
    on-primary: "#FFFFFF"
    primary-container: "#E4E4E7"
    on-primary-container: "#111216"
    secondary: "#5B5CE6"
    on-secondary: "#FFFFFF"
    secondary-container: "#E8E8FF"
    on-secondary-container: "#24258A"
    tertiary: "#15803D"
    on-tertiary: "#FFFFFF"
    tertiary-container: "#DCFCE7"
    on-tertiary-container: "#14532D"
    error: "#DC2626"
    on-error: "#FFFFFF"
    error-container: "#FEE2E2"
    on-error-container: "#7F1D1D"
    background: "#F5F5F7"
    on-background: "#111216"
    surface: "#F5F5F7"
    surface-container-lowest: "#FFFFFF"
    surface-container-low: "#FAFAFC"
    surface-container: "#EFEFF2"
    surface-container-high: "#E4E4E7"
    on-surface: "#111216"
    on-surface-variant: "#52525B"
    outline: "#71717A"
    outline-variant: "#E4E4E7"
  dark:
    primary: "#FFFFFF"
    on-primary: "#111216"
    primary-container: "#27272A"
    on-primary-container: "#F4F4F5"
    secondary: "#A5B4FC"
    on-secondary: "#1E1B4B"
    secondary-container: "#312E81"
    on-secondary-container: "#E0E7FF"
    tertiary: "#86EFAC"
    on-tertiary: "#052E16"
    tertiary-container: "#14532D"
    on-tertiary-container: "#DCFCE7"
    error: "#FCA5A5"
    on-error: "#450A0A"
    error-container: "#7F1D1D"
    on-error-container: "#FEE2E2"
    background: "#0E0F12"
    on-background: "#F4F4F5"
    surface: "#0E0F12"
    surface-container-lowest: "#09090B"
    surface-container-low: "#18181B"
    surface-container: "#1F1F23"
    surface-container-high: "#27272A"
    on-surface: "#F4F4F5"
    on-surface-variant: "#A1A1AA"
    outline: "#71717A"
    outline-variant: "#27272A"
```

## Typography

**Wix Madefor Display** brings crisp geometric clarity to headings and metric figures, paired with **Instrument Sans** for clean UI labels and **Spline Sans Mono** for page counts and file sizes.

```yaml
typography:
  display-lg:
    fontFamily: "Wix Madefor Display"
    fontSize: 34px
    fontWeight: 700
    lineHeight: 40px
    letterSpacing: -0.3px
  display-lg-mobile:
    fontFamily: "Wix Madefor Display"
    fontSize: 26px
    fontWeight: 700
    lineHeight: 32px
    letterSpacing: -0.2px
  headline-lg:
    fontFamily: "Wix Madefor Display"
    fontSize: 24px
    fontWeight: 600
    lineHeight: 30px
    letterSpacing: -0.15px
  headline-md:
    fontFamily: "Wix Madefor Display"
    fontSize: 20px
    fontWeight: 600
    lineHeight: 26px
    letterSpacing: -0.1px
  title-lg:
    fontFamily: "Instrument Sans"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0px
  title-md:
    fontFamily: "Instrument Sans"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: 0px
  title-sm:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0px
  body-lg:
    fontFamily: "Instrument Sans"
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0px
  body-md:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  body-sm:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 400
    lineHeight: 16px
    letterSpacing: 0.1px
  label-lg:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0px
  label-md:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 600
    lineHeight: 16px
    letterSpacing: 0.2px
  mono-md:
    fontFamily: "Spline Sans Mono"
    fontSize: 13px
    fontWeight: 500
    lineHeight: 18px
    letterSpacing: 0px
```

## Layout & Spacing

Modular 8px/12px bento grid with 16px outer phone padding and 12px card gutters. Every interactive target maintains a 48px minimum hit area.

```yaml
spacing:
  xs: 4px
  sm: 8px
  md: 12px
  lg: 16px
  xl: 20px
  2xl: 24px
  3xl: 32px
```

## Elevation & Depth

Crisp flat layering: `#FFFFFF` bento cards rest on `#F5F5F7` alabaster with `1px` `#E4E4E7` borders and subtle ambient shadow on the floating pill navigation dock.

## Shapes

Generous rounded bento containers (`16px`–`20px`) paired with `full` pill navigation and circular icon buttons.

```yaml
rounded:
  xs: 6px
  sm: 10px
  md: 14px
  lg: 18px
  xl: 22px
  full: 9999px
```

## Motion & Micro-interaction

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
```

## Voice & Content Strategy

Concise, offline-first Android PDF copy with tabular metrics and clear verb-based actions (`Open PDF`, `Resume`, `Save Copy`).
