#!/bin/bash
# Runs the migrations and their tests on a Postgres, in databases of their own that it removes again.
# PGHOST and PGUSER say which one. The user has to be allowed to create databases and roles.
set -euo pipefail
cd "$(dirname "$0")/.."
db="questline_test_$$"
trap 'dropdb --if-exists --force "$db"' EXIT

sql() { psql -d "$db" -v ON_ERROR_STOP=1 -q -At "$@"; }

# $@: what the project has before the migrations
prepare() {
    dropdb --if-exists --force "$db"
    createdb "$db"
    local files=()
    for file in "$@" migrations/*.sql; do files+=(-f "$file"); done
    sql "${files[@]}"
}

# $1: the revision that the phone knows, $2: an id for its row
push() {
    sql -c "set role authenticated" \
        -c "do \$\$ begin perform set_config('request.jwt.claim.sub', '$racer', false); end \$\$" \
        -c "select public.sync_push($1, '[{\"kind\": \"task\", \"id\": \"$2\", \"body\": {}}]')"
}

# Twenty phones that know the same revision push at the same moment. Only one may be the first.
race() {
    racer="00000000-0000-0000-0000-00000000000c"
    sql -c "insert into auth.users values ('$racer')"
    push 0 first > /dev/null
    local answers
    answers=$(for n in $(seq 20); do push 1 "$n" & done; wait)
    [ "$(grep -c . <<<"$answers")" = 1 ] || { echo "FAILED: 20 pushes at once must have exactly one first" >&2; exit 1; }
    echo "ok: of 20 pushes at once, one is the first"
}

prepare tests/supabase_stub.sql tests/open_tables.sql
sql -f tests/sync_test.sql
prepare tests/supabase_stub.sql
sql -f tests/sync_test.sql
race
