# FaceGuard

An open-source Android app that closes social apps when it recognises a registered child's face.

It was built for one situation: a small child is handed an adult's phone to keep them quiet, and ends up in a feed of endless short videos. The adult will not supervise, so the phone has to notice who is holding it and step in by itself.

> **Status: early prototype.** It works on the author's phone. Face matching has not been measured on real children, so read [Limitations](#limitations) before relying on it.

## How it works

1. An adult registers the child's face from the camera or from gallery photos (one face per photo).
2. An **accessibility service** notices when a guarded app opens (WhatsApp, Facebook, Messenger, Instagram, YouTube, Snapchat, TikTok, X, Telegram, Reddit, Pinterest, ShareChat), when a Shorts/Reels page appears, and every few seconds while the app stays open.
3. Each time, a short-lived screen briefly uses the **front camera**. Every face in view is compared with the registered one.
4. On a match the phone goes to the home screen and the app's background process is stopped. If nobody registered is seen, the app opens normally.

Everything runs on the phone: ML Kit finds faces, a MobileFaceNet TFLite model turns each face into an embedding, and cosine similarity decides.

## Privacy

- **No network.** The app removes the `INTERNET` and `ACCESS_NETWORK_STATE` permissions from the manifest, so it cannot send anything anywhere. There is no analytics and no account.
- Face data (embeddings, not photos) is kept in app-private storage and excluded from backups.
- The camera is **not** hidden: Android's camera dot or light shows during every check, and the service appears in *Settings → Accessibility* under its real name, FaceGuard.

## Responsible use

FaceGuard is for a parent or carer protecting a child on a phone they own or manage. The launcher entry is disguised as a calculator so a young child does not tap it; the real screen opens with a secret code. Do **not** install it on someone else's phone without their knowledge. That is stalkerware, it is not what this is for, and the app is deliberately not designed to hide the camera indicator or its accessibility entry.

## Features

- Calculator launcher with real operator precedence, parentheses, percent, history; the secret code (default `1234`, change it in Settings) followed by `=` opens FaceGuard. Dialing `*#*#<code>#*#*` also works on phones whose dialer allows it.
- Settings: guarded apps, check interval, sensitivity, cover screen while checking, a 1-hour pause for adults, hide from Recents, battery and auto-start shortcuts, remove all faces.
- The settings screen closes itself on Home/Recents and is kept out of Recents; its window is secure in release builds.
- Material 3 Expressive UI (Compose), light and dark.

## Limitations

- **Accuracy is unverified for young children.** Face recognition is generally less accurate for children, and a toddler's face changes quickly. The default threshold is a guess; use *Test the check* to see real similarity scores for the child and for adults, then adjust *Sensitivity*.
- Shorts/Reels detection reads other apps' view ids, which change when those apps update. A miss is still caught by the periodic re-check.
- Phone makers' battery managers can stop background services. Use *No battery limits* and the auto-start shortcut in Settings. Force-stopping the app can switch the accessibility service off.
- Needs the accessibility permission, which **Google Play restricts for this kind of use**. This project is not intended for the Play Store.
- ML Kit is not free software, so the app does not meet F-Droid's inclusion rules as it stands.

## Build

Requirements: JDK 17 or newer, Android SDK (API 36), a device or emulator on Android 10+.

```bash
./gradlew testDebugUnitTest assembleDebug
```

### The face model is not included

The matcher needs a MobileFaceNet TFLite model at
`app/src/main/assets/models/mobile_face_net.tflite`.
It is **not** in this repository because its license has not been verified. See
[`app/src/main/assets/models/README.md`](app/src/main/assets/models/README.md) for the exact input and output it expects. Without it the app builds and the calculator works, but faces cannot be registered or matched.

## License

[Apache License 2.0](LICENSE). Third-party components and their licenses are listed in [NOTICE](NOTICE).

## Size and battery

- Release builds use R8 (minify + resource shrinking), English-only resources and per-ABI splits: the arm64 APK is about 25 MB (the debug APK was 61 MB). Most of the rest is ML Kit's detector and the face model.
- Checks sample about 4 frames/s, stop early once faces are clearly not the child, and run half as often after four clean checks in the same app session. Guarded-app and face data are cached in memory.
