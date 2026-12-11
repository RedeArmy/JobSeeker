-- Bandera del perfil público del reclutador (ADR-0033, BR-ACCT-08). Nace apagada: publicar datos
-- personales de reclutadores exige que la política de privacidad lo diga (TD-052).
insert into feature_flags (name, state, description) values
    ('recruiter-public-profile', 'OFF',
     'Mostrar el perfil del reclutador a quien consulta una de sus vacantes');
