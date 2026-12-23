package it.govpay.portal.lettura;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;

import it.govpay.common.persistence.config.DatabaseTimezoneAutoConfiguration;
import it.govpay.pendenze.entity.Pendenza;
import it.govpay.pendenze.entity.PosizioneDebitoria;
import it.govpay.pendenze.entity.Rpt;
import it.govpay.portal.model.StatoPendenza;
import it.govpay.portal.repository.DominioRepository;
import it.govpay.portal.repository.PendenzaPortaleRepository;
import it.govpay.portal.repository.RicevutaPortaleRepository;

/**
 * Lettura delle pendenze v3 sullo schema reale: visibilita' per debitore dell'opzione,
 * data di pubblicazione della posizione, filtri sugli stati, ricevuta piu' recente.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@ImportAutoConfiguration(DatabaseTimezoneAutoConfiguration.class)
@Import({ LetturaPendenze.class, LetturaPendenzeDbTest.Orologio.class })
@Sql("/db/dati/pendenze-v3.sql")
class LetturaPendenzeDbTest {

    private static final String COD_DOMINIO = "12345678901";
    private static final String ROSSI = "RSSMRA80A01H501U";
    private static final String VERDI = "VRDLGU80A01H501X";

    /** 15/06/2026 alle 10:00 in Europe/Rome. */
    @TestConfiguration
    static class Orologio {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-06-15T08:00:00Z"), ZoneId.of("Europe/Rome"));
        }
    }

    @Autowired
    private LetturaPendenze lettura;

    @Autowired
    private RicevutaPortaleRepository ricevutaRepository;

    @Autowired
    private PendenzaPortaleRepository pendenzaRepository;

    @Autowired
    private DominioRepository dominioRepository;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestEntityManager entityManager;

    /** Ogni richiesta legge in una sessione nuova: qui va svuotata dopo l'aggiornamento. */
    private void pubblica(long idPosizione, String data) {
        jdbc.update("UPDATE documenti SET data_pubblicazione = DATE '" + data + "' WHERE id = ?", idPosizione);
        entityManager.clear();
    }

    private List<Long> ids(String debitore, StatoPendenza stato) {
        return lettura.delDebitore(COD_DOMINIO, debitore, stato).stream().map(Pendenza::getId).toList();
    }

    @Test
    @DisplayName("Ogni debitore della posizione vede solo le pendenze delle proprie opzioni, pubblicate")
    void elencoPerDebitore() {
        assertThat(ids(ROSSI, null)).containsExactly(42L, 41L, 31L, 13L, 11L);
        assertThat(ids(VERDI, null)).containsExactly(12L);
    }

    @Test
    @DisplayName("Pendenza senza opzione di pagamento: esclusa da elenco, dettaglio e verifica di sessione")
    void pendenzaSenzaOpzioneEsclusa() {
        assertThat(ids(ROSSI, null)).doesNotContain(51L);
        assertThat(lettura.perNumeroAvviso(COD_DOMINIO, "301000000000000051")).isEmpty();
        assertThat(lettura.esistePerNumeroAvvisoESessione(COD_DOMINIO, "301000000000000051", "sessione-51")).isFalse();
        assertThat(lettura.esistePerIuvESessione(COD_DOMINIO, "01000000000000051", "sessione-51")).isFalse();
    }

    @Test
    @DisplayName("Filtro ESEGUITA: eseguito, eseguito su altro canale, eseguito senza RPT e incassato")
    void filtroEseguita() {
        assertThat(ids(ROSSI, StatoPendenza.ESEGUITA)).containsExactly(42L, 41L, 31L);
        assertThat(ids(VERDI, StatoPendenza.ESEGUITA)).containsExactly(12L);
    }

    @Test
    @DisplayName("Filtri NON_ESEGUITA e SCADUTA, esclusa la posizione non ancora pubblicata")
    void filtriNonEseguitaEScaduta() {
        assertThat(ids(ROSSI, StatoPendenza.NON_ESEGUITA)).containsExactly(13L, 11L);
        assertThat(ids(ROSSI, StatoPendenza.SCADUTA)).containsExactly(11L);
    }

    /**
     * Il filtro SCADUTA segue la scadenza effettiva: la piu' vicina tra pendenza e opzione, scaduta
     * solo dal giorno dopo. Oggi e' il 15/06/2026; i giorni sono relativi a oggi, la scadenza della
     * pendenza e' alla mezzanotte e quella dell'opzione e' una data.
     */
    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            "-,  -,  false",
            "0,  -,  false",
            "-1, 5,  true",
            "5,  -1, true",
            "-,  -1, true",
            "5,  0,  false"
    })
    @DisplayName("Filtro SCADUTA sulla scadenza effettiva di pendenza e opzione")
    void filtroScadutaSegueLaScadenzaEffettiva(Integer giorniPendenza, Integer giorniOpzione, boolean scaduta) {
        LocalDate oggi = LocalDate.of(2026, 6, 15);
        jdbc.update("UPDATE versamenti SET data_scadenza = ? WHERE id = 13",
                giorniPendenza == null ? null : java.sql.Timestamp.valueOf(oggi.plusDays(giorniPendenza).atStartOfDay()));
        jdbc.update("UPDATE opzioni_pagamento SET data_scadenza = ? WHERE id = 13",
                giorniOpzione == null ? null : java.sql.Date.valueOf(oggi.plusDays(giorniOpzione)));
        entityManager.clear();

        assertThat(ids(ROSSI, StatoPendenza.SCADUTA).contains(13L)).isEqualTo(scaduta);
        assertThat(ids(ROSSI, StatoPendenza.NON_ESEGUITA)).contains(13L);
    }

    @Test
    @DisplayName("Per numero avviso: pubblicazione futura esclusa, odierna, passata e assente incluse")
    void perNumeroAvvisoEPubblicazione() {
        assertThat(lettura.perNumeroAvviso(COD_DOMINIO, "301000000000000021")).isEmpty();
        assertThat(lettura.perNumeroAvviso(COD_DOMINIO, "301000000000000031")).isPresent();
        assertThat(lettura.perNumeroAvviso(COD_DOMINIO, "301000000000000041")).isPresent();
        assertThat(lettura.perNumeroAvviso(COD_DOMINIO, "301000000000000011")).isPresent();
    }

    @Test
    @DisplayName("Cambio della data di pubblicazione sulla posizione: vale per tutte le sue pendenze")
    void cambioDataPubblicazione() {
        pubblica(2, "2026-06-15");
        assertThat(ids(ROSSI, null)).contains(21L);

        pubblica(1, "2026-07-01");
        assertThat(ids(ROSSI, null)).doesNotContain(11L, 13L);
        assertThat(ids(VERDI, null)).isEmpty();
        assertThat(lettura.perNumeroAvviso(COD_DOMINIO, "301000000000000012")).isEmpty();
    }

    @Test
    @DisplayName("Debitore dell'opzione: confronto senza distinzione di maiuscole")
    void debitoreSenzaDistinzioneDiMaiuscole() {
        Pendenza pendenza = lettura.perNumeroAvviso(COD_DOMINIO, "301000000000000041").orElseThrow();

        assertThat(LetturaPendenze.isDelDebitore(pendenza, ROSSI)).isTrue();
        assertThat(LetturaPendenze.isDelDebitore(pendenza, VERDI)).isFalse();
    }

    @Test
    @DisplayName("Verifica della sessione per numero avviso e per IUV")
    void verificaSessione() {
        assertThat(lettura.esistePerNumeroAvvisoESessione(COD_DOMINIO, "301000000000000011", "sessione-11")).isTrue();
        assertThat(lettura.esistePerNumeroAvvisoESessione(COD_DOMINIO, "301000000000000011", "altra")).isFalse();
        assertThat(lettura.esistePerIuvESessione(COD_DOMINIO, "01000000000000011", "sessione-11")).isTrue();
    }

    /**
     * La posizione 1 ha la pendenza 11 (non eseguita, scaduta, con sessione), la 13 (non eseguita) e
     * la 12 (eseguita, di un altro debitore). Oggi e' il 15/06/2026. Il risultato atteso e'
     * esplicito e deve coincidere con la regola della libreria.
     */
    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
            "-,          true",
            "2026-06-14, true",
            "2026-06-15, true",
            "2026-06-16, false"
    })
    @DisplayName("Pubblicazione: elenco, stati, scadute, numero avviso e sessione, come la libreria")
    void pubblicazioneInTutteLeLetture(LocalDate dataPubblicazione, boolean visibile) {
        jdbc.update("UPDATE documenti SET data_pubblicazione = ? WHERE id = 1",
                dataPubblicazione == null ? null : java.sql.Date.valueOf(dataPubblicazione));
        jdbc.update("UPDATE versamenti SET id_sessione = 'sessione-12' WHERE id = 12");
        entityManager.clear();

        assertThat(entityManager.find(PosizioneDebitoria.class, 1L).isPubblicata(LocalDate.of(2026, 6, 15)))
                .isEqualTo(visibile);
        assertThat(ids(ROSSI, null).contains(11L)).isEqualTo(visibile);
        assertThat(ids(ROSSI, null).contains(13L)).isEqualTo(visibile);
        assertThat(ids(ROSSI, StatoPendenza.NON_ESEGUITA).contains(11L)).isEqualTo(visibile);
        assertThat(ids(ROSSI, StatoPendenza.SCADUTA).contains(11L)).isEqualTo(visibile);
        assertThat(ids(VERDI, StatoPendenza.ESEGUITA).contains(12L)).isEqualTo(visibile);
        assertThat(lettura.perNumeroAvviso(COD_DOMINIO, "301000000000000011").isPresent()).isEqualTo(visibile);
        assertThat(lettura.esistePerNumeroAvvisoESessione(COD_DOMINIO, "301000000000000011", "sessione-11"))
                .isEqualTo(visibile);
        assertThat(lettura.esistePerIuvESessione(COD_DOMINIO, "01000000000000011", "sessione-11"))
                .isEqualTo(visibile);
        assertThat(lettura.esistePerNumeroAvvisoESessione(COD_DOMINIO, "301000000000000012", "sessione-12"))
                .isEqualTo(visibile);
    }

    @ParameterizedTest
    @CsvSource({
            "2026-01-15, 2026-01-14T22:59:59Z, false",
            "2026-01-15, 2026-01-14T23:00:00Z, true",
            "2026-07-01, 2026-06-30T21:59:59Z, false",
            "2026-07-01, 2026-06-30T22:00:00Z, true"
    })
    @DisplayName("Pubblicazione dalle 00:00 in Europe/Rome, in ora solare e legale")
    void pubblicazioneAMezzanotte(LocalDate dataPubblicazione, Instant adesso, boolean visibile) {
        pubblica(1, dataPubblicazione.toString());
        Clock orologio = Clock.fixed(adesso, ZoneId.of("Europe/Rome"));
        LetturaPendenze alle = new LetturaPendenze(pendenzaRepository, dominioRepository, orologio);

        assertThat(entityManager.find(PosizioneDebitoria.class, 1L).isPubblicata(LocalDate.now(orologio)))
                .isEqualTo(visibile);
        assertThat(alle.delDebitore(COD_DOMINIO, ROSSI, null).stream().anyMatch(p -> p.getId() == 11L))
                .isEqualTo(visibile);
        assertThat(alle.perNumeroAvviso(COD_DOMINIO, "301000000000000011").isPresent()).isEqualTo(visibile);
        assertThat(alle.esistePerNumeroAvvisoESessione(COD_DOMINIO, "301000000000000011", "sessione-11"))
                .isEqualTo(visibile);
        assertThat(alle.esistePerIuvESessione(COD_DOMINIO, "01000000000000011", "sessione-11"))
                .isEqualTo(visibile);
    }

    @Test
    @DisplayName("Ricevuta: la piu' recente con RT, ignorando i tentativi senza RT")
    void ricevutaPiuRecente() {
        Rpt rpt = ricevutaRepository.findFirstByIdVersamentoAndXmlRtIsNotNullOrderByDataMsgRicevutaDesc(12L)
                .orElseThrow();

        assertThat(rpt.getIur()).isEqualTo("IUR-RECENTE");
        assertThat(ricevutaRepository.findFirstByIdVersamentoAndXmlRtIsNotNullOrderByDataMsgRicevutaDesc(11L))
                .isEmpty();
    }
}
