# 23. The Mac app is Compose, compiled for the Mac

**Status:** Chosen by the owner on 28 December 2026.

## Context

Questline comes to the Mac and opens from the notch. It should look like the phone app and use the same components.

## Options

| Option | Why, or why not |
|---|---|
| SwiftUI over the shared Kotlin core | Feels the most native. But each component is built twice, and it needs Xcode |
| Compose on the JVM | The way that JetBrains supports for desktops. It brings Java with it, and is the way out if the choice below fails |
| **Compose for `macosArm64`** | All components as they are, in a small program without Java. A trial ran it in the notch |

The bold one is the choice.

## What follows

- JetBrains doesn't list this target as supported. So we own the window code, and raise Compose only together with the tests on the Mac
- Only Macs with Apple silicon can run it
- Code for all Apple systems is in `appleMain`. Code for one of them is in `macosMain` or `iosMain`
- GitHub runs the shared tests on a Mac too, because Linux can't
- Xcode isn't needed for the Mac. The build turns off the compiler's question for its version
- [mac/README.md](../mac/README.md) holds the whole plan
