# Motion in CookinStash

How things move in the app. Every screen and every new feature follows this. The values live in
code in `ui/theme/Motion.kt`; this file explains when to use them.

## The style

Motion shows where something came from, that a tap worked, or that the app is busy. It is never
decoration for its own sake. There are three kinds, and each moment uses exactly one:

- **Simple** for moving between screens and for anything that changes the whole screen or a whole
  list: short, quiet, quick. Shared axis slide plus fade, crossfades, fades.
- **Creative** only for the small things I touch inside a screen: chips, circles, tabs, counters,
  the egg. Plus one big moment: opening a recipe from its picture.
- **Smooth** (the calm style) for checking off an ingredient and for errors.

Big transitions get small effects. Effects never fight with each other: two screens' content is
never visible at the same time, and nothing grows out of a button like an app launching.

- **Keep it short.** Screen changes 300 ms, everything inside a screen 150 to 250 ms, the recipe
  opening at most 400 ms. Nothing longer, except waiting for work that really takes time.
- **Never block a tap.** I can always tap the next thing while an animation runs. A new tap
  interrupts the old animation and goes on from where it is.
- **Direction means something.** Forward comes in from the right, back goes out to the right.
  Adding goes up, removing goes down.
- **Respect "Remove animations".** When the phone's animations are turned off, everything changes
  instantly and looping animations stand still. Read `LocalReduceMotion` from the theme.

## The building blocks (`ui/theme/Motion.kt`)

| Token | Value | Use it for |
|---|---|---|
| `Motion.Fade` | 100 ms | The old content leaving in a fade-through or a screen change |
| `Motion.Short` | 150 ms | Small state changes: colors, a check mark, a dialog closing |
| `Motion.Dialog` | 200 ms | Dialogs and menus appearing, lists crossfading, pictures fading in |
| `Motion.Medium` | 250 ms | Taps that change content inside a screen: tabs, chips, counters, the color crossfade |
| `Motion.Screen` | 300 ms | Moving between screens (shared axis), whole-list changes |
| `Motion.RecipeOpen` | 400 ms | Opening a recipe from its picture |
| `Motion.Enter` | cubic-bezier(0.2, 0, 0, 1) | Things arriving (decelerate) |
| `Motion.Exit` | cubic-bezier(0.3, 0, 1, 1) | Things leaving (accelerate) |
| `Motion.Standard` | cubic-bezier(0.2, 0, 0, 1) | Something moving from A to B on screen |
| `Motion.Pop` | spring, damping 0.5, medium stiffness | The small bounce on a check, a selected circle, a finished stage |
| `Motion.Stagger` | 25 ms per item, at most 5 items | Items arriving one after another (steps, rolling amounts) |
| `Motion.PressScale` | 96 % | How far a pressed button squishes |
| `Motion.ScreenSlideDp` | 30 dp | How far screens slide in the shared axis |
| `Motion.FabScrollDp` | 48 dp | How far to scroll before the "Add recipe" button changes |

Use the tokens. Don't write raw durations or easing curves in screens.

## Patterns already in the app

| Moment | Style | What happens |
|---|---|---|
| Opening a recipe from Home | Creative | The picture grows from the card into the recipe's header (same centered crop, only bounds and corners change). Home fades out in the first 100 ms, the sheet moves up with the picture's bottom edge, always above it with its rounded top, and the top buttons fade in at the end. 400 ms, one movement. Back is the exact reverse. No picture, or not loaded yet: the shared axis. |
| Settings, Categories, Add, Edit (and every other screen change) | **Simple** | Shared axis X: the new screen slides in from 30 dp to the right while fading in, the old one slides 30 dp to the left while fading out, 300 ms. Back is the reverse. |
| Dialogs and menus | **Simple** | Fade in plus scale from 95 %, 200 ms. Out in 150 ms. |
| Filtering by category | **Simple** for the list, creative for the chip | The list crossfades to the new result in 200 ms. |
| Big cards ↔ grid | **Simple** | Fade-through: the old layout fades out in 100 ms, the new one fades in over 200 ms from 96 %. The toggle icon crossfades. |
| Light/dark mode and app color | **Simple** | Every color of the scheme crossfades over 250 ms. The status and navigation bars switch with it. |
| Deleting a recipe or category | **Simple** | Shrinks to 90 % and fades, 200 ms; the rest slides up. |
| Reordering (categories, ingredients on Edit) | **Simple** | Rows move to their new place, no lift, no pop. |
| Lists changing (adding an ingredient, search) | **Simple** | New items fade in, the rest move to their new place. |
| "Model switched" notice | **Simple** | Slides down and fades in; on OK it fades out and the gap closes. |
| Pictures loading | **Simple** | Fade in, 200 ms. No zoom. |
| Waiting ↔ the form (Add recipe) | **Simple** | Fade-through. |
| Checking an ingredient | **Smooth** | The box fills, the tick draws, a line runs through the text, the text turns grey. No bounce. |
| Errors (cards, helper lines under fields) | **Smooth** | The card slides down calmly and pushes the content; it leaves by fading and closing the gap. |
| Category chip | Creative | The honey color spreads from the middle, the check mark pops. |
| Color circles in Settings | Creative | The ring and the check pop. |
| Segmented controls (Ingredients/Steps, Mode) | Creative | The thumb stretches while it slides. Ingredients/Steps content slides sideways in the same direction, the steps arrive staggered. |
| Numbers changing (servings, amounts) | Creative | Roll like a counter: up when the number grows, down when it shrinks, rows staggered. |
| Waiting (link import) | Creative | The fried egg from the app icon wobbles; the yolk and white grow with each real stage; each stage mark pops. |
| Waiting (pasted text, other short waits) | Creative | The egg wobbles without growing, instead of a spinner. |
| Recipe ready after the wait | Creative | The last stage mark pops, the egg does a small hop, then the recipe opens. |
| Empty states | Creative | The icon circle pops in, the text and button rise in after it. |
| The "Add recipe" button | Creative | After scrolling down 48 dp the label fades out, then the button narrows to its icon toward the right edge. After scrolling up 48 dp (or at the top) it widens with a small spring, then the label fades in. |
| A button that appears (Uncheck) | Creative | Pops in with a small bounce; fades out when it's no longer needed. |
| Pressing buttons | Creative | A subtle squish to 96 % that springs back. |

## Checklist for every new feature or screen

Before a PR that adds UI is ready, answer these for every new element:

- [ ] Does it move between screens or change the whole screen or a whole list? Then it's simple.
  Is it checking off an ingredient or an error? Then it's smooth. Only a control I touch is creative.
- [ ] How does it **arrive**? (pick a pattern above)
- [ ] How does it **leave**?
- [ ] What happens when I **tap** it?
- [ ] Does anything **change state** (selected, checked, loading, error)? How does that change look?
- [ ] Does it work with "Remove animations" turned on?
- [ ] Can I tap the next thing while it animates?

If no pattern above fits, make a new one in the same style, add it to the table in this file in the
same PR, and mention it in the PR text.
