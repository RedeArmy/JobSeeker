-- TD-066: la aplicación habla con Postgres con credenciales directas y nunca por la API de datos de
-- Supabase (PostgREST). Si esa API estuviera activa y los roles `anon` y `authenticated` heredaran
-- permisos, quien tuviera la clave pública del proyecto leería datos personales sin pasar por
-- ninguna regla de la aplicación. Dos defensas independientes, para que una sola omisión no baste:
--   1. seguridad por filas (RLS) activada en toda tabla y sin políticas: nadie que no sea el
--      dueño ve filas (el dueño, que es el rol de la aplicación, la ignora);
--   2. sin ningún permiso para `anon` y `authenticated`, ni sobre lo existente ni sobre lo que se
--      cree después (`alter default privileges`).
-- Es dinámica a propósito: aplica a todas las tablas de todos los módulos sin tocar el esquema de
-- ninguno, y un esquema local sin esos roles (Postgres a secas) la ejecuta sin error. Una tabla
-- nueva debe activar su RLS en su propia migración: lo exige MigrationsIntegrationTest.
-- Condición: la aplicación y Flyway se conectan con el mismo rol (el dueño de las tablas, que ignora
-- la RLS); un rol de aplicación distinto, sin `bypassrls`, dejaría de ver filas.

do $$
declare
    tabla record;
begin
    for tabla in select tablename from pg_tables where schemaname = 'public' loop
        execute format('alter table public.%I enable row level security', tabla.tablename);
    end loop;
end
$$;

do $$
declare
    rol text;
begin
    foreach rol in array array['anon', 'authenticated'] loop
        if exists (select 1 from pg_roles where rolname = rol) then
            execute format('revoke all on all tables in schema public from %I', rol);
            execute format('revoke all on all sequences in schema public from %I', rol);
            execute format('revoke all on all functions in schema public from %I', rol);
            execute format('alter default privileges in schema public revoke all on tables from %I', rol);
            execute format('alter default privileges in schema public revoke all on sequences from %I', rol);
            execute format('alter default privileges in schema public revoke all on functions from %I', rol);
        end if;
    end loop;
end
$$;
