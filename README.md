# TetraPad

Play [TETR.IO](https://tetr.io) on an Android phone, with menus laid out for a small landscape screen and
[Techmino](https://github.com/26F-Studio/Techmino)'s touch controls.

TetraPad is unofficial. It is not made, endorsed or supported by TETR.IO.

## Before you sign in

TetraPad opens the live site in Android's own WebView, restyles its menus and sends it ordinary key presses.
TETR.IO's terms (section 9) don't allow modified clients, and there is no official word on whether an app like this counts
as one. The risk to your account is yours. Ask TETR.IO's support before you use an account you care about, above all in
ranked modes. Playing as a guest needs no account.

What it does to stay on the right side:

- One touch is one key press. Techmino's buttons that do several moves at once are left out, because TETR.IO bans macros.
- During a round the page can only load things from the game's own servers, so there are no ads. Nothing is loaded out of sight, and no
  advertiser pays for an ad you never saw. TETR.IO's own desktop app has a setting for this too.
  In the menus ads show as usual, because they pay for the game. The small video ad is moved to the free space on the left, full size,
  so it isn't tapped by accident.
- It says what it is: the browser identification is left as Android sets it.
- None of TETR.IO's code, art, fonts or sounds are in the app.

## Install

Needs Android 8.0 or newer and an up-to-date Android System WebView.

1. On the phone, download the APK from the [latest release](https://github.com/dhullsc/tetrapad/releases/latest) and open it.
2. Allow the app you opened it with to install unknown apps, when Android asks.

Or over USB: `adb install <the APK>`.

## Play

The buttons appear when a round starts and go away when it ends. In between, the menus work by touch.

| Left side | Right side | Top left |
| --- | --- | --- |
| Left, right, hard drop, soft drop | Rotate clockwise, counterclockwise and 180°, hold | Retry (Chat in multiplayer), Exit |

- Slide a finger off a button to let go of it. As in Techmino, sliding onto another button doesn't press that one.
- Retry and Exit have to be held, because TETR.IO asks for that.
- Android's Back goes back one menu, and closes the chat or a dialog.
- If the board looks small, raise **board zoom** in TETR.IO's own Config, under Gameplay. Its maximum, 130%, suits
  most phones.

**Config > Touch controls** changes the buttons:

- five preset layouts, or drag and resize each button yourself, with two slots to save layouts in
- five shapes, opacity, icons, vibration and press sound
- **Spread**, which moves both sides out to the edges of a long screen. At 0 the buttons are exactly where Techmino puts them.
- buttons that follow your thumbs (Techmino's auto-track)
- two extra buttons for anything else, such as targeting
- the size of TETR.IO's menus

The buttons press whichever keys are set in TETR.IO's Config, custom ones included.

## Known limits

- Landscape only.
- If TETR.IO moves something the game needs to a new domain, that part won't load during rounds until the domain is added to
  `GameServers.kt`. The connection to other players is not affected by this list.
- When you watch others play there can still be ads. The app moves them to the top, off the board.
- Vibration needs touch feedback to be on in the phone's settings.
- The menu layout is built on the site's current markup. A redesign of TETR.IO can break it until TetraPad is updated. The
  game itself should still load.

## Build

Needs JDK 17 or newer and the Android SDK (platform 36). Put `sdk.dir=/path/to/Sdk` in `local.properties`.

```sh
./gradlew :app:assembleDebug             # app/build/outputs/apk/debug
./gradlew :app:testDebugUnitTest         # includes a comparison with Techmino's original Lua code
./gradlew :app:connectedDebugAndroidTest # needs a phone or emulator
./gradlew :app:assembleRelease           # app/build/outputs/apk/release
```

Release builds are signed with the key named in `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`,
`keyPassword`). Neither that file nor the key belongs in version control. Keep a backup of both: Android only installs an
update that is signed with the same key.

| Folder in `app/src/main` | What is in it |
| --- | --- |
| `java/…/vk` | the touch controls, ported from Techmino |
| `java/…/ui` | their settings and the layout editor |
| `java/…/input` | from buttons to key presses |
| `java/…/web` | the WebView and what it exchanges with the page |
| `assets/page.css`, `assets/page.js` | the phone layout for tetr.io |

## Licence

LGPL-3.0, like Techmino, whose touch controls and button icons it uses. See [LICENSE](LICENSE) and [NOTICE](NOTICE).
TETR.IO belongs to its owners and is not covered by this licence.
