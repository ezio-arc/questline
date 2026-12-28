# 21. Feature flags only stop things

**Status:** In use, open for a veto. It replaces the part about feature flags in [decision 19](0019-no-maestro.md).

## Context

A panel that crashes, or a sync that spoils data, must end before every user has the next version.

## Options

| Option | Why, or why not |
|---|---|
| Flags that turn a feature on | Each phone needs an answer before the feature runs, also offline |
| Our own table in Supabase | It reaches every user, but it is one more thing to build, and the free project can be asleep |
| **PostHog flags that turn a feature off** | Without a flag or a network, all runs as before. PostHog is in the app already, and is free |

The bold one is the choice.

## What follows

- There is nothing to set up until something breaks. [flags.md](../flags.md) says what to do then
- PostHog hears of the app at each start, and not only at the first event. The question holds the random id and the time zone, which PostHog's code adds by itself
- A user who shares no usage can't be reached. Only an update helps there
- One flag for one version, such as `stop-panel-7`, keeps the fixed version running. So each release needs a new version code
