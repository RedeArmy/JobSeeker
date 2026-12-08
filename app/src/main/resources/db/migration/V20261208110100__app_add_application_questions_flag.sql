-- ADR-0033: la bandera que deja configurar las preguntas de postulación (TDD de job §10.9). Nace
-- apagada; la enciende un operador para el piloto.
insert into feature_flags (name, state, description) values
    ('application-questions', 'OFF', 'Configurar las preguntas de postulación de una vacante');
