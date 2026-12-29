# 9. The edge panel is off until the user turns it on

**Status:** In use. Claude's choice, open for a veto in the review ([#19](https://github.com/ezio4518/questline/pull/19)).

## Context

The panel needs "Display over other apps", which only a system screen can give.

## Options

| Option | Why, or why not |
|---|---|
| **Off, with an offer on Today** | A new user sees the app first, and no permission question without a reason |
| On, with the question at the first start | Many say no to a question they don't understand yet |

## What follows

- The offer goes away with the first answer, and the first start makes it too ([decision 18](0018-onboarding.md)). After a "Not now", only Settings has the switch
- **This can cost what the product counts on.** The spec wants half of all completions to come from the panel, and a user who never turns it on has none there. The dashboard shows how many do ([dashboards.md](../dashboards.md))
