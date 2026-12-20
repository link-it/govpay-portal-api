package it.govpay.portal.mapper;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import it.govpay.pendenze.avviso.DataAvvisoPagamento;
import it.govpay.pendenze.avviso.InputDataAvviso;
import it.govpay.pendenze.entity.Debitore;
import it.govpay.pendenze.entity.OpzionePagamento;
import it.govpay.pendenze.entity.Pendenza;
import it.govpay.portal.config.GovPayStampeClientConfig;
import it.govpay.portal.dominio.DominioLogoCodec;
import it.govpay.portal.entity.Dominio;
import it.govpay.portal.lettura.LetturaPendenze;
import it.govpay.portal.repository.DominioLogoRepository;
import it.govpay.portal.repository.DominioRepository;
import it.govpay.portal.util.DateRoma;
import it.govpay.portal.model.LinguaSecondaria;
import it.govpay.portal.util.IuvUtils;
import it.govpay.stampe.client.model.Amount;
import it.govpay.stampe.client.model.Creditor;
import it.govpay.stampe.client.model.Debtor;
import it.govpay.stampe.client.model.Languages;
import it.govpay.stampe.client.model.NoticeMetadataSecondLanguage;
import it.govpay.stampe.client.model.PaymentNotice;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class StampeMapper {

    private static final Logger log = LoggerFactory.getLogger(StampeMapper.class);

    /** Proprieta' della pendenza (JSON della colonna proprieta) lette per l'avviso. */
    static final String PROP_LINGUA_SECONDARIA_CAUSALE = "linguaSecondariaCausale";
    static final String PROP_INFORMATIVA_IMPORTO_AVVISO = "informativaImportoAvviso";
    static final String PROP_LINGUA_SECONDARIA_INFORMATIVA_IMPORTO_AVVISO = "linguaSecondariaInformativaImportoAvviso";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final DominioLogoRepository dominioLogoRepository;
    private final DominioRepository dominioRepository;
    private final GovPayStampeClientConfig stampeConfig;

    /**
     * Giorni dalla creazione della pendenza da usare come data dell'avviso quando non ha altre
     * date; {@code null} se non configurati o non validi.
     */
    private final Integer giorniValiditaPendenza;

    public StampeMapper(DominioLogoRepository dominioLogoRepository, DominioRepository dominioRepository,
            GovPayStampeClientConfig stampeConfig,
            @Value("${govpay.stampe.giorni-validita-pendenza:}") Integer giorniValiditaPendenza) {
        this.dominioLogoRepository = dominioLogoRepository;
        this.dominioRepository = dominioRepository;
        this.stampeConfig = stampeConfig;
        if (giorniValiditaPendenza != null && giorniValiditaPendenza < 1) {
            log.warn("govpay.stampe.giorni-validita-pendenza non valida [{}]: ignorata.", giorniValiditaPendenza);
            this.giorniValiditaPendenza = null;
        } else {
            this.giorniValiditaPendenza = giorniValiditaPendenza;
        }
    }

    /**
     * Data «entro il» dell'avviso, con la precedenza condivisa con il core: flag
     * {@code nascondiDataScadenzaAvviso} delle proprieta' (nessuna data), {@code dataScandenzaAvviso}
     * delle proprieta', {@code dataValidita}, {@code dataScadenza} della pendenza, {@code dataScadenza}
     * dell'opzione di pagamento e, se configurati i giorni, data di creazione piu' i giorni.
     * {@code null} se nessuna regola fornisce una data.
     */
    LocalDate dataAvviso(Pendenza versamento) {
        OpzionePagamento opzione = versamento.getOpzionePagamento();
        return DataAvvisoPagamento.risolviDataAvviso(new InputDataAvviso(null, null), versamento.getProprieta(),
                DateRoma.toLocalDate(versamento.getDataValidita()), DateRoma.toLocalDate(versamento.getDataScadenza()),
                opzione == null ? null : opzione.getDataScadenza(), DateRoma.toLocalDate(versamento.getDataCreazione()),
                giorniValiditaPendenza).orElse(null);
    }

    /**
     * Converte una pendenza in un PaymentNotice per la generazione del PDF avviso. Il debitore
     * e' quello associato all'opzione di pagamento della pendenza.
     */
    public PaymentNotice toPaymentNotice(Pendenza versamento, LinguaSecondaria linguaSecondaria) {
        PaymentNotice notice = new PaymentNotice();
        Dominio dominio = dominioRepository.findById(versamento.getIdDominio())
                .orElseThrow(() -> new IllegalStateException("Dominio della pendenza non censito: id "
                        + versamento.getIdDominio()));

        JsonNode proprieta = leggiProprieta(versamento);

        // Lingua principale
        notice.setLanguage(Languages.IT);
        notice.setTitle(getCausale(versamento));
        // Passata cosi' com'e': vuota omette l'informativa, assente lascia il testo standard
        notice.setInformativaImporto(testo(proprieta, PROP_INFORMATIVA_IMPORTO_AVVISO));

        // Lingua secondaria (se richiesta)
        notice.setSecondLanguage(secondaLingua(versamento, proprieta, linguaSecondaria));

        // Creditore
        Creditor creditor = new Creditor();
        creditor.setFiscalCode(dominio.getCodDominio());
        creditor.setBusinessName(dominio.getRagioneSociale());
        if (dominio.getCbill() != null && !dominio.getCbill().isBlank()) {
            creditor.setCbillCode(dominio.getCbill());
        }
        // "oppure sul sito di <ente>, ..." solo se il portale di pagamento dell'ente e' attivo
        creditor.setPayOnWebsite(stampeConfig.isPayOnWebsite());
        notice.setCreditor(creditor);

        // Debitore
        Debitore debitore = LetturaPendenze.debitoreDi(versamento);
        Debtor debtor = new Debtor();
        debtor.setFiscalCode(debitore.getIdentificativo());
        debtor.setFullName(debitore.getAnagrafica());
        if (debitore.getIndirizzo() != null) {
            debtor.setAddressLine1(debitore.getIndirizzo() +
                    (debitore.getCivico() != null ? ", " + debitore.getCivico() : ""));
        }
        if (debitore.getLocalita() != null) {
            debtor.setAddressLine2((debitore.getCap() != null ? debitore.getCap() + " " : "") +
                    debitore.getLocalita() +
                    (debitore.getProvincia() != null ? " (" + debitore.getProvincia() + ")" : ""));
        }
        notice.setDebtor(debtor);

        // Bollettino postale (per ora disabilitato)
        notice.setPostal(false);

        // Importo e dati pagamento
        Amount fullAmount = new Amount();
        fullAmount.setAmount(versamento.getImporto());
        fullAmount.setNoticeNumber(versamento.getNumeroAvviso());
        fullAmount.setQrcode(IuvUtils.buildQrCode002(dominio.getCodDominio(), 0, 0, null,
                BigDecimal.valueOf(versamento.getImporto()), versamento.getNumeroAvviso()));
        fullAmount.setDueDate(dataAvviso(versamento));
        notice.setFull(fullAmount);

        // Logo del creditore: byte dell'immagine, non il testo base64 salvato in colonna
        byte[] logoBytes = dominioLogoRepository.findLogoByCodDominio(dominio.getCodDominio())
                .map(DominioLogoCodec::decode)
                .filter(bytes -> bytes.length > 0)
                .orElseGet(this::getDefaultLogoBytes);
        notice.setFirstLogo(logoBytes);

        return notice;
    }

    /**
     * Seconda lingua dell'avviso bilingue. L'oggetto del pagamento tradotto e' la causale
     * tradotta della pendenza ({@code proprieta.linguaSecondariaCausale}), come nel core
     * (AvvisoPagamentoV2Utils) e in console-api. Se la pendenza non ce l'ha l'avviso esce
     * solo in italiano: govpay-stampe vuole {@code second_language.title} obbligatorio.
     */
    NoticeMetadataSecondLanguage secondaLingua(Pendenza versamento, JsonNode proprieta,
            LinguaSecondaria linguaSecondaria) {
        Languages lingua = mapLinguaSecondaria(linguaSecondaria);
        if (lingua == null) {
            return null;
        }
        String causaleTradotta = testo(proprieta, PROP_LINGUA_SECONDARIA_CAUSALE);
        if (causaleTradotta == null || causaleTradotta.isBlank()) {
            log.info("Pendenza {} senza {}: avviso stampato solo in italiano invece che bilingue ({})",
                    versamento.getIdPendenza(), PROP_LINGUA_SECONDARIA_CAUSALE, linguaSecondaria);
            return null;
        }
        NoticeMetadataSecondLanguage secondLang = new NoticeMetadataSecondLanguage();
        secondLang.setBilinguism(true);
        secondLang.setLanguage(lingua);
        secondLang.setTitle(causaleTradotta);
        // govpay-stampe la legge solo se e' valorizzata anche informativa_importo in italiano
        secondLang.setInformativaImporto(testo(proprieta, PROP_LINGUA_SECONDARIA_INFORMATIVA_IMPORTO_AVVISO));
        return secondLang;
    }

    private static String testo(JsonNode proprieta, String nome) {
        if (proprieta == null) {
            return null;
        }
        JsonNode valore = proprieta.get(nome);
        return valore != null && valore.isString() ? valore.asString() : null;
    }

    private static JsonNode leggiProprieta(Pendenza versamento) {
        String proprieta = versamento.getProprieta();
        if (proprieta == null || proprieta.isBlank()) {
            return null;
        }
        try {
            JsonNode node = JSON.readTree(proprieta);
            return node != null && node.isObject() ? node : null;
        } catch (JacksonException e) {
            log.warn("Proprieta' della pendenza {} non leggibili, ignorate per l'avviso: {}",
                    versamento.getIdPendenza(), e.getOriginalMessage());
            return null;
        }
    }

    /**
     * Restituisce i bytes del logo di default (immagine placeholder).
     */
    private byte[] getDefaultLogoBytes() {
        // Logo placeholder minimo PNG 1x1 pixel trasparente
        return new byte[] {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4,
            (byte) 0x89, 0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41,
            0x54, 0x78, (byte) 0x9C, 0x63, 0x00, 0x01, 0x00, 0x00,
            0x05, 0x00, 0x01, 0x0D, 0x0A, 0x2D, (byte) 0xB4, 0x00,
            0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, (byte) 0xAE,
            0x42, 0x60, (byte) 0x82
        };
    }

    private Languages mapLinguaSecondaria(LinguaSecondaria lingua) {
        if (lingua == null || lingua == LinguaSecondaria.FALSE) return null;
        return switch (lingua) {
            case EN -> Languages.EN;
            case DE -> Languages.DE;
            case FR -> Languages.FR;
            case SL -> Languages.SL;
            case FALSE -> null;
        };
    }

    private String getCausale(Pendenza versamento) {
        if (versamento.getCausaleVersamento() == null) {
            return "";
        }
        return versamento.getCausaleVersamento();
    }

}
