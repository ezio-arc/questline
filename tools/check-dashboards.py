#!/usr/bin/env python3
"""Runs each query of docs/dashboards.md on made-up events, and compares the numbers with ones that
were counted by hand. Also checks that the code sends each event and property that a query names.

pip install chdb
python3 tools/check-dashboards.py
"""
import json
import re
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path

import chdb

ROOT = Path(__file__).resolve().parent.parent
DOC = (ROOT / "docs/dashboards.md").read_text()
CODE = ROOT / "core/analytics/src/commonMain/kotlin/io/github/ezio4518/questline/core/analytics/Analytics.kt"

NOW = datetime.now(timezone.utc).replace(tzinfo=None, microsecond=0)
THIS_MONDAY = (NOW - timedelta(days=NOW.weekday())).replace(hour=0, minute=0, second=0)


def monday(weeks_ago):
    return THIS_MONDAY - timedelta(weeks=weeks_ago)


events = []


def send(user, at, name, maker="Google", emulator=False, **properties):
    events.append({
        "event": name,
        "distinct_id": user,
        "timestamp": at.strftime("%Y-%m-%d %H:%M:%S"),
        "properties": json.dumps({
            "$is_emulator": emulator, "$device_manufacturer": maker, **properties
        }),
    })


def hours(count):
    return timedelta(hours=count)


def days(count):
    return timedelta(days=count)


def activation():
    start = monday(2) + hours(9)
    for hour in range(3):
        send("active", start + hours(hour), "task_created", surface="app", tier="main")
        send("nothing_done", start + hours(hour), "task_created", surface="app", tier="side")
        send("emulator", start + hours(hour), "task_created", emulator=True, surface="app", tier="main")
        send("our-phone", start + hours(hour), "task_created", surface="app", tier="main")
    send("active", start, "onboarding_step", step="tiers", action="done", repeated=False)
    send("active", start, "onboarding_step", step="first_task", action="done", repeated=False)
    send("active", start + hours(4), "task_completed", surface="panel", tier="main")
    # The third task and the first tick come after 24 hours.
    for hour in (0, 1, 30):
        send("late", start + hours(hour), "task_created", surface="app", tier="side")
    send("late", start + hours(31), "task_completed", surface="app", tier="side")
    # Signed in on a new phone, and looked at the pages again later.
    send("restored", start, "onboarding_step", step="welcome", action="done", repeated=False)
    send("restored", start, "onboarding_step", step="phone", action="done", repeated=False)
    send("restored", start + hours(1), "onboarding_step", step="tiers", action="done", repeated=True)
    send("too_new", NOW - hours(1), "task_created", surface="app", tier="main")
    return [[monday(2), 3, 1, 3, 2, 1, 33.3]]


def panel_share():
    at = monday(1) + hours(9)
    for surface in ("panel", "panel", "panel", "app", "notification", "sync"):
        send("a", at, "task_completed", surface=surface, tier="main")
    send("our-mac", at, "task_completed", surface="app", tier="main")
    return [[monday(1), 3, 1, 1, 1, 60.0]]


def ghost_rate():
    at = monday(1) + hours(9)
    for _ in range(4):
        send("a", at, "task_created", surface="app", tier="side")
    send("a", at, "task_created", surface="app", tier="bonus")
    for count in (1, 2, 3):
        send("a", at, "task_pushed", surface="rollover", tier="main", push_count_after=count)
    # The first day of the oldest week, which a window of days would cut off.
    send("a", monday(12) + hours(1), "task_created", surface="app", tier="side")
    send("a", monday(13) + hours(1), "task_created", surface="app", tier="side")
    return [[monday(12), 1, 0, 0.0], [monday(1), 4, 1, 25.0]]


def ritual_adoption():
    for weeks_ago in (12, 1):
        for day in range(4):
            at = monday(weeks_ago) + days(day) + hours(8)
            send("four", at, "ritual_completed", ritual="lock_in", duration_s=5)
            if day < 3:
                send("three", at, "ritual_completed", ritual="lock_in", duration_s=5)
            send("evenings", at, "ritual_completed", ritual="wrap_up", duration_s=5)
    # Nobody used these two in the week. The night and Jira sent something for them.
    send("asleep", monday(1), "day_closed", main_total=1, main_done=0)
    send("asleep", monday(1), "task_pushed", surface="rollover", tier="main", push_count_after=1)
    send("asleep", monday(1), "notice_sent", kind="lock_in")
    send("in_jira", monday(1), "task_completed", surface="sync", tier="main")
    return [[monday(12), 3, 1, 33.3], [monday(1), 3, 1, 33.3]]


def panel_health():
    recent, old = NOW - days(2), NOW - days(20)

    def issue(user, at, reason, maker):
        send(user, at, "panel_health_issue", maker, reason=reason, device_brand="other")

    for number in range(5):
        send(f"s{number}", recent, "panel_opened", "samsung", closed_without_action=True)
        send(f"v{number}", old if number < 2 else recent, "panel_opened", "vivo", closed_without_action=True)
        send(f"x{number}", old, "task_created", "Xiaomi", surface="app", tier="side")
    for user in ("s0", "s1", "s2"):
        issue(user, recent, "crashed", "samsung")
    for reason in ("stopped", "stopped", "start_refused", "not_allowed"):
        issue("v2", recent, reason, "vivo")
    issue("v3", recent, "ended_by_user", "vivo")
    send("v1", recent, "task_completed", "vivo", surface="app", tier="side")
    # Too few phones to say anything about the maker.
    issue("o0", recent, "stopped", "OPPO")
    return [
        ["vivo", 5, 1, 20.0, 1, 1, 2, 1, 0, 0.0, 1, 1],
        ["samsung", 5, 0, 0.0, 0, 0, 0, 0, 3, 60.0, 0, 0],
    ]


def clear_rate():
    at = monday(1) + hours(4)
    for done in (2, 2, 1, 0, 0):
        send("a", at, "day_closed", main_total=2, main_done=done)
    return [[monday(1), 5, 2, 40.0]]


def d30_retention():
    start = monday(6) + hours(9)
    for user in ("back", "gone", "asleep", "too_late"):
        send(user, start, "task_created", surface="app", tier="side")
    send("back", start + days(30) + hours(2), "task_completed", surface="app", tier="side")
    send("asleep", start + days(30), "day_closed", main_total=1, main_done=0)
    send("too_late", start + days(31), "task_completed", surface="app", tier="side")
    send("too_new", monday(1), "task_created", surface="app", tier="side")
    return [[monday(6), 4, 1, 25.0]]


CASES = [activation, panel_share, ghost_rate, ritual_adoption, panel_health, clear_rate, d30_retention]


def in_clickhouse(query):
    """What PostHog does before ClickHouse sees a query, as far as these queries need it."""
    def read(match):
        table, name = match.group(1) or "", match.group(2)
        raw = f"JSONExtractRaw({table}properties, '{name}')"
        return f"nullIf(replaceRegexpAll({raw}, '^\"|\"$', ''), '')"

    query = re.sub(r"\b(events\.)?properties\.(\$?\w+)", read, query)
    return query.replace("toFloat(", "toFloat64OrNull(")


def run(query):
    rows = "\n".join(json.dumps(event) for event in events).replace("\\", "\\\\").replace("'", "\\'")
    table = (
        "events AS (SELECT * FROM format(JSONEachRow, 'event String, distinct_id String, "
        f"timestamp DateTime(\\'UTC\\'), properties String', '{rows}'))"
    )
    query = in_clickhouse(query)
    query = f"WITH {table}, {query[5:]}" if query.startswith("WITH ") else f"WITH {table} {query}"
    answer = chdb.query(f"{query} SETTINGS session_timezone = 'UTC'", "JSONCompactEachRow")
    return [json.loads(line) for line in str(answer).splitlines()]


def sent_names(enum):
    body = re.search(rf"enum class {enum} \{{(.*?)\}}", CODE.read_text(), re.S).group(1)
    return {name.lower() for name in re.findall(r"[A-Z_]+", body)}


def unknown_names(query):
    known = sent_names("EventName") | sent_names("Property")
    named = set(re.findall(r"properties\.([a-z]\w*)", query))
    for equal, several in re.findall(r"\bevent (?:=|!=) '(\w+)'|\bevent (?:NOT )?IN \(([^)]*)\)", query):
        named |= {equal} if equal else set(re.findall(r"'(\w+)'", several))
    return named - known


def main():
    queries = re.findall(r"^## \d+\. ([^\n]+)\n.*?```sql\n(.*?)```", DOC, re.S | re.M)
    assert len(queries) == len(CASES), "each query needs a case here"
    failures = 0
    for (title, query), case in zip(queries, CASES):
        events.clear()
        expected = [
            [str(cell.date()) if isinstance(cell, datetime) else cell for cell in row] for row in case()
        ]
        problems = [f"the code doesn't send {name}" for name in sorted(unknown_names(query))]
        result = [[float(cell) if isinstance(cell, str) and cell.isdigit() else cell for cell in row]
                  for row in run(query)]
        if result != expected:
            problems.append(f"expected {expected}\n    but got  {result}")
        failures += len(problems)
        print("FAILED" if problems else "ok", title, *problems, sep="\n    " if problems else " ")
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
