# Motion in CookinStash

How things move in the app. Every screen and every new feature follows this. The values live in
code in `ui/theme/Motion.kt`; this file explains when to use them.

## The style

CookinStash moves in a **creative but quick** way. Motion shows where something came from, that a
tap worked, or that the app is busy. It is never decoration for its own sake.

**Creative is the default for everything.** There are exactly two exceptions, which use the smooth
style:

1. **Checking off an ingredient** (and unchecking it): the box fills, the tick draws, a line runs
   through the text. No bounce, no flash.
2. **Errors** (error cards and error messages): they slide or fade in calmly. No shake, no pop.

Anything else, including every new feature, is creative. "Creative" means: something visibly grows,
stretches, pops or travels, instead of only fading or sliding.

- **Play with the thing I touched.** A tapped chip fills from its middle, a tapped card grows into
  its screen, a checked box pops.
- **Keep it short.** Taps and state changes 150–300 ms. Screen changes and layout changes up to
  450 ms. Nothing longer, except waiting for work that really takes time.
- **Never block a tap.** I can always tap the next thing while an animation runs. A new tap
  interrupts the old animation and goes on from where it is.
- **Direction means something.** Forward goes in from the right or grows out of what I tapped. Back
  plays the same motion in reverse. Adding goes up, removing goes down.
- **Respect "Remove animations".** When the phone's animations are turned off, everything changes
  instantly and looping animations stand still. Read `LocalReduceMotion` from the theme.

## The building blocks (`ui/theme/Motion.kt`)

| Token | Value | Use it for |
|---|---|---|
| `Motion.Short` | 150 ms | Small state changes: colors, fades, a check mark |
| `Motion.Medium` | 250 ms | Taps that change content: tabs, chips, cards appearing |
| `Motion.Long` | 400 ms | Layout changes: grid toggle, list items moving |
| `Motion.Screen` | 450 ms | Moving between screens, the shared picture |
| `Motion.Enter` | cubic-bezier(0.2, 0, 0, 1) | Things arriving (decelerate) |
| `Motion.Exit` | cubic-bezier(0.3, 0, 1, 1) | Things leaving (accelerate) |
| `Motion.Standard` | cubic-bezier(0.2, 0, 0, 1) | Something moving from A to B on screen |
| `Motion.Pop` | spring, damping 0.5, medium stiffness | The small bounce on a check, a selected circle, a finished stage |
| `Motion.Stagger` | 40 ms per item, at most 5 items | Items arriving one after another |

Use the tokens. Don't write raw durations or easing curves in screens.

## Patterns already in the app

| Moment | Style | What happens |
|---|---|---|
| Opening a recipe | Creative | The card's picture grows into the recipe's big picture, the sheet slides up over it. Back reverses it. No picture: the card itself grows into the screen. |
| Other screens (Settings, Categories, Add, Edit) | Creative | The button I tapped grows into the new screen (the gear into Settings, the "Add recipe" button into Add recipe). Back shrinks it back into the button. |
| Segmented controls (Ingredients/Steps, Mode) | Creative | The thumb stretches while it slides. Content slides sideways in the same direction, items arrive staggered. |
| Selecting (category chip, color circle) | Creative | The selected color spreads from the middle, the check mark pops. |
| Checking an ingredient | **Smooth** | The box fills, the tick draws, a line runs through the text. |
| Numbers changing (servings, amounts) | Creative | Roll like a counter: up when the number grows, down when it shrinks, rows staggered. |
| Lists changing (filter, grid toggle) | Creative | Items move and resize to their new place; new ones rise in staggered. |
| Deleting (recipe, category) | Creative | The item shrinks toward its center and drops out, the others slide up with a small pop. |
| Reordering (categories) | Creative | The moving row lifts (slightly bigger, with a shadow), travels, and settles with a pop. |
| Dialogs | Creative | Grow out of the button that opened them with a small overshoot; close by shrinking back toward it. |
| Notices (model switched) | Creative | Drop in with a small bounce; on OK they fold up and the gap closes. |
| Errors | **Smooth** | The card slides down calmly and pushes the content; it leaves by fading and closing the gap. |
| Waiting (link import) | Creative | The fried egg from the app icon spreads and wobbles; the yolk grows with each real stage; each stage mark pops. |
| Waiting (pasted text, other short waits) | Creative | The egg wobbles without growing, instead of a spinner. |
| Recipe ready after the wait | Creative | The last stage mark pops, the egg does a small hop, then the recipe opens. |
| Pictures loading | Creative | The picture fades in while settling from slightly zoomed in (105 %) to normal size. |
| Empty states | Creative | The icon circle pops in, the text and button rise in after it. |
| The "Add recipe" button | Creative | Shrinks to the icon while scrolling down and springs back out when scrolling up. |
| Changing the app color | Creative | The new colors spread out from the tapped circle across the screen. If that isn't smooth on a mid-range phone: a quick crossfade. |
| Pressing buttons | Creative | A short squish (about 90 %) that springs back. |
| Screens opened from outside (a share, a notification) or after an import | Creative | There is no button to grow from, so they slide in from the right; back slides them out to the right. |
| Changing the mode (System / Light / Dark) | Creative | Like changing the color: the new colors spread out from the tapped segment. |
| Waiting ↔ the form (Add recipe) | Creative | The waiting view grows in from 92 % while it fades in; the form fades back in when the wait ends with an error. |
| A button that appears (Uncheck) | Creative | Pops in with a small bounce; fades out when it's no longer needed. |
| Helper lines under fields | **Smooth** (part of Errors, as they can be error messages) | The line fades in while its space opens, and fades out while it closes. A changed text just replaces the old one. |

## Checklist for every new feature or screen

Before a PR that adds UI is ready, answer these for every new element:

- [ ] Is it one of the two smooth exceptions? If not, it's creative.
- [ ] How does it **arrive**? (pick a pattern above)
- [ ] How does it **leave**?
- [ ] What happens when I **tap** it?
- [ ] Does anything **change state** (selected, checked, loading, error)? How does that change look?
- [ ] Does it work with "Remove animations" turned on?
- [ ] Can I tap the next thing while it animates?

If no pattern above fits, make a new one in the same style, add it to the table in this file in the
same PR, and mention it in the PR text.
