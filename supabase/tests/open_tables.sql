-- Older Supabase projects give every new table to everybody. Newer ones give it to nobody.
alter default privileges in schema public grant all on tables to anon, authenticated, service_role;
