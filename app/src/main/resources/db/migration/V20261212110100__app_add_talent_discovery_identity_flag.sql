-- Bandera del descubrimiento con identidad (ADR-0035, ADR-0033). Nace apagada: sin ella los
-- sugeridos siguen siendo anónimos y no hay exclusiones ni detección de empleador, como hasta ahora.
insert into feature_flags (name, state, description) values
    ('talent-discovery-identity', 'OFF',
     'Descubrir candidatos con nombre y perfil, con empleador actual y exclusiones');
