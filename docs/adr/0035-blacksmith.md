# 35. The checks run on Blacksmith, and on GitHub when that is used up

**Status:** Accepted by the owner, 30 December 2026. Off until the repository is in an organization.

## Context

The checks are slow, and the Mac ones often wait for a machine of GitHub. Blacksmith's machines are faster, and [3,000 minutes a month are free](https://docs.blacksmith.sh/blacksmith-runners/overview). A minute on 4 Linux processors counts as 2 of them, and one on a Mac as 20. At the limit, [Blacksmith fails new jobs](https://docs.blacksmith.sh/blacksmith-administration/spend-limits) and doesn't send them to GitHub. The app may cost nothing.

## Options

| Option | Why, or why not |
|---|---|
| Only GitHub | Free without a limit, but slower |
| Only Linux on Blacksmith | The free minutes last much longer, but the Mac jobs still wait |
| **Everything on Blacksmith, then GitHub** | The fastest as long as the minutes last, and nobody has to switch |

## What follows

- The job `probe` asks Blacksmith for a machine. `.github/pick-machines.sh` waits up to two minutes for it and then names the machines of all other jobs of that run
- The variable `BLACKSMITH` of the repository has to be `on`. Without it, everything runs on GitHub
- Blacksmith needs an organization, a card, and a limit of $0 that blocks new jobs
- If Blacksmith never starts `probe`, the other jobs still finish on GitHub, but the run as a whole stays open until the next push or until GitHub ends it
- Blacksmith has a cache of its own, so the first runs back on GitHub start with an old one or none
- Pull requests from a fork always run on GitHub
