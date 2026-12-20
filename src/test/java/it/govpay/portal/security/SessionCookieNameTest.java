package it.govpay.portal.security;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/**
 * Cookie di sessione con nome personalizzato (#67): serve quando portal-api e
 * console-api sono pubblicate sullo stesso host e con il default JSESSIONID
 * (Path=/) le due sessioni si sovrascrivono. Server reale: MockMvc non applica
 * server.servlet.session.cookie.*.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.servlet.session.cookie.name=GOVPAY_PORTAL_SESSIONID")
@ActiveProfiles("test")
class SessionCookieNameTest {

    private static final String NOME = "GOVPAY_PORTAL_SESSIONID";

    @LocalServerPort
    private int port;

    @Test
    @DisplayName("Login e logout usano il nome configurato del cookie di sessione")
    void loginLogoutConNomePersonalizzato() throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpResponse<Void> login = client.send(richiesta("/login")
                    .header("X-SPID-FISCALNUMBER", "RSSMRA80A01H501U").build(),
                    HttpResponse.BodyHandlers.discarding());
            String sessione = setCookie(login, NOME);
            assertTrue(sessione.contains("Path=/"), sessione);
            assertTrue(login.headers().allValues("Set-Cookie").stream().noneMatch(h -> h.startsWith("JSESSIONID=")),
                    "JSESSIONID non atteso: " + login.headers());

            String id = sessione.substring(0, sessione.indexOf(';'));
            HttpResponse<Void> logout = client.send(richiesta("/logout").header("Cookie", id).build(),
                    HttpResponse.BodyHandlers.discarding());
            String rimosso = setCookie(logout, NOME);
            // Tomcat esprime Max-Age=0 come Expires nel 1970
            assertTrue(rimosso.startsWith(NOME + "=;") && rimosso.contains("Expires=Thu, 01 Jan 1970"),
                    "Cookie scaduto atteso: " + rimosso);
            assertTrue(rimosso.contains("Path=/"), rimosso);
        }
    }

    private HttpRequest.Builder richiesta(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Accept", "application/json")
                .GET();
    }

    private static String setCookie(HttpResponse<Void> response, String nome) {
        return response.headers().allValues("Set-Cookie").stream()
                .filter(h -> h.startsWith(nome + "="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Set-Cookie " + nome + " assente: " + response.headers()));
    }
}
