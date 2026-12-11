-- Bandera de las transiciones programadas de una vacante (ADR-0033, tdd/job-module.md §10.11).
-- Nace apagada: un operador la enciende cuando lo decida.
insert into feature_flags (name, state, description) values
    ('scheduled-transitions', 'OFF', 'Programar para una fecha el cambio de estado de una vacante');
