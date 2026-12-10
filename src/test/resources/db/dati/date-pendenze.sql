-- Pendenze con date vicine alla mezzanotte, scritte in ora Europe/Rome come vuole la
-- convenzione del database di GovPay. Eseguibile anche sullo schema del core (vincoli
-- di chiave esterna compresi): per questo contiene le righe di anagrafica richieste.
--
-- 71 ESEGUITO, pagata l'1/07/2026 alle 00:30 (ora legale, +02:00)
-- 72 ESEGUITO, pagata il 15/01/2026 alle 00:30 (ora solare, +01:00)
-- 73 NON_ESEGUITO, scadenza 30/06/2026 alle 23:59:59
-- 74 NON_ESEGUITO, scadenza 1/07/2026 alle 00:00
-- 75 NON_ESEGUITO, scadenza 1/07/2026 alle 00:30

INSERT INTO utenze (id, principal, principal_originale) VALUES (1, 'portale', 'portale');
INSERT INTO applicazioni (id, cod_applicazione, auto_iuv, firma_ricevuta, trusted, id_utenza)
VALUES (2, 'A2A-PORTALE', true, '0', false, 1);
INSERT INTO intermediari (id, cod_intermediario, cod_connettore_pdd, denominazione, principal, principal_originale, abilitato)
VALUES (1, '12345678901', 'PDD', 'Intermediario di Test', 'intermediario', 'intermediario', true);
INSERT INTO stazioni (id, cod_stazione, password, abilitato, application_code, versione, id_intermediario)
VALUES (1, '12345678901_01', 'password', true, 1, 'V2', 1);
INSERT INTO domini (id, cod_dominio, abilitato, ragione_sociale, intermediato, scarica_fr, id_stazione)
VALUES (1, '12345678901', true, 'Comune di Test', true, false, 1);
INSERT INTO tipi_versamento (id, cod_tipo_versamento, descrizione, abilitato) VALUES (3, 'TARI', 'Tassa rifiuti', true);
INSERT INTO tipi_vers_domini (id, id_tipo_versamento, id_dominio) VALUES (3, 3, 1);

INSERT INTO documenti (id, cod_documento, descrizione, data_creazione, data_ultimo_aggiornamento, anomalo, id_dominio, id_applicazione)
VALUES (7, 'POS-7', 'Posizione con date vicine alla mezzanotte', '2026-01-10 10:00:00', '2026-01-10 10:00:00', false, 1, 2);
INSERT INTO debitori (id, tipo, identificativo, anagrafica) VALUES (7, 'F', 'RSSMRA80A01H501U', 'Mario Rossi');
INSERT INTO pd_debitori (id, posizione, id_documento, id_debitore) VALUES (7, 0, 7, 7);
INSERT INTO opzioni_pagamento (id, id_opzione_pagamento, tipologia, stato, versione, data_creazione, data_ultimo_aggiornamento, id_pd_debitore)
VALUES (7, '00000000-0000-0000-0000-000000000007', 'PIANO_RATEALE', 'ATTIVATA', 0, '2026-01-10 10:00:00', '2026-01-10 10:00:00', 7);

INSERT INTO versamenti (id, cod_versamento_ente, importo_totale, stato_versamento, aggiornabile, data_creazione,
        data_ora_ultimo_aggiornamento, debitore_identificativo, debitore_anagrafica, ack, anomalo, importo_pagato,
        importo_incassato, stato_pagamento, src_debitore_identificativo, numero_rata, tipo, send_abilitato,
        id_tipo_versamento_dominio, id_tipo_versamento, id_dominio, id_applicazione,
        numero_avviso, iuv_versamento, causale_versamento, data_scadenza, data_pagamento, id_documento, id_opzione_pagamento) VALUES
    (71, 'PND-71', 10.00, 'ESEGUITO', false, '2026-01-10 10:00:00', '2026-01-10 10:00:00', 'VEDERE_DEBITORI', 'VEDERE_DEBITORI', false, false, 10.00, 0, 'PAGATO', 'VEDERE_DEBITORI', 1, 'DOVUTO', false, 3, 3, 1, 2,
        '301000000000000071', '01000000000000071', 'Rata 1', '2026-07-01 00:30:00', '2026-07-01 00:30:00', 7, 7),
    (72, 'PND-72', 10.00, 'ESEGUITO', false, '2026-01-10 10:00:00', '2026-01-10 10:00:00', 'VEDERE_DEBITORI', 'VEDERE_DEBITORI', false, false, 10.00, 0, 'PAGATO', 'VEDERE_DEBITORI', 2, 'DOVUTO', false, 3, 3, 1, 2,
        '301000000000000072', '01000000000000072', 'Rata 2', '2026-01-15 00:30:00', '2026-01-15 00:30:00', 7, 7),
    (73, 'PND-73', 10.00, 'NON_ESEGUITO', true, '2026-01-10 10:00:00', '2026-01-10 10:00:00', 'VEDERE_DEBITORI', 'VEDERE_DEBITORI', false, false, 0, 0, 'NON_PAGATO', 'VEDERE_DEBITORI', 3, 'DOVUTO', false, 3, 3, 1, 2,
        '301000000000000073', '01000000000000073', 'Rata 3', '2026-06-30 23:59:59', NULL, 7, 7),
    (74, 'PND-74', 10.00, 'NON_ESEGUITO', true, '2026-01-10 10:00:00', '2026-01-10 10:00:00', 'VEDERE_DEBITORI', 'VEDERE_DEBITORI', false, false, 0, 0, 'NON_PAGATO', 'VEDERE_DEBITORI', 4, 'DOVUTO', false, 3, 3, 1, 2,
        '301000000000000074', '01000000000000074', 'Rata 4', '2026-07-01 00:00:00', NULL, 7, 7),
    (75, 'PND-75', 10.00, 'NON_ESEGUITO', true, '2026-01-10 10:00:00', '2026-01-10 10:00:00', 'VEDERE_DEBITORI', 'VEDERE_DEBITORI', false, false, 0, 0, 'NON_PAGATO', 'VEDERE_DEBITORI', 5, 'DOVUTO', false, 3, 3, 1, 2,
        '301000000000000075', '01000000000000075', 'Rata 5', '2026-07-01 00:30:00', NULL, 7, 7);
