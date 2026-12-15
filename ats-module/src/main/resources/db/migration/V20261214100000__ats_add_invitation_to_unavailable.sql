-- BR-MSG-06: la cuota de contactos a «No disponible» cuenta lo que el candidato era al enviarse la
-- solicitud, no lo que es hoy. Las filas anteriores no lo registraron y cuentan como disponibles.
alter table recontact_invitations
    add column to_unavailable boolean not null default false;
