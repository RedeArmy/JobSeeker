-- TD-072: arrendamiento de trabajos programados. Con una segunda instancia (o un despliegue sin
-- corte, en que la nueva arranca antes de parar la vieja) cada `@Scheduled` correría dos veces. Un
-- bloqueo de aviso de Postgres no sirve: el pooler de Supabase trabaja en modo transacción y un
-- bloqueo de sesión no sobrevive a él. Una fila por trabajo, tomada con una sola sentencia
-- condicional, funciona por cualquier conexión. Como las demás tablas de `app`, sin claves foráneas
-- (ADR-0027).
create table scheduled_job_leases (
    job_name text primary key,
    owner text not null,
    leased_until timestamptz not null
);

alter table scheduled_job_leases enable row level security;
