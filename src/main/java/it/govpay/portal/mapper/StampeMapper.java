package it.govpay.portal.mapper;

import java.math.BigDecimal;

import org.springframework.stereotype.Component;

import it.govpay.pendenze.entity.Debitore;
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

@Component
public class StampeMapper {

    private final DominioLogoRepository dominioLogoRepository;
    private final DominioRepository dominioRepository;
    private final GovPayStampeClientConfig stampeConfig;

    public StampeMapper(DominioLogoRepository dominioLogoRepository, DominioRepository dominioRepository,
            GovPayStampeClientConfig stampeConfig) {
        this.dominioLogoRepository = dominioLogoRepository;
        this.dominioRepository = dominioRepository;
        this.stampeConfig = stampeConfig;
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

        // Lingua principale
        notice.setLanguage(Languages.IT);
        notice.setTitle(getCausale(versamento));

        // Lingua secondaria (se richiesta)
        if (linguaSecondaria != null) {
            NoticeMetadataSecondLanguage secondLang = new NoticeMetadataSecondLanguage();
            secondLang.setBilinguism(true);
            secondLang.setLanguage(mapLinguaSecondaria(linguaSecondaria));
            secondLang.setTitle(getTitleForLanguage(linguaSecondaria));
            notice.setSecondLanguage(secondLang);
        }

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
        fullAmount.setDueDate(DateRoma.toLocalDate(versamento.getDataScadenzaAvviso()));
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

    private String getTitleForLanguage(LinguaSecondaria lingua) {
        return switch (lingua) {
            case EN -> "Payment notice";
            case DE -> "Zahlungsaufforderung";
            case FR -> "Avis de paiement";
            case SL -> "Obvestilo o plačilu";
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
