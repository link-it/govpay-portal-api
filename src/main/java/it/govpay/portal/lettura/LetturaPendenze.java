package it.govpay.portal.lettura;

import java.time.Clock;
import java.time.LocalDate;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import it.govpay.pendenze.entity.Debitore;
import it.govpay.pendenze.entity.Pendenza;
import it.govpay.portal.mapper.StatiPendenza;
import it.govpay.portal.model.StatoPendenza;
import it.govpay.portal.repository.DominioRepository;
import it.govpay.portal.repository.PendenzaPortaleRepository;
import it.govpay.portal.util.DateRoma;

/**
 * Lettura delle pendenze visibili dal portale. Una pendenza e' visibile se ha un'opzione di
 * pagamento e la sua posizione debitoria e' pubblicata (data di pubblicazione assente o non
 * successiva al giorno corrente in Europe/Rome). Il debitore di una pendenza e' quello associato
 * alla sua opzione di pagamento.
 */
@Component
public class LetturaPendenze {

    private final PendenzaPortaleRepository pendenzaRepository;
    private final DominioRepository dominioRepository;
    private final Clock clock;

    public LetturaPendenze(PendenzaPortaleRepository pendenzaRepository, DominioRepository dominioRepository,
            Clock clock) {
        this.pendenzaRepository = pendenzaRepository;
        this.dominioRepository = dominioRepository;
        this.clock = clock;
    }

    /**
     * Pendenze visibili del dominio di cui il soggetto e' il debitore, dalla piu' recente.
     *
     * @param stato filtro sullo stato; {@code null} per tutti
     */
    public List<Pendenza> delDebitore(String codDominio, String identificativo, StatoPendenza stato) {
        Optional<Long> idDominio = idDominio(codDominio);
        if (idDominio.isEmpty()) {
            return List.of();
        }
        List<Pendenza> pendenze;
        if (stato == StatoPendenza.SCADUTA) {
            LocalDate oggi = LocalDate.now(clock);
            pendenze = pendenzaRepository.findScaduteDelDebitore(idDominio.get(), identificativo,
                    oggi.atStartOfDay(DateRoma.FUSO).toOffsetDateTime(), oggi);
        } else {
            pendenze = pendenzaRepository.findDelDebitore(idDominio.get(), identificativo,
                    stato == null ? EnumSet.allOf(it.govpay.pendenze.model.StatoPendenza.class)
                            : StatiPendenza.statiSalvati(stato));
        }
        return pendenze.stream().filter(this::isPubblicata).toList();
    }

    /** Pendenza visibile del dominio con il numero avviso indicato. */
    public Optional<Pendenza> perNumeroAvviso(String codDominio, String numeroAvviso) {
        return idDominio(codDominio)
                .flatMap(id -> pendenzaRepository.findByIdDominioAndNumeroAvvisoAndOpzionePagamentoIsNotNull(id,
                        numeroAvviso))
                .filter(this::isPubblicata);
    }

    /**
     * Indica se esiste una pendenza del dominio con il numero avviso e l'identificativo di
     * sessione indicati, senza verificarne la pubblicazione.
     */
    public boolean esistePerNumeroAvvisoESessione(String codDominio, String numeroAvviso, String idSessione) {
        return idDominio(codDominio)
                .map(id -> pendenzaRepository.existsByIdDominioAndNumeroAvvisoAndIdSessioneAndOpzionePagamentoIsNotNull(
                        id, numeroAvviso, idSessione))
                .orElse(false);
    }

    /** Come {@link #esistePerNumeroAvvisoESessione} con lo IUV al posto del numero avviso. */
    public boolean esistePerIuvESessione(String codDominio, String iuv, String idSessione) {
        return idDominio(codDominio)
                .map(id -> pendenzaRepository.existsByIdDominioAndIuvAndIdSessioneAndOpzionePagamentoIsNotNull(
                        id, iuv, idSessione))
                .orElse(false);
    }

    /** Debitore associato all'opzione di pagamento della pendenza. */
    public static Debitore debitoreDi(Pendenza pendenza) {
        return pendenza.getOpzionePagamento().getPdDebitore().getDebitore();
    }

    public static boolean isDelDebitore(Pendenza pendenza, String identificativo) {
        String debitore = debitoreDi(pendenza).getIdentificativo();
        return debitore != null && debitore.equalsIgnoreCase(identificativo);
    }

    private boolean isPubblicata(Pendenza pendenza) {
        return pendenza.getOpzionePagamento().getPosizioneDebitoria().isPubblicata(LocalDate.now(clock));
    }

    private Optional<Long> idDominio(String codDominio) {
        return dominioRepository.findByCodDominio(codDominio).map(d -> d.getId());
    }
}
