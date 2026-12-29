# 28. What waits in other services comes into an inbox

**Status:** Asked for by the owner, with the same data on all devices. The way is open for a veto.

## Context

Some work begins in another service: a ticket, a review. The user wants to see it in Questline, decide on it once, and see the same on the phone and on the Mac.

## The way it works

```
phone with a token ──► the service: "what is open for me?"
        │
        ▼
   inbox_item ◄────────── the sync we have ──────────► inbox_item on the Mac, without a token
        │
        ├── Today, Vault ──► a task. The item remembers which one
        ├── Dismiss      ──► gone on every device, until it was closed and opened again
        └── done over there ──► the item goes, and its task is ticked
```

- **Nothing gets into the day by itself.** The user taps Today or Vault
- **The id is made from the service and its own id**, so two devices that find one item have one row
- **A task is ticked only after a question about that single item.** An item that is missing in the list says nothing: the token may have ended, or the answer had only a part. No answer, or an unclear one, changes nothing
- A device looks when the app or the panel opens, at most once a minute, and then every 15 minutes

## The tokens

Each user makes an own token in the service, which can only read. It is stored on the device where it was typed: on a phone encrypted with a key of the Android Keystore, on a Mac in the Keychain. It is in no sync, export, log, usage number or phone backup.

## A new kind of row

An app from before this one stops its sync when it sees a kind that it doesn't know ([decision 17](0017-sync.md)). It loses nothing and asks for the update.

| Option | Why, or why not |
|---|---|
| **A new kind, `inbox_item`** | Such a row exists only after somebody connects a service, so nobody else notices. The form says to update the other devices first |
| Put the items into rows that old apps know, such as a deleted task | No old app would stop, but each one could change or remove what it doesn't understand |
| Keep the items on each device | No question at all, but then a device without a token shows nothing, and a Dismiss counts on one device only |

The bold one is the choice.

**From this version on, an unknown kind no longer stops the sync.** The app keeps such rows aside in `sync_base` and takes them over after its update. A task that it can't read still stops it.

## What follows

- The titles of the items are on the server, protected as the tasks are. When an item is done, its title, address and tags are removed
- When two devices change one item, a decision by the user wins over "still waiting"
- Without a connected device that is running, nothing new comes and nothing is ticked
- Disconnect removes the token of this device and what still waits from that login. If another device has a token as well, its next look brings the items back
- A task made from an item is a normal task. Its title doesn't follow the service
- The text of a service is stored as text (`source`), so one more service doesn't stop an app of this version
