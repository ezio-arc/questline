# 36. Every merge that changes the app is a release

**Status:** Asked for by the owner, 30 December 2026. The way it is done is open for a veto. Off until the keys are on GitHub.

## Context

A release was made by hand on the owner's Mac. The owner wants one after each merge into `main`, for free. An app that can update itself does so, and the others tell the user.

## Options

| Option | Why, or why not |
|---|---|
| By hand with `tools/release.sh` | The keys never leave the Mac, but somebody has to remember it |
| GitHub counts, the Mac builds | The keys stay on the Mac, but it has to be awake |
| **GitHub does all of it** | Free for a public repository, also on a Mac. The keys have to be on GitHub |

For the version:

| Option | Why, or why not |
|---|---|
| A tool for semantic versions, such as semantic-release | Reads `feat:` and `fix:` in the commits, which this repository doesn't use |
| **The name of the merged branch** | It says already what the change is: `quest/` is a feature |

## What follows

- `.github/workflows/release.yml` starts after a green build of `main`. The variable `RELEASES` has to be `on`
- A `quest/` branch makes 1.3.2 into 1.4.0, and any other branch into 1.3.3. Phones and Macs only compare the number of the release, which always goes up by one
- Nothing goes out when only texts, tests, tools or the server changed
- **Both apps are opened over the last release first.** A new one that ends by itself stops the release, because it could never get a later update. This finds a crash at the start, and no other mistake
- The keys are in the environment `release`, which only `main` may use. Whoever can merge into `main` can sign a release
- The jobs with the keys always run on GitHub's machines, and never on Blacksmith's
- GitHub cancels a job that waits 15 minutes for a Mac. `again.yml` starts it again, up to 5 times
- Each release can bring one question of Play Protect to a phone, so small changes are better merged together
