package it.govpay.portal.mapper;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import it.govpay.common.utils.DateTimePatterns;

import it.govpay.portal.config.GovPayStampeClientConfig;
import it.govpay.portal.dominio.DominioLogoCodec;
import it.govpay.portal.repository.DominioLogoRepository;
import it.govpay.portal.entity.Dominio;
import it.govpay.portal.entity.Versamento;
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

    /** Proprieta' della pendenza (JSON della colonna versamenti.proprieta) lette per l'avviso. */
    static final String PROP_NASCONDI_DATA_SCADENZA_AVVISO = "nascondiDataScadenzaAvviso";
    static final String PROP_DATA_SCADENZA_AVVISO = "dataScandenzaAvviso";
    static final String PROP_LINGUA_SECONDARIA_CAUSALE = "linguaSecondariaCausale";
    static final String PROP_INFORMATIVA_IMPORTO_AVVISO = "informativaImportoAvviso";
    static final String PROP_LINGUA_SECONDARIA_INFORMATIVA_IMPORTO_AVVISO = "linguaSecondariaInformativaImportoAvviso";

    /** Il core salva le date delle proprieta' come yyyy-MM-dd'T'HH:mm: per l'avviso conta solo la data. */
    private static final Pattern DATA_ISO = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}");
    private static final ZoneId FUSO_DATE = ZoneId.of(DateTimePatterns.DEFAULT_TIME_ZONE);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final DominioLogoRepository dominioLogoRepository;
    private final GovPayStampeClientConfig stampeConfig;

    public StampeMapper(DominioLogoRepository dominioLogoRepository, GovPayStampeClientConfig stampeConfig) {
        this.dominioLogoRepository = dominioLogoRepository;
        this.stampeConfig = stampeConfig;
    }

    /**
     * Converte un Versamento in un PaymentNotice per la generazione del PDF avviso.
     */
    public PaymentNotice toPaymentNotice(Versamento versamento, LinguaSecondaria linguaSecondaria) {
        PaymentNotice notice = new PaymentNotice();
        Dominio dominio = versamento.getDominio();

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
        Debtor debtor = new Debtor();
        debtor.setFiscalCode(versamento.getDebitoreIdentificativo());
        debtor.setFullName(versamento.getDebitoreAnagrafica());
        if (versamento.getDebitoreIndirizzo() != null) {
            debtor.setAddressLine1(versamento.getDebitoreIndirizzo() +
                    (versamento.getDebitoreCivico() != null ? ", " + versamento.getDebitoreCivico() : ""));
        }
        if (versamento.getDebitoreLocalita() != null) {
            debtor.setAddressLine2((versamento.getDebitoreCap() != null ? versamento.getDebitoreCap() + " " : "") +
                    versamento.getDebitoreLocalita() +
                    (versamento.getDebitoreProvincia() != null ? " (" + versamento.getDebitoreProvincia() + ")" : ""));
        }
        notice.setDebtor(debtor);

        // Bollettino postale (per ora disabilitato)
        notice.setPostal(false);

        // Importo e dati pagamento
        Amount fullAmount = new Amount();
        fullAmount.setAmount(versamento.getImportoTotale());
        fullAmount.setNoticeNumber(versamento.getNumeroAvviso());
        fullAmount.setQrcode(IuvUtils.buildQrCode002(dominio.getCodDominio(), 0, 0, null,
                BigDecimal.valueOf(versamento.getImportoTotale()), versamento.getNumeroAvviso()));
        fullAmount.setDueDate(dataScadenzaAvviso(versamento, proprieta));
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
    NoticeMetadataSecondLanguage secondaLingua(Versamento versamento, JsonNode proprieta,
            LinguaSecondaria linguaSecondaria) {
        Languages lingua = mapLinguaSecondaria(linguaSecondaria);
        if (lingua == null) {
            return null;
        }
        String causaleTradotta = testo(proprieta, PROP_LINGUA_SECONDARIA_CAUSALE);
        if (causaleTradotta == null || causaleTradotta.isBlank()) {
            log.info("Pendenza {} senza {}: avviso stampato solo in italiano invece che bilingue ({})",
                    versamento.getCodVersamentoEnte(), PROP_LINGUA_SECONDARIA_CAUSALE, linguaSecondaria);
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

    /**
     * Data entro cui pagare stampata sull'avviso, con la precedenza del core
     * (AvvisoPagamentoUtils.impostaDataScadenza):
     * <ol>
     * <li>proprieta' {@code nascondiDataScadenzaAvviso} a true: nessuna data;</li>
     * <li>proprieta' {@code dataScandenzaAvviso};</li>
     * <li>{@code dataValidita} della pendenza;</li>
     * <li>{@code dataScadenza} della pendenza;</li>
     * <li>altrimenti nessuna data.</li>
     * </ol>
     */
    LocalDate dataScadenzaAvviso(Versamento versamento) {
        return dataScadenzaAvviso(versamento, leggiProprieta(versamento));
    }

    private static LocalDate dataScadenzaAvviso(Versamento versamento, JsonNode proprieta) {
        if (proprieta != null) {
            if (proprieta.path(PROP_NASCONDI_DATA_SCADENZA_AVVISO).asBoolean(false)) {
                return null;
            }
            LocalDate dataAvviso = leggiData(proprieta.get(PROP_DATA_SCADENZA_AVVISO), versamento);
            if (dataAvviso != null) {
                return dataAvviso;
            }
        }
        if (versamento.getDataValidita() != null) {
            return versamento.getDataValidita().toLocalDate();
        }
        if (versamento.getDataScadenza() != null) {
            return versamento.getDataScadenza().toLocalDate();
        }
        return null;
    }

    private static JsonNode leggiProprieta(Versamento versamento) {
        String proprieta = versamento.getProprieta();
        if (proprieta == null || proprieta.isBlank()) {
            return null;
        }
        try {
            JsonNode node = JSON.readTree(proprieta);
            return node != null && node.isObject() ? node : null;
        } catch (JacksonException e) {
            log.warn("Proprieta' della pendenza {} non leggibili, ignorate per l'avviso: {}",
                    versamento.getCodVersamentoEnte(), e.getOriginalMessage());
            return null;
        }
    }

    /** Accetta il testo salvato dal core (yyyy-MM-dd'T'HH:mm, o la sola data) o un timestamp in millisecondi. */
    private static LocalDate leggiData(JsonNode valore, Versamento versamento) {
        if (valore == null || valore.isNull()) {
            return null;
        }
        if (valore.isNumber()) {
            return Instant.ofEpochMilli(valore.asLong()).atZone(FUSO_DATE).toLocalDate();
        }
        String testo = valore.asString();
        if (testo != null && DATA_ISO.matcher(testo).find()) {
            try {
                return LocalDate.parse(testo.substring(0, 10));
            } catch (DateTimeException e) {
                // gestito sotto
            }
        }
        log.warn("Proprieta' {} della pendenza {} non valida, ignorata: {}",
                PROP_DATA_SCADENZA_AVVISO, versamento.getCodVersamentoEnte(), testo);
        return null;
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

    private String getCausale(Versamento versamento) {
        if (versamento.getCausaleVersamento() == null) {
            return "";
        }
        return versamento.getCausaleVersamento();
    }

}
