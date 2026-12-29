# 26. The model on the device writes titles

**Status:** Chosen by the owner. The details are open for a veto.

## Context

A copied message fills in the form of a new task. Fixed rules find the day, the time and the area well. For the title they can only take a sentence as it is, and people rarely write a message like a title.

## Options

| Question | Choice | Not chosen, and why |
|---|---|---|
| Who writes the title | **The model on the device**: Apple's on the Mac, Gemini Nano on the phone | A model in the cloud: messages from work would leave the device, and the free plans may learn from them. Our own model in the app: hundreds of megabytes |
| What it writes | **The title alone.** The rules keep the day and the time | All of it: in a trial it took "last night" for a deadline |
| Without a model | **The title of the rules** | An error: most phones have no model |
| How the Mac asks | **A small Swift program** in the app, `Title.swift` | From Kotlin: the framework is for Swift alone |
| How the phone asks | **ML Kit's Prompt API** | Nothing else reaches Gemini Nano |

## What follows

- The form is there at once. The better title takes about a second, and longer the first time after a while
- **It is never saved by itself.** The user sees it before the tap on Add. A title that shares no word with the message is thrown away. Small words such as "the" and "with" don't count
- Apple's model often refuses Hindi in Latin letters, and the title of the rules stays then. The model is asked to write in the language of the message, and doesn't always do it
- Apple's usual filter also refuses harmless messages, such as "rent is due". Then the program asks once more with the milder filter that Apple has for changing a text. That one takes no schema, so it comes second
- Without a title, the Mac logs the reason, and never the message
- The phone may have to download the model first, and it can be large. So the app asks, and never starts that by itself. After a "Not now" it asks again a month later
- Android refuses the model to an app in the background. It may count the edge panel as that
- ML Kit sends Google numbers about its use: the phone, the version of the app, the languages, how long an answer took, how large it was. With them go identifiers: Google names "user, device or other identifiers" and one for each installation. [The message and the title stay on the phone](https://developers.google.com/ml-kit/terms). The [data safety form](https://developers.google.com/ml-kit/android-data-disclosure) of the Play Store has to list both the numbers and the identifiers
- **The phone's model is only used while "Share anonymous usage" is on**, because ML Kit has no switch of its own for those numbers. The text beside the switch says so. The Mac asks Apple's model in both cases: the app sends nothing for it, and the model runs on the Mac. (Open for a veto)
- An emulator has no Gemini Nano, so each change to that part needs a try on a real phone
