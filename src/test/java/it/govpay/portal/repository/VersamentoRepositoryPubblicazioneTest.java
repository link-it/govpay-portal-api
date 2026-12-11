package it.govpay.portal.repository;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import it.govpay.portal.entity.Dominio;
import it.govpay.portal.entity.StatoVersamento;
import it.govpay.portal.entity.Versamento;

/**
 * Le letture del portale restituiscono solo le pendenze pubblicate: data di pubblicazione
 * assente o non successiva all'ora indicata (Issue #63, link-it/govpay#914).
 */
@DataJpaTest
@ActiveProfiles("test")
class VersamentoRepositoryPubblicazioneTest {

    private static final String DOMINIO = "12345678901";
    private static final String DEBITORE = "RSSMRA80A01H501U";
    private static final String SESSIONE = "sessione-1";
    /** Momento della lettura: le date di pubblicazione sono a mezzanotte, come le salva il core. */
    private static final LocalDateTime ORA = LocalDateTime.of(2026, 12, 11, 10, 30);

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private VersamentoRepository repository;

    private Dominio dominio;
    private int progressivo;

    @BeforeEach
    void setUp() {
        dominio = Dominio.builder().codDominio(DOMINIO).ragioneSociale("Comune di Test").build();
        entityManager.persist(dominio);

        pendenza("SENZA_DATA", null, StatoVersamento.NON_ESEGUITO, null);
        pendenza("PUBBLICATA_IERI", ORA.toLocalDate().minusDays(1).atStartOfDay(), StatoVersamento.NON_ESEGUITO, null);
        pendenza("PUBBLICATA_OGGI", ORA.toLocalDate().atStartOfDay(), StatoVersamento.ESEGUITO, null);
        pendenza("PUBBLICATA_DOMANI", ORA.toLocalDate().plusDays(1).atStartOfDay(), StatoVersamento.NON_ESEGUITO, null);
        // scadute (non eseguite con scadenza passata): una pubblicata e una no
        pendenza("SCADUTA_PUBBLICATA", null, StatoVersamento.NON_ESEGUITO, ORA.minusDays(3));
        pendenza("SCADUTA_NON_PUBBLICATA", ORA.plusDays(2), StatoVersamento.NON_ESEGUITO, ORA.minusDays(3));
        entityManager.flush();
        entityManager.clear();
    }

    private void pendenza(String codice, LocalDateTime dataPubblicazione, StatoVersamento stato,
            LocalDateTime dataScadenza) {
        progressivo++;
        entityManager.persist(Versamento.builder()
                .dominio(dominio)
                .codVersamentoEnte(codice)
                .numeroAvviso(String.format("30000000000000%04d", progressivo))
                .iuvVersamento(String.format("0000000000000%04d", progressivo))
                .idSessione(SESSIONE)
                .debitoreIdentificativo(DEBITORE)
                .statoVersamento(stato)
                .dataCreazione(ORA.minusDays(10).plusMinutes(progressivo))
                .dataScadenza(dataScadenza)
                .dataPubblicazione(dataPubblicazione)
                .build());
    }

    private static List<String> codici(List<Versamento> versamenti) {
        return versamenti.stream().map(Versamento::getCodVersamentoEnte).toList();
    }

    @Test
    @DisplayName("Elenco del debitore: solo pubblicate, dalla piu' recente")
    void elencoDelDebitore() {
        assertEquals(List.of("SCADUTA_PUBBLICATA", "PUBBLICATA_OGGI", "PUBBLICATA_IERI", "SENZA_DATA"),
                codici(repository.findPubblicateDelDebitore(DOMINIO, DEBITORE, ORA)));
    }

    @Test
    @DisplayName("Elenco del debitore per stato: solo pubblicate")
    void elencoPerStato() {
        assertEquals(List.of("SCADUTA_PUBBLICATA", "PUBBLICATA_IERI", "SENZA_DATA"), codici(repository
                .findPubblicateDelDebitoreNelloStato(DOMINIO, DEBITORE, StatoVersamento.NON_ESEGUITO, ORA)));
        assertEquals(List.of("PUBBLICATA_OGGI"), codici(repository
                .findPubblicateDelDebitoreNelloStato(DOMINIO, DEBITORE, StatoVersamento.ESEGUITO, ORA)));
    }

    @Test
    @DisplayName("Scadute: solo pubblicate")
    void scadute() {
        assertEquals(List.of("SCADUTA_PUBBLICATA"),
                codici(repository.findScadutePubblicateDelDebitore(DOMINIO, DEBITORE, ORA)));
    }

    @Test
    @DisplayName("La pendenza diventa visibile dalla mezzanotte del giorno di pubblicazione")
    void visibileDallaMezzanotte() {
        LocalDateTime mezzanotteDomani = ORA.toLocalDate().plusDays(1).atStartOfDay();
        assertFalse(codici(repository.findPubblicateDelDebitore(DOMINIO, DEBITORE, mezzanotteDomani.minusNanos(1000)))
                .contains("PUBBLICATA_DOMANI"));
        assertTrue(codici(repository.findPubblicateDelDebitore(DOMINIO, DEBITORE, mezzanotteDomani))
                .contains("PUBBLICATA_DOMANI"));
    }

    @Test
    @DisplayName("Lettura per numero avviso: la pendenza non pubblicata non esiste")
    void perNumeroAvviso() {
        assertTrue(repository.findPubblicataPerNumeroAvviso(DOMINIO, "300000000000000001", ORA).isPresent());
        assertTrue(repository.findPubblicataPerNumeroAvviso(DOMINIO, "300000000000000003", ORA).isPresent());
        assertTrue(repository.findPubblicataPerNumeroAvviso(DOMINIO, "300000000000000004", ORA).isEmpty());
        assertTrue(repository.findPubblicataPerNumeroAvviso(DOMINIO, "300000000000000099", ORA).isEmpty());
    }

    @Test
    @DisplayName("Controllo di sessione per numero avviso e IUV: la pendenza non pubblicata non esiste")
    void controlloDiSessione() {
        assertTrue(repository.existsPubblicataPerNumeroAvvisoESessione(DOMINIO, "300000000000000002", SESSIONE, ORA));
        assertFalse(repository.existsPubblicataPerNumeroAvvisoESessione(DOMINIO, "300000000000000004", SESSIONE, ORA));
        assertFalse(repository.existsPubblicataPerNumeroAvvisoESessione(DOMINIO, "300000000000000002", "altra", ORA));

        assertTrue(repository.existsPubblicataPerIuvESessione(DOMINIO, "00000000000000002", SESSIONE, ORA));
        assertFalse(repository.existsPubblicataPerIuvESessione(DOMINIO, "00000000000000004", SESSIONE, ORA));
    }
}
