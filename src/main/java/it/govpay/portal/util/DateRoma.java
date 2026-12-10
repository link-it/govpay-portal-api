package it.govpay.portal.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import it.govpay.common.utils.DateTimePatterns;

/** Data e ora locali in Europe/Rome di un istante letto dal database. */
public final class DateRoma {

    public static final ZoneId FUSO = ZoneId.of(DateTimePatterns.DEFAULT_TIME_ZONE);

    private DateRoma() {
    }

    public static LocalDate toLocalDate(OffsetDateTime istante) {
        return istante != null ? istante.atZoneSameInstant(FUSO).toLocalDate() : null;
    }

    public static LocalDateTime toLocalDateTime(OffsetDateTime istante) {
        return istante != null ? istante.atZoneSameInstant(FUSO).toLocalDateTime() : null;
    }
}
