-- ADR-0023 y ADR-0027: las extensiones van en `app`. pg_trgm tolera errores de tipeo en la búsqueda
-- de vacantes (word_similarity); solo la usa la consulta, así que ninguna tabla depende de ella.
create extension if not exists pg_trgm;
