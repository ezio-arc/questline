# Dashboards

The dashboards of the product spec (section 10), as SQL for PostHog, and the two other metrics that have a target. The formulas behind them are in [observability.md](observability.md).

## Set it up once

1. PostHog → **Settings → Project**: set the time zone to yours. The days and weeks below follow it.
2. **Dashboards → New dashboard → Blank dashboard**, with the name `Questline`.
3. Find the ids of your own devices: do something in the app, open **Activity**, and copy the distinct id of that event. Put them in place of `our-phone` and `our-mac` in each query.
4. For each query below: **New → SQL**, paste the query, run it, save it under the name of the heading, and add it to the dashboard.
5. For a line over the weeks, choose the line chart, with `week` below and the column with `percent` on the side.

Good to know:

- A "user" is an installation, because the events hold no account.
- Each query leaves out the emulator and your own devices. In a small beta, one heavy user can move a whole chart.
- The weeks are whole weeks, from a Monday on. The current one is not over yet, so its last point still moves.
- The date picker of the dashboard does nothing here, on purpose. It would cut a week in the middle, and PostHog only uses it in a query with [`{filters}`](https://posthog.com/docs/product-analytics/sql).
- "Used the app" means an event that the user caused. The end of the day, a notification and a sync also send events while nobody looks.

After a change to a query, run `tools/check-dashboards.py`. It runs each one on made-up events with known results, and checks the names against the code. It can't replace one run in the real project, because PostHog translates its own SQL first.

## 1. Activation

How far new users come in their first 24 hours. Target for `activated_percent`: 60.

```sql
WITH newcomers AS (
    SELECT distinct_id AS id, min(timestamp) AS started
    FROM events
    WHERE ifNull(toString(properties.$is_emulator), '') NOT IN ('true', '1')
        AND distinct_id NOT IN ('our-phone', 'our-mac')
    GROUP BY distinct_id
),
intro AS (
    SELECT distinct_id AS id, timestamp, properties.step AS step
    FROM events
    WHERE event = 'onboarding_step'
        AND ifNull(toString(properties.repeated), '') NOT IN ('true', '1')
),
restored AS (
    SELECT id
    FROM intro
    GROUP BY id
    HAVING countIf(step IN ('phone', 'notch')) > 0 AND countIf(step IN ('tiers', 'first_task')) = 0
),
first_days AS (
    SELECT
        newcomers.id AS id,
        min(newcomers.started) AS started,
        countIf(events.event = 'onboarding_step' AND events.properties.step = 'first_task') AS intro_ends,
        countIf(events.event = 'task_created') AS created,
        countIf(events.event = 'task_completed') AS completed
    FROM events
    INNER JOIN newcomers ON events.distinct_id = newcomers.id
    WHERE events.timestamp < newcomers.started + INTERVAL 1 DAY
        AND newcomers.started < now() - INTERVAL 1 DAY
        AND toMonday(newcomers.started) >= toMonday(now()) - INTERVAL 12 WEEK
        AND newcomers.id NOT IN (SELECT id FROM restored)
    GROUP BY newcomers.id
)
SELECT
    toMonday(started) AS week,
    count() AS new_users,
    countIf(intro_ends > 0) AS finished_intro,
    countIf(created >= 1) AS one_task,
    countIf(created >= 3) AS three_tasks,
    countIf(created >= 3 AND completed >= 1) AS activated,
    round(100 * activated / new_users, 1) AS activated_percent
FROM first_days
GROUP BY week
ORDER BY week
```

- A user who started less than a day ago isn't in it yet.
- `restored` are the devices of somebody who signed in and got their tasks back. They skip the pages about the tiers and the first task, so they aren't new users.
- The app asks for the usage on the page `phone` and sends nothing before a yes. So a new user has no `tiers`, and one who gives up on the last page looks like `restored`.
- Only users who share the usage are in any of these numbers. Somebody who says yes later, in Settings, counts as new from that moment on.

## 2. Panel share

Where tasks get completed. Target for `panel_percent`: 50.

```sql
SELECT
    toMonday(timestamp) AS week,
    countIf(properties.surface = 'panel') AS panel,
    countIf(properties.surface = 'app') AS app,
    countIf(properties.surface = 'notification') AS notification,
    countIf(properties.surface = 'sync') AS elsewhere,
    round(100 * panel / nullIf(count() - elsewhere, 0), 1) AS panel_percent
FROM events
WHERE event = 'task_completed'
    AND toMonday(timestamp) >= toMonday(now()) - INTERVAL 12 WEEK
    AND ifNull(toString(properties.$is_emulator), '') NOT IN ('true', '1')
    AND distinct_id NOT IN ('our-phone', 'our-mac')
GROUP BY week
ORDER BY week
```

`elsewhere` are tasks that somebody finished in Jira or GitHub. They say nothing about the panel, so the percent leaves them out.

## 3. Ghost rate

Tasks that reached a third push. Target for `ghost_percent`: under 10.

```sql
SELECT
    toMonday(timestamp) AS week,
    countIf(event = 'task_created') AS created,
    countIf(event = 'task_pushed' AND toFloat(properties.push_count_after) = 3) AS third_pushes,
    round(100 * third_pushes / nullIf(created, 0), 1) AS ghost_percent
FROM events
WHERE event IN ('task_created', 'task_pushed')
    AND ifNull(properties.tier, '') != 'bonus'
    AND toMonday(timestamp) >= toMonday(now()) - INTERVAL 12 WEEK
    AND ifNull(toString(properties.$is_emulator), '') NOT IN ('true', '1')
    AND distinct_id NOT IN ('our-phone', 'our-mac')
GROUP BY week
ORDER BY week
```

- A third push often belongs to a task of the week before, so read the trend and not one week.
- Bonus Quests are left out, because they never climb. A repeating task is in it, because the events don't say that a task repeats.
- "Do it today" doesn't count a task again. After "Pick a date" its pushes start from 0, so the same task can come back for a second third push.

## 4. Ritual adoption

Users who locked in on 4 or more days of a week. Target for `adoption_percent`: 30.

```sql
WITH user_weeks AS (
    SELECT
        distinct_id,
        toMonday(timestamp) AS week,
        uniqIf(
            toDate(timestamp),
            event = 'ritual_completed' AND properties.ritual = 'lock_in'
        ) AS lock_in_days
    FROM events
    WHERE toMonday(timestamp) >= toMonday(now()) - INTERVAL 12 WEEK
        AND event NOT IN ('day_closed', 'notice_sent', 'notice_capped', 'panel_health_issue', 'calendar_connected')
        AND ifNull(properties.surface, '') NOT IN ('rollover', 'sync')
        AND ifNull(toString(properties.$is_emulator), '') NOT IN ('true', '1')
        AND distinct_id NOT IN ('our-phone', 'our-mac')
    GROUP BY distinct_id, week
)
SELECT
    week,
    count() AS active_users,
    countIf(lock_in_days >= 4) AS adopters,
    round(100 * adopters / active_users, 1) AS adoption_percent
FROM user_weeks
GROUP BY week
ORDER BY week
```

## 5. Panel health by phone

Which phones end the panel. It has no target: the maker on top needs better steps in Settings.

```sql
WITH phones AS (
    SELECT
        distinct_id,
        lower(any(properties.$device_manufacturer)) AS maker,
        countIf(event IN ('panel_opened', 'panel_health_issue')) AS panel_events,
        countIf(event = 'panel_health_issue' AND properties.reason = 'stopped') AS stopped,
        countIf(event = 'panel_health_issue' AND properties.reason = 'start_refused') AS refused,
        countIf(event = 'panel_health_issue' AND properties.reason = 'crashed') AS crashed,
        countIf(event = 'panel_health_issue' AND properties.reason = 'ended_by_user') AS ended,
        countIf(event = 'panel_health_issue' AND properties.reason = 'not_allowed') AS not_allowed,
        maxIf(timestamp, event = 'panel_opened') AS last_opened,
        maxIf(timestamp, properties.surface = 'app') AS last_in_app,
        countIf(event = 'panel_opened') > 0 AND last_opened < now() - INTERVAL 7 DAY AS is_quiet
    FROM events
    WHERE timestamp > now() - INTERVAL 30 DAY
        AND properties.$device_manufacturer IS NOT NULL
        AND ifNull(toString(properties.$is_emulator), '') NOT IN ('true', '1')
        AND distinct_id NOT IN ('our-phone', 'our-mac')
    GROUP BY distinct_id
    HAVING panel_events > 0
)
SELECT
    maker,
    count() AS panel_users,
    countIf(stopped + refused > 0) AS with_trouble,
    round(100 * with_trouble / panel_users, 1) AS trouble_percent,
    countIf(stopped > 0) AS phones_stopped,
    countIf(refused > 0) AS phones_refused,
    countIf(is_quiet) AS went_quiet,
    countIf(is_quiet AND last_in_app > last_opened) AS quiet_but_app_used,
    countIf(crashed > 0) AS phones_crashed,
    round(100 * phones_crashed / panel_users, 1) AS crashed_percent,
    countIf(ended > 0) AS ended_by_user,
    countIf(not_allowed > 0) AS permission_lost
FROM phones
GROUP BY maker
HAVING panel_users >= 5
ORDER BY trouble_percent DESC
```

- Each column counts phones. A maker with fewer than 5 of them isn't shown, because one phone would decide its place.
- `went_quiet`: the panel was opened in these 30 days, but not in the last 7. A phone that kills the panel and our background check for good sends no trouble at all, so a maker with many of these needs a look too. The events can't tell it from a user who left.
- `quiet_but_app_used`: the same, and the user still did something in the app after that.
- A crash is our own bug, and no step in Settings helps. So it has a percent of its own.
- `ended_by_user` (Force stop, or Stop under Active apps) and `permission_lost` aren't trouble, because the user may have wanted it.
- Settings has steps for each `PhoneBrand`, which joins makers of the same group, such as Redmi and Poco with Xiaomi.

## 6. Main Quest clear rate

Days on which every Main Quest got done. Target for `clear_percent`: 40.

```sql
SELECT
    toMonday(timestamp) AS week,
    count() AS days_with_main,
    countIf(toFloat(properties.main_done) = toFloat(properties.main_total)) AS cleared,
    round(100 * cleared / days_with_main, 1) AS clear_percent
FROM events
WHERE event = 'day_closed'
    AND toMonday(timestamp) >= toMonday(now()) - INTERVAL 12 WEEK
    AND ifNull(toString(properties.$is_emulator), '') NOT IN ('true', '1')
    AND distinct_id NOT IN ('our-phone', 'our-mac')
GROUP BY week
ORDER BY week
```

## 7. D30 retention

Users who used the app on day 30 after their first event. Target for `retained_percent`: 25.

```sql
WITH newcomers AS (
    SELECT distinct_id AS id, min(timestamp) AS started
    FROM events
    WHERE ifNull(toString(properties.$is_emulator), '') NOT IN ('true', '1')
        AND distinct_id NOT IN ('our-phone', 'our-mac')
    GROUP BY distinct_id
),
uses AS (
    SELECT distinct_id AS id, timestamp AS used
    FROM events
    WHERE event NOT IN ('day_closed', 'notice_sent', 'notice_capped', 'panel_health_issue', 'calendar_connected')
        AND ifNull(properties.surface, '') NOT IN ('rollover', 'sync')
),
day_30 AS (
    SELECT
        newcomers.id AS id,
        min(newcomers.started) AS started,
        countIf(
            uses.used >= newcomers.started + INTERVAL 30 DAY
            AND uses.used < newcomers.started + INTERVAL 31 DAY
        ) AS uses_on_day_30
    FROM newcomers
    LEFT JOIN uses ON uses.id = newcomers.id
    WHERE newcomers.started < now() - INTERVAL 31 DAY
        AND toMonday(newcomers.started) >= toMonday(now()) - INTERVAL 16 WEEK
    GROUP BY newcomers.id
)
SELECT
    toMonday(started) AS week,
    count() AS new_users,
    countIf(uses_on_day_30 > 0) AS retained,
    round(100 * retained / new_users, 1) AS retained_percent
FROM day_30
GROUP BY week
ORDER BY week
```

- `week` is the one in which they started, so the newest point is about a month old.
- Nothing is sent when somebody only opens the app and looks, so the real number is higher.
