-- Dominio con tre tipi pendenza dal form portale definito sul tipo pendenza dominio
-- (inseriti in ordine di descrizione non alfabetico) e tre tipi che differiscono
-- solo per pag_abilitato (true, false, null).
INSERT INTO domini (id, cod_dominio, abilitato, ragione_sociale, intermediato, scarica_fr)
VALUES (100, '12345678901', true, 'Comune di Test', true, false);

INSERT INTO tipi_versamento (id, cod_tipo_versamento, descrizione, abilitato, pag_form_tipo, pag_form_definizione) VALUES
    (101, 'ZZZ', 'Zzz - Ultimo tipo', true, 'formTipo', 'formDef'),
    (102, 'AAA', 'Aaa - Primo tipo', true, 'formTipo', 'formDef'),
    (103, 'MMM', 'Mmm - Tipo intermedio', true, 'formTipo', 'formDef'),
    (104, 'ABILITATO', 'Tipo abilitato', true, 'formTipo', 'formDef'),
    (105, 'DISABILITATO', 'Tipo disabilitato', true, 'formTipo', 'formDef'),
    (106, 'NULL', 'Tipo con pagAbilitato null', true, 'formTipo', 'formDef');
