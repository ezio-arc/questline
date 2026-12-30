# 37. The Mac checks run on CircleCI before they wait for GitHub

**Status:** Accepted by the owner, 30 December 2026.

## Context

GitHub's Macs are free without a limit, but often none is there: on 30 December 2026, 9 of 28 Mac jobs got no machine within 15 minutes and were cancelled. A release waits for these checks. [Blacksmith](0035-blacksmith.md) stays the first choice, but it needs an organization and a card. The app may cost nothing.

## Options

| Option | Why, or why not |
|---|---|
| Only wait for GitHub, and start again | Free, but a merge can take hours to become a release |
| Bitrise | 500 free minutes a month, but it asks for a card, and the free Mac has 6 GB of memory |
| Codemagic | [250 free minutes a month](https://docs.codemagic.io/billing/pricing/) on an M2 with 8 GB. Good as a third service |
| **CircleCI** | [30,000 free credits a month, no card](https://circleci.com/pricing/), which is 150 minutes on an M4 Pro with 28 GB |

## What follows

- CircleCI starts by itself on every push, with `.circleci/config.yml`. It has no secret of ours, and we have no token of it
- The job `circleci` in `build.yml` waits for its result on the commit. After a pass, the Mac jobs on GitHub are skipped. After anything else, they run as before
- A failure on CircleCI also sends the checks to GitHub, because a job fails there in the same way when the free minutes are used up. So a real mistake is seen twice
- The free plan runs one Mac job at a time. The others wait, and CircleCI doesn't say so on the commit. After 10 minutes without a word, their checks go to GitHub
- The release itself stays on GitHub's Mac, because the signing keys don't leave GitHub
- While `BLACKSMITH` is on, CircleCI would still use up its minutes on every push. This has to be solved before Blacksmith is switched on
