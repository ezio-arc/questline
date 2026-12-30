-- The app reads a head without the new column too, so it doesn't matter which of the two comes first.

-- Names the count that the revision belongs to, so that a phone notices when it started again. A
-- head that is made anew gets another one by itself. After restoring an older copy of the database,
-- run: update public.sync_head set epoch = gen_random_uuid();
alter table public.sync_head add column epoch uuid not null default gen_random_uuid();

-- A row that is written past sync_push keeps its old revision, and then no other phone pulls it. So
-- the function alone writes, with the rights of its owner. It only ever touches the rows of its caller.
alter function public.sync_push(bigint, jsonb) security definer;
revoke insert, update on public.sync_head, public.sync_row from authenticated;

-- A pull reads pages of 1000 rows and takes a shorter one for the last. "Max rows" in the API settings
-- of the project must not be lower than that, or rows get lost without an error.
