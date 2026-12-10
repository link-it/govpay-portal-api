package it.govpay.portal.support;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import it.govpay.pendenze.entity.Debitore;
import it.govpay.pendenze.entity.OpzionePagamento;
import it.govpay.pendenze.entity.PdDebitore;
import it.govpay.pendenze.entity.Pendenza;
import it.govpay.pendenze.entity.PosizioneDebitoria;
import it.govpay.pendenze.entity.VocePendenza;
import it.govpay.pendenze.model.StatoPendenza;
import it.govpay.pendenze.model.TipoSoggetto;

/**
 * Grafi in memoria del modello v3 (posizione, debitore, opzione, pendenza) per i test unitari.
 */
public final class PendenzeV3 {

    public static final long ID_DOMINIO = 1L;
    public static final long ID_APPLICAZIONE = 2L;
    public static final long ID_TIPO_VERSAMENTO = 3L;
    public static final String CF_DEBITORE = "RSSMRA80A01H501U";

    private PendenzeV3() {
    }

    /** Debitore persona fisica con indirizzo completo. */
    public static Debitore debitore(String identificativo) {
        Debitore d = new Debitore();
        d.setTipo(TipoSoggetto.F);
        d.setIdentificativo(identificativo);
        d.setAnagrafica("Mario Rossi");
        d.setIndirizzo("Via Roma");
        d.setCivico("1");
        d.setCap("00100");
        d.setLocalita("Roma");
        d.setProvincia("RM");
        d.setNazione("IT");
        d.setEmail("mario.rossi@example.com");
        d.setCellulare("3331234567");
        return d;
    }

    /** Pendenza non eseguita di 100 euro, del debitore {@link #CF_DEBITORE}, su posizione pubblicata. */
    public static Pendenza pendenza() {
        return pendenza(debitore(CF_DEBITORE), null);
    }

    /** Pendenza non eseguita di 100 euro sull'opzione del debitore indicato. */
    public static Pendenza pendenza(Debitore debitore, LocalDate dataPubblicazione) {
        PosizioneDebitoria posizione = new PosizioneDebitoria();
        posizione.setIdDominio(ID_DOMINIO);
        posizione.setIdApplicazione(ID_APPLICAZIONE);
        posizione.setDataPubblicazione(dataPubblicazione);

        PdDebitore pd = new PdDebitore();
        pd.setDebitore(debitore);
        posizione.addPdDebitore(pd);

        OpzionePagamento opzione = new OpzionePagamento();
        pd.addOpzionePagamento(opzione);

        Pendenza p = new Pendenza();
        p.setId(10L);
        p.setIdDominio(ID_DOMINIO);
        p.setIdApplicazione(ID_APPLICAZIONE);
        p.setIdTipoVersamento(ID_TIPO_VERSAMENTO);
        p.setIdPendenza("COD_VERS_001");
        p.setStato(StatoPendenza.NON_ESEGUITO);
        p.setImporto(100.00);
        p.setIuv("01000000000000001");
        p.setNumeroAvviso("301000000000000001");
        p.setCausaleVersamento("TARI 2024");
        p.setDataCreazione(OffsetDateTime.of(2024, 1, 15, 10, 30, 0, 0, ZoneOffset.ofHours(1)));
        p.setDataUltimoAggiornamento(p.getDataCreazione());
        opzione.addPendenza(p);
        return p;
    }

    public static VocePendenza voce(String id, double importo, String descrizione, int indice) {
        VocePendenza v = new VocePendenza();
        v.setIdVocePendenza(id);
        v.setImporto(importo);
        v.setDescrizione(descrizione);
        v.setIndice(indice);
        return v;
    }
}
