-- ADR-0033: la bandera que deja mover o descartar varias postulaciones de una vez (REQ-R-05,
-- tdd/wave-2-completion.md §4). Nace apagada: un error en lote multiplica los avisos a candidatos, así
-- que la enciende un operador para el piloto.
insert into feature_flags (name, state, description) values
    ('bulk-application-actions', 'OFF',
     'Mover o descartar varias postulaciones de una vacante de una vez');
