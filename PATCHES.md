# Sync Unified 1.9.0 patch inventory

Source-level defaults. In-app settings and dependency selection can change behavior. Appearance and commenter-activity switches, including centering and enlarged emotes, default to off. Internal patches are excluded.

| Patch | Implementation | Default | Description |
| --- | --- | --- | --- |
| Add archive links to menus | Sync Up | true | Adds configurable Wayback Machine and archive.today options to the menus behind a post and behind a link. |
| Add Best post sort | Mix | true | Adds Best to the default post sort and subreddit sort menus. |
| Add Reddit chat | Mix | true | Adds Reddit chat to the Inbox. |
| Animated profile pictures | Mix + Unified | true | Plays animated profile pictures and animated PNGs in the image viewer. |
| Ask for notification permission | TheLastWallaby + Unified | true | Requests notification permission once on Android 13+ when inbox checks are enabled. |
| Back a see-through picture with grey | Sync Up | true | Adds a grey background behind dark artwork on transparent images. |
| Back up every setting | Sync Up | true | Writes every setting into a backup, including the ones left at their default, so restoring it puts back exactly what was backed up. |
| Back up settings automatically | Sync Up | true | Saves automatic backups to the folder selected in Sync's Backup settings. |
| Back up settings to S3 | Sync Up | true | Backs up and restores settings using an S3-compatible storage provider. |
| Center media in posts | AfterSync + Sync Up + Unified | true | Optionally centers inline picture spans (images, GIFs and video previews) in post bodies. Comments stay left-aligned. |
| Choose pictures with the photo picker | Sync Up | true | Opens Android's photo picker instead of the file browser when choosing a picture to upload. |
| Choose swipe actions in one sheet | Sync Up + Unified | true | Edit all three native post or comment swipe actions together, keeping their native choices and defaults. |
| Choose the post menu's rows | Sync Up + Unified | true | Reorder or hide known post menu actions and add dividers, preserving unknown and inapplicable actions. |
| Choose video quality | Mix | true | Replaces the viewer's HD button on Reddit videos with a choice of the video's renditions. |
| Choose what the bottom bar shows | Sync Up | true | Hides, replaces or adds navigation buttons. |
| Clone Sync app | Sync Up | false | Changes the app package name so that the app can be installed more than once, with ".morphe" appended to it unless another name is given. |
| Color comment scores | SyncIt | true | Colors a comment's score number orange when positive and purple when negative. |
| Color post scores | SyncIt | true | Colors a post's score number orange when positive and purple when negative. |
| Colorful viewer backgrounds everywhere | Sync Up | true | Sync's Use colorful backgrounds applies however a picture is opened, so one opened from the feed is drawn on a color from the picture, as one opened from its post is. |
| Continue on another device | Sync Up | true | On Android 17 and later, offers the post, subreddit, or picture open in Sync to the reader's other devices with Handoff, opening it there in Sync, or in a browser where Sync is not installed. |
| Copy the text of any post | Sync Up | true | Adds Copy selftext to the Copy menu of a picture or link post that has text, as Sync offers on a text post. |
| Custom fonts | Mix + Sync Up | true | Adds Google Sans Flex and imported variable fonts to Sync's typeface choices. |
| Customize the comment navigation bar | Sync Up + Unified | true | Optionally customizes comment navigation buttons, ordering, layout, colors and animation; native behavior is retained until enabled. |
| Diagnostics and crash logging | Mix + sazap10 | true | Captures crashes, optionally exports reports to Downloads, and supports on-demand reports and detailed tracing. |
| Disable ads | Sync Up | true | Removes the ads shown between posts. |
| Disable Sync for Lemmy bottom sheet | Sync Up | true | Disables the bottom sheet at the startup that asks you to signup to "Sync for Lemmy". |
| Don't report Amazon links | TheLastWallaby + Unified | true | Stops Sync from reporting tapped Amazon links to its former ad server. |
| Drag pictures into other apps | Sync Up | true | Long-press a picture in the viewer and move your finger to drag it into another app, such as one open beside Sync in split screen. |
| Enable Android debugging | Sync Up | false | Enables Android developer debugging capabilities. Including this patch can slow down the app. |
| Enlarge inline emotes | AfterSync | true | Optionally displays subreddit emotes at 160 dp instead of 42 dp. |
| Exit on single back press | SyncPatch | true | Makes the app exit on the first back press. |
| Expressive look | Sync Up + Unified | true | Adds Material 3 Expressive as an optional style with individually adjustable controls; stock remains default. |
| Filter comments | Sync Up | true | Filters comments by words, by who wrote them, or by score, on Sync's own Filters screen, and lets post keyword filters take a regular expression or apply to one subreddit. |
| Fix /s/ links | Sync Up + Unified | true | Opens Reddit's shortened /s/ share links in the app. |
| Fix a superscript holding brackets | Sync Up | true | Draws a superscript holding brackets, such as a Wikipedia citation marker, as the marker rather than as broken characters. |
| Fix blank images in post bodies | AfterSync + Unified | true | Provides the renderer with the available width for post images. |
| Fix comment submission status | Mix + Sync Up + Unified | true | Reads current Reddit comment replies, shows confirmed comments promptly and suppresses misleading retries after uncertain submissions. |
| Fix deleting a download | Sync Up | true | Makes the Delete button on a finished download delete the saved file, and say so only when it did. |
| Fix GIF decoding | Mix | true | Opens GIFs with a stray byte between frames, which the image viewer fails to load. |
| Fix Glide decode fallback | Mix | true | Lets Glide report a missing decoder and try another image source. |
| Fix hardcoded title fonts | SyncPatch | true | Makes title rendering honor the selected typeface. |
| Fix image link detection | Mix | true | Opens WebP images and image links with a query string in the image viewer instead of the browser. |
| Fix image peek | TheLastWallaby + Unified | true | Repairs HTML-escaped image peek URLs and uses full-size text-post images rather than thumbnails. |
| Fix Image Post Selftext | Mix / humzakh | true | Fixes selftext in image posts to properly render Markdown. |
| Fix Imgur links | Sync Up | true | Resolves Imgur links in the app instead of through Sync's proxy, which no longer exists. |
| Fix install source lookup | Mix | true | Avoids the startup and Sync Ultra settings crash on Android 10 and older, where the install-source check needs Android 11. |
| Fix links broken by Reddit's escaping | Sync Up | true | Opens a link whose address contains an underscore or other punctuation. |
| Fix loading more comments | Sync Up + TheLastWallaby + Patcheddit + Unified | true | Loads missing comments in bounded parallel batches, preserves sort and verified parent placement, and respects rate limits. |
| Fix OAuth rate-limit date parsing | Mix | true | Reads Reddit's rate-limit response dates on devices using non-English locales. |
| Fix Open in browser | Sync Up + Unified | true | Prevents external web links from opening Sync again while retaining native URL rewrites, browser selection and custom-tab extras. |
| Fix opening albums | Sync Up + ReVanced RedditSync | true | Checks the requested post ID and inherits gallery media only from a matching crosspost parent. |
| Fix Other discussions | Mix | true | Uses Reddit search for Other discussions and applies the selected sort. |
| Fix post thumbnails | Sync Up | true | Fixes loading post thumbnails by correcting their URLs. |
| Fix profile links | Mix + Unified | true | Opens usernames ending with a hyphen in Sync and prevents deleted-author links from opening the browser. |
| Fix r/random | Sync Up + Unified | true | Restores random subreddit selection using RedditRand with a Reddit-search fallback or Reddit search only. |
| Fix Reddit Video Links | Mix + Unified | true | Fixes reddit video links (reddit.com/link/.../video) so they open in the native video player. |
| Fix Redgifs API | Sync Up | true | Fixes loading RedGifs media, which RedGifs otherwise refuses. |
| Fix RedGifs link IDs | TheLastWallaby + Unified | true | Normalizes RedGifs links with trailing slashes and query parameters before extracting their IDs. |
| Fix redirected threads | Mix | true | Opens threads in subreddits whose thread links the API redirects to a subreddit search. |
| Fix revealing spoilers | Sync Up | true | Opens a spoiler where it sits when it is tapped, which Sync otherwise answers with "Missing post information". |
| Fix running out of memory | Sync Up | true | Lets a thread's screen go once it is closed. Each one used to stay in memory, so a long session filled it and the app crashed. |
| Fix saved post sort | Mix | true | Corrects how Sync reads saved default and per-feed post sorts. |
| Fix searching for a picture | Sync Up | true | Uses Google Lens for reverse image searches. |
| Fix subreddit About and Wiki | Mix | true | Fills empty About and Wiki pages from the subreddit's sidebar widgets and wiki pages. |
| Fix the flair list | Sync Up + Unified | true | Loads available post flairs through modern and fallback endpoints and renders Reddit flair emojis as pictures. |
| Fix the video position bar falling behind | Sync Up | true | Moves the position bar under a video straight to where the video has reached, instead of animating it there. |
| Fix video downloads | Sync Up | true | Fixes a bug in Sync's MPD parser resulting in only the audio-track being saved. |
| Fix webpage previews | Mix | true | Recovers broken webpage preview images from their own Open Graph metadata. |
| Floating bottom bar | Sync Up | true | Adds settings under Settings > General to draw the bottom bar as a rounded bar floating over the feed, and to put see-through or frosted glass behind the bar and the floating button. Off until turned on. |
| Gather this bundle's settings in one place | Sync Up | true | Groups Sync Up and Sync extras in Settings when available. Existing preference keys stay unchanged. |
| Gestures for the video player | Sync Up | true | Double tap a video or GIF to play or pause it rather than zoom, drag sideways to seek, and drag up or down after a double tap for volume. |
| Glass look | Sync Up | true | Adds a setting under Settings > General that redraws Sync in glass: posts, comments, and settings as panes over a soft wash of the theme's color, glass buttons and chips, dark glass controls in the viewer and the album, and gentle motion, each of which can be shaped or turned off. Off until turned on. |
| Hacker News Feed | Mix + Unified | false | Integrates Hacker News (news.ycombinator.com) into Reddit Sync as a custom feed. |
| Hand off retired messaging to Reddit Chat | TheLastWallaby + Unified | true | Offers Reddit Chat when a private message or reply fails because Reddit retired its messaging endpoint. |
| Handle unavailable award data | TheLastWallaby + Unified | true | Handles missing or changed award metadata without breaking listings or the awards sheet. |
| Haptic feedback (Experimental) | Sync Up | true | Adds shaped haptics, as Android's own apps have, when you vote, save, refresh, swipe, scroll, send, or open things, each of which can be turned off. They are off until turned on in Settings > General. |
| Hidden previews | Sync Up | true | Optional blurred NSFW and spoiler previews plus thread coverage and tap-to-reveal; original behavior remains default. |
| Hide the card dropdown button | SyncIt | true | Hides the expand button in compact layouts to give post text more room. |
| Icon sets | Sync Up | true | Lets you choose the icons Sync draws from ten sets: Sync's own, Tabler, Lucide, Phosphor, Material Symbols, Material Design Icons, Heroicons, Fluent, Bootstrap, and Iconoir, with a preview of each. Starts on Sync's own. Votes and saves are drawn filled. |
| Keep the feed's header when the screen changes | Sync Up | true | Restores the feed app bar after rotation and folding. |
| Keep the links in the text of a post | Sync Up | true | Keeps the formatting and links in the body shown under a post, which Sync otherwise discards. |
| Keep transparency in a picture | Sync Up | true | Draws the transparent parts of a picture opened in the viewer as the background behind it rather than as white. |
| Keep your place in a feed | Sync Up | true | Returns a feed to the post you were on rather than to the top, where posts have been cleared out of the cache while you were reading. |
| Keyword filter matching | Mix | true | Adds whole-word, regex, case-sensitive and loose matching to keyword filters, with per-filter toggles and bulk editing. |
| Let Android say what was copied | Sync Up | true | Drops Sync's own message after copying something on Android 13 and later, which show their own. |
| Lists of painted and tagged users | Sync Up | true | Adds pages to the Comments settings listing the users you have painted and tagged, where each can be searched for, changed, or removed. |
| Load full-size ImgBB pictures | Sync Up | true | Requests the full-size ImgBB image instead of its blurry thumbnail. |
| Load threads whose text contains a dollar sign | Sync Up | true | Stops a thread failing to load when the text in it contains a dollar sign. |
| Lock an account with a PIN | Sync Up | true | Protects individual accounts with a PIN and optionally locks Sync at startup. |
| Make an address in a post tappable | Sync Up | true | Draws a bare address in a post's body as a link. |
| Make room for a superscript | Sync Up | true | Stops a comment written as superscript being drawn with its top cut off by the author's name above it. |
| Media badges | Sync Up | true | Optionally draws media badges in a corner as words or icons with known durations and gallery counts; stock badges remain default. |
| Modify login WebView | Sync Up | true | Modify the WebView used for logging into reddit to prevent login issues |
| More actions on the floating button | Sync Up | true | Puts up to four of Sync's own actions beside the feed's floating button. |
| More theme colors | Sync Up | true | Adds link, background, card, chip, icon, bar, selected tab, rail, pane divider, and navigation pill colors to Theme management, set separately for dark and light mode, and lets its preview show two panes and the navigation pill. |
| Move the card score to the bottom | SyncIt | true | Places points and comment counts below the title and author in compact card layouts. |
| Name the comment sort a thread is in | Sync Up | true | Shows the active comment sort and labels the suggested sort separately. |
| Navigation pill | Sync Up | true | Adds a setting under Settings > General for a floating pill that moves through posts, comments, and pictures, opens posts, and goes back, so Sync can be used from the pill alone. Off until turned on. |
| Offer reasons when reporting | Sync Up | true | Offers subreddit rules and Reddit's site-wide reasons when reporting posts. |
| Open links from search | Sync Up | true | Opens Reddit URLs and partial paths pasted into the search panel. |
| Open Redgifs links in WebView on failure | Mix | true | Falls back to Sync's in-app WebView when native Redgifs playback fails. |
| Pick colors from the screen or a picture | Sync Up | true | Adds a button to Sync's color picker for taking a theme color from a picture, such as a screenshot, on Android 17 and later an eyedropper for anything on the screen, and a row of preset colors. |
| Picture-in-picture for videos | Sync Up | true | Adds a setting under Settings > Media that keeps a video playing in a small window when you leave the viewer. Off until turned on. |
| Play a YouTube video where Sync's player cannot | Sync Up | true | Opens YouTube videos in a web view if the built-in player fails. |
| Play Reddit videos that have no HLS playlist | Sync Up | true | Plays a Reddit video from its DASH manifest rather than its HLS playlist. |
| Predictive back gesture | SyncPatch + Sync Up | true | Retains native back handling and adds optional screen/window animations. |
| Read Instagram posts in Sync | Sync Up | true | Opens an Instagram post as a thread, with its caption, its picture, and its comments, read from a Kittygram instance you host yourself. |
| Read X posts in Sync | Sync Up | true | Displays X posts, media and replies through your own Shitter instance. |
| Recover post thumbnails from the archive | Sync Up | true | Loads a post's thumbnail from the Wayback Machine when its Reddit preview has been purged. |
| Redirect Gfycat links to RedGifs | Sync Up | true | Loads Gfycat links from RedGifs, including the autoplaying video Sync asks its own proxy for. |
| Remove Gestures settings | AfterSync | false | Hides the gesture preferences and removes their initialization code. |
| Remove Privacy section | AfterSync | false | Hides the Privacy settings section and includes Remove telemetry. |
| Remove telemetry | AfterSync + sazap10 | true | Sets both Firebase startup flags and disables runtime reporting and registration. |
| Repair a gallery Reddit says has failed | Sync Up | true | Tries to recover failed gallery images from i.redd.it. |
| Repair relative Markdown links | Patcheddit | true | Repairs malformed user and subreddit links before Sync parses HTML. |
| Report a Sync problem | Sync Up + Unified | true | Offers session recording and prepares a GitHub issue with build details. |
| Resizable panes | Sync Up | true | Adds handles in tablet mode that drag to resize the two panes and to widen the side bar, which then shows each button's name. |
| Restore deleted content | Mix + Unified | true | Restores archived posts, comments and media. Supports manual post recovery and automatic, manual and combined comment recovery. |
| Scrub through GIFs | Sync Up + Unified | true | Plays Reddit-hosted GIFs as seekable video when a matching signed MP4 is available. |
| Say why media is missing | Sync Up + Unified | true | Explains recognized Reddit, RedGifs, Imgur and Streamable media failures without changing recovery. |
| Send a message without a subject | Sync Up | true | Sends a message to a person without asking for a subject, which Reddit never shows: a new message arrives as a Reddit Chat message. |
| Show a hidden profile from the archive | Sync Up | true | Fills in a profile from Project Arctic Shift when Reddit answers with nothing. |
| Show a subreddit's banner on its feed | Sync Up | true | Draws the banner a subreddit sets at the top of its posts, rather than only on its About page. |
| Show commenter's top subreddits | SyncIt | true | Shows 1 to 5 communities based on recent public Arctic Shift activity. Defaults to 3. |
| Show crossposted galleries | Sync Up | true | Draws a crosspost of a gallery with its pictures, as the original is drawn, rather than as a link with none. |
| Show downloads as a Live Update | Sync Up | true | Shows a download's progress at the top of the notifications, on the lock screen, and in the status bar, on Android 16 and later. |
| Show media in a comment where it sits | Sync Up + AfterSync + Mix + Wallaby | true | Draws inline media, recovers preview dimensions, preserves signed links, fits images, refreshes bounded video posters, recognizes embedded post videos, and offers experimental inline playback. |
| Show polls | Sync Up | true | Shows poll choices, results and closing time with a link to vote. |
| Show mature content | Sync Up + Unified | true | Explains Reddit's mature-content placeholder and provides explicitly confirmed account settings changes under Filters; private community creation requires separate consent. |
| Show posts hidden from a profile | Sync Up | true | Adds a chip to a profile that fills in the posts and comments its author has taken off it, from Project Arctic Shift. |
| Show subreddit highlights | Mix | true | Pins the subreddit's community highlights atop its hot feed, as on the website. |
| Show subreddit restrictions | Mix + Unified | true | Explains confirmed subreddit restrictions when a feed has no posts. |
| Show subreddit weekly stats | Mix | true | Shows weekly visitors and contributions when available. Otherwise shows members only. Requires Use Reddit web session. |
| Show the feed while a post is swiped away | Sync Up | true | Draws the screen behind a post as it is dragged aside, which is otherwise left black. |
| Show videos posted in comments | Sync Up | true | Draws a video posted in a comment in the comment, and plays it when tapped. |
| Sign in again without a duplicate account | Sync Up | true | Updates an existing account when you sign in again. |
| Skip onboarding | sazap10 | true | Opens the main feed on first launch instead of Sync's welcome and setup screens. |
| Skip retired media hosts | TheLastWallaby + Unified | true | Avoids failed native resolvers for retired media services; links can still open normally. |
| Spoof client | Sync Up | true | Restores functionality of the app by using custom client ID. |
| Slide through a gallery while peeking | Sync Up + Unified | true | Slide a held finger through a gallery with cached ordered metadata, showing the page number. |
| Stack a link post's picture over its title in columns | Sync Up | true | Places the image above the title on link cards in multi-column feeds. |
| Stop comments ghosting as a thread folds | Sync Up | true | Collapsing or expanding a comment draws the thread twice over for a moment, one copy sliding across the other. |
| Stop the toolbar menus closing the app | Sync Up | true | Keeps Sync open when the sort or overflow button in the toolbar is tapped, which closes it on some devices. |
| Sync's actions in the share sheet | Sync Up | true | Adds Open in browser, Copy title, and Copy as Markdown to the top of Android's share sheet when sharing from Sync, on Android 14 and later. |
| Target SDK 36 | sazap10 | true | Raises targetSdkVersion to 36. |
| Tidy interactive posts | Sync Up | true | Replaces unsupported interactive posts with a short explanation and a link. |
| Translate posts and comments | Sync Up | true | Translates a post or comment where it sits, on this device, through DeepL, or Google Cloud. |
| Unblock Imgur | Sync Up | true | Loads Imgur media through DuckDuckGo, Rimgo or a custom proxy. |
| Unlock 90 or 120 Hz where Sync is held at 60 | Sync Up | true | For phones that keep apps at 60 Hz unless they ask for more: Sync asks for the screen's highest refresh rate. Phones that already run it faster see no change. |
| Unlock Sync Ultra | Sync Up | true | Turns on the Sync Ultra features that work on the device alone, and removes the offers to buy it. |
| Upload pictures to Reddit | Sync Up | true | Uploads a picture to Reddit, which hosts them itself, rather than to Imgur, whether it is being posted or written into a comment. |
| Use /user/ endpoint | Sync Up + Patcheddit | true | Repairs profile paths and isolates profile objects from the Premium Boolean cache. |
| Use Reddit web session | Mix | true | Keeps a Reddit website session per account for features the app's API access cannot reach, and retries requests Reddit blocks through it. |
| Views per feed | Sync Up | true | Change view shows and changes the view of the feed it is opened on where the feed has one of its own, and Customize view opens on that view, with the default view, this feed's view, and every feed's own view at the top. Its View type chips show any view's settings without making it the default. |
