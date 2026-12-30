# 30. GitHub is read with a fine-grained token

**Status:** In use, open for a veto.

## Options

| Option | Why, or why not |
|---|---|
| **A fine-grained token that the user makes** | It can only read pull requests. No server and no secret of ours |
| A classic token | It works for all organizations at once, but the scope for private repositories can also write to them. Questline accepts one, and doesn't suggest it |
| A GitHub App with the device login | No token to copy, but every organization has to install the app first |

## What is shown

| Tag | Search | Done when |
|---|---|---|
| Review | `is:pr is:open draft:false user-review-requested:@me` | the user sent a review after the item came in, or the pull request is closed or merged |
| My PR | `is:pr is:open draft:false author:@me` | it is closed or merged |

- **A draft isn't shown**, because nobody has to act on it yet. An item whose pull request turns into a draft leaves the inbox, also when the user had dismissed it, and a task that was made from it stays open. When the pull request is ready again, the item is back. If its task is still open, the item belongs to that task again and nothing waits twice
- A request to a whole team isn't shown. Everybody in the team would get the same item, and nobody knows whose it is
- GitHub doesn't say when it asked for a review. So a review counts from the moment when Questline saw the request, and a review of an earlier request ticks nothing
- **There is no "checks failed" tag yet.** A fine-grained token can't read the results of checks. The search can filter by them (`status:failure`), but nobody has tried yet whether it does so for such a token
- When a review isn't asked for any more and the user sent none, the item leaves, and its task stays open. The same goes for a repository that was archived

## What follows

- **Only github.com works.** A GitHub Enterprise Server and an address under `ghe.com` have an API of their own
- **One fine-grained token covers one owner**: the user, or one organization. Questline keeps one GitHub login on each device
- An organization may have to approve the token. Until then GitHub answers as if there were only public repositories, and no app can tell the difference. The form says so
- A wrong and an ended token give the same answer, so the text names both
- A pull request that GitHub doesn't show any more changes nothing
