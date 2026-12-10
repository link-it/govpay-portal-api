-- Pendenze v3 per i test di lettura del portale (giorno di riferimento: 15/06/2026).
--
-- Posizione 1 (senza data di pubblicazione), due debitori:
--   RSSMRA80A01H501U: pendenza 11 NON_ESEGUITO scaduta il 10/06, pendenza 13 NON_ESEGUITO in scadenza a fine anno
--   VRDLGU80A01H501X: pendenza 12 ESEGUITO, con due ricevute e un tentativo senza RT
-- Posizione 2 (pubblicazione 16/06, futura): RSSMRA80A01H501U, pendenza 21 NON_ESEGUITO scaduta
-- Posizione 3 (pubblicazione 15/06, odierna): RSSMRA80A01H501U, pendenza 31 ESEGUITO_ALTRO_CANALE
-- Posizione 4 (pubblicazione 14/06, passata): rssmra80a01h501u (minuscolo), pendenze 41 ESEGUITO_SENZA_RPT e 42 INCASSATO
-- Pendenza 51 senza opzione di pagamento, debitore RSSMRA80A01H501U sulla colonna legacy.

INSERT INTO domini (id, cod_dominio, abilitato, ragione_sociale, intermediato, scarica_fr)
VALUES (1, '12345678901', true, 'Comune di Test', true, false);

INSERT INTO documenti (id, cod_documento, descrizione, data_pubblicazione, data_creazione, data_ultimo_aggiornamento, anomalo, id_dominio, id_applicazione) VALUES
    (1, 'POS-1', 'Posizione con due debitori', NULL, '2026-01-10 10:00:00', '2026-01-10 10:00:00', false, 1, 2),
    (2, 'POS-2', 'Posizione da pubblicare', '2026-06-16', '2026-01-11 10:00:00', '2026-01-11 10:00:00', false, 1, 2),
    (3, 'POS-3', 'Posizione pubblicata oggi', '2026-06-15', '2026-01-12 10:00:00', '2026-01-12 10:00:00', false, 1, 2),
    (4, 'POS-4', 'Posizione pubblicata ieri', '2026-06-14', '2026-01-13 10:00:00', '2026-01-13 10:00:00', false, 1, 2);

INSERT INTO debitori (id, tipo, identificativo, anagrafica) VALUES
    (1, 'F', 'RSSMRA80A01H501U', 'Mario Rossi'),
    (2, 'F', 'VRDLGU80A01H501X', 'Luigi Verdi'),
    (3, 'F', 'RSSMRA80A01H501U', 'Mario Rossi'),
    (4, 'F', 'RSSMRA80A01H501U', 'Mario Rossi'),
    (5, 'F', 'rssmra80a01h501u', 'Mario Rossi');

INSERT INTO pd_debitori (id, posizione, id_documento, id_debitore) VALUES
    (1, 0, 1, 1),
    (2, 1, 1, 2),
    (3, 0, 2, 3),
    (4, 0, 3, 4),
    (5, 0, 4, 5);

INSERT INTO opzioni_pagamento (id, id_opzione_pagamento, tipologia, stato, versione, data_creazione, data_ultimo_aggiornamento, id_pd_debitore) VALUES
    (11, '00000000-0000-0000-0000-000000000011', 'SOLUZIONE_UNICA', 'ATTIVATA', 0, '2026-01-10 10:00:00', '2026-01-10 10:00:00', 1),
    (13, '00000000-0000-0000-0000-000000000013', 'PIANO_RATEALE', 'DISPONIBILE', 0, '2026-01-10 10:00:00', '2026-01-10 10:00:00', 1),
    (12, '00000000-0000-0000-0000-000000000012', 'SOLUZIONE_UNICA', 'ATTIVATA', 0, '2026-01-10 10:00:00', '2026-01-10 10:00:00', 2),
    (21, '00000000-0000-0000-0000-000000000021', 'SOLUZIONE_UNICA', 'DISPONIBILE', 0, '2026-01-11 10:00:00', '2026-01-11 10:00:00', 3),
    (31, '00000000-0000-0000-0000-000000000031', 'SOLUZIONE_UNICA', 'ATTIVATA', 0, '2026-01-12 10:00:00', '2026-01-12 10:00:00', 4),
    (41, '00000000-0000-0000-0000-000000000041', 'PIANO_RATEALE', 'ATTIVATA', 0, '2026-01-13 10:00:00', '2026-01-13 10:00:00', 5);

INSERT INTO versamenti (id, cod_versamento_ente, importo_totale, stato_versamento, aggiornabile, data_creazione,
        data_ora_ultimo_aggiornamento, debitore_identificativo, debitore_anagrafica, ack, anomalo, importo_pagato,
        importo_incassato, stato_pagamento, src_debitore_identificativo, numero_rata, tipo, send_abilitato,
        id_tipo_versamento_dominio, id_tipo_versamento, id_dominio, id_applicazione,
        numero_avviso, iuv_versamento, id_sessione, causale_versamento, data_scadenza, id_documento, id_opzione_pagamento) VALUES
    (11, 'PND-11', 100.00, 'NON_ESEGUITO', true, '2026-01-10 10:00:00', '2026-01-10 10:00:00', 'VEDERE_DEBITORI', 'VEDERE_DEBITORI', false, false, 0, 0, 'NON_PAGATO', 'VEDERE_DEBITORI', 0, 'DOVUTO', false, 3, 3, 1, 2,
        '301000000000000011', '01000000000000011', 'sessione-11', 'TARI 2026', '2026-06-10 23:59:59', 1, 11),
    (13, 'PND-13', 50.00, 'NON_ESEGUITO', true, '2026-01-10 11:00:00', '2026-01-10 11:00:00', 'VEDERE_DEBITORI', 'VEDERE_DEBITORI', false, false, 0, 0, 'NON_PAGATO', 'VEDERE_DEBITORI', 1, 'DOVUTO', false, 3, 3, 1, 2,
        '301000000000000013', '01000000000000013', NULL, 'TARI 2026 rata 1', '2026-12-31 23:59:59', 1, 13),
    (12, 'PND-12', 100.00, 'ESEGUITO', false, '2026-01-10 10:00:00', '2026-01-10 10:00:00', 'VEDERE_DEBITORI', 'VEDERE_DEBITORI', false, false, 100.00, 0, 'PAGATO', 'VEDERE_DEBITORI', 0, 'DOVUTO', false, 3, 3, 1, 2,
        '301000000000000012', '01000000000000012', NULL, 'TARI 2026', '2026-06-10 23:59:59', 1, 12),
    (21, 'PND-21', 70.00, 'NON_ESEGUITO', true, '2026-01-11 10:00:00', '2026-01-11 10:00:00', 'VEDERE_DEBITORI', 'VEDERE_DEBITORI', false, false, 0, 0, 'NON_PAGATO', 'VEDERE_DEBITORI', 0, 'DOVUTO', false, 3, 3, 1, 2,
        '301000000000000021', '01000000000000021', 'sessione-21', 'Mensa', '2026-06-01 23:59:59', 2, 21),
    (31, 'PND-31', 30.00, 'ESEGUITO_ALTRO_CANALE', false, '2026-01-12 10:00:00', '2026-01-12 10:00:00', 'VEDERE_DEBITORI', 'VEDERE_DEBITORI', false, false, 30.00, 0, 'PAGATO', 'VEDERE_DEBITORI', 0, 'DOVUTO', false, 3, 3, 1, 2,
        '301000000000000031', '01000000000000031', NULL, 'Trasporto', NULL, 3, 31),
    (41, 'PND-41', 20.00, 'ESEGUITO_SENZA_RPT', false, '2026-01-13 10:00:00', '2026-01-13 10:00:00', 'VEDERE_DEBITORI', 'VEDERE_DEBITORI', false, false, 20.00, 0, 'PAGATO', 'VEDERE_DEBITORI', 1, 'DOVUTO', false, 3, 3, 1, 2,
        '301000000000000041', '01000000000000041', NULL, 'Retta rata 1', NULL, 4, 41),
    (42, 'PND-42', 20.00, 'INCASSATO', false, '2026-01-13 11:00:00', '2026-01-13 11:00:00', 'VEDERE_DEBITORI', 'VEDERE_DEBITORI', false, false, 20.00, 20.00, 'INCASSATO', 'VEDERE_DEBITORI', 2, 'DOVUTO', false, 3, 3, 1, 2,
        '301000000000000042', '01000000000000042', NULL, 'Retta rata 2', NULL, 4, 41),
    (51, 'PND-51', 10.00, 'NON_ESEGUITO', true, '2026-01-14 10:00:00', '2026-01-14 10:00:00', 'RSSMRA80A01H501U', 'Mario Rossi', false, false, 0, 0, 'NON_PAGATO', 'RSSMRA80A01H501U', 0, 'DOVUTO', false, 3, 3, 1, 2,
        '301000000000000051', '01000000000000051', 'sessione-51', 'Senza opzione', '2026-06-01 23:59:59', NULL, NULL);

INSERT INTO rpt (id, id_versamento, iuv, ccp, cod_dominio, cod_stazione, cod_msg_richiesta, stato, data_msg_richiesta,
        data_aggiornamento_stato, versione, data_msg_ricevuta, xml_rt) VALUES
    (1, 12, '01000000000000012', 'IUR-VECCHIA', '12345678901', '12345678901_01', 'MSG-1', 'RT_ACCETTATA_PA', '2026-02-01 10:00:00', '2026-02-01 10:05:00', 'SANP_240', '2026-02-01 10:05:00', X'3C72742F3E'),
    (2, 12, '01000000000000012', 'IUR-RECENTE', '12345678901', '12345678901_01', 'MSG-2', 'RT_ACCETTATA_PA', '2026-03-01 10:00:00', '2026-03-01 10:05:00', 'SANP_240', '2026-03-01 10:05:00', X'3C72742F3E'),
    (3, 12, '01000000000000012', 'SENZA-RT', '12345678901', '12345678901_01', 'MSG-3', 'RPT_ATTIVATA', '2026-04-01 10:00:00', '2026-04-01 10:00:00', 'SANP_240', NULL, NULL);
