# Privacy Policy

**Ogesture** — last updated 30 December 2026

Ogesture does not collect, store, transmit, or share any personal data. There are no accounts, no analytics, no crash reporting, and no advertising. Everything the app does happens on your device.

Ogesture does not request the `INTERNET` permission, so it has no technical ability to send anything anywhere. The app is open source under the AGPL-3.0, so anyone can verify every claim on this page against the code.

## Data we collect

None.

We do not collect your name, email, contacts, location, files, screen content, or any identifier. Nothing is uploaded, because nothing can be — the app has no network access.

## The accessibility service

Ogesture runs an Android accessibility service. Android reserves the Back, Home, and Recents actions for accessibility services, so this is the only way any app can perform them when you swipe in from a screen edge.

**What the service cannot do.** It is configured with `canRetrieveWindowContent="false"`. It cannot read the content of your screen, the text you type, your passwords, your messages, or what you tap. It is also limited to a single event type, `typeWindowStateChanged` — it does not receive typing, scrolling, focus, or click events at all.

**What the service does.** Three things, and nothing else:

1. **Performs Back, Home, and Recents** when you swipe in from an edge zone.
2. **Reads the package name of the app currently in the foreground.** This comes from the window-state event — never from screen content. It is used for two purposes: to switch the gesture zones off while you are inside an app you added to the compatibility exclusion list, and to remember up to 20 recently used apps so you can change between them. The list of recently used apps is stored on the device so it survives a restart; it holds package names in order of use, with no times. None of this ever leaves the device.
3. **Reopens a recently used app** when you swipe left or right along the bottom edge. You can turn this off on the main screen, which also deletes the list of recently used apps.

**Shizuku (optional).** If you use Shizuku and allow Ogesture to use it, Ogesture asks the system for its recent-apps report just after you leave the Recents screen, to forget the apps you closed there. Only the package names are taken from the report; the rest is discarded right away, and nothing from it is sent anywhere. Ogesture uses Shizuku for nothing else, and you can turn this off under Change apps or withdraw access in the Shizuku app.

**Touch replay.** The service is allowed to dispatch touch gestures. This is used solely to hand back a touch that an edge strip consumed but that did not turn out to be a gesture, so your tap still reaches the app underneath. Ogesture never synthesizes taps of its own and never interacts with the contents of any app on your behalf.

You can turn the service off at any time in **Settings › Accessibility › Ogesture**.

## The list of apps on your phone

The compatibility screen lets you pick apps to turn gestures off in, so it shows your launchable apps with their names and icons. Icons are decoded and held in a small in-memory cache while the screen is open; they are never written to disk. The list is read fresh each time and is never stored or transmitted.

Ogesture does **not** request `QUERY_ALL_PACKAGES`. Its `<queries>` declaration is deliberately narrow: apps with a launcher icon (for the picker and for changing apps), home screens (so they are not mistaken for apps to return to), and installed keyboards (so a keyboard opening is not mistaken for you switching apps).

## Permissions

| Permission | Why it is needed |
|---|---|
| **Accessibility service** | Owns the thin, invisible edge overlays that detect your swipes, performs Back, Home, and Recents, and changes apps. See above. |
| **Unrestricted battery usage** (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) | Stops the system from killing the accessibility service in the background. |
| **Vibrate** (`VIBRATE`) | Haptic feedback when a gesture triggers. |

Ogesture also reads one system setting, `ENABLED_ACCESSIBILITY_SERVICES`, to check whether you have granted it accessibility access — so the app can show the correct setup state and turn gestures off if the permission goes away.

## What is stored on your device

Four things, in the app's private storage:

- Whether gestures are switched on.
- The list of apps you excluded, stored as package names.
- Your gesture settings and your choices on the Look and feel screen.
- Up to 20 recently used apps, stored as package names, for changing apps. Only while that gesture is on.

That is the entire contents. There is no database of your activity, no history of gestures performed, and no record of when or how long you used an app. Uninstalling Ogesture removes all of it.

## Backups

Ogesture is excluded from Android's backup system entirely. Its settings are not included in your Google account backup, and are not carried over by device-to-device transfer when you set up a new phone. Nothing about Ogesture leaves your device by any route.

The trade-off is deliberate: after moving to a new phone you will need to switch gestures back on and re-add any apps you had excluded.

## Third parties

There are none. Ogesture bundles no analytics SDK, no advertising SDK, no crash reporter, and no third-party service of any kind. Its dependencies are Google's own AndroidX and Jetpack Compose libraries and the open-source Shizuku API library, none of which transmit data on the app's behalf.

## Children

Ogesture is suitable for all ages. It collects no data from anyone, including children under 13.

## Changes

If this policy ever changes, the updated version will be published at this address and the date above will be revised.

## Contact

Questions: open an issue at <https://github.com/slxtx-alt/Ogesture/issues>.
