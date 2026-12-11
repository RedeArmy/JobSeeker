-- ADR-0033: la bandera que activa las búsquedas guardadas con alerta (REQ-C-02). Nace apagada: cada
-- alerta puede costar una consulta y un correo, así que la enciende un operador para el piloto.
insert into feature_flags (name, state, description) values
    ('saved-search-alerts', 'OFF', 'Guardar búsquedas de vacantes y recibir un aviso con las nuevas');
