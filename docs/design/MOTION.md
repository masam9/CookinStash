# Motion in CookinStash

How things move in the app. Every screen and every new feature follows this. The values live in
code in `ui/theme/Motion.kt`; this file explains when to use them.

## The style

Motion shows where something came from, that a tap worked, or that the app is busy. It is never
decoration for its own sake.

**Simple motion for moving between screens. Creative motion for what happens inside a screen:
controls, lists changing, layout changes and the color/mode circle. Smooth for checking off
ingredients and errors.**

- **Simple:** short, quiet, quick. Shared axis slide plus fade, fades. Plus dialogs and small
  housekeeping (deleting, reordering, a notice, a picture loading).
- **Creative:** something grows, slides, pops or rolls: chips, circles, tabs, counters, the egg,
  lists switching, cards resizing, the color circle. Plus one big moment: opening a recipe from its
  picture.
- **Smooth** (the calm style): checking off an ingredient and errors.

Effects never fight with each other: old and new content are never blended over each other, and
no screen grows out of a button like an app launching.

- **Keep it short.** Screen changes 300 ms, everything inside a screen 150 to 250 ms, the recipe
  opening at most 400 ms. Nothing longer, except waiting for work that really takes time.
- **Never block a tap.** I can always tap the next thing while an animation runs. A new tap
  interrupts the old animation and goes on from where it is.
- **Direction means something.** Forward comes in from the right, back goes out to the right.
  Adding goes up, removing goes down.
- **Things come out of the button you tapped, as glass, and Home blurs behind them.**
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
| `Motion.Resize` | 400 ms | Cards resizing and moving between big cards and the grid |
| `Motion.Reveal` | 400 ms | The circle covering the screen when light/dark changes |
| `Motion.Paint`, `PaintSpread` | 560 ms, cubic-bezier(0.32, 0.06, 0.3, 1) | The circle covering the screen when the app color changes |
| `Motion.PaintPastCornerDp` | 60 dp | How far the paint's edge runs past the farthest corner, so the band leaves the screen smoothly |
| `Motion.PaintWidthDp`, `PaintWidthGrowDp` | 30 dp, plus 70 dp until the end | The width of the band of paint along the edge |
| `Motion.PaintStrength`, `PaintFadeStart` | 0.85, from 45 % of the time evenly down to 0 | How strong the paint is at its edge |
| `Motion.PaintThinAt`, `PaintThinStrength`, `PaintSoftDp` | 40 % of the width behind the edge, 0.35 of the strength; 1 dp | How the paint thins out behind the edge, and how soft the edge is |
| `Motion.Enter` | cubic-bezier(0.2, 0, 0, 1) | Things arriving (decelerate) |
| `Motion.Exit` | cubic-bezier(0.3, 0, 1, 1) | Things leaving (accelerate) |
| `Motion.Gentle` | cubic-bezier(0.4, 0, 0.2, 1) | Opening a recipe from its picture: slow start, slow end, spread evenly |
| `Motion.SmallSpring` | cubic-bezier(0.22, 1.28, 0.42, 1) | A small spring in a fixed time: goes a little past its place, then settles (the inside of the tin's lid, the letters of Home's title) |
| `Motion.Standard` | cubic-bezier(0.2, 0, 0, 1) | Something moving from A to B on screen |
| `Motion.Pop` | spring, damping 0.5, medium stiffness | The small bounce on a check, a selected circle, a finished stage |
| `Motion.Stagger` | 25 ms per item, at most 5 items | Items arriving one after another (steps, rolling amounts) |
| `Motion.CategoryRowDelay`, `CategoryRows` | 70 ms per row, at most 5 rows | The rows of cards changing one after another when a category chip is tapped |
| `Motion.CategoryOut` | 200 ms, linear | An old row of cards sliding out and fading |
| `Motion.CategoryInDelay`, `CategoryIn` | 170 ms, then 300 ms with Enter | A new row of cards coming in, after the old row in its place has nearly gone |
| `Motion.PressScale` | 96 % | How far a pressed button squishes |
| `Motion.ScreenSlideDp` | 30 dp | How far screens slide in the shared axis |
| `Motion.bar()` (`BarDamping`, `BarStiffness`) | spring, damping 0.7, stiffness 200 (settles in about 450 ms, a slight overshoot) | Home's bottom bar and the green button changing shape |
| `Motion.BarFade` | 270 ms | Opacity in the bottom bar (faster than its size) |
| `Motion.BarSettingsSlide` | 200 ms | The highlight sliding to settings and back |
| `Motion.sheet()` (`SheetDamping`, `SheetStiffness`) | spring, damping 0.75, stiffness 280 (a bounce of about 3 %, settled in about 450 ms) | The settings sheet coming up, and springing back after a short swipe |
| `Motion.SheetBehindIn` | 480 ms with Enter | The screen behind the settings sheet shrinking, rounding, blurring and dimming |
| `Motion.SheetClose` | 260 ms with Exit | The settings sheet sliding off and the screen behind coming back |
| `Motion.SheetRise`, `SheetRiseStart`, `SheetRiseStep`, `SheetRiseDp` | 360 ms with Enter, from 140 ms, 40 ms apart, 16 dp | The sections in the settings sheet rising in one after another |
| `Motion.SheetPopStart`, `SheetPopStep` | from 200 ms, 28 ms apart | The color circles in the settings sheet popping in (`pop()`) one after another |
| `Motion.CardFadeIn` | 120 ms, linear | A glass card on Home fading in while it grows out of its button with `Motion.sheet()` |
| `Motion.CardRiseStart`, `CardRiseStep` | from 120 ms, 35 ms apart, with `SheetRise` and `SheetRiseDp` (360 ms with Enter, 16 dp) | The blocks in a glass card rising in one after another |
| `Motion.CardClose` | 240 ms with Exit | A glass card shrinking back into its button, and the screen behind it coming back (with Enter) |
| `Motion.CardFadeOutDelay`, `CardFadeOut` | from 80 ms, 160 ms, linear | A glass card fading out while it shrinks |
| `Motion.CardBehindIn` | 400 ms with Enter | The screen behind a glass card blurring and dimming |
| `Motion.PinCurtainIn`, `PinCurtainOut` | 450 ms with Enter, 250 ms with Exit | The glass pouring down behind Home's pinned category row, and pulling back up |
| `Motion.BackupTextRiseDp` | 12 dp | How far a new text in the backup card rises (over `SheetRise`, fading in over `Dialog`, after the old one is gone in `Fade`) |
| `Motion.TinLidOpen`, `TinLidInside` | 170 ms with Exit, then 340 ms with `SmallSpring` | The tin's lid tipping away, and its inside rising behind the recipes with a small spring |
| `Motion.TinOver`, `TinDropDelay`, `TinDrop`, `Fall` | 260 ms with Enter; from 150 ms, 230 ms with cubic-bezier(0.5, 0, 0.9, 0.6) | A recipe going into the tin: sideways over the opening, then falling in |
| `Motion.TinGive` | 220 ms | The tin giving a little (3.5 % wider, 4.5 % lower) when a recipe lands in it |
| `Motion.TinOutSideDelay` | 60 ms | A recipe coming out of the tin goes up first and this much later to the side (both `sheet()`) |
| `Motion.TinPeekStart`, `TinPeekStep` | from 180 ms, 50 ms apart | The recipes peeking out of the open tin (`sheet()`) before an import is confirmed |
| `Motion.TinWobble`, `TinWobblePause` | 1300 ms, then 600 ms still | The shut tin's gentle wobble (5°, 5°, 4°, 3°) while a file is checked, a loop |
| `Motion.TinHopDp` | 12 dp | How high the tin hops when the backup is saved (the egg's hop: `Short` up with Exit, down with `pop()`) |
| `Motion.TitleLetterOut`, `TitleLetterOutStep`, `TitleLetterOutDp`, `TitleLetterOutTall` | 160 ms with Exit, 14 ms apart, up 14 dp, to 34 % of the height | The old letters of Home's title leaving |
| `Motion.TitleLetterIn`, `TitleLetterInStart`, `TitleLetterInStep`, `TitleLetterInDp`, `TitleLetterInTall` | 380 ms with `SmallSpring`, from 120 ms, 26 ms apart, from 14 dp below, from 20 % of the height | The new letters arriving |
| `Motion.TitleLetters` | 8 | At most this many letters one after another; the rest go with the 8th |
| `Motion.YolkMove`, `YolkMoveDelay` | 420 ms with Enter, after 60 ms | The yolk moving to the end of the new word |
| `Motion.YolkHop`, `YolkHopDp` | 560 ms, 26 dp | The yolk's hop when a category is picked |
| `Motion.YolkJump`, `YolkJumpDp`, `YolkSmallHop`, `YolkSmallHopDp` | 640 ms, 38 dp, then 380 ms, 12 dp | The yolk's jump for a new recipe, and the small hop after it |
| `Motion.YolkFall`, `YolkFallDelay`, `YolkFallDp`, `YolkBounceDp` | 820 ms, after 330 ms, from 80 dp, bounce 14 dp | The yolk falling in when the app starts |
| `Motion.YolkRoll`, `YolkRollDp`, `YolkRollBackDp`, `YolkRollRoomDp` | 900 ms, 26 dp, 3 dp past its place, needs 30 dp of room | The tapped yolk rolling to the right and back |
| `Motion.YolkWide`, `YolkFlat` | 1.4 times, 0.6 times | The yolk at its flattest, on landing; its bottom stays on the ground |
| `Motion.Toss`, `Settle` | cubic-bezier(0.15, 0.6, 0.4, 1), cubic-bezier(0, 0, 0.58, 1) | The yolk going up (it comes down with `Fall`); giving way on the ground, springing back and rolling out |

Use the tokens. Don't write raw durations or easing curves in screens.

## Patterns already in the app

| Moment | Style | What happens |
|---|---|---|
| Opening a recipe from Home | Creative | The picture grows from the card into the recipe's header (same centered crop, only bounds and corners change). The mirror of going back: Home stays fully visible behind it, the sheet slides up from the bottom of the screen without fading, and the picture and the sheet use the same gentle curve (`Motion.Gentle`, slow start and slow end) and the same 400 ms, so they arrive together and the sheet never covers more of the picture than the usual overlap. The recipe's background only switches on at the end, when the picture and the sheet cover the screen; the top buttons fade in at the end. Turning around during the opening goes back from wherever it is. Going back: the top buttons fade out, the sheet slides straight down off the screen (250 ms), the picture shrinks back into its card (350 ms), and Home is behind it the whole time; the card's own picture shows the moment the flying one lands. Swipe back plays the same once the gesture is done. No picture, or not loaded yet: the shared axis. |
| Edit, the Add screen (and every other screen change) | **Simple** | Shared axis X: the new screen slides in from 30 dp to the right while fading in, the old one slides 30 dp to the left while fading out, 300 ms. Back is the reverse. |
| Settings sheet | Creative | Settings is a sheet over the current screen, not a screen change. **Opening** (from Home's bar or from Add recipe) starts right on the tap. A frosted glass sheet (`surface` at 94 %, a thin light top edge, 28 dp top corners, its top 8 dp below the status bar) comes up from below the screen with a spring that bounces a little past its place (`Motion.sheet()`, about 500 ms). At the same time the screen behind shrinks to 92 %, rounds its corners to 28 dp, blurs to 16 dp and gets a 16 % scrim (480 ms, Enter). Inside, the sections rise 16 dp while fading in (360 ms, Enter), the first 140 ms after the tap and then 40 ms apart, and the color circles pop in (`pop()`) 28 ms apart from 200 ms. **Closing** (Back in the sheet, the system back, a tap on the dimmed screen above, or swiping down): the sheet slides off (260 ms, Exit) while the screen behind comes back in the same 260 ms, and the bar's highlight slides back to search. **Swiping down:** the sheet follows the finger 1:1 and resists being pulled up past its place; the screen behind follows it. Letting go more than 120 dp down or with a fast flick closes it, otherwise it springs back with the opening spring. The handle and the header move the sheet; the settings scroll first and only pull the sheet down once they're at the top. With a typed Gemini key or model that isn't saved, closing asks "Discard changes?" first (the usual dialog); after a swipe the sheet springs back up behind it. Once the sheet is closing, it always finishes closing: grabbing or swiping it then does nothing, and the settings just scroll. Changing the color or mode plays the circle over everything and the sheet stays open. With "Remove animations", the sheet slides quickly (150 ms), the screen behind switches at once, and nothing bounces or arrives one after another; swiping still works. |
| Add card | Creative | Add recipe on Home is a glass card over Home, not a screen change. A shared link and the "Couldn't get the recipe" notification still open the Add **screen** (shared axis), because there's no + to grow out of. The card has the settings sheet's glass (`surface` at 94 %, the thin light edge), 28 dp corners and a soft shadow; it sits 12 dp in from the sides with its bottom 12 dp above the green +, and is as tall as its content (when that doesn't fit, it stops just below the status bar and scrolls inside). **Opening** (tapping the +): the card grows out of the + from 12 % with the settings sheet's spring (`Motion.sheet()`) and fades in over 120 ms. Its blocks rise 16 dp while fading in (360 ms, Enter), the first 120 ms after the tap, then 35 ms apart. The + stays sharp on top of everything: its icon turns 135° with the same spring, so it becomes an ×, and the button shrinks to 86 %. All of Home, from the very top to the bottom, blurs to 6 dp behind a 22 % scrim (400 ms, Enter). **Closing** (the ×, a tap on the dimmed area, back): the card shrinks back into the + (240 ms, Exit) and fades out (160 ms, from 80 ms), the × turns back into the +, and Home comes back in 240 ms. Inside, "Paste recipe text" and "Use a link instead" fade through while the card's height changes (300 ms, Standard), and so do the form and the waiting egg. With the keyboard open, the card sits 12 dp above it and the bar stays where it is. After an import the card closes into the + while the recipe opens; "Type it myself" closes it while Edit opens; "Settings" in an error closes it while the settings sheet opens. With "Remove animations", the card only fades (150 ms): no scale, spring, stagger or animated blur. In an empty library, where there's no + yet, the card grows out of "Add your first recipe". |
| Categories card | Creative | Categories is the same glass card, mirrored: it drops down out of the tag button at the end of the chip row, its top 8 dp below the row (below the pinned row's glass when the row is pinned), and it ends at least 12 dp above the bottom bar. When the list is longer, the list scrolls inside the card; with little room (landscape, a very large font) everything in it scrolls together. Opening and closing are the Add card's, from and into the tag button. Behind it, the whole screen blurs and dims exactly like for the Add card, with the same code: from the very top to the bottom, the title, the chip row, the recipes, the bar and the + included, 6 dp under a 22 % scrim (400 ms, Enter; back in 240 ms). No line, band or smear anywhere. Only the tag button stays sharp, drawn on top of the blur and the scrim exactly where it was when the card opened (also when the row is pinned), with the honey highlight (`tertiaryContainer` behind it, `onTertiaryContainer` icon, 200 ms, like settings in the bar); it says "Close categories", and tapping it closes the card. A tap anywhere else outside the card closes it too, chips included. "New category" is a green button at the bottom right of the card. The rows keep their motion (moving, deleting), and the list's height follows them (300 ms, Standard). The new, rename and delete dialogs open above the card. |
| Dialogs and menus | **Simple** | Fade in plus scale from 95 %, 200 ms. Out in 150 ms. |
| Filtering by category | Creative | Row by row (`CategorySwitch`). A row is one big card, or both cards of a row in the grid. Each old row slides 40 dp to the side and fades out (linear, 200 ms); 170 ms after it started, when it's at 15 %, the new row slides in from the side of the tapped chip and fades in (300 ms, Enter). The next row starts 70 ms later, at most 5 rows apart. So rows above already show the new cards while rows below still show the old ones: the list is never empty, and old and new are never both clearly visible in one place. Timed from the tap, also when the new list takes a moment. The first rows' pictures are loaded before they come in, so a card never shows a grey box. Not the recipe tabs' `ContentSwitch` timing: there the old content is gone before the new one starts, which can't be seen with text but blinks with big pictures. Typing in the search field filters without it. The chip spreads its honey color and pops its check. |
| Big cards ↔ grid | Creative | Each card shrinks or grows and moves to its new place (400 ms), fully visible the whole time. Its text fades out in the first 80 ms and back in during the last 120 ms. Cards that only now come on screen rise in staggered. No fade of the whole list. |
| Light/dark mode | Creative | The whole app switches underneath, and the old screen shrinks away through a circle that grows from the tapped segment (`Reveal`, 400 ms, soft edge), covering everything including the status and navigation bars. One circle at a time. Nothing animates its own color meanwhile. The layout must be the same before and after a color or mode change, otherwise old and new don't line up in the circle. |
| App color | Creative | The same circle, growing from the tapped color, with a band of the new `primary` along the inside of its edge, like wet paint (`Paint`, 560 ms). The band is strongest right at the edge, thins out behind it, gets wider on the way and fades once the circle is big. The edge runs past the farthest corner, so the band leaves the screen and doesn't stop in it. The numbers are in `Motion.kt` (`Paint…`). |
| Deleting a recipe or category | **Simple** | Shrinks to 90 % and fades, 200 ms; the rest slides up. |
| Reordering (categories, ingredients on Edit) | **Simple** | Rows move to their new place, no lift, no pop. |
| Lists changing (adding an ingredient, search) | **Simple** | New items fade in, the rest move to their new place. |
| "Model switched" notice | **Simple** | Slides down and fades in; on OK it fades out and the gap closes. |
| Pictures loading | **Simple** | Fade in, 200 ms. No zoom. |
| Waiting ↔ the form (Add recipe) | **Simple** | Fade-through. |
| Checking an ingredient | **Smooth** | The box fills, the tick draws, a line runs through the text, the text turns grey. No bounce. |
| Errors (cards, helper lines under fields) | **Smooth** | The card slides down calmly and pushes the content; it leaves by fading and closing the gap. Inside dialogs it's different: the helper line's space is always reserved (the text is always laid out, invisible when there's no error), and the error only fades in (250 ms) and out (150 ms) with the field's error color, so the dialog never changes height or moves. No height animation inside dialogs. For a field that's too narrow for its hint (amounts and servings in Edit), the hint is below the whole row (`FieldHint`). It never shows while I'm typing, only after leaving the field or tapping Save, and the rows below follow the opening space exactly. |
| Category chip | Creative | The honey color spreads from the middle, the check mark pops. |
| Color circles in Settings | Creative | The ring and the check pop. |
| Segmented controls (Ingredients/Steps, Mode) | Creative | The thumb stretches while it slides. Ingredients/Steps content switches with `ContentSwitch`, the steps arrive staggered. |
| Numbers changing (servings, amounts) | Creative | Roll like a counter: up when the number grows, down when it shrinks, rows staggered. |
| Waiting (link import) | Creative | The fried egg from the app icon wobbles; the yolk and white grow with each real stage; each stage mark pops. |
| "Taking longer than usual" while waiting | **Smooth** | Like an error card, without the slide: the line fades in while the content below moves down, and fades out while the gap closes. |
| Waiting (pasted text, other short waits) | Creative | The egg wobbles without growing, instead of a spinner. |
| Recipe ready after the wait | Creative | The last stage mark pops, the egg does a small hop, then the recipe opens. |
| Empty states | Creative | The icon circle pops in, the text and the buttons rise in after it, one after another (`Stagger`). |
| Backup card and the recipe tin | Creative | In settings, "Export recipes" or "Import recipes" opens Android's file picker; once a file is picked, the tapped button grows into a card in the same place: same left and right edges, from the button's place and height to the card's (`Resize`, Standard), the border going from `outline` to `outlineVariant`, 24 dp corners, `background` on the sheet's `surface`. The two buttons fade out (`Fade`), the card fades in (`Fade`) and its content after it (`Dialog`). Everything happens in that card; the first step shows while it grows, and a step that comes before it has finished opening waits for it (the only wait, so it never flashes). Between steps the card's height changes (`Resize`, Standard) and the texts fade through: the old ones are gone after `Fade`, then the new ones rise 12 dp (`SheetRise`, Enter) while they fade in (`Dialog`). A new count is not a new step: only the counter rolls like the app's other counters, and the thin bar moves (`Medium`). "Done" and "Cancel" fold the card back into its button (`Screen`, Standard; the texts go first, the card fades at the end, the buttons fade back in). **One scroll per flow:** when a flow starts, every step of it is measured once (with all optional lines), and the settings scroll up together with the growing card (`Resize`, Standard), only as far as the tallest of them needs to be fully visible, 24 dp above the bottom; they stay there until the card closes, never up and down between the steps, and never so far that the card's top leaves the screen. Opened from the empty Home's "Import a backup", settings open already scrolled to the card at Checking. **The tin** (Canvas, 348 × 172 dp, smaller in a narrower card) is `primary` with the egg from the app icon on its front; the lid is 16 % darker, its inside 28 %, the tin's inside 45 % (black over `primary`). The little recipe cards (62 × 50 dp, 12 dp corners, 3 dp light border, the real picture or the letter tile; fewer recipes, fewer cards) are drawn between the lid's inside and the tin's front, so they really go in. Opening, the lid tips away (`TinLidOpen`) and its inside rises with a small spring (`TinLidInside`, `SmallSpring`); shutting, the lid comes down with `pop()`. Export: the cards drop in one by one as the real progress passes them, sideways over the opening, then down (`TinOver`, `TinDrop`, `Fall`), and the tin gives a little with each (`TinGive`); if the work is done sooner, the rest drop together (`Stagger`), then the lid shuts, the tin does the egg's hop and the honey check (`tertiaryContainer`) pops (`pop()`) on the lid. Import: checking, the shut tin wobbles gently with pauses; asking, the lid opens and up to three recipes peek out (`sheet()`, `TinPeekStart`, `TinPeekStep`); adding, they hop out up first and then to the side (`sheet()`, `TinOutSideDelay`) as the real progress passes them; added, the tin slides 70 dp down and fades (`SheetClose`, Exit; `Dialog`), the recipes settle into a row (`Resize`) and the check pops below them. Errors show the shut tin and the app's error look (`errorContainer`, the error icon and words). TalkBack skips the tin and reads each step's title once (a polite live region), never every count. With "Remove animations", the card and the texts switch at once, the tin is simply open or shut, and nothing hops, wobbles or flies; the counter and the bar still change. Back closes the sheet as always; the work goes on. |
| Home's title | Creative | "My stash" or the selected category, with a little egg yolk as its full stop. It only moves when something happens, never by itself. **The app starts** (once per process, after Home's first frame, not when a shared link or a notification opened the app): the letters come up from below one after another, and the yolk falls in from above and bounces once. **Picking a category**: starts with the cards; the old letters leave upwards, squashed and fading, the new ones come in like at the start (clipped at the title's bottom edge, so never over the category row), and the yolk hops to the end of the new word. A new tap ends the running change at once and starts from the word on its way in. **A new recipe**: once Home is fully visible again (no screen change, sheet or card), the yolk jumps high and then once more, small; once for a whole backup, not while searching. **Tapping the yolk**: it rolls to the right and back, or does the small hop when there's no room. While the title is scrolled away nothing plays, and nothing is made up for later. Scripts with joined letters, and names with emoji, move as one piece. With "Remove animations" everything changes at once. |
| Home's bottom bar | Creative | A floating glass bar (search, view switch, settings) with the green "+" next to it. Every change is one movement with `Motion.bar()`, opacity faster (`BarFade`); sizes and places come from `BottomBarLayout`. Scrolling changes nothing. Tapping search: the bar stretches across, the view switch and settings fold away, the green button shrinks into the end of the bar where a close button appears, and the honey highlight becomes the search field. Closing (the X or back) flows back. Tapping settings: the settings sheet opens right on the tap while the highlight slides there in 200 ms; when the sheet closes, the highlight slides back to search. The view switch only crossfades its icon. Empty library: a round settings button; the first recipe unrolls it into the full bar and the green button pops in. |
| Home's pinned category row | Creative | The category chips and, after a thin divider, the category button share one row. Its ends fade softly while the chips can scroll that way (a fade appearing or going fades in 150 ms), so no chip is cut off hard. Scrolling down, the row stops under the status bar when it reaches it, without sliding or jumping, and a glass strip (the bottom bar's glass, rounded bottom corners) pours down from the status bar behind it like a curtain (450 ms, Enter). Recipes blur under it and under the clock. Scrolling back up, the glass pulls back up (250 ms, Exit) and the row scrolls on with the list. Turning around mid-way goes on from where the glass is. The row itself never moves or fades, and the chips keep their sideways place. Pinned, the row is clipped to the glass, so no chip hangs out of its corners. With "Remove animations", the glass and the fades show and hide at once. |
| A button that appears (Uncheck) | Creative | Pops in with a small bounce; fades out when it's no longer needed. |
| Pressing buttons | Creative | A subtle squish to 96 % that springs back. |

## Checklist for every new feature or screen

Before a PR that adds UI is ready, answer these for every new element:

- [ ] Does it move between screens? Then it's simple. Is it checking off an ingredient or an error?
  Then it's smooth. What happens inside a screen (controls, lists changing, layout changes) is
  creative.
- [ ] How does it **arrive**? (pick a pattern above)
- [ ] How does it **leave**?
- [ ] What happens when I **tap** it?
- [ ] Does anything **change state** (selected, checked, loading, error)? How does that change look?
- [ ] Does it work with "Remove animations" turned on?
- [ ] Can I tap the next thing while it animates?

If no pattern above fits, make a new one in the same style, add it to the table in this file in the
same PR, and mention it in the PR text.
