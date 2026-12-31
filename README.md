# Material Keyboard

Material Keyboard is a Russian and English keyboard for Android 8.0 and later. It offers offline word suggestions, adjustable keys, and a frosted glass background. The interface follows Material Design 3 and uses your system colors on Android 12 and later. Background blur requires Android 12 or later and a device that supports and allows cross-window blur.

## Get started

1. Download `MaterialKeyboard.apk` from [Releases](https://github.com/IGORDOR/MaterialKeyboard/releases), install it, and open Material Keyboard.
2. On the first launch, tap **Enable in Android** and turn on Material Keyboard in the system keyboard list.
3. Return to the app, tap **Select Material Keyboard**, and choose Material Keyboard. The main menu opens automatically.

Open **Appearance → Toolbar** to hide or reorder toolbar buttons. Tap **Reset toolbar** to restore the original layout.

Tap the floating keyboard button on the main screen or in the theme editor to try typing. Closing the preview discards the text.

The interface follows your device language. Russian devices use Russian labels. Other devices use English. You can switch typing languages independently.

## Typing shortcuts

- Tap the globe to switch between Russian and English. Hold it to open the Android keyboard picker.
- Double-tap Shift for Caps Lock. To type **Ё**, hold **Е**, slide to **Ё**, and release.
- Hold Backspace to keep deleting. Press Space after punctuation or a symbol to return to letters. After a digit, Space keeps the current layout.
- Swipe left on the suggestion row to see more offline suggestions. See the [dictionary credits and licenses](app/src/main/assets/dictionary-notices.txt).
- Open **Dictionary** to add or remove personal words. Matching entries appear first in suggestions and are stored locally.
- Tap the microphone and grant microphone access. Tap again after granting permission. Speak in the current layout language (Russian or English), then pause or tap **Done** to insert the result. Tap **Cancel** to discard it. Material Keyboard uses the Android speech recognition service, which may send audio to its provider and require internet access. No separate voice keyboard is needed.
- Tap the smiley to browse emoji. Tap it again or use the letters key to return. Voice typing and emoji are hidden in password fields.
- Tap the copied text in the suggestion strip to paste it once. Typing temporarily hides this shortcut. Delete the word to bring it back. Pasting leaves the clipboard and its history intact.
- Tap the clipboard icon to paste from Android or select a recent clip. The keyboard keeps recent clips in memory.

## Customize the keyboard

On Android 13 and later, enable themed icons in a compatible launcher to match the Material Keyboard icon to your Material You palette.

Open **Appearance → Themes** to choose Automatic, Light or Dark with a solid or frosted background. Tap **+** to name a new theme. Changes apply immediately and save automatically. The theme editor includes light and dark modes, Material You and five accent colors, key sizes, fill, borders and frosted glass. Choose an image to use a private, resized copy as your keyboard background. Adjust the tint to keep labels readable. The toolbar and number row are shared across themes.

The default keyboard uses a soft wash of blurred color. When Android disables background blur, the panel becomes opaque. Each settings section opens on its own screen. Android 15 supports a preview of the previous screen during the back gesture. Under **Appearance**, enable **Number row** for a fixed 1–0 row across letters and both symbol pages. In the theme editor under **Key size**, change key width, row height, row spacing, text size, and corner radius. Tap **Reset sizes** to restore the defaults. Choose key sounds and vibration independently under **Sound and vibration**. Key sounds are off by default. Open **Accessibility** to disable keyboard animations. **About** shows the installed version and a link to this project.

## Build a debug APK

Open the project in Android Studio with Android SDK 35 and JDK 17, or run `bash gradlew assembleDebug`. The APK is saved to `app/build/outputs/apk/debug/app-debug.apk`.
