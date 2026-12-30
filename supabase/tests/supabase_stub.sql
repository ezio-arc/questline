-- The parts of a Supabase project that the migrations use, for a plain Postgres.

-- Roles belong to the whole server and not to one database, so they can be here from the last run.
do $$
declare
    name text;
begin
    foreach name in array array['anon', 'authenticated', 'service_role'] loop
        if not exists (select from pg_catalog.pg_roles where rolname = name) then
            execute format('create role %I nologin', name);
        end if;
    end loop;
end;
$$;
alter role service_role bypassrls;

create schema auth;
create table auth.users (id uuid primary key);
create function auth.uid() returns uuid language sql stable
as $$ select nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
grant usage on schema auth, public to anon, authenticated, service_role;

alter default privileges in schema public grant all on functions to anon, authenticated, service_role;
