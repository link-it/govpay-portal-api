package it.govpay.portal.mapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import it.govpay.pendenze.entity.Debitore;
import it.govpay.pendenze.scadenza.Scadenze;
import it.govpay.portal.lettura.LetturaPendenze;
import it.govpay.portal.model.Avviso;
import it.govpay.portal.model.Dominio;
import it.govpay.portal.model.Pendenza;
import it.govpay.portal.model.Ricevuta;
import it.govpay.portal.model.Soggetto;
import it.govpay.portal.model.StatoAvviso;
import it.govpay.portal.model.StatoPendenza;
import it.govpay.portal.model.TassonomiaAvviso;
import it.govpay.portal.model.TipoSoggetto;
import it.govpay.portal.model.VocePendenza;
import it.govpay.portal.model.VoceRicevuta;
import it.govpay.portal.repository.ApplicazioneRepository;
import it.govpay.portal.repository.DominioRepository;
import it.govpay.portal.repository.TipoVersamentoRepository;
import it.govpay.portal.util.DateRoma;
import it.govpay.portal.util.IuvUtils;

/**
 * Conversione delle pendenze del modello v3 nel modello del portale. Il soggetto pagatore e' il
 * debitore associato all'opzione di pagamento della pendenza; le anagrafiche (dominio,
 * applicazione, tipo pendenza) sono lette dagli identificativi salvati sulla pendenza.
 */
@Component
public class PendenzeMapper {

    private static final String STATO_ESEGUITO = "ESEGUITO";

    private final DominioRepository dominioRepository;
    private final ApplicazioneRepository applicazioneRepository;
    private final TipoVersamentoRepository tipoVersamentoRepository;
    private final Clock clock;

    public PendenzeMapper(DominioRepository dominioRepository, ApplicazioneRepository applicazioneRepository,
            TipoVersamentoRepository tipoVersamentoRepository, Clock clock) {
        this.dominioRepository = dominioRepository;
        this.applicazioneRepository = applicazioneRepository;
        this.tipoVersamentoRepository = tipoVersamentoRepository;
        this.clock = clock;
    }

    public Pendenza toPendenza(it.govpay.pendenze.entity.Pendenza entity) {
        if (entity == null) {
            return null;
        }

        Pendenza pendenza = new Pendenza();

        pendenza.setIdA2A(applicazioneRepository.findById(entity.getIdApplicazione())
                .map(a -> a.getCodApplicazione()).orElse(null));
        pendenza.setIdPendenza(entity.getIdPendenza());
        pendenza.setIdTipoPendenza(tipoVersamentoRepository.findById(entity.getIdTipoVersamento())
                .map(t -> t.getCodTipoVersamento()).orElse(null));
        pendenza.setDominio(dominio(entity.getIdDominio()));

        pendenza.setStato(StatiPendenza.toStatoPortale(entity.getStato()));
        pendenza.setIuv(entity.getIuv());
        pendenza.setCausale(entity.getCausaleVersamento());
        pendenza.setImporto(entity.getImporto());
        pendenza.setNumeroAvviso(entity.getNumeroAvviso());

        pendenza.setDataCaricamento(DateRoma.toLocalDate(entity.getDataCreazione()));
        pendenza.setDataValidita(DateRoma.toLocalDate(entity.getDataValidita()));
        pendenza.setDataScadenza(scadenzaEffettiva(entity));
        pendenza.setDataPagamento(DateRoma.toLocalDate(entity.getDataPagamento()));

        if (entity.getCodAnnoTributario() != null) {
            try {
                pendenza.setAnnoRiferimento(Integer.parseInt(entity.getCodAnnoTributario()));
            } catch (NumberFormatException e) {
                // ignore
            }
        }

        pendenza.setSoggettoPagatore(mapSoggettoPagatore(LetturaPendenze.debitoreDi(entity)));

        List<VocePendenza> voci = entity.getVoci().stream()
                .map(this::toVocePendenza).toList();
        pendenza.setVoci(voci);

        return pendenza;
    }

    private Dominio dominio(Long idDominio) {
        if (idDominio == null) {
            return null;
        }
        return dominioRepository.findById(idDominio).map(d -> {
            Dominio dominio = new Dominio();
            dominio.setIdDominio(d.getCodDominio());
            dominio.setRagioneSociale(d.getRagioneSociale());
            return dominio;
        }).orElse(null);
    }

    private static Soggetto mapSoggettoPagatore(Debitore debitore) {
        Soggetto soggetto = new Soggetto();

        if (debitore.getTipo() != null) {
            soggetto.setTipo(TipoSoggetto.fromValue(debitore.getTipo().name()));
        }

        soggetto.setIdentificativo(debitore.getIdentificativo());
        soggetto.setAnagrafica(debitore.getAnagrafica());
        soggetto.setIndirizzo(debitore.getIndirizzo());
        soggetto.setCivico(debitore.getCivico());
        soggetto.setCap(debitore.getCap());
        soggetto.setLocalita(debitore.getLocalita());
        soggetto.setProvincia(debitore.getProvincia());
        soggetto.setNazione(debitore.getNazione());
        soggetto.setEmail(debitore.getEmail());
        soggetto.setCellulare(debitore.getCellulare());

        return soggetto;
    }

    private VocePendenza toVocePendenza(it.govpay.pendenze.entity.VocePendenza entity) {
        VocePendenza voce = new VocePendenza();
        voce.setIdVocePendenza(entity.getIdVocePendenza());
        voce.setImporto(entity.getImporto());
        voce.setDescrizione(entity.getDescrizione());
        voce.setIndice(entity.getIndice());
        voce.setDominio(dominio(entity.getIdDominio()));
        return voce;
    }

    public Avviso toAvviso(it.govpay.pendenze.entity.Pendenza pendenza) {
        if (pendenza == null) {
            return null;
        }

        it.govpay.portal.entity.Dominio dominio = dominioRepository.findById(pendenza.getIdDominio())
                .orElseThrow(() -> new IllegalStateException("Dominio della pendenza non censito: id "
                        + pendenza.getIdDominio()));
        String numeroAvviso = pendenza.getNumeroAvviso();

        Avviso rsModel = new Avviso();

        rsModel.setDescrizione(pendenza.getCausaleVersamento());
        rsModel.setDataScadenza(scadenzaEffettiva(pendenza));
        rsModel.setDataPagamento(DateRoma.toLocalDate(pendenza.getDataPagamento()));
        rsModel.setDataValidita(DateRoma.toLocalDate(pendenza.getDataValidita()));

        rsModel.setIdDominio(dominio.getCodDominio());
        rsModel.setImporto(pendenza.getImporto());
        rsModel.setNumeroAvviso(numeroAvviso);

        if (pendenza.getTassonomiaAvviso() != null) {
            try {
                rsModel.setTassonomiaAvviso(TassonomiaAvviso.fromValue(pendenza.getTassonomiaAvviso()));
            } catch (IllegalArgumentException e) {
                // ignore invalid tassonomia
            }
        }

        BigDecimal importo = BigDecimal.valueOf(pendenza.getImporto());
        rsModel.setBarcode(IuvUtils.buildBarCode(dominio.getGln(), dominio.getAuxDigit(),
                dominio.getStazione().getApplicationCode(), pendenza.getIuv(), importo, numeroAvviso));
        rsModel.setQrcode(IuvUtils.buildQrCode002(dominio.getCodDominio(), dominio.getAuxDigit(),
                dominio.getStazione().getApplicationCode(), pendenza.getIuv(), importo, numeroAvviso));

        rsModel.setStato(statoAvviso(pendenza));

        return rsModel;
    }

    /**
     * Scadenza effettiva della pendenza: la prima, in ordine cronologico, tra la sua e quella
     * dell'opzione di pagamento. E' la data riportata dalle risposte, dello stato SCADUTA e del
     * filtro delle scadute. {@code null} se nessuna delle due e' valorizzata.
     */
    static LocalDate scadenzaEffettiva(it.govpay.pendenze.entity.Pendenza pendenza) {
        it.govpay.pendenze.entity.OpzionePagamento opzione = pendenza.getOpzionePagamento();
        return Scadenze.risolviDataScadenzaEffettiva(DateRoma.toLocalDate(pendenza.getDataScadenza()),
                opzione == null ? null : opzione.getDataScadenza()).orElse(null);
    }

    private StatoAvviso statoAvviso(it.govpay.pendenze.entity.Pendenza pendenza) {
        it.govpay.pendenze.model.StatoPendenza stato = pendenza.getStato();
        if (stato == null) {
            return StatoAvviso.SCONOSCIUTA;
        }
        if (StatiPendenza.isPagata(stato) || stato == it.govpay.pendenze.model.StatoPendenza.PARZIALMENTE_ESEGUITO) {
            return StatoAvviso.DUPLICATA;
        }
        return switch (stato) {
            case ANNULLATO -> StatoAvviso.ANNULLATA;
            case NON_ESEGUITO -> {
                LocalDate scadenza = scadenzaEffettiva(pendenza);
                yield scadenza != null && scadenza.isBefore(LocalDate.now(clock))
                        ? StatoAvviso.SCADUTA : StatoAvviso.NON_ESEGUITA;
            }
            default -> StatoAvviso.SCONOSCIUTA;
        };
    }

    public Ricevuta toRicevuta(it.govpay.pendenze.entity.Pendenza pendenza) {
        if (pendenza == null) {
            return null;
        }

        Ricevuta ricevuta = new Ricevuta();

        ricevuta.setOggettoDelPagamento(pendenza.getCausaleVersamento());
        ricevuta.setDominio(dominio(pendenza.getIdDominio()));
        ricevuta.setSoggetto(mapSoggettoPagatore(LetturaPendenze.debitoreDi(pendenza)));
        ricevuta.setIstitutoAttestante("N/D"); // TODO: da recuperare dal pagamento
        ricevuta.setImportoTotale(pendenza.getImporto());

        if (pendenza.getDataPagamento() != null) {
            ricevuta.setDataOperazione(pendenza.getDataPagamento().atZoneSameInstant(DateRoma.FUSO).toOffsetDateTime());
            ricevuta.setDataApplicativa(DateRoma.toLocalDate(pendenza.getDataPagamento()));
        }

        ricevuta.setStato(mapStatoRicevuta(pendenza.getStato()));
        ricevuta.setIuv(pendenza.getIuv());
        ricevuta.setIdRicevuta(pendenza.getIdSessione());

        ricevuta.setElencoVoci(toVociRicevuta(pendenza));

        return ricevuta;
    }

    private static List<VoceRicevuta> toVociRicevuta(it.govpay.pendenze.entity.Pendenza pendenza) {
        List<VoceRicevuta> voci = new ArrayList<>();
        for (it.govpay.pendenze.entity.VocePendenza vp : pendenza.getVoci()) {
            voci.add(toVoceRicevuta(vp));
        }
        if (voci.isEmpty()) {
            voci.add(toVoceRicevutaDefault(pendenza));
        }
        return voci;
    }

    private static VoceRicevuta toVoceRicevuta(it.govpay.pendenze.entity.VocePendenza vp) {
        VoceRicevuta voce = new VoceRicevuta();
        voce.setDescrizione(vp.getDescrizione() != null ? vp.getDescrizione() : "Voce di pagamento");
        voce.setIdRiscossione(String.valueOf(vp.getIndice()));
        voce.setImporto(vp.getImporto());
        voce.setStato(STATO_ESEGUITO);
        return voce;
    }

    private static VoceRicevuta toVoceRicevutaDefault(it.govpay.pendenze.entity.Pendenza pendenza) {
        VoceRicevuta voce = new VoceRicevuta();
        String causale = pendenza.getCausaleVersamento();
        voce.setDescrizione(causale != null && !causale.isBlank() ? causale : "Pagamento");
        voce.setIdRiscossione("1");
        voce.setImporto(pendenza.getImporto());
        voce.setStato(STATO_ESEGUITO);
        return voce;
    }

    private static String mapStatoRicevuta(it.govpay.pendenze.model.StatoPendenza stato) {
        if (stato == null) return "SCONOSCIUTO";
        return switch (stato) {
            case ESEGUITO, INCASSATO, ESEGUITO_ALTRO_CANALE, ESEGUITO_SENZA_RPT -> STATO_ESEGUITO;
            case PARZIALMENTE_ESEGUITO -> "PARZIALMENTE_ESEGUITO";
            case NON_ESEGUITO -> "NON_ESEGUITO";
            case ANNULLATO -> "ANNULLATO";
            case ANOMALO -> "ANOMALO";
        };
    }

    /**
     * Converte la risposta della creazione pendenza dal client GovPay nel modello portal.
     */
    public Pendenza toPendenzaFromCreata(
            it.govpay.pendenze.client.model.PendenzaCreata pendenzaCreata,
            it.govpay.pendenze.client.model.NuovaPendenza nuovaPendenza) {

        Pendenza pendenza = new Pendenza();

        // Dati dalla risposta di creazione
        pendenza.setNumeroAvviso(pendenzaCreata.getNumeroAvviso());

        // Dati dal dominio
        if (pendenzaCreata.getIdDominio() != null) {
            Dominio dominio = new Dominio();
            dominio.setIdDominio(pendenzaCreata.getIdDominio());
            pendenza.setDominio(dominio);
        }

        // Dati dalla richiesta originale
        pendenza.setIdTipoPendenza(nuovaPendenza.getIdTipoPendenza());
        pendenza.setCausale(nuovaPendenza.getCausale());
        pendenza.setImporto(nuovaPendenza.getImporto());

        if (nuovaPendenza.getDataValidita() != null) {
            pendenza.setDataValidita(nuovaPendenza.getDataValidita());
        }
        if (nuovaPendenza.getDataScadenza() != null) {
            pendenza.setDataScadenza(nuovaPendenza.getDataScadenza());
        }
        if (nuovaPendenza.getAnnoRiferimento() != null) {
            pendenza.setAnnoRiferimento(nuovaPendenza.getAnnoRiferimento());
        }

        // UUID dalla risposta (se presente)
        pendenza.setUUID(pendenzaCreata.getUUID());

        // Stato iniziale
        pendenza.setStato(StatoPendenza.NON_ESEGUITA);

        // Data caricamento
        pendenza.setDataCaricamento(java.time.LocalDate.now());

        // Soggetto pagatore
        if (nuovaPendenza.getSoggettoPagatore() != null) {
            Soggetto soggetto = new Soggetto();
            it.govpay.pendenze.client.model.Soggetto sp = nuovaPendenza.getSoggettoPagatore();

            if (sp.getTipo() != null) {
                soggetto.setTipo(TipoSoggetto.fromValue(sp.getTipo().getValue()));
            }
            soggetto.setIdentificativo(sp.getIdentificativo());
            soggetto.setAnagrafica(sp.getAnagrafica());
            soggetto.setIndirizzo(sp.getIndirizzo());
            soggetto.setCivico(sp.getCivico());
            soggetto.setCap(sp.getCap());
            soggetto.setLocalita(sp.getLocalita());
            soggetto.setProvincia(sp.getProvincia());
            soggetto.setNazione(sp.getNazione());
            soggetto.setEmail(sp.getEmail());
            soggetto.setCellulare(sp.getCellulare());

            pendenza.setSoggettoPagatore(soggetto);
        }

        // Voci di pendenza
        if (nuovaPendenza.getVoci() != null && !nuovaPendenza.getVoci().isEmpty()) {
            List<VocePendenza> voci = new ArrayList<>();
            int indice = 1;
            for (it.govpay.pendenze.client.model.NuovaVocePendenza nv : nuovaPendenza.getVoci()) {
                VocePendenza voce = new VocePendenza();
                voce.setIdVocePendenza(nv.getIdVocePendenza());
                voce.setImporto(nv.getImporto());
                voce.setDescrizione(nv.getDescrizione());
                voce.setIndice(indice++);

                if (nv.getIdDominio() != null) {
                    Dominio d = new Dominio();
                    d.setIdDominio(nv.getIdDominio());
                    voce.setDominio(d);
                }

                voci.add(voce);
            }
            pendenza.setVoci(voci);
        }

        return pendenza;
    }

}
