-- Bandera del generador de CV, propio y de marca (ADR-0033, tdd/cv-module.md §10.11). Nace apagada.
insert into feature_flags (name, state, description) values
    ('cv-generator', 'OFF', 'Generar el CV propio en PDF y el CV de marca de un reclutador');
