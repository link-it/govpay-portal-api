package it.govpay.portal.lettura;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import it.govpay.pendenze.entity.Pendenza;
import it.govpay.pendenze.model.StatoPendenza;
import it.govpay.portal.entity.Dominio;
import it.govpay.portal.repository.DominioRepository;
import it.govpay.portal.repository.PendenzaPortaleRepository;
import it.govpay.portal.support.PendenzeV3;

class LetturaPendenzeTest {

    private static final String COD_DOMINIO = "12345678901";
    private static final String NUMERO_AVVISO = "301000000000000001";

    /** 15/06/2026 alle 23:30 in Europe/Rome: in UTC e' ancora il 15, alle 21:30. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-15T21:30:00Z"),
            ZoneId.of("Europe/Rome"));
    private static final LocalDate OGGI = LocalDate.of(2026, 6, 15);

    private PendenzaPortaleRepository pendenzaRepository;
    private LetturaPendenze lettura;

    @BeforeEach
    void setUp() {
        pendenzaRepository = mock(PendenzaPortaleRepository.class);
        DominioRepository dominioRepository = mock(DominioRepository.class);
        when(dominioRepository.findByCodDominio(COD_DOMINIO))
                .thenReturn(Optional.of(Dominio.builder().id(PendenzeV3.ID_DOMINIO).codDominio(COD_DOMINIO).build()));
        when(dominioRepository.findByCodDominio("99999999999")).thenReturn(Optional.empty());
        lettura = new LetturaPendenze(pendenzaRepository, dominioRepository, CLOCK);
    }

    private static Pendenza conPubblicazione(LocalDate data) {
        return PendenzeV3.pendenza(PendenzeV3.debitore(PendenzeV3.CF_DEBITORE), data);
    }

    @Test
    @DisplayName("Elenco: esclude le pendenze con pubblicazione futura, include odierna, passata e assente")
    void elencoEscludeNonPubblicate() {
        Pendenza futura = conPubblicazione(OGGI.plusDays(1));
        Pendenza odierna = conPubblicazione(OGGI);
        Pendenza passata = conPubblicazione(OGGI.minusDays(1));
        Pendenza assente = conPubblicazione(null);
        when(pendenzaRepository.findDelDebitore(eq(PendenzeV3.ID_DOMINIO), eq(PendenzeV3.CF_DEBITORE), any()))
                .thenReturn(List.of(futura, odierna, passata, assente));

        List<Pendenza> risultato = lettura.delDebitore(COD_DOMINIO, PendenzeV3.CF_DEBITORE, null);

        assertEquals(List.of(odierna, passata, assente), risultato);
    }

    @Test
    @DisplayName("Elenco senza filtro: tutti gli stati")
    void elencoSenzaFiltroTuttiGliStati() {
        lettura.delDebitore(COD_DOMINIO, PendenzeV3.CF_DEBITORE, null);

        verify(pendenzaRepository).findDelDebitore(PendenzeV3.ID_DOMINIO, PendenzeV3.CF_DEBITORE,
                EnumSet.allOf(StatoPendenza.class));
    }

    @Test
    @DisplayName("Filtro ESEGUITA: eseguito, incassato, eseguito su altro canale ed eseguito senza RPT")
    void filtroEseguitaComprendeTuttiIPagati() {
        lettura.delDebitore(COD_DOMINIO, PendenzeV3.CF_DEBITORE, it.govpay.portal.model.StatoPendenza.ESEGUITA);

        verify(pendenzaRepository).findDelDebitore(PendenzeV3.ID_DOMINIO, PendenzeV3.CF_DEBITORE,
                EnumSet.of(StatoPendenza.ESEGUITO, StatoPendenza.INCASSATO, StatoPendenza.ESEGUITO_ALTRO_CANALE,
                        StatoPendenza.ESEGUITO_SENZA_RPT));
    }

    @Test
    @DisplayName("Filtro NON_ESEGUITA: solo non eseguito")
    void filtroNonEseguita() {
        lettura.delDebitore(COD_DOMINIO, PendenzeV3.CF_DEBITORE, it.govpay.portal.model.StatoPendenza.NON_ESEGUITA);

        verify(pendenzaRepository).findDelDebitore(PendenzeV3.ID_DOMINIO, PendenzeV3.CF_DEBITORE,
                EnumSet.of(StatoPendenza.NON_ESEGUITO));
    }

    @Test
    @DisplayName("Filtro SCADUTA: ricerca per scadenza anteriore al giorno corrente, a Roma")
    void filtroScaduta() {
        lettura.delDebitore(COD_DOMINIO, PendenzeV3.CF_DEBITORE, it.govpay.portal.model.StatoPendenza.SCADUTA);

        verify(pendenzaRepository).findScaduteDelDebitore(PendenzeV3.ID_DOMINIO, PendenzeV3.CF_DEBITORE,
                OGGI.atStartOfDay(ZoneId.of("Europe/Rome")).toOffsetDateTime(), OGGI);
        verify(pendenzaRepository, never()).findDelDebitore(any(), anyString(), any());
    }

    @Test
    @DisplayName("Dominio non censito: nessuna pendenza")
    void dominioNonCensito() {
        assertTrue(lettura.delDebitore("99999999999", PendenzeV3.CF_DEBITORE, null).isEmpty());
        assertTrue(lettura.perNumeroAvviso("99999999999", NUMERO_AVVISO).isEmpty());
        assertFalse(lettura.esistePerNumeroAvvisoESessione("99999999999", NUMERO_AVVISO, "uuid"));
    }

    @Test
    @DisplayName("Per numero avviso: pubblicata dal giorno della data di pubblicazione in Europe/Rome")
    void perNumeroAvvisoRispettaLaPubblicazione() {
        when(pendenzaRepository.findByIdDominioAndNumeroAvvisoAndOpzionePagamentoIsNotNull(PendenzeV3.ID_DOMINIO,
                NUMERO_AVVISO)).thenReturn(Optional.of(conPubblicazione(OGGI.plusDays(1))));
        assertTrue(lettura.perNumeroAvviso(COD_DOMINIO, NUMERO_AVVISO).isEmpty());

        when(pendenzaRepository.findByIdDominioAndNumeroAvvisoAndOpzionePagamentoIsNotNull(PendenzeV3.ID_DOMINIO,
                NUMERO_AVVISO)).thenReturn(Optional.of(conPubblicazione(OGGI)));
        assertTrue(lettura.perNumeroAvviso(COD_DOMINIO, NUMERO_AVVISO).isPresent());
    }

    @Test
    @DisplayName("Debitore della pendenza: quello dell'opzione, confronto senza distinzione di maiuscole")
    void debitoreDellOpzione() {
        Pendenza pendenza = PendenzeV3.pendenza(PendenzeV3.debitore("rssmra80a01h501u"), null);

        assertTrue(LetturaPendenze.isDelDebitore(pendenza, PendenzeV3.CF_DEBITORE));
        assertFalse(LetturaPendenze.isDelDebitore(pendenza, "VRDLGU80A01H501X"));
    }
}
