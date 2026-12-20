package it.govpay.portal.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;

import jakarta.servlet.http.Cookie;

class SessionCookieClearingLogoutHandlerTest {

    private final SessionCookieClearingLogoutHandler handler = new SessionCookieClearingLogoutHandler();

    @Test
    @DisplayName("Senza configurazione rimuove JSESSIONID con path /")
    void defaultContainer() {
        MockServletContext context = new MockServletContext();
        MockHttpServletRequest request = new MockHttpServletRequest(context);
        request.setContextPath("");

        Cookie cookie = esegui(request);

        assertEquals("JSESSIONID", cookie.getName());
        assertEquals("/", cookie.getPath());
        assertNull(cookie.getDomain());
        assertEquals(0, cookie.getMaxAge());
        assertTrue(cookie.isHttpOnly());
    }

    @Test
    @DisplayName("Senza path configurato usa il context path, senza barra finale")
    void contextPath() {
        MockServletContext context = new MockServletContext();
        MockHttpServletRequest request = new MockHttpServletRequest(context);
        request.setContextPath("/govpay-portal-api");

        assertEquals("/govpay-portal-api", esegui(request).getPath());
    }

    @Test
    @DisplayName("Usa nome, path e dominio configurati nel SessionCookieConfig")
    void cookieConfigurato() {
        MockServletContext context = new MockServletContext();
        context.getSessionCookieConfig().setName("GOVPAY_PORTAL_SESSIONID");
        context.getSessionCookieConfig().setPath("/govpay-portal-api");
        context.getSessionCookieConfig().setDomain("ente.example.it");
        MockHttpServletRequest request = new MockHttpServletRequest(context);
        request.setSecure(true);

        Cookie cookie = esegui(request);

        assertEquals("GOVPAY_PORTAL_SESSIONID", cookie.getName());
        assertEquals("/govpay-portal-api", cookie.getPath());
        assertEquals("ente.example.it", cookie.getDomain());
        assertEquals(0, cookie.getMaxAge());
        assertTrue(cookie.getSecure());
    }

    @Test
    @DisplayName("Secure se lo e' il cookie di sessione, anche con richiesta HTTP dietro un proxy TLS")
    void secureDallaConfigurazione() {
        MockServletContext context = new MockServletContext();
        context.getSessionCookieConfig().setSecure(true);
        MockHttpServletRequest request = new MockHttpServletRequest(context);

        assertTrue(esegui(request).getSecure());
    }

    @Test
    @DisplayName("Non Secure con richiesta HTTP e cookie di sessione non Secure")
    void nonSecureDiDefault() {
        assertFalse(esegui(new MockHttpServletRequest(new MockServletContext())).getSecure());
    }

    private Cookie esegui(MockHttpServletRequest request) {
        MockHttpServletResponse response = new MockHttpServletResponse();
        handler.logout(request, response, null);
        assertEquals(1, response.getCookies().length);
        Cookie cookie = response.getCookies()[0];
        assertNotNull(cookie);
        return cookie;
    }
}
