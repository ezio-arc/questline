# Dashboards

The five dashboards of the product spec (section 10), as SQL for PostHog. The metrics behind them are in [observability.md](observability.md).

## Set it up once

1. PostHog → **Settings → Project**: set the time zone to yours. The days and weeks below follow it.
2. **Dashboards → New dashboard → Blank dashboard**, with the name `Questline`.
3. For each query below: **New → SQL**, paste the query, run it, save it under the name of the heading, and add it to the dashboard.
4. For a line over the weeks, choose the line chart, with `week` below and the column with `percent` on the side.

A "user" is an installation, because the events hold no account. Each query leaves out the emulator. The current week is not over yet, so its last point still moves.

## 1. Activation

How far new users come in their first 24 hours. Target for `activated_percent`: 60.

```sql
WITH newcomers AS (
    SELECT distinct_id AS id, min(timestamp) AS started
    FROM events
    WHERE ifNull(toString(properties.$is_emulator), '') NOT IN ('true', '1')
    GROUP BY distinct_id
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
        AND newcomers.started > now() - INTERVAL 90 DAY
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

A user who started less than a day ago isn't in it yet.

## 2. Panel share

Where tasks get completed. Target for `panel_percent`: 50.

```sql
SELECT
    toMonday(timestamp) AS week,
    countIf(properties.surface = 'panel') AS panel,
    countIf(properties.surface = 'app') AS app,
    countIf(properties.surface = 'notification') AS notification,
    round(100 * panel / count(), 1) AS panel_percent
FROM events
WHERE event = 'task_completed'
    AND timestamp > now() - INTERVAL 90 DAY
    AND ifNull(toString(properties.$is_emulator), '') NOT IN ('true', '1')
GROUP BY week
ORDER BY week
```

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
    AND timestamp > now() - INTERVAL 90 DAY
    AND ifNull(toString(properties.$is_emulator), '') NOT IN ('true', '1')
GROUP BY week
ORDER BY week
```

A third push often belongs to a task of the week before, so read the trend and not one week.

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
    WHERE timestamp > now() - INTERVAL 90 DAY
        AND ifNull(toString(properties.$is_emulator), '') NOT IN ('true', '1')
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

## 5. Panel health by brand

Which phones end the panel. It has no target: the brand on top needs better steps in Settings.

```sql
WITH phones AS (
    SELECT
        distinct_id,
        any(multiIf(
            lower(properties.$device_manufacturer) IN ('xiaomi', 'redmi', 'poco'), 'xiaomi',
            lower(properties.$device_manufacturer) IN ('oppo', 'realme', 'oneplus'), 'oppo',
            lower(properties.$device_manufacturer) IN ('vivo', 'iqoo'), 'vivo',
            lower(properties.$device_manufacturer) = 'samsung', 'samsung',
            'other'
        )) AS brand,
        countIf(event = 'panel_health_issue' AND properties.reason = 'stopped') AS stopped,
        countIf(event = 'panel_health_issue' AND properties.reason = 'crashed') AS crashed,
        countIf(event = 'panel_health_issue' AND properties.reason = 'start_refused') AS refused,
        countIf(event = 'panel_health_issue' AND properties.reason = 'not_allowed') AS not_allowed
    FROM events
    WHERE event IN ('panel_opened', 'panel_health_issue')
        AND timestamp > now() - INTERVAL 30 DAY
        AND ifNull(toString(properties.$is_emulator), '') NOT IN ('true', '1')
    GROUP BY distinct_id
)
SELECT
    brand,
    count() AS panel_users,
    countIf(stopped + crashed + refused > 0) AS with_trouble,
    round(100 * with_trouble / panel_users, 1) AS trouble_percent,
    sum(stopped) AS times_stopped,
    sum(crashed) AS times_crashed,
    sum(refused) AS starts_refused,
    sum(not_allowed) AS permission_lost
FROM phones
GROUP BY brand
ORDER BY trouble_percent DESC
```

`permission_lost` isn't trouble, because the user may have wanted it.
