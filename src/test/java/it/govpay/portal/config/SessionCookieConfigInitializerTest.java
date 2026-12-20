package it.govpay.portal.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockServletContext;

class SessionCookieConfigInitializerTest {

    @Test
    @DisplayName("Applica nome, path e dominio configurati al SessionCookieConfig")
    void applicaProprieta() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("server.servlet.session.cookie.name", "GOVPAY_PORTAL_SESSIONID")
                .withProperty("server.servlet.session.cookie.path", "/govpay-portal-api")
                .withProperty("server.servlet.session.cookie.domain", "ente.example.it");
        MockServletContext context = new MockServletContext();

        new SessionCookieConfigInitializer(env).onStartup(context);

        assertEquals("GOVPAY_PORTAL_SESSIONID", context.getSessionCookieConfig().getName());
        assertEquals("/govpay-portal-api", context.getSessionCookieConfig().getPath());
        assertEquals("ente.example.it", context.getSessionCookieConfig().getDomain());
    }

    @Test
    @DisplayName("Senza proprieta' lascia i default del container")
    void senzaProprieta() {
        MockServletContext context = new MockServletContext();

        new SessionCookieConfigInitializer(new MockEnvironment()).onStartup(context);

        assertNull(context.getSessionCookieConfig().getName());
        assertNull(context.getSessionCookieConfig().getPath());
        assertNull(context.getSessionCookieConfig().getDomain());
    }
}
