-- Enlaza de una vez las experiencias escritas antes de que existiera el enlace con las empresas
-- registradas (ADR-0035 D4): pide lo mismo que un cambio de alias y lo atiende `cv` por la bandeja
-- de salida. Repetirlo no cambia nada ya enlazado.
insert into outbox_events (id, aggregate_type, aggregate_id, aggregate_version, event_type, payload)
values (gen_random_uuid(), 'company', gen_random_uuid(), 1, 'company.aliases_changed', '{}');
