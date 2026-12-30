#!/bin/sh
# Prints `mac=passed` once the job `mac` of CircleCI passed for the commit $SHA. In every other case it
# prints nothing, and the Mac checks run on GitHub's machines: CircleCI fails a job at its limit too, so
# a failure there doesn't tell whether the code is wrong.
set -eu

# CircleCI says nothing about a job that waits behind another one. After 10 minutes of that, GitHub is faster.
quiet=30
tries=75
while [ "$tries" -gt 0 ]; do
  state=$(gh api "repos/$GITHUB_REPOSITORY/commits/$SHA/statuses?per_page=100" \
    --jq '[.[] | select(.context == "ci/circleci: mac")][0].state // empty') || state=""
  case "$state" in
    success)
      echo "mac=passed"
      exit
      ;;
    failure | error) break ;;
    "")
      quiet=$((quiet - 1))
      [ "$quiet" -gt 0 ] || break
      ;;
  esac
  tries=$((tries - 1))
  sleep "${PAUSE:-20}"
done
echo "::warning::The Mac checks didn't pass on CircleCI (${state:-no answer}), so they run on GitHub." >&2
