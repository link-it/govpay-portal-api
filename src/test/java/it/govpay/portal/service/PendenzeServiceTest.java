package it.govpay.portal.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import it.govpay.pendenze.entity.Pendenza;
import it.govpay.portal.config.SpidUserDetails;
import it.govpay.portal.exception.UnauthorizedException;
import it.govpay.portal.lettura.LetturaPendenze;
import it.govpay.portal.mapper.PendenzeMapper;
import it.govpay.portal.model.Avviso;
import it.govpay.portal.model.ListaPendenze;
import it.govpay.portal.model.Ricevuta;
import it.govpay.portal.model.StatoPendenza;
import it.govpay.portal.support.PendenzeV3;

@ExtendWith(MockitoExtension.class)
class PendenzeServiceTest {

    private static final String COD_DOMINIO = "12345678901";
    private static final String NUMERO_AVVISO = "301000000000000001";

    @Mock
    private LetturaPendenze letturaPendenze;

    @Mock
    private PendenzeMapper pendenzeMapper;

    @InjectMocks
    private PendenzeService pendenzeService;

    @BeforeEach
    @AfterEach
    void pulisci() {
        SecurityContextHolder.clearContext();
    }

    private static void autenticato(String codiceFiscale) {
        SpidUserDetails spidUser = new SpidUserDetails(codiceFiscale, "Mario", "Rossi", "mario.rossi@email.it",
                "3331234567", "Via Roma 1, Roma");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(spidUser, null));
    }

    @Test
    @DisplayName("Elenco: le pendenze del cittadino autenticato, con il filtro sullo stato")
    void elencoDelCittadino() {
        autenticato(PendenzeV3.CF_DEBITORE);
        Pendenza entity = PendenzeV3.pendenza();
        it.govpay.portal.model.Pendenza modello = new it.govpay.portal.model.Pendenza();
        when(letturaPendenze.delDebitore(COD_DOMINIO, PendenzeV3.CF_DEBITORE, StatoPendenza.ESEGUITA))
                .thenReturn(List.of(entity));
        when(pendenzeMapper.toPendenza(entity)).thenReturn(modello);

        ListaPendenze result = pendenzeService.getPendenze(COD_DOMINIO, StatoPendenza.ESEGUITA);

        assertEquals(List.of(modello), result.getRisultati());
    }

    @Test
    @DisplayName("Elenco senza pendenze: lista vuota")
    void elencoVuoto() {
        autenticato(PendenzeV3.CF_DEBITORE);
        when(letturaPendenze.delDebitore(COD_DOMINIO, PendenzeV3.CF_DEBITORE, null)).thenReturn(List.of());

        assertTrue(pendenzeService.getPendenze(COD_DOMINIO, null).getRisultati().isEmpty());
    }

    @Test
    @DisplayName("Senza autenticazione SPID: errore")
    void senzaAutenticazione() {
        assertThrows(UnauthorizedException.class, () -> pendenzeService.getPendenze(COD_DOMINIO, null));
    }

    @Test
    @DisplayName("Dettaglio: restituito se il cittadino e' il debitore dell'opzione")
    void dettaglioDelDebitore() {
        autenticato(PendenzeV3.CF_DEBITORE);
        Pendenza entity = PendenzeV3.pendenza();
        it.govpay.portal.model.Pendenza modello = new it.govpay.portal.model.Pendenza();
        when(letturaPendenze.perNumeroAvviso(COD_DOMINIO, NUMERO_AVVISO)).thenReturn(Optional.of(entity));
        when(pendenzeMapper.toPendenza(entity)).thenReturn(modello);

        assertEquals(Optional.of(modello), pendenzeService.getPendenza(COD_DOMINIO, NUMERO_AVVISO));
    }

    @Test
    @DisplayName("Dettaglio: non restituito se la pendenza e' dell'opzione di un altro debitore della posizione")
    void dettaglioDiAltroDebitore() {
        autenticato("VRDLGU80A01H501X");
        when(letturaPendenze.perNumeroAvviso(COD_DOMINIO, NUMERO_AVVISO))
                .thenReturn(Optional.of(PendenzeV3.pendenza()));

        assertTrue(pendenzeService.getPendenza(COD_DOMINIO, NUMERO_AVVISO).isEmpty());
        verify(pendenzeMapper, never()).toPendenza(any());
    }

    @Test
    @DisplayName("Dettaglio: non restituito se la pendenza non e' visibile")
    void dettaglioNonVisibile() {
        autenticato(PendenzeV3.CF_DEBITORE);
        when(letturaPendenze.perNumeroAvviso(COD_DOMINIO, NUMERO_AVVISO)).thenReturn(Optional.empty());

        assertTrue(pendenzeService.getPendenza(COD_DOMINIO, NUMERO_AVVISO).isEmpty());
    }

    @Test
    @DisplayName("Avviso e ricevuta: dalla pendenza visibile con il numero avviso")
    void avvisoERicevuta() {
        Pendenza entity = PendenzeV3.pendenza();
        Avviso avviso = new Avviso();
        Ricevuta ricevuta = new Ricevuta();
        when(letturaPendenze.perNumeroAvviso(COD_DOMINIO, NUMERO_AVVISO)).thenReturn(Optional.of(entity));
        when(pendenzeMapper.toAvviso(entity)).thenReturn(avviso);
        when(pendenzeMapper.toRicevuta(entity)).thenReturn(ricevuta);

        assertEquals(Optional.of(avviso), pendenzeService.getAvviso(COD_DOMINIO, NUMERO_AVVISO));
        assertEquals(Optional.of(ricevuta), pendenzeService.getRicevuta(COD_DOMINIO, NUMERO_AVVISO));
    }

    @Test
    @DisplayName("Avviso e ricevuta di una pendenza non visibile: assenti")
    void avvisoERicevutaNonVisibili() {
        when(letturaPendenze.perNumeroAvviso(COD_DOMINIO, NUMERO_AVVISO)).thenReturn(Optional.empty());

        assertTrue(pendenzeService.getAvviso(COD_DOMINIO, NUMERO_AVVISO).isEmpty());
        assertTrue(pendenzeService.getRicevuta(COD_DOMINIO, NUMERO_AVVISO).isEmpty());
    }
}
