# Arc Home: a car launcher for UIS Android head units

A home screen launcher styled in the spirit of a factory car infotainment system: dark, landscape,
one large row of round tiles with the selected tile enlarged and lit. All artwork is drawn in code.

## Install
1. Copy `arc-home-0.14.0.apk` to a USB stick, open it on the head unit and allow installs from unknown sources.
2. Press Home and pick **Arc Home**, then "Always". On some UIS units the default launcher is set in
   Settings > Apps > Default apps > Home app (or in the factory settings menu).

## Use
- The row runs right to left: shortcut 1 is the rightmost tile. The leftmost tile opens **All apps**.
- Customise > **Home layout: arc** puts every icon on a pronounced, symmetrical arc instead (no scrolling; icons shrink as you add more and towards the ends). Same order as the row (1 on the right, All apps on the left); the highlight starts on the middle icon.
- Hold an icon and drag it to a new spot to reorder it right on the home screen. Hold and let go without moving for the icon's menu.
- Tap a tile to open the app.
- Hold a tile for: Move left / Move right / Rename / Remove / App info / Customise. Renaming is also in Customise.
- **Customise** (the small gear at the bottom right, or hold the background): add apps, reorder by dragging the ≡ handle (or ▲/▼ with the knob), remove, reset to suggestions, change highlight colour.
- In All apps, hold an app to add it to or remove it from the home row.
- Knob / steering wheel: left/right (or up/down, Tab, rotary scroll) moves the highlight; Enter/centre opens; hold Enter for the tile menu; Menu opens Customise; Home returns to the first tile.

## Floating button
Customise > **Floating button** turns on a round button that floats on top of every app (needs "Display over
other apps"). Hold it until it grows, then drag it anywhere; it remembers where you put it. Letting go without dragging runs the Hold action. Choose what each
gesture does: flick left/right/up/down, tap, hold without dragging. Size (small to extra large) and transparency (solid to faint, solid while touched) are adjustable. Actions: go home, back, switch to last app, show open apps (system task view), next/previous home
screen app, volume up/down, mute, show volume, all apps, quick menu, open a chosen app, or nothing.
Defaults: left = next app, right = previous app, up = volume up, down = volume down, tap = home, hold = quick menu. The button can be dragged right up to every screen edge, over the unit's own bars.

**Quick menu:** an action that opens a ring of up to 8 shortcuts around the button (home, back, last app, open apps, mute and your first home screen apps by default). Tap one to run it, tap elsewhere to close. Edit the ring under Floating button > Quick menu items.

**Volume & brightness panel:** an action (in the quick menu by default) that opens a card beside the floating button: big round − and + buttons (hold to keep going) and mute, using the unit's sound module (the level is shown only if the unit reports it), plus a brightness slider (Android screen brightness; needs "Modify system settings", which the panel offers to open). Closes after 8 s or when you tap outside it.
On FYT/UIS units volume goes through the unit's sound module (com.syu.ms module 4, command 0:
-1 up, -2 down, -5 mute toggle, -6 show), because Android's own volume doesn't reach the amplifier.

"Show open apps" and "Back" press the system's own Recents/Back through an accessibility service
(Settings > Accessibility > Arc Home floating button). It only notes which app comes to the front (package name),
never what's on screen. "Switch to last app" uses that history, so it always goes to the app you were in just before
the current one (Settings included); if the service is off it falls back to Android's usage history ("Usage access").

## Commander knob
Works out of the box on FYT/UIS units with the Mazda CX-5 decoder: the knob reports on unit module 0, code 60
(6 = clockwise, moves right; 5 = anticlockwise, moves left; 0 = click). Teaching is only needed for other cars.

Customise > **Commander knob setup** shows every key or knob event the unit passes to apps, live. The "At the end" button there chooses whether turning past the last item stops or goes round to the start.
Tap **Start teaching** and follow the prompts (turn clockwise, turn anticlockwise, click); each one is saved.

FYT-style UIS units often route the knob and wheel keys to their own system service (com.syu.ms)
instead of Android key events. If nothing shows up in the live list, tap **Scan head unit service**:
the launcher listens on that service (keep hands off for 4 s while it filters background chatter),
then shows anything the knob sends there ("Hide signals shown now" filters unrelated ones), and **Start teaching** learns from it too: do each movement twice so only the stable part of the signal is learned (three times if it arrives on a different channel from the knob), signals that keep firing on their own are hidden automatically, and "Undo last step" reverts a wrong capture.
If neither shows anything, the knob isn't reaching Android at all (check the unit's CAN/canbus
settings for the right Mazda decoder and car model).

## Build
`./build.sh` (JDK 17+, python3, plus android.jar API 33, dalvik-dx 16.0.1 and apksig 2.3.0 in `$TOOLS`).
Keep `signing/arc-home.p12` so later versions install over the old one. Bump `VERSION_CODE` for each release.

## Releases
Pushing a version tag (e.g. `v0.22.1`, matching `VERSION_NAME` in build.sh) runs `.github/workflows/release.yml`, which builds the APK with the release key from the repo secrets `ARC_HOME_KEYSTORE_B64` and `ARC_HOME_KEYSTORE_PASSWORD` and publishes it as a GitHub release.

## Signing key
The release keystore (`signing/arc-home.p12`) isn't in this repository. Builds signed with a different key
can't install over an existing install; uninstall first or use the original keystore.

![Home screen mockup](docs/preview.png)
