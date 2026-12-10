package it.govpay.portal.mapper;

import java.util.EnumSet;
import java.util.Set;

import it.govpay.portal.model.StatoPendenza;

/**
 * Corrispondenza tra gli stati della pendenza salvati ({@link it.govpay.pendenze.model.StatoPendenza})
 * e quelli esposti dal portale ({@link StatoPendenza}), usata da dettaglio, filtri e avviso.
 * Eseguito, incassato, eseguito su altro canale ed eseguito senza RPT sono pagati.
 */
public final class StatiPendenza {

    private static final Set<it.govpay.pendenze.model.StatoPendenza> PAGATI = EnumSet.of(
            it.govpay.pendenze.model.StatoPendenza.ESEGUITO,
            it.govpay.pendenze.model.StatoPendenza.INCASSATO,
            it.govpay.pendenze.model.StatoPendenza.ESEGUITO_ALTRO_CANALE,
            it.govpay.pendenze.model.StatoPendenza.ESEGUITO_SENZA_RPT);

    private StatiPendenza() {
    }

    public static StatoPendenza toStatoPortale(it.govpay.pendenze.model.StatoPendenza stato) {
        if (stato == null) {
            return null;
        }
        return switch (stato) {
            case ESEGUITO, INCASSATO, ESEGUITO_ALTRO_CANALE, ESEGUITO_SENZA_RPT -> StatoPendenza.ESEGUITA;
            case NON_ESEGUITO -> StatoPendenza.NON_ESEGUITA;
            case PARZIALMENTE_ESEGUITO -> StatoPendenza.ESEGUITA_PARZIALE;
            case ANNULLATO -> StatoPendenza.ANNULLATA;
            case ANOMALO -> StatoPendenza.ANOMALA;
        };
    }

    /**
     * Stati salvati che corrispondono allo stato del portale. {@link StatoPendenza#SCADUTA} e'
     * derivato dalla data di scadenza e non ha un corrispondente: va cercato a parte.
     */
    public static Set<it.govpay.pendenze.model.StatoPendenza> statiSalvati(StatoPendenza stato) {
        return switch (stato) {
            case ESEGUITA -> EnumSet.copyOf(PAGATI);
            case NON_ESEGUITA -> EnumSet.of(it.govpay.pendenze.model.StatoPendenza.NON_ESEGUITO);
            case ESEGUITA_PARZIALE -> EnumSet.of(it.govpay.pendenze.model.StatoPendenza.PARZIALMENTE_ESEGUITO);
            case ANNULLATA -> EnumSet.of(it.govpay.pendenze.model.StatoPendenza.ANNULLATO);
            case ANOMALA -> EnumSet.of(it.govpay.pendenze.model.StatoPendenza.ANOMALO);
            case SCADUTA -> throw new IllegalArgumentException("SCADUTA deve essere gestito separatamente");
        };
    }

    public static boolean isPagata(it.govpay.pendenze.model.StatoPendenza stato) {
        return stato != null && PAGATI.contains(stato);
    }
}
