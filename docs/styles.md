# Making a style

A **style** is a whole look for Sync, chosen under *Settings → Style*. There are two: **Stock**,
which is Sync as it ships, and **Glass**, which redraws nearly everything Sync shows as panes of
glass over a soft wash. This guide is everything learnt building Glass, written so that a third
style can be made to cover the same ground without finding it all out again.

**Keep this guide current.** Anything that changes what Glass styles, how it reaches a part of
Sync, or what went wrong doing it, belongs here as well as in the code. A new surface goes in
[What a style has to cover](#what-a-style-has-to-cover); a new trap goes in
[Traps](#traps). The [new patch checklist](new-patch-checklist.md) says so too.

- [Every change, in every style](#every-change-in-every-style)
- [How a style works](#how-a-style-works)
- [Adding a style, step by step](#adding-a-style-step-by-step)
- [What a style has to cover](#what-a-style-has-to-cover)
- [Colors](#colors)
- [What a style does not own](#what-a-style-does-not-own)
- [Traps](#traps)
- [Testing a style](#testing-a-style)

## Every change, in every style

**A new feature works in every style, and a change is tested in every released style.** A reader
can be in any of them, so a feature that only works, or only looks right, in the one it was built
in is a broken feature for everybody else. Today that means Stock and Glass.

- **A feature belongs to every style unless it is a feature of the style itself.** A new row in a
  post's menu, a new sheet, a new screen, or a new thing drawn in a feed has to be dressed by each
  style that dresses its neighbors: in Glass, that is a new entry under
  [What a style has to cover](#what-a-style-has-to-cover). What only makes sense in one style
  (glass's frosting, its wash, its etched lines) belongs to that style alone, gated on it.
- **Take colors from the palette, not from a constant.** Anything drawn in color asks
  `gb.i` (or `ThemeColours` for parts of ours), so each style's own colors reach it.
- **Test it in each style, light and dark**, with screenshots of each. A view that looks right in
  Stock can be unreadable on glass, or opaque where everything around it is clear, and neither
  crashes, so only looking finds it.
- **Switch style with the screen open**, both ways, and check nothing is left behind in Stock.

The same holds for the [fonts](fonts.md) and [icon sets](icon-sets.md), which are available in
every style: a change to either is tested in each.

## How a style works

### The choice and the gate

The style is one setting, `sync_up_style`, in the account's settings (so it travels in a backup),
with the values `stock` and `glass`. It is a `SyncListPreference` on the **Style page**
(`cat_sync_up_style`, screen id 8601, `StyleScreen`), which takes the place of Theme management on
the root of the settings: `glassLookSettingsPatch` repoints Sync's *Theme management* row there
and keeps its icon. The page has the choice, and a *Customize* section with one row per style:
*Stock* opens Sync's own Theme management, and *Glass* opens the glass page (`cat_sync_up_glass`,
8600, `GlassScreen`).

`GlassConfig.read()` turns the setting into `GlassConfig.on`, and `GlassConfig.styled()` is the
question everything else asks: *is the glass look in this build, and is it the style chosen?*
A style has to answer that same question for itself, and **every single thing it does has to be
behind it**, because Stock must be exactly Sync. Where no style has been chosen yet, the old
`sync_up_look_glass` switch is carried over once.

A new style needs its own value in the list, its own row in *Customize*, its own `styled()`, and
its own page. Choosing it must turn every other style off, which a single list setting gives for
free.

### Three ways a style reaches Sync

Everything Glass does is one of three kinds. Choose the right one for each part:

1. **Dressing a window every frame.** `GlassLook.watch` registers activity callbacks and puts a
   pre-draw listener on every screen; `GlassLook.dress(activity)` runs on each frame and walks the
   window for views by **resource id** (the ids are Sync's, and survive the minifier). This is how
   the wash, the feed's cards, the threads, the header, the settings cards, the viewer, and the
   spinners are done. It suits anything Sync builds from a layout and does not repaint itself.
2. **Answering Sync's own coloring.** Where Sync paints a view in code (a chip, the floating
   button, a flair, a comment's fill), a call is injected at the end of that method, or the
   method's color call is swapped for one of ours of the same shape. This suits anything Sync
   repaints, since what is set from outside is undone the next time it does.
3. **Answering the palette.** Sync asks `gb.i` for every theme color; `themeColoursPatch` answers
   those methods at index 0 from `ThemeColours.colour(role, dark)`, which reads the chosen style's
   own color set. A style's colors are this. See [Colors](#colors).

### Giving everything back

Stock must look like Sync, and switching style must not need a restart. So nothing is set without
a way to put it back:

- `GlassLook.wear(view, making)` sets a background, remembering what the view had in `backgrounds`
  and what it was given in `given`; `GlassLook.giveBack(view)` restores it. Use these for every
  background, never `setBackground` directly.
- Anything else changed (margins, padding, elevation, outline, scale type, a scrub bar's track) is
  kept in a `WeakHashMap` keyed by the view and put back when the style is off. Rows are recycled,
  so a value put on a view for one post must come off for the next.
- `GlassConfig.generation` goes up whenever a setting changes; `dress` then marks everything worn
  as `stale`, so the next frame makes it again in what the settings now say.
- A change of style or of colors changes Sync's theme hash (`gb.i.s()`, folded in by
  `ThemeColours.hash`), so Sync rebuilds its screens itself.

## Adding a style, step by step

1. **The value.** Add it to `sync_up_style`'s entries and values in `glassLookSettingsPatch`
   (or, better, move the Style page to a patch of its own once there are three), and a row under
   *Customize* leading to the style's page.
2. **The config.** A `XxxConfig` like `GlassConfig`: reads its keys under a prefix of its own
   (`sync_up_look_` is Glass's; pick one no other patch begins with, since
   [settings are claimed by prefix](#traps)), listens for changes, bumps a generation, and offers
   `styled()`.
3. **The page.** A `pa.d` subclass, its XML written by the patch, its integer id answered by
   `answerTheScreenLookupWith`. Keep the style's choices on it, and its colors on a page beneath it
   with a preview, as *Glass colors* does.
4. **The watcher.** Either reuse `GlassLook`'s machinery with the style as a parameter, or copy its
   shape: watch activities, dress on pre-draw, give back when off. Sheets and dialogs are windows
   of their own and need the hooks listed below.
5. **Each surface** in [What a style has to cover](#what-a-style-has-to-cover), gated on the
   style.
6. **Its colors**, a set of keys of its own read by `ThemeColours`, with defaults.
7. **Its tests**: add its keys to `test/device/settings_combos.py`'s `DOMAIN`, and run it.
8. **This guide**, for whatever was found doing it.

## What a style has to cover

Everything Glass styles, where it is reached, and what to know about it. File names are under
`extensions/syncforreddit/src/main/java/app/morphe/extension/syncforreddit/ui/`, and the hooks
are in `glass/GlassLookPatch.kt` unless said otherwise.

### Behind everything

| Part | How Glass reaches it | Notes |
| --- | --- | --- |
| The wash | `GlassLook.dress`: `BACKDROPS` (`coordinator`, `fragment_comments_coordinator`) and `android.R.id.content` wear an `Aurora` | The screen's background with soft pools of the accent. Glass needs something behind it to read as glass. Where Sync's swipe back moves a child of its own (`ac.a`), the wash goes on that child, or it stays put and hides the screen being uncovered. Strength is `sync_up_look_wash_amount`, 0 to 100, read as an `int`. Each coordinator wears an `Aurora` of its own: one drawing shared between the feed and a post beside it took the shorter pane's bounds, and the feed's wash stopped above the post's tabs, a band across the foot in tablet mode. Every solid layer between the wash and a coordinator is cleared too, since a subreddit's own window in tablet mode paints its pane layout solid |
| Clearing Sync's own backgrounds | `CLEAR` ids worn as `null` | The app bar, toolbars, refresh layouts, and lists. A list that wears something of its own (the thread's panes) must be taken off this list, which runs first each frame and would otherwise win |
| The status bar band | `statusBandIsColored/IsFaded` fingerprints on `CustomCoordinatorLayout` | Drawn by the coordinator with two `Paint` fields, colored in `n0()` and faded in `l0(float)`; the window's own status bar color is already clear |

### Feeds

| Part | How | Notes |
| --- | --- | --- |
| Each post | `FEED` (`recyclerView`) rows, `GlassLook.card` | All six view types (`ui_mode_new` 0 to 5). In some, the row **is** the card (`holder_card_generic_wrapper`); in Slides the card is a child called `root`. Spacer rows are thin and hold no words: clear them, don't card them |
| Pictures and thumbnails | `ROUNDED`, `ROUNDED_BOXES`, `BEHIND_PICTURES` | Sync rounds pictures by painting their corners in the card's color, which shows as white squares on glass; clip to an outline instead. A playing gif sits in a view of its own over the picture and needs rounding too |
| Small panes | `SMALL_PANES` (`voting`, `comments`) | The vote and comment chips under a post |
| Arrival and pressing | `GlassMotion` | Posts drift up as they arrive (only rows nothing else is moving); things sink as they are pressed, with a `StateListAnimator`, so no touch is taken from Sync |
| Votes | `GlassVotes`, hooks on `AnimationHelper.performAnimatedPostAction`, `CompactHolder.onExpandedButtonPressed`, `UpvoteButton/DownvoteButton.f(Z)` | Shown on the tap rather than after Sync's flash. Sync's flash is `holder_card_generic_buttons_expand`, a circular reveal cut to the button strip; it is hidden and replaced by a `Wave` |
| Flairs | `PostFlairTextView.M(String)` and `.I()` | A pill in the flair's own color. Its color reaches the view two ways: noted at `M`'s top, or read back off the box Sync painted (`GradientDrawable.getColor`, API 24) |
| The inbox | `INBOX` (`fragment_messages_recycler`) | Rows are cards as a feed's are |

### Threads

| Part | How | Notes |
| --- | --- | --- |
| The post at the head | `THREAD` rows holding `holder_card_generic_wrapper` | Its card and spacers cleared; carded like a feed post |
| Comments | `ThreadPanes`, worn by the comment list | One pane per thread, drawn as the list's background from where each row is on this frame; a thread starts at the least-indented comment. Rows wear only a press ripple. The list's background is only redrawn when the list redraws, so `ThreadPanes.follow` hashes row positions each frame and invalidates. *Comment panes* offers one pane per comment instead |
| Etched lines | `ThreadPanes.draw` | A dark hairline over a light one between comments, starting at each reply's indent |
| A comment's own fill | `commentIsDrawnFingerprint`: the indentation helper's `(Canvas)V` | `CommentRow` paints the whole row opaque in `gb.i.f()`, which covered every glass pane. `gb.i.f` is asked all over the app, so only **this call site** is swapped for `GlassLook.commentFill` |
| Indent bands and lines | Same method: `a(I)I` before the `colorfulComments` read (bands, cleared) and the `drawRect` after it (lines) | The depth color helper is asked twice; clearing both hid the colorful lines. The lines are swapped for `GlassLook.indentLine`, an etched groove with a glow in the line's color |
| Collapsing | Nothing of the style's | The panes follow the fold because they are drawn from where rows are on each frame |

### The header and the bars

| Part | How | Notes |
| --- | --- | --- |
| Header buttons | `BUBBLES` (`menu_search`, `menu_sort`, `menu_more`, `menu_comments_more`) wear a `Bubble` | A `Bubble` is a circle the size of the narrower side; a plain oval stretches to the view's shape |
| Chips | `ContentChip.l0(Z)` and `.n0(Z)` | **A Material `Chip` ignores a background from outside.** Color it through its own setters (`N` background, `S` stroke color, `T` stroke width) straight after Sync does. Every chip dressed is remembered and dressed again when the palette changes, since a change of dark mode does not always have Sync bind its chips again. A see-through fill also needs the chip's own surface and words in the new mode: Material reads both from the theme as the chip is inflated, and Sync's screens are not built again on a switch, so `GlassLook.inTheMode` swaps Material's light and dark values where it finds them |
| The bottom bar and rail | `nav/FloatingBar` (*Floating bottom bar and rail*) | A separate patch with its own glass setting (`sync_up_bar_glass`, *Bar background*, which the Glass page carries a copy of in a *Bottom bar* category, hidden by `GlassScreen` where the bar's own word list is not in the build, since neither patch depends on the other). In Glass, *See-through* keeps 25% to 90% of the bar's color by the Glass opacity: kept between 60% and 92%, every step read alike over a feed. Its color is read off what Sync just painted, so it follows any style's palette. In Glass, how much of that color a see-through or frosted bar keeps follows Glass's opacity for the mode (`FloatingBar.glassStyleKeeps`), since a reader set to the most solid step found the bar still too clear; a new style that has an opacity should be asked there too. The floating rail is only as tall as its buttons (`FloatingBar.fitRail`, worked out each frame from the buttons showing: the rail is measured before ours are settled, and left to wrap it kept the height of three and cut Settings off). In every style, the floating button and its actions take the bar's fill and its icon color (`gb.i.D()`), including the actions' surface, which is a copy of the button's Material shape and so carries Sync's tint unless it is tinted itself. *Above the bar* stands the button and its actions in a row of their own over the bar's end, in the bar's shape (`FloatingBar.cornerOf`: the bar's corners where it is *Rounded*), with the bar left its full length. Where the button sits in the side bar (*Floating button in the side bar*, with the rail floating), `RailButton` draws it at the rail's top in the rail's icon color over a 12% wash of it, so it follows any style's palette as the rail does |
| Bar buttons | `BAR_BUTTONS` | Pressable |
| The floating button | `MonetFab`'s `setBackgroundTintList` method | Repainted with `gb.i.F()` (the bar's color), and its icon with `gb.i.D()`, the color Sync gives the bottom bar's icons. Set the icon as the image's **tint**, not a color filter: the surface of extra actions over the button reads the tint for its own icons, and a filter left them in Sync's accent, a purple nowhere else in a reader's theme. `gb.i.c` looks like the button's color and is not |
| The navigation pill | `NavigationPill.color` and `draw` | A view of ours, so the style is asked rather than the pill dressed from outside: in Glass its background is `GlassLook.paneFill` with `paneEdge` as a fine stroke, its icons the text color, and its shadow 2dp (a full one shows through the pane as a dark shape). A pill color chosen in Theme management still wins. The settings preview of the pill asks the same `color`, so it follows |
| Opening a post | `PostsPresenterImpl.v(post)`, past its bounce check → `GlassLook.opening` | A heavy `Wave` from the tap across the row under it, in the highlight. **`CommentsPresenterImpl.v` logs the same "Opening comments: " in a method of the same shape**, so the fingerprint also asks for the tag "PostsPresenterImpl"; matched on the words alone it hooked the comments' presenter and never ran. The card's own press ripple is made clear while ripples are on (`quietTheRipple`): Material's card wraps it in an inset, so unwrap `DrawableWrapper` to find it. The post slides in over the feed within about a third of a second, so only the wave's start is seen |
| The preview's floating button | `GlassPreview.button`, after Sync's `SingleThemePreferencePreview.b()` | Sync fills its plain `fab` view with `gb.i.c`, the accent; Glass draws it as a circle of the bar's own glass. With the floating bar on it stands beside the bar at the pill's height, or inside the pill's end when joined, read from the bar's settings each time and laid out from layouts kept on first sight. **The bar is raised by its `Z`, not its elevation**, so matching `getElevation()` put the joined disc under the bar and left the beside one without a shadow. Two panes hide the bar and move the button themselves, so only its look is set there |
| The wash's tilt | `GlassTilt`, from gravity, read by `Aurora.draw` | Off unless chosen. The pools drift against the tilt and turn up to about 40° about the middle; drift alone moved such broad pools too little to see. **Side to side is measured from level, and only forward and back from a baseline**, which follows over about twenty seconds: the first version's baseline followed in two seconds on both axes and took back any tilt that was held, so on a phone the wash seemed not to move at all. The sensor is only on while a screen is in front with Glass and Tilt both chosen. On the emulator, `adb emu sensor set acceleration x:y:z` drives it (the gravity sensor follows), and a switch written as a string rather than a boolean reads as off |
| The pull-to-refresh spinner | `REFRESHING` layouts: their one `ImageView` child | androidx's circle. Sync's `MonetSwipeRefreshLayout.K()` recolors it with `setBackgroundColor`, which only reaches androidx's own oval, so a style's drawable stays. The arc is drawn at 8.75dp, 2.5dp wide. Take its elevation away on glass and give it back |

### Settings

| Part | How | Notes |
| --- | --- | --- |
| Category cards | `SETTINGS` (`recycler_view`) rows | Rows are told apart by what they hold: a heading has `title_textview`, a row `title`; the spacer between categories holds a hidden title, so a row must also be taller than 32dp. The page title is `title_wrapper` |
| Room in a row | `GlassLook.padRow` | Sync's rows have no padding, only a minimum height with the words centered, so a large font or a two-line summary ran one row's words into the next, which a card made plain. Each row in a card is padded above and below by a share of its title's size (0.35, 0.55, and 0.8 for Tight, Normal, and Roomy), so it holds at any font size and typeface; where the words are short the minimum height still decides. Checked at the largest Base font size and at the normal one with Tight |
| Two panes | Same | Tablet mode shows two settings panes; both are walked |

### Sheets, dialogs, and writing

| Part | How | Notes |
| --- | --- | --- |
| Sync's sheets | `s9.f.o2(View, Bundle)` → `GlassSheets.sheet` | Every sheet is an `s9.f`, a window of its own, dressed a frame later through `design_bottom_sheet`. A sheet opened from below 82% of the screen keeps its slide |
| A sheet taller than the screen | `GlassSheets.dress` outline | The pane's foot is off the bottom of the screen, so its list ran square into the bottom until scrolled to the end. The sheet is clipped to an outline rounded at whichever is higher, its own foot or the visible screen's bottom less the gap, and the outline is worked out again on every frame as the sheet moves. **Measure the visible bottom with `getWindowVisibleDisplayFrame`**: the display's height less the navigation bar took the bar off twice on a phone whose display height already leaves it out, and cut every sheet's last row away as it settled, which the emulator never showed |
| A sheet's foot | `GlassSheets.clearTheFoot` | The glass pane is inset from the bottom so it floats, and the sheet's window paints the strip behind the navigation bar in the background color, which read as a solid band under a gap. The window's navigation bar is made clear, so the dimmed screen runs to the edge |
| A sheet's list | `GlassSheets.rowsOf` | Each row is inset and rounded, so a highlighted row is a pill. **A cell of a grid is not inset**: More actions' buttons are a grid, and 16dp off a quarter of the screen broke "Submit" in the middle |
| Labels in a sheet | `GlassSheets.fitWords` | A label whose longest word is wider than its line is shrunk to fit, down to three quarters, since Android breaks such a word mid-way. A grid's cells all take the smallest size any of them needs, so the grid reads as one size |
| The account switcher | `AccountPickerFragment.T1` returns | A dialog of its own, not one of Sync's sheets |
| Sync's dialogs | `MaterialAlertDialogBuilder.a()` and `androidx.appcompat.app.b$a.a()` returns → `GlassDialogs.dress` | After Material gives it its own background |
| Our dialogs | `OnScreen.show` / `OnScreen.shown` | Every dialog this bundle builds goes through these, so one call covers them all |
| Writing a comment | `EditFragment.o2` → `GlassSheets.composer` | The writing screen and its formatting buttons |

### The viewer and albums

| Part | How | Notes |
| --- | --- | --- |
| Panes | `GlassMedia.dress`: the actions row, the details sheet | *Viewer panes* chooses solid, glass, nearly clear, or buttons only. The details sheet goes back to glass as it is pulled open, so its words read over the picture. The controls follow the app's mode (`GlassMedia.light`, from `t7.s.e()`): light glass with dark ink on the icons, the words, and the scrub bar, while the album and anything drawn over the picture stay dark. The details pane is a `GlassMedia.Floating`, whose foot is kept above the navigation bar while the sheet only peeks: its real foot is below the screen, which drew it squared off at the screen's edge. It is laid round its end buttons with one gap, 10dp, from each end button to the pane's side and, while peeking, to its foot; each side's padding is worked out on its own, since Sync lays the two ends out at different distances, and the corners are the buttons' radius plus the gap, so both end buttons are concentric with their corners (`GlassMedia.concentric`). With *Buttons only* (`mediaFill` 0) nothing is concentric: the sheet is padded half a side, and the words and the glass the sheet grows as it opens stay dark-mode colors over the video, and the scrub bar's played part is white in every mode; the buttons alone show the mode. Only on a light pane is the unplayed track dark ink and the knob given a dark rim (`GlassScrub.dress` with `light && onPane`), since white on near-white could hardly be seen. The knob reached into the top of the buttons' outlined circles, so it is kept `SEEK_LIFT_DP` clear of them: over the video the seek strip is lifted, and on a pane the sheet's top padding is raised instead (`GlassMedia.drop`), since a lifted bar sat on the pane's top edge, and the pane's foot follows the buttons down. *Buttons only* is the default, being nearest to Sync's own viewer |
| Round buttons | `BUBBLES` in `GlassMedia` | Each icon is sized to about half its bubble (`sizeIcon`, `FIT_CENTER`). The details button (`image_options_button`) is 144px tall against the others' 78, so its bubble is drawn the size of a neighbor's, measured on screen |
| Morphing icons | `GlassMorph`, `MorphIcon` | Pause and play, sound and mute, the chevron to close. No reflections |
| The scrub bar | `GlassScrub` on `image_gif_seek` | A `LayerDrawable` with Android's three ids: an etched groove, a brighter buffered band, a bright played fill, and a glass bead for the knob. Clear Sync's tints first; `setSplitTrack(false)`. Its track is padded clear of the pane's rounded corners |
| The gesture overlay | `GlassMedia.gesturePane`, called by `gestures/VideoGestureOverlay` | Seeking, volume, and pausing. Gated on the style |
| Spinners | `SPINNERS` (`ipb_indeterminate`, `fragment_multi_image_progress`) | Material's `BaseProgressIndicator`: `s(int[])` colors the arc and `u(int)` the track (both checked at patch time). The viewer's holder can fill the screen, so its disc is drawn at a size of its own around whichever ring is showing |
| Album tiles | `TILE_WRAPPER`, `image_grid` | Rounded tiles; the album's toolbar buttons are bubbles of their own |
| The viewer's background | Not the style's | *Colorful viewer backgrounds everywhere* is its own patch |

### Colors and preview

See [Colors](#colors). The style's color page carries **Sync's own preview row**
(`ThemePreviewPreference`), drawn in the style's colors and then glazed by a `Glazer`.

## Colors

`ThemeColours` (in `ui/theme/`) is the one place colors are answered. `ROLES` lists the parts of
the palette and which `gb.i` method each answers: background `Q`, cards `g`, chips `i`, chip icons
`y`, bars `G`, selected `N`, links, rail, divider, pill, pill icons, and three that only Glass
answers, text `E`, secondary text `L`, and highlight `r`, since Stock leaves those to Sync's own
overrides. A read post's title is a fourth: Sync draws it in `gb.i.K()`, the secondary text,
from `StyleSingleton` (`Lj9/g;->b(Context, read, dark)`), and on a wallpaper's palette that sat
too close to the unread title. `readTitle` answers that one call with the style's *Read posts*
color, a step dimmer than the secondary text, and a style needs its own answer for it or read
and unread posts look alike.

- **Each style has a set of its own.** Stock's are `sync_up_theme_<dark|light>_<part>`; Glass's are
  `sync_up_theme_glass_<dark|light>_<part>`. `colour()` reads the set of the style in use, and
  `previewing` lets a preview ask for a set other than the one in use. A new style adds its own
  prefix there and its own `partOf` handling. Keep every key under `sync_up_theme_`, so Sync's own
  color row (`MonetDarkColorOverridePreference`) can show, pick, reset, and save it; see
  `read`/`wrote`/`automatic`.
- **Auto is a real color, not nothing.** Glass's defaults come from the wallpaper
  (`android.R.color.system_accent1_*`, `system_neutral*`, API 31 and up) through `fromWallpaper`,
  and below 31 Sync works them out. `automatic()` must return what Auto actually draws, or the row
  shows a color that is not on the screen.
- **The theme hash.** Fold every color the style draws in into `ThemeColours.hash`, or a change
  redraws nothing. Glass's wash color was missed once and changed only the page it was picked on.
- **Tints are their own shades.** Glass's panes take their hue from `glassTint`, not from the cards
  color, because in Glass the cards color also answers `gb.i.g`, which Sync draws in places that
  are not panes. A mid accent there lit up the *Hot* and *Change view* buttons.
- **Opacity belongs beside the preview.** Glass's *Glass opacity* rows, one per mode and worded on one
  scale from *Very clear* to *Nearly solid* (a reader could not tell how the old light and dark
  names related), sit first in each mode's category on the colors page, and `GlassConfig.read`
  redraws the preview on any change, so the choice can be judged as it is made. On the glass page
  they were three hard-to-tell steps away from anything showing them, and a reader on a pale beige
  palette reported them as doing nothing; the steps were widened too, to 25%, 62%, and 92% in
  light mode and 2%, 8%, 18%, and 32% in dark.
- **The preview.** The style's color page reuses Sync's `ThemePreviewPreference`. Its key is its
  own class name (`y("ThemePreviewPreference")`); `PanePreview.forGlass` marks a row as showing a
  style; `PanePreview.begin` (index 0 of `SingleThemePreferencePreview.b()`) says which style's
  colors to draw it in; the style then glazes the mock screen. Hide Sync's own *Automatic* and
  *Manual selection* buttons under it, which choose Sync's own theme, and keep the *One pane* and
  *Two panes* pair, which only changes the preview: a style's preview has to draw two panes as
  well. `PanePreview` splits a marked screen in the style's colors (`previewing` held through the
  split, which can run a frame later), and the style glazes it afterwards, along with the rail, the
  post, and the comment the split adds (`PanePreview.threadGlazer`). The first version kept a Glass
  preview as one pane and hid the pair with Sync's buttons, so the choice was missing there.

## What a style does not own

These look like part of a style and are deliberately separate patches, available with any style:

- **Icon sets** (`ui/icons/IconSets`, see [icon-sets.md](icon-sets.md)), **fonts** (`ui/fonts/`,
  see [fonts.md](fonts.md)), **colorful viewer backgrounds**, **views per feed**, and the
  **floating bar** (which has its own glass setting).
- **Sync's own Theme management** is Stock's settings and is left exactly as it is, so a backup
  restores into it as before.

A style may pick defaults for these, but it must not take them over.

## Traps

Each of these cost a round, most of them several.

**Drawing**

- **No reflections.** Highlight ovals and top-lit sheens look tacky. Glassiness is translucency,
  a fine edge, a soft shadow, and etched lines.
- **A view inflated in one mode keeps that mode's theme values.** Sync handles a change of dark
  mode itself rather than rebuilding the screen, so anything Material read from the theme as the
  view was built (a chip's surface and words, for one) stays in the old mode. Measured: after a
  switch to dark, the *Hot*, *Change view*, and *Random* chips held `#FFFBFE` under the glass
  fill, where a cold start in dark holds `#1C1B1F`. Anything of ours that is see-through shows
  this, so swap the value rather than trusting the theme.
- **A shader is drawn at the paint's own alpha.** A translucent shape drawn just before with the
  same `Paint` leaves the next one translucent too. Set the color opaque before a shader.
- **A background cannot draw outside its view.** A disc behind a small spinner has to be on the
  parent, drawn at a size of its own, or it takes the parent's shape (which was a screen-sized
  ellipse once).
- **A list's background is only redrawn when the list is.** Moving children by translation (a
  fold, an animation) does not redraw it; track what it is drawn from and invalidate.
- **A seek bar works out its track only when its size changes**, so padding given to one already
  laid out does nothing until it is laid out at another size.
- **A Material `Chip` ignores a background set from outside**, and Material's spinners and chips
  rename their setters; reach them through compile-only stubs and check them at patch time.
- **Sync paints some things opaque as it draws them** (a comment's fill). Find who paints, and
  swap that one call, never the palette method, which is asked everywhere.
- **One drawable on two views is drawn at whichever's bounds were set last.** Build a drawing per
  view. A shared wash on two coordinators of different heights stopped short on the taller one.
- **A change of dark mode repaints only what Sync repaints.** Anything of ours on a view Sync
  leaves alone keeps the old mode's colors until it is dressed again, so a change of palette
  marks everything stale (`GlassLook.dressAgain`), and the chips and the viewer are dressed afresh
  too.

**Reaching things**

- **Resource ids are the reliable handle**; class and method names are the minifier's.
- **One id can be on the screen more than once** (a subreddit's window has a second
  `recyclerView`), and a row can be the card. `GlassLook.all` walks for every match.
- **The order of the per-frame lists matters.** `CLEAR` runs first, and `wear` keeps whichever came
  first in a frame; a view worn by two lists flickers between them or loses.
- **Sheets and dialogs are windows of their own**; the activity watcher never sees them.
- **A setting read before Sync knows the account** comes from the wrong file. Ask
  `SyncUpSettings.ready()` first; `whenChanged` does nothing until there are settings to listen to.
- **Settings are claimed by prefix** on the Sync Up screen; a style's prefix must not begin like
  another patch's.
- **`GradientDrawable.getColor` is API 24**, and the app runs from 23. Remember what you gave
  instead of asking it back.

**Changing things**

- **Rows are recycled.** Anything set on a row for one post must be undone for the next; keep it in
  a `WeakHashMap` and check it each frame.
- **What Sync repaints undoes what was set from outside.** Hook the repaint, not the view.
- **A screen rebuilt while one of Sync's sheets is closing brings the sheet back.** Rebuild a moment
  after a choice made in a sheet.
- **A live switch of dark mode lags in Sync itself** (`t7.s.e()`), so one frame can mix modes; a
  restart settles it, and it is not the style's.
- **Two things dressing one view must not share the record of what they have done.** The
  floating bar starts a per-frame listener on its button the first time it sees it, deciding
  "first" from the map its glazing writes to. Code dressing buttons on screens with no bar glazed
  the same button first, as Sync painted it before the bar was on the screen, so the bar took it
  as already watched and never started the listener; the surface of actions, rebuilt a moment
  later, kept Sync's square corners. Each keeps its own record now, and the code for screens
  with no bar decides nothing until the button is attached and laid out.
- **A reader's screen is not the emulator's.** A grid that fits at 1248 pixels breaks words at
  1080 with a large font. `wm size 1080x2342` and `wm density 440` stand in for a typical phone,
  and `wm size reset` puts it back.

## Testing a style

Everything in the [new patch checklist](new-patch-checklist.md), and these, which a style needs
more than most:

- **Every value on its own, then combinations.** `test/device/settings_combos.py` writes settings
  straight into the account's file and opens the feed, a thread, the viewer, and Settings for
  each, checking the log for crashes and freezes and keeping a screenshot of each screen. Add the
  style's keys to its `DOMAIN`, then run `one` and a few `random` batches, and **look at the
  screenshots**: a style's faults are mostly ones that do not crash. Keep runs short if memory is
  tight; a long background run can be stopped by the host.
- **All six view types**, **light and dark**, and **tablet mode**, which is a different app, not
  a wider one.
- **The thread**: collapse and open a comment, scroll, and turn colorful indents on.
- **The viewer**: a video (the scrub bar and the gesture overlay), a picture, an album, and the
  spinners. A spinner only shows while something loads; a throttling proxy set with
  `settings put global http_proxy` holds a download open, and pictures with a cached preview open
  too fast to see one.
- **Switching style while the app runs**, both ways, with nothing left behind in Stock.
- **Backup and restore**, with every key of the style changed between the two, and an older backup
  restored over the new build.
- **On the latest Android emulator** as well as the phone to hand.
