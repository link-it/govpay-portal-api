package it.govpay.portal.lettura;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;

import it.govpay.common.persistence.config.DatabaseTimezoneAutoConfiguration;
import it.govpay.pendenze.entity.Pendenza;
import it.govpay.pendenze.entity.Rpt;
import it.govpay.portal.mapper.PendenzeMapper;
import it.govpay.portal.model.StatoAvviso;
import it.govpay.portal.model.StatoPendenza;
import it.govpay.portal.repository.RicevutaPortaleRepository;
import it.govpay.portal.util.DateRoma;

/**
 * Date lette dal database: le colonne contengono l'ora Europe/Rome, anche quando la JVM
 * o il database usano un altro fuso. Orologio fermo all'1/07/2026 alle 00:15 in Europe/Rome
 * (30/06 alle 22:15 in UTC).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@ImportAutoConfiguration(DatabaseTimezoneAutoConfiguration.class)
@Import({ LetturaPendenze.class, PendenzeMapper.class, DateSulDatabaseTest.Orologio.class })
@Sql("/db/dati/date-pendenze.sql")
class DateSulDatabaseTest {

    private static final String COD_DOMINIO = "12345678901";
    private static final String DEBITORE = "RSSMRA80A01H501U";

    @TestConfiguration
    static class Orologio {
        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-06-30T22:15:00Z"), ZoneId.of("Europe/Rome"));
        }
    }

    @Autowired
    private LetturaPendenze lettura;

    @Autowired
    private PendenzeMapper mapper;

    @Autowired
    private RicevutaPortaleRepository ricevutaRepository;

    @Autowired
    private JdbcTemplate jdbc;

    private Pendenza pendenza(String numeroAvviso) {
        return lettura.perNumeroAvviso(COD_DOMINIO, numeroAvviso).orElseThrow();
    }

    @Test
    @DisplayName("Ricevuta in ora legale a cavallo della mezzanotte: data operazione +02:00, stesso giorno")
    void ricevutaOraLegale() {
        Pendenza p = pendenza("301000000000000071");

        assertThat(mapper.toRicevuta(p).getDataOperazione())
                .isEqualTo(OffsetDateTime.of(2026, 7, 1, 0, 30, 0, 0, ZoneOffset.ofHours(2)));
        assertThat(mapper.toRicevuta(p).getDataApplicativa()).isEqualTo(LocalDate.of(2026, 7, 1));
        assertThat(mapper.toPendenza(p).getDataPagamento()).isEqualTo(LocalDate.of(2026, 7, 1));
        assertThat(mapper.toPendenza(p).getDataScadenza()).isEqualTo(LocalDate.of(2026, 7, 1));
    }

    @Test
    @DisplayName("Ricevuta in ora solare a cavallo della mezzanotte: data operazione +01:00, stesso giorno")
    void ricevutaOraSolare() {
        Pendenza p = pendenza("301000000000000072");

        assertThat(mapper.toRicevuta(p).getDataOperazione())
                .isEqualTo(OffsetDateTime.of(2026, 1, 15, 0, 30, 0, 0, ZoneOffset.ofHours(1)));
        assertThat(mapper.toRicevuta(p).getDataApplicativa()).isEqualTo(LocalDate.of(2026, 1, 15));
        assertThat(mapper.toPendenza(p).getDataPagamento()).isEqualTo(LocalDate.of(2026, 1, 15));
    }

    @Test
    @DisplayName("Filtro SCADUTA: scaduta solo dal giorno dopo la scadenza, in ora italiana, come lo stato")
    void filtroScaduta() {
        List<Long> scadute = lettura.delDebitore(COD_DOMINIO, DEBITORE, StatoPendenza.SCADUTA).stream()
                .map(Pendenza::getId).toList();

        assertThat(scadute).containsExactly(73L);
    }

    @Test
    @DisplayName("Stato dell'avviso: scaduto se il giorno di scadenza in ora italiana e' passato")
    void statoAvviso() {
        assertThat(mapper.toAvviso(pendenza("301000000000000073")).getStato()).isEqualTo(StatoAvviso.SCADUTA);
        assertThat(mapper.toAvviso(pendenza("301000000000000074")).getStato())
                .isEqualTo(StatoAvviso.NON_ESEGUITA);
    }

    @Test
    @DisplayName("Data della richiesta della ricevuta (ripiego della data operazione nel PDF) in ora italiana")
    void dataRichiestaRicevuta() {
        jdbc.update("INSERT INTO rpt (id, id_versamento, iuv, ccp, cod_dominio, cod_stazione, cod_msg_richiesta, stato,"
                + " data_msg_richiesta, data_aggiornamento_stato, versione, data_msg_ricevuta, xml_rt)"
                + " VALUES (71, 71, '01000000000000071', 'IUR-71', '12345678901', '12345678901_01', 'MSG-71',"
                + " 'RT_ACCETTATA_PA', TIMESTAMP '2026-07-01 00:30:00', TIMESTAMP '2026-07-01 00:31:00', 'SANP_230',"
                + " TIMESTAMP '2026-07-01 00:31:00', ?)", (Object) "<RT/>".getBytes());

        Rpt rpt = ricevutaRepository.findFirstByIdVersamentoAndXmlRtIsNotNullOrderByDataMsgRicevutaDesc(71L)
                .orElseThrow();

        assertThat(DateRoma.toLocalDateTime(rpt.getDataMsgRichiesta())).isEqualTo(LocalDateTime.of(2026, 7, 1, 0, 30));
    }
}
