-- La carga de archivo como tipo de pregunta (BR-APPQ-01, tdd/job-module.md §10.9, sub-paso 6).
-- Las tres tablas se crearon en este mismo cambio y no existen en ningún entorno desplegado (TD-A02):
-- no hay filas que escanear ni lectores del CHECK que se reemplaza. `ck_*_options` ya cubre el tipo:
-- fuera de los de opción, `options` debe ser nulo.
-- squawk-ignore ban-drop-constraint
alter table application_questions drop constraint ck_aq_type;
-- squawk-ignore constraint-missing-not-valid
alter table application_questions add constraint ck_aq_type check (question_type in ('TEXT',
    'YES_NO', 'NUMBER', 'SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'FILE_UPLOAD'));

-- squawk-ignore ban-drop-constraint
alter table standard_questions drop constraint ck_sq_type;
-- squawk-ignore constraint-missing-not-valid
alter table standard_questions add constraint ck_sq_type check (question_type in ('TEXT',
    'YES_NO', 'NUMBER', 'SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'FILE_UPLOAD'));

-- squawk-ignore ban-drop-constraint
alter table saved_questions drop constraint ck_svq_type;
-- squawk-ignore constraint-missing-not-valid
alter table saved_questions add constraint ck_svq_type check (question_type in ('TEXT',
    'YES_NO', 'NUMBER', 'SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'FILE_UPLOAD'));
