# 31. PostHog for events

**Status:** Accepted by the owner, 26 October 2026. It was a part of [decision 15](0015-crash-reports.md) until 30 December 2026.

## Context

We want to see which features get used. The running cost has to be zero, and no task title may leave the phone.

## Options

| Option | Why, or why not |
|---|---|
| **PostHog** | Answers the questions of the product spec, open source, can be hosted by ourselves |
| Google Analytics | Its screens are made for marketing. The app doesn't contain it |

## What follows

- It is behind a port of our own, `Analytics`. An event takes no text, only the fields that the port names
- What leaves the device is in [observability.md](../observability.md), and the questions are in [dashboards.md](../dashboards.md)
