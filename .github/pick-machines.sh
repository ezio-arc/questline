#!/bin/sh
# Prints the machines for the other jobs of this run: Blacksmith's if its job `probe` passed, else
# GitHub's. Blacksmith fails a job at its limit, but a job that it never starts only waits.
set -eu

tries=24
while [ "$tries" -gt 0 ]; do
  probe=$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$GITHUB_RUN_ID/jobs?per_page=100" \
    --jq '.jobs[] | select(.name == "probe") | .conclusion // empty') || probe=""
  case "$probe" in
    success)
      echo "linux=blacksmith-4vcpu-ubuntu-2404"
      echo "mac=blacksmith-6vcpu-macos-15"
      exit
      ;;
    ?*) break ;;
  esac
  tries=$((tries - 1))
  sleep 5
done
echo "::warning::Blacksmith took no job, so this run is on the machines of GitHub." >&2
