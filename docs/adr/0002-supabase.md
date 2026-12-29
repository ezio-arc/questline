# 2. Supabase for login and sync

**Status:** Accepted by the owner, 26 October 2026.

## Context

A new phone has to get the tasks back. The running cost has to be zero.

## Options

| Option | Why, or why not |
|---|---|
| **Supabase** | Real Postgres, open source, can be hosted by ourselves |
| Firestore, Firebase's usual database | Never pauses and is older, but it is no SQL and can't be moved. Firebase has a Postgres too ([SQL Connect](https://firebase.google.com/docs/sql-connect/pricing)), which costs money after a trial |
| Own Ktor server | Somebody has to run it |
| Backup to Drive only | No sync between two devices |

## What follows

- The free plan pauses a project after [7 days with little activity](https://supabase.com/docs/guides/platform/free-project-pausing), so a regular ping has to keep it awake
- The sync logic is our own, behind `SyncClient`. The database on the phone stays the truth
