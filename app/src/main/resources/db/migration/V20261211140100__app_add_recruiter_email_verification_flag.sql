-- Bandera de las vías nuevas de verificación del reclutador (ADR-0029 enmienda 1, ADR-0033). Nace
-- apagada: sin ella solo existe la verificación de un operador, como hasta ahora.
insert into feature_flags (name, state, description) values
    ('recruiter-email-verification', 'OFF',
     'Verificar al reclutador por correo corporativo, aval de un colega o como independiente');
