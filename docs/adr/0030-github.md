# 30. GitHub is read with a fine-grained token

**Status:** In use, open for a veto.

## Options

| Option | Why, or why not |
|---|---|
| **A fine-grained token that the user makes** | It can only read pull requests. No server and no secret of ours |
| A classic token | It works for all organizations at once, but the scope for private repositories can also write to them. Questline accepts one, and doesn't suggest it |
| A GitHub App with the device login | No token to copy, but every organization has to install the app first |

The bold one is the choice.

## What is shown

| Tag | Search | Done when |
|---|---|---|
| Review | `is:pr is:open user-review-requested:@me` | the user sent a review, or the pull request is closed or merged |
| My PR | `is:pr is:open author:@me` | it is closed or merged |

- A request to a whole team isn't shown. Everybody in the team would get the same item, and nobody knows whose it is
- **There is no "checks failed" tag.** A fine-grained token can't read the results of checks
- When a review isn't asked for any more and the user sent none, the item leaves, and its task stays open

## What follows

- **One fine-grained token covers one owner**: the user, or one organization. Questline keeps one GitHub login on each device
- An organization may have to approve the token. Until then GitHub answers as if there were only public repositories, and no app can tell the difference. The form says so
- A wrong and an ended token give the same answer, so the text names both
- A pull request that GitHub doesn't show any more changes nothing
