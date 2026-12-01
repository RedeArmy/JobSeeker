-- ADR-0023: el documento de búsqueda de una vacante, guardado para no analizar cada descripción en
-- cada consulta. Solo usa funciones de PostgreSQL (`translate` quita los acentos y `spanish` es una
-- configuración incluida), así que no exige ninguna extensión en las bases que aplican esta migración.
-- La consulta aplica el MISMO `translate` a lo que se busca: si cambia aquí, cambia allí.
--
-- Reescribe la tabla: es segura porque todavía no hay datos de producción y la tabla es pequeña.
-- squawk-ignore adding-field-with-default
alter table job_postings add column search_document tsvector generated always as (
    setweight(to_tsvector('spanish'::regconfig,
        translate(lower(title), 'áàäâéèëêíìïîóòöôúùüûñ', 'aaaaeeeeiiiioooouuuun')), 'A')
    || setweight(to_tsvector('spanish'::regconfig,
        translate(lower(description), 'áàäâéèëêíìïîóòöôúùüûñ', 'aaaaeeeeiiiioooouuuun')), 'C')
) stored;
