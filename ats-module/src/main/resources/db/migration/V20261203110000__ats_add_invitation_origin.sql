-- BR-VIS-12: una invitación a postular puede salir de un proceso anterior (recontacto) o de un
-- candidato sugerido. El origen decide qué se comprueba al aceptar. Las filas que ya existen son de
-- recontacto, el único origen que había.
alter table recontact_invitations
    add column origin text not null default 'RECONTACT'
        constraint ck_ri_origin check (origin in ('RECONTACT', 'SUGGESTION'));
