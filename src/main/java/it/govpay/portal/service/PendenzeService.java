package it.govpay.portal.service;

import java.util.List;
import java.util.Optional;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import it.govpay.portal.config.SpidUserDetails;
import it.govpay.portal.exception.UnauthorizedException;
import it.govpay.portal.lettura.LetturaPendenze;
import it.govpay.portal.mapper.PendenzeMapper;
import it.govpay.portal.model.Avviso;
import it.govpay.portal.model.ListaPendenze;
import it.govpay.portal.model.Pendenza;
import it.govpay.portal.model.Ricevuta;
import it.govpay.portal.model.StatoPendenza;

@Service
@Transactional(readOnly = true)
public class PendenzeService {

    private final LetturaPendenze letturaPendenze;
    private final PendenzeMapper pendenzeMapper;

    public PendenzeService(LetturaPendenze letturaPendenze, PendenzeMapper pendenzeMapper) {
        this.letturaPendenze = letturaPendenze;
        this.pendenzeMapper = pendenzeMapper;
    }

    public ListaPendenze getPendenze(String idDominio, StatoPendenza stato) {
        String codiceFiscale = getAuthenticatedUser().getFiscalNumber();

        List<Pendenza> pendenze = letturaPendenze.delDebitore(idDominio, codiceFiscale, stato).stream()
                .map(pendenzeMapper::toPendenza).toList();

        ListaPendenze result = new ListaPendenze();
        result.setRisultati(pendenze);

        return result;
    }

    public Optional<Pendenza> getPendenza(String idDominio, String numeroAvviso) {
        String codiceFiscale = getAuthenticatedUser().getFiscalNumber();

        return letturaPendenze.perNumeroAvviso(idDominio, numeroAvviso)
                .filter(p -> LetturaPendenze.isDelDebitore(p, codiceFiscale))
                .map(pendenzeMapper::toPendenza);
    }

    public Optional<Avviso> getAvviso(String idDominio, String numeroAvviso) {
        return letturaPendenze.perNumeroAvviso(idDominio, numeroAvviso)
                .map(pendenzeMapper::toAvviso);
    }

    public Optional<Ricevuta> getRicevuta(String idDominio, String numeroAvviso) {
        return letturaPendenze.perNumeroAvviso(idDominio, numeroAvviso)
                .map(pendenzeMapper::toRicevuta);
    }

    private SpidUserDetails getAuthenticatedUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || authentication.getPrincipal() == null) {
            throw new UnauthorizedException("Autenticazione non presente");
        }

        if (!(authentication.getPrincipal() instanceof SpidUserDetails)) {
            throw new UnauthorizedException("Utente non autenticato tramite SPID");
        }

        return (SpidUserDetails) authentication.getPrincipal();
    }

}
