---
name: TapItTV
description: Your phone is the TV's touch screen.
colors:
  lamp-amber: "#FFB648"
  signal-green: "#5BD08A"
  signal-red: "#FF6B5E"
  screen-black: "#000000"
  warm-ink: "#0E0D0C"
  warm-surface: "#191715"
  warm-raised: "#26231F"
  warm-line: "#322E29"
  soft-white: "#F3EFE8"
  dusk-gray: "#A0978B"
  scrim: "#141210D9"
  scrim-light: "#14121099"
typography:
  title:
    fontFamily: "sans-serif-medium"
    fontSize: "21px"
    fontWeight: 500
  status:
    fontFamily: "sans-serif-medium"
    fontSize: "19px"
    fontWeight: 500
  input:
    fontFamily: "sans-serif"
    fontSize: "17px"
    fontWeight: 400
  label:
    fontFamily: "sans-serif-medium"
    fontSize: "16px"
    fontWeight: 500
  body:
    fontFamily: "sans-serif"
    fontSize: "16px"
    fontWeight: 400
    lineHeight: 1.15
  chip:
    fontFamily: "sans-serif-medium"
    fontSize: "15px"
    fontWeight: 500
  detail:
    fontFamily: "sans-serif"
    fontSize: "14px"
    fontWeight: 400
rounded:
  field: "16px"
  picture: "18px"
  button: "26px"
  panel: "28px"
  bar: "32px"
spacing:
  xs: "8px"
  sm: "12px"
  md: "16px"
  lg: "20px"
  xl: "24px"
components:
  button-ok:
    backgroundColor: "{colors.lamp-amber}"
    textColor: "{colors.warm-ink}"
    typography: "{typography.label}"
    size: "84px"
  button-primary:
    backgroundColor: "{colors.lamp-amber}"
    textColor: "{colors.warm-ink}"
    typography: "{typography.label}"
    rounded: "{rounded.button}"
    height: "52px"
  button-secondary:
    backgroundColor: "{colors.warm-surface}"
    textColor: "{colors.soft-white}"
    typography: "{typography.label}"
    rounded: "{rounded.button}"
    height: "52px"
  button-round:
    backgroundColor: "{colors.warm-surface}"
    textColor: "{colors.soft-white}"
    size: "60px"
  button-round-small:
    backgroundColor: "{colors.warm-surface}"
    textColor: "{colors.soft-white}"
    size: "52px"
  button-over-picture:
    backgroundColor: "{colors.scrim}"
    textColor: "{colors.soft-white}"
    size: "52px"
  chip-app:
    backgroundColor: "{colors.warm-surface}"
    textColor: "{colors.soft-white}"
    typography: "{typography.chip}"
    rounded: "{rounded.button}"
    padding: "0 18px"
    height: "48px"
  volume-bar:
    backgroundColor: "{colors.warm-surface}"
    textColor: "{colors.soft-white}"
    rounded: "{rounded.bar}"
    height: "64px"
  field:
    backgroundColor: "{colors.warm-ink}"
    textColor: "{colors.soft-white}"
    typography: "{typography.input}"
    rounded: "{rounded.field}"
    padding: "0 18px"
    height: "56px"
  sheet:
    backgroundColor: "{colors.warm-surface}"
    textColor: "{colors.soft-white}"
    rounded: "{rounded.panel}"
    padding: "20px"
---

# Design System: TapItTV

The values above come from `app/src/main/res`; if they disagree, the code is right and this file needs updating. Read `px` as `dp` for sizes and `sp` for text. Android writes the scrims as `#D9141210` and `#99141210`, with transparency first.

## 1. Overview

**Creative North Star: "The Lamplit Room"**

A dim living room with one warm lamp on. Near-black surfaces recede, one amber light marks the thing to press, and the TV's picture is the brightest thing in view. The neutrals lean slightly warm so the app belongs to the same room as the lamp.

The personality is clean, premium and calm, with the Sonos app as the reference: dark, polished and built around a device in the room. Controls are solid and sure: large, clear and easy to hit without looking closely.

It rejects ad-filled remote apps, copies of plastic remotes, developer tools and flashy gamer apps.

**Key Characteristics:**
- Dark only, in warm neutrals.
- One amber accent.
- Flat surfaces separated by tone and a hairline.
- Circles and generous curves.
- Motion only where it shows what is happening.

**Layout.** Upright, the picture is a full-width 16:9 area under a 68dp top bar, with the remote below. Sideways, the picture fills the phone. A floating dot opens the floating pad, and the pad opens a 320dp panel with the full remote. The picture moves aside for the panel, and the arrow ring shrinks to fit. If that is not enough, the other rows shrink to 48dp too. The remote's rows are inset 24dp, and the picture and settings 16dp.

**Motion.** At launch, three amber rings spread from the logo and fade. The status dot pulses while connecting. Panels slide up from the bottom. Buttons over the picture dim when left alone. Everything else is a ripple under the finger.

## 2. Colors

Warm near-blacks with a single amber light, plus green and red for connection status only.

### Primary
- **Lamp Amber** (`lamp-amber`): the OK button, the main button in a sheet or guide, switches that are on, settings section headings, the settings icon when an update is available, and the status dot while connecting.

### Secondary
- **Signal Green** (`signal-green`): the status dot when connected.
- **Signal Red** (`signal-red`): the status dot when disconnected or not approved.

### Neutral
- **Screen Black** (`screen-black`): behind the TV's picture only.
- **Warm Ink** (`warm-ink`): the app background, the inside of text fields, and text on amber.
- **Warm Surface** (`warm-surface`): buttons, chips, sheets and settings groups.
- **Warm Raised** (`warm-raised`): the top of the arrow ring's gradient, which fades down to Warm Surface.
- **Warm Line** (`warm-line`): 1dp outlines and the track of a switch that is off.
- **Soft White** (`soft-white`): main text and icons. It is softened to be easier on the eyes in the dark.
- **Dusk Gray** (`dusk-gray`): help text, hints, values and switches that are off. It keeps at least 6:1 contrast on Warm Ink and Warm Surface.
- **Scrim** (`scrim`): controls that float over the picture.
- **Light Scrim** (`scrim-light`): the floating pad only, so the picture shows through it. Icons only, no small text.

### Named Rules
**The One Lamp Rule.** Only one filled amber shape per layer: OK on the remote, the main button in a sheet or guide. If two things glow, neither is the thing to press.

**The Signal Rule.** Green and red mean connected and not connected. Never use them as decoration, and always pair them with the status text or the link button.

## 3. Typography

**Display Font:** none
**Body Font:** the phone's own sans-serif, normally Roboto
**Label Font:** the same family in medium weight

**Character:** one family in two weights. The type should go unnoticed, like the labels on good equipment.

### Hierarchy
- **Title** (medium, 21sp): sheet, settings and guide titles.
- **Status** (medium, 19sp): the TV's name or the connection state in the top bar. One line, shortened with an ellipsis.
- **Input** (regular, 17sp): what the user is typing.
- **Label** (medium, 16sp): buttons, settings rows and section headings.
- **Body** (regular, 16sp, 1.15 line spacing): messages in the picture area and guides. Setting values use the same size.
- **Chip** (medium, 15sp): app buttons.
- **Detail** (regular, 14sp): second lines and help text. Short labels, such as Reset zoom and CH+, use this size in medium weight.

### Named Rules
**The Medium Means Press Rule.** Medium weight is for titles and things that can be pressed or changed. Explanations stay regular.

**The Sentence Case Rule.** Labels use sentence case. All-caps is only for short names such as OK and CH+.

## 4. Elevation

Flat, with no shadows. Depth comes from tone: Warm Ink at the back, Warm Surface on top, each edge drawn with a 1dp Warm Line. Controls over the picture use the Scrim so they stay readable on any image.

A sheet dims what is behind it by 60%. The typing sheet dims it by only 15%, so the TV's picture still shows what has been typed.

### Named Rules
**The Hairline Rule.** Separate surfaces with tone and a 1dp line. Shadows and glows are forbidden.

## 5. Components

Solid and sure: big shapes, clear edges and a ripple on every press. When there is no TV to control, the whole remote fades to 40%.

### Buttons
- **OK:** an 84dp amber circle at the center of the arrow ring. The most prominent control in the app.
- **Primary:** a full-width amber bar, 52dp high with a 26dp radius. The main action in a sheet or guide.
- **Secondary:** Warm Surface with a hairline, 52dp high with a 26dp radius, such as Delete on TV and Enter.
- **Round:** 60dp circles for Back, Home, Play and Type, and 52dp for the optional power, input and channel buttons.
- **Over the picture:** 52dp Scrim circles, used in full screen. After 4 seconds without a touch they and the dot dim to 40%.
- **Pressed:** a white ripple at 20%, with an optional vibration.

### Chips
- **App buttons:** 48dp high pills in one row that scrolls sideways. They open something, so they have no selected state.

### Cards / Containers
- **Sheets and settings groups:** Warm Surface, 28dp radius, hairline outline. Sheets have 20dp padding. Settings rows are 60dp high and never contain another card.

### Inputs / Fields
- **Text field:** Warm Ink set into a Warm Surface sheet, 56dp high with a 16dp radius. Hints use Dusk Gray.
- **Errors:** a short message in plain words, never the TV's own error text. In the typing sheet, text that couldn't be sent stays in the field.

### Navigation
- **Top bar:** the status dot and the TV's name, which opens the TV chooser, then the link button. Settings and full screen sit at the right.
- **Settings:** a full page over the remote, with a back arrow and grouped rows.

### The Picture
The TV's live picture and the largest touch area. Black behind, 18dp radius when upright, edge to edge in full screen. While the app is busy, its message appears here.

### Guide
Replaces both the picture and the remote when nothing will happen until the user acts: no TV found, not approved or disconnected. A title says what is wrong, a line says what to check, then one primary and one secondary button. Centered, and at most 440dp wide. Short waits such as Reconnecting keep the faded remote instead, so the screen doesn't jump.

### Arrow Ring
A 236dp circle with a 76dp arrow button on each side and OK in the middle. It can be found by feel, which matters because the user is looking at the TV.

### Floating Pad
A see-through remote for full screen, small enough to leave the picture at full size: a 144dp ring with 48dp arrows and OK, above a 192dp by 48dp bar with Back, Home, three dots for the full remote and a minimize button. Minimized, it is a single 52dp dot, which starts just above the exit full screen button. OK is Lamp Amber at 80%. Dragging any part moves it. The dot and the open pad each stay where they were left.

### Volume Bar
One 64dp pill with minus and plus at the ends and mute between them.

## 6. Do's and Don'ts

### Do:
- **Do** keep the picture the brightest and largest thing on screen while a TV is connected.
- **Do** make new touch targets at least 48dp. Reset zoom looks 36dp high so it covers less of the picture, but its touch area is 48dp.
- **Do** use the existing color names in `values.xml` instead of new hex values.
- **Do** keep text at 6:1 contrast or better, because the app is used in the dark at arm's length.
- **Do** say what to do next in every waiting or error state.

### Don't:
- **Don't** look like an **ad-filled remote app**: no banners, upsells or pop-ups.
- **Don't** make **a copy of a plastic remote**: no dozens of tiny buttons. Extra buttons stay optional and off by default.
- **Don't** look like **a developer tool**: no terminal styling, jargon or raw error messages.
- **Don't** look like **a flashy gamer app**: no neon, glows or constant animation.
- **Don't** add a second accent color, a light panel or a drop shadow.
- **Don't** place a second filled amber button beside the first.
