package it.govpay.portal.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import it.govpay.common.utils.DateTimePatterns;
import jakarta.persistence.EntityManagerFactory;

/**
 * Le colonne data e ora del database di GovPay contengono l'ora Europe/Rome: la configurazione di
 * Hibernate e' impostata da govpay-common (DatabaseTimezoneAutoConfiguration) e il portale non deve
 * sovrascriverla (issue #47).
 */
@SpringBootTest
@ActiveProfiles("test")
class DatabaseTimezoneTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    @DisplayName("Hibernate legge e scrive le date del database in ora Europe/Rome")
    void hibernateUsaOraItaliana() {
        assertThat(entityManagerFactory.getProperties())
                .containsEntry("hibernate.jdbc.time_zone", DateTimePatterns.DEFAULT_TIME_ZONE)
                .containsEntry("hibernate.timezone.default_storage", "NORMALIZE");
    }
}
