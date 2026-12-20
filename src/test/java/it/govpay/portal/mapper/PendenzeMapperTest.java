package it.govpay.portal.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import it.govpay.pendenze.entity.Debitore;
import it.govpay.pendenze.model.TipoSoggetto;
import it.govpay.portal.entity.Applicazione;
import it.govpay.portal.entity.Dominio;
import it.govpay.portal.entity.Stazione;
import it.govpay.portal.entity.TipoVersamento;
import it.govpay.portal.model.Avviso;
import it.govpay.portal.model.Pendenza;
import it.govpay.portal.model.Ricevuta;
import it.govpay.portal.model.StatoAvviso;
import it.govpay.portal.model.StatoPendenza;
import it.govpay.portal.repository.ApplicazioneRepository;
import it.govpay.portal.repository.DominioRepository;
import it.govpay.portal.repository.TipoVersamentoRepository;
import it.govpay.portal.support.PendenzeV3;

class PendenzeMapperTest {

    /** 15/06/2026 12:00 in Europe/Rome. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"),
            ZoneId.of("Europe/Rome"));

    private DominioRepository dominioRepository;
    private ApplicazioneRepository applicazioneRepository;
    private TipoVersamentoRepository tipoVersamentoRepository;
    private PendenzeMapper mapper;

    @BeforeEach
    void setUp() {
        dominioRepository = mock(DominioRepository.class);
        applicazioneRepository = mock(ApplicazioneRepository.class);
        tipoVersamentoRepository = mock(TipoVersamentoRepository.class);
        when(dominioRepository.findById(PendenzeV3.ID_DOMINIO)).thenReturn(Optional.of(dominio()));
        when(applicazioneRepository.findById(PendenzeV3.ID_APPLICAZIONE)).thenReturn(Optional.of(
                Applicazione.builder().codApplicazione("APP001").build()));
        when(tipoVersamentoRepository.findById(PendenzeV3.ID_TIPO_VERSAMENTO)).thenReturn(Optional.of(
                TipoVersamento.builder().codTipoVersamento("TARI").build()));
        mapper = new PendenzeMapper(dominioRepository, applicazioneRepository, tipoVersamentoRepository, CLOCK);
    }

    @Nested
    @DisplayName("toPendenza")
    class ToPendenzaTests {

        @Test
        @DisplayName("Pendenza nulla: null")
        void nullPendenzaShouldReturnNull() {
            assertNull(mapper.toPendenza(null));
        }

        @Test
        @DisplayName("Pendenza completa: anagrafiche risolte dagli identificativi, date in Europe/Rome")
        void completePendenzaShouldBeMappedCorrectly() {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.setDataValidita(OffsetDateTime.of(2024, 12, 31, 0, 0, 0, 0, ZoneOffset.ofHours(1)));
            // 29/06 alle 23:30 UTC: in Europe/Rome e' gia' il 30/06
            entity.setDataScadenza(OffsetDateTime.of(2024, 6, 29, 23, 30, 0, 0, ZoneOffset.UTC));
            entity.setCodAnnoTributario("2024");

            Pendenza pendenza = mapper.toPendenza(entity);

            assertEquals("APP001", pendenza.getIdA2A());
            assertEquals("COD_VERS_001", pendenza.getIdPendenza());
            assertEquals("TARI", pendenza.getIdTipoPendenza());
            assertEquals("12345678901", pendenza.getDominio().getIdDominio());
            assertEquals("Comune di Test", pendenza.getDominio().getRagioneSociale());
            assertEquals(StatoPendenza.NON_ESEGUITA, pendenza.getStato());
            assertEquals("01000000000000001", pendenza.getIuv());
            assertEquals("TARI 2024", pendenza.getCausale());
            assertEquals(100.00, pendenza.getImporto());
            assertEquals("301000000000000001", pendenza.getNumeroAvviso());
            assertEquals(LocalDate.of(2024, 1, 15), pendenza.getDataCaricamento());
            assertEquals(LocalDate.of(2024, 12, 31), pendenza.getDataValidita());
            assertEquals(LocalDate.of(2024, 6, 30), pendenza.getDataScadenza());
            assertEquals(2024, pendenza.getAnnoRiferimento());
        }

        @Test
        @DisplayName("Anagrafiche non censite: idA2A, tipo pendenza e dominio assenti")
        void missingAnagraficheShouldBeNull() {
            when(dominioRepository.findById(anyLong())).thenReturn(Optional.empty());
            when(applicazioneRepository.findById(anyLong())).thenReturn(Optional.empty());
            when(tipoVersamentoRepository.findById(anyLong())).thenReturn(Optional.empty());

            Pendenza pendenza = mapper.toPendenza(PendenzeV3.pendenza());

            assertNull(pendenza.getIdA2A());
            assertNull(pendenza.getIdTipoPendenza());
            assertNull(pendenza.getDominio());
        }

        @Test
        @DisplayName("Anno tributario non numerico: ignorato")
        void nonNumericAnnoTributarioShouldBeIgnored() {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.setCodAnnoTributario("INVALID");

            assertNull(mapper.toPendenza(entity).getAnnoRiferimento());
        }

        @Test
        @DisplayName("Soggetto pagatore: il debitore dell'opzione di pagamento, con indirizzo e recapiti")
        void soggettoPagatoreShouldBeDebitoreOfOpzione() {
            Pendenza pendenza = mapper.toPendenza(PendenzeV3.pendenza());

            assertEquals(it.govpay.portal.model.TipoSoggetto.F, pendenza.getSoggettoPagatore().getTipo());
            assertEquals(PendenzeV3.CF_DEBITORE, pendenza.getSoggettoPagatore().getIdentificativo());
            assertEquals("Mario Rossi", pendenza.getSoggettoPagatore().getAnagrafica());
            assertEquals("Via Roma", pendenza.getSoggettoPagatore().getIndirizzo());
            assertEquals("1", pendenza.getSoggettoPagatore().getCivico());
            assertEquals("00100", pendenza.getSoggettoPagatore().getCap());
            assertEquals("Roma", pendenza.getSoggettoPagatore().getLocalita());
            assertEquals("RM", pendenza.getSoggettoPagatore().getProvincia());
            assertEquals("IT", pendenza.getSoggettoPagatore().getNazione());
            assertEquals("mario.rossi@example.com", pendenza.getSoggettoPagatore().getEmail());
            assertEquals("3331234567", pendenza.getSoggettoPagatore().getCellulare());
        }

        @Test
        @DisplayName("Soggetto pagatore persona giuridica")
        void soggettoPagatoreGShouldBeMappedAsPersonaGiuridica() {
            Debitore debitore = PendenzeV3.debitore("01234567890");
            debitore.setTipo(TipoSoggetto.G);

            Pendenza pendenza = mapper.toPendenza(PendenzeV3.pendenza(debitore, null));

            assertEquals(it.govpay.portal.model.TipoSoggetto.G, pendenza.getSoggettoPagatore().getTipo());
        }

        @Test
        @DisplayName("Voci della pendenza, con il dominio della voce")
        void vociShouldBeMapped() {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            it.govpay.pendenze.entity.VocePendenza v1 = PendenzeV3.voce("V1", 60.00, "Quota fissa", 1);
            v1.setIdDominio(PendenzeV3.ID_DOMINIO);
            entity.addVocePendenza(v1);
            entity.addVocePendenza(PendenzeV3.voce("V2", 40.00, "Quota variabile", 2));

            List<it.govpay.portal.model.VocePendenza> voci = mapper.toPendenza(entity).getVoci();

            assertEquals(2, voci.size());
            assertEquals("V1", voci.get(0).getIdVocePendenza());
            assertEquals(60.00, voci.get(0).getImporto());
            assertEquals("Quota fissa", voci.get(0).getDescrizione());
            assertEquals(1, voci.get(0).getIndice());
            assertEquals("12345678901", voci.get(0).getDominio().getIdDominio());
            assertNull(voci.get(1).getDominio());
        }

        @ParameterizedTest(name = "{0} -> {1}")
        @CsvSource({
                "ESEGUITO, ESEGUITA",
                "INCASSATO, ESEGUITA",
                "ESEGUITO_ALTRO_CANALE, ESEGUITA",
                "ESEGUITO_SENZA_RPT, ESEGUITA",
                "NON_ESEGUITO, NON_ESEGUITA",
                "PARZIALMENTE_ESEGUITO, ESEGUITA_PARZIALE",
                "ANNULLATO, ANNULLATA",
                "ANOMALO, ANOMALA" })
        @DisplayName("Stato della pendenza")
        void statoShouldBeMapped(it.govpay.pendenze.model.StatoPendenza salvato, StatoPendenza atteso) {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.setStato(salvato);

            assertEquals(atteso, mapper.toPendenza(entity).getStato());
        }
    }

    @Nested
    @DisplayName("toAvviso")
    class ToAvvisoTests {

        @Test
        @DisplayName("Pendenza nulla: null")
        void nullPendenzaShouldReturnNull() {
            assertNull(mapper.toAvviso(null));
        }

        @Test
        @DisplayName("Avviso completo, con barcode e QR code del dominio")
        void completeAvvisoShouldBeMappedCorrectly() {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.setTassonomiaAvviso("Imposte e tasse");
            entity.setDataScadenza(OffsetDateTime.of(2026, 12, 31, 0, 0, 0, 0, ZoneOffset.ofHours(1)));

            Avviso avviso = mapper.toAvviso(entity);

            assertEquals("TARI 2024", avviso.getDescrizione());
            assertEquals("12345678901", avviso.getIdDominio());
            assertEquals(100.00, avviso.getImporto());
            assertEquals("301000000000000001", avviso.getNumeroAvviso());
            assertEquals(LocalDate.of(2026, 12, 31), avviso.getDataScadenza());
            assertEquals("Imposte e tasse", avviso.getTassonomiaAvviso().getValue());
            assertNotNull(avviso.getBarcode());
            assertNotNull(avviso.getQrcode());
            assertEquals(StatoAvviso.NON_ESEGUITA, avviso.getStato());
        }

        @Test
        @DisplayName("Tassonomia avviso non valida: ignorata")
        void invalidTassonomiaShouldBeIgnored() {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.setTassonomiaAvviso("NON_VALIDA");

            assertNull(mapper.toAvviso(entity).getTassonomiaAvviso());
        }

        @ParameterizedTest(name = "{0} -> {1}")
        @CsvSource({
                "ESEGUITO, DUPLICATA",
                "INCASSATO, DUPLICATA",
                "ESEGUITO_ALTRO_CANALE, DUPLICATA",
                "ESEGUITO_SENZA_RPT, DUPLICATA",
                "PARZIALMENTE_ESEGUITO, DUPLICATA",
                "ANNULLATO, ANNULLATA",
                "ANOMALO, SCONOSCIUTA",
                "NON_ESEGUITO, NON_ESEGUITA" })
        @DisplayName("Stato dell'avviso")
        void statoShouldBeMapped(it.govpay.pendenze.model.StatoPendenza salvato, StatoAvviso atteso) {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.setStato(salvato);

            assertEquals(atteso, mapper.toAvviso(entity).getStato());
        }

        @Test
        @DisplayName("Non eseguita con scadenza passata: SCADUTA")
        void nonEseguitoWithPastScadenzaShouldBeScaduta() {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.setDataScadenza(OffsetDateTime.of(2026, 6, 14, 0, 0, 0, 0, ZoneOffset.ofHours(2)));

            assertEquals(StatoAvviso.SCADUTA, mapper.toAvviso(entity).getStato());
        }

        @Test
        @DisplayName("Non eseguita in scadenza oggi: NON_ESEGUITA")
        void nonEseguitoScadenteOggiShouldBeNonEseguita() {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.setDataScadenza(OffsetDateTime.of(2026, 6, 15, 0, 0, 0, 0, ZoneOffset.ofHours(2)));

            assertEquals(StatoAvviso.NON_ESEGUITA, mapper.toAvviso(entity).getStato());
        }

        @Test
        @DisplayName("Stato nullo: SCONOSCIUTA")
        void nullStatoShouldBeSconosciuta() {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.setStato(null);

            assertEquals(StatoAvviso.SCONOSCIUTA, mapper.toAvviso(entity).getStato());
        }
    }

    @Nested
    @DisplayName("scadenza effettiva di pendenza e opzione di pagamento")
    class ScadenzaEffettiva {

        /** Oggi e' il 15/06/2026. La data e lo stato SCADUTA seguono la scadenza piu' vicina. */
        @ParameterizedTest(name = "pendenza {0}, opzione {1} -> {2}, {3}")
        @CsvSource(nullValues = "-", value = {
                "2026-12-31, -,          2026-12-31, NON_ESEGUITA",
                "2026-12-31, 2026-06-01, 2026-06-01, SCADUTA",
                "2026-06-01, 2026-12-31, 2026-06-01, SCADUTA",
                "-,          2026-06-14, 2026-06-14, SCADUTA",
                "-,          2026-06-15, 2026-06-15, NON_ESEGUITA",
                "2026-06-15, -,          2026-06-15, NON_ESEGUITA",
                "-,          -,          -,          NON_ESEGUITA" })
        @DisplayName("Data in elenco, dettaglio e avviso, e stato SCADUTA, sulla scadenza piu' vicina")
        void dataEStatoSeguonoLaScadenzaEffettiva(LocalDate pendenza, LocalDate opzione, LocalDate attesa,
                StatoAvviso stato) {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.setDataScadenza(pendenza == null ? null
                    : pendenza.atStartOfDay(java.time.ZoneId.of("Europe/Rome")).toOffsetDateTime());
            entity.getOpzionePagamento().setDataScadenza(opzione);

            assertEquals(attesa, mapper.toPendenza(entity).getDataScadenza());
            Avviso avviso = mapper.toAvviso(entity);
            assertEquals(attesa, avviso.getDataScadenza());
            assertEquals(stato, avviso.getStato());
        }
    }

    @Nested
    @DisplayName("toRicevuta")
    class ToRicevutaTests {

        @Test
        @DisplayName("Pendenza nulla: null")
        void nullPendenzaShouldReturnNull() {
            assertNull(mapper.toRicevuta(null));
        }

        @Test
        @DisplayName("Ricevuta completa: data operazione con il fuso Europe/Rome")
        void completeRicevutaShouldBeMappedCorrectly() {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.setStato(it.govpay.pendenze.model.StatoPendenza.ESEGUITO);
            entity.setDataPagamento(OffsetDateTime.of(2024, 3, 15, 9, 30, 0, 0, ZoneOffset.UTC));
            entity.setIdSessione("SESSIONE-1");

            Ricevuta ricevuta = mapper.toRicevuta(entity);

            assertEquals("TARI 2024", ricevuta.getOggettoDelPagamento());
            assertEquals("12345678901", ricevuta.getDominio().getIdDominio());
            assertEquals(PendenzeV3.CF_DEBITORE, ricevuta.getSoggetto().getIdentificativo());
            assertEquals(100.00, ricevuta.getImportoTotale());
            assertEquals(OffsetDateTime.of(2024, 3, 15, 10, 30, 0, 0, ZoneOffset.ofHours(1)),
                    ricevuta.getDataOperazione());
            assertEquals(ZoneOffset.ofHours(1), ricevuta.getDataOperazione().getOffset());
            assertEquals(LocalDate.of(2024, 3, 15), ricevuta.getDataApplicativa());
            assertEquals("ESEGUITO", ricevuta.getStato());
            assertEquals("01000000000000001", ricevuta.getIuv());
            assertEquals("SESSIONE-1", ricevuta.getIdRicevuta());
        }

        @Test
        @DisplayName("Data di pagamento estiva a cavallo della mezzanotte: fuso +02:00 e giorno italiano")
        void dataOperazioneEstivaShouldHaveOffsetPlusTwo() {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.setDataPagamento(OffsetDateTime.of(2024, 7, 15, 22, 30, 0, 0, ZoneOffset.UTC));

            Ricevuta ricevuta = mapper.toRicevuta(entity);

            assertEquals(OffsetDateTime.of(2024, 7, 16, 0, 30, 0, 0, ZoneOffset.ofHours(2)),
                    ricevuta.getDataOperazione());
            assertEquals(ZoneOffset.ofHours(2), ricevuta.getDataOperazione().getOffset());
            assertEquals(LocalDate.of(2024, 7, 16), ricevuta.getDataApplicativa());
        }

        @Test
        @DisplayName("Voci della pendenza, descrizione di default se assente")
        void vociShouldBeMapped() {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.addVocePendenza(PendenzeV3.voce("V1", 60.00, "Quota fissa", 1));
            entity.addVocePendenza(PendenzeV3.voce("V2", 40.00, null, 2));

            Ricevuta ricevuta = mapper.toRicevuta(entity);

            assertEquals(2, ricevuta.getElencoVoci().size());
            assertEquals("Quota fissa", ricevuta.getElencoVoci().get(0).getDescrizione());
            assertEquals("1", ricevuta.getElencoVoci().get(0).getIdRiscossione());
            assertEquals(60.00, ricevuta.getElencoVoci().get(0).getImporto());
            assertEquals("Voce di pagamento", ricevuta.getElencoVoci().get(1).getDescrizione());
        }

        @Test
        @DisplayName("Senza voci: una voce con la causale e l'importo della pendenza")
        void withoutVociShouldHaveDefaultVoce() {
            Ricevuta ricevuta = mapper.toRicevuta(PendenzeV3.pendenza());

            assertEquals(1, ricevuta.getElencoVoci().size());
            assertEquals("TARI 2024", ricevuta.getElencoVoci().get(0).getDescrizione());
            assertEquals(100.00, ricevuta.getElencoVoci().get(0).getImporto());
        }

        @ParameterizedTest(name = "{0} -> {1}")
        @CsvSource({
                "ESEGUITO, ESEGUITO",
                "INCASSATO, ESEGUITO",
                "ESEGUITO_ALTRO_CANALE, ESEGUITO",
                "ESEGUITO_SENZA_RPT, ESEGUITO",
                "PARZIALMENTE_ESEGUITO, PARZIALMENTE_ESEGUITO",
                "NON_ESEGUITO, NON_ESEGUITO",
                "ANNULLATO, ANNULLATO",
                "ANOMALO, ANOMALO" })
        @DisplayName("Stato della ricevuta")
        void statoShouldBeMapped(it.govpay.pendenze.model.StatoPendenza salvato, String atteso) {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.setStato(salvato);

            assertEquals(atteso, mapper.toRicevuta(entity).getStato());
        }

        @Test
        @DisplayName("Stato nullo: SCONOSCIUTO")
        void nullStatoShouldBeSconosciuto() {
            it.govpay.pendenze.entity.Pendenza entity = PendenzeV3.pendenza();
            entity.setStato(null);

            assertEquals("SCONOSCIUTO", mapper.toRicevuta(entity).getStato());
        }
    }

    private static Dominio dominio() {
        Stazione stazione = Stazione.builder()
                .applicationCode(Integer.valueOf(1))
                .build();

        return Dominio.builder()
                .id(PendenzeV3.ID_DOMINIO)
                .codDominio("12345678901")
                .ragioneSociale("Comune di Test")
                .gln("1234567890123")
                .auxDigit(Integer.valueOf(3))
                .stazione(stazione)
                .build();
    }
}
