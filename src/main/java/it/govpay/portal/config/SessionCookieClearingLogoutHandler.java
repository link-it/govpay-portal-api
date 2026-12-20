package it.govpay.portal.config;

import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.util.StringUtils;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

import jakarta.servlet.SessionCookieConfig;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Rimuove al logout il cookie di sessione con il nome, il path e il dominio con cui
 * il container lo emette (#67).
 * <p>
 * I valori si leggono dal {@link SessionCookieConfig} del contesto, dove Spring Boot
 * riporta {@code server.servlet.session.cookie.name}, {@code .path} e {@code .domain}.
 * Senza configurazione valgono i default del container: nome {@code JSESSIONID} e
 * path uguale al context path ({@code /} per l'applicazione alla radice). Il cookie
 * e' {@code Secure} se lo e' quello di sessione ({@code server.servlet.session.cookie.secure},
 * per esempio dietro un proxy che termina il TLS) o se la richiesta e' HTTPS.
 * <p>
 * Sostituisce {@code CookieClearingLogoutHandler("JSESSIONID")}, che con un nome
 * personalizzato lasciava il cookie nel browser e, con un context path diverso da
 * {@code /}, usava il path {@code <context>/} invece di {@code <context>}.
 */
public class SessionCookieClearingLogoutHandler implements LogoutHandler {

    static final String NOME_DEFAULT = "JSESSIONID";

    @Override
    @SuppressFBWarnings(value = "INSECURE_COOKIE",
            justification = "Cookie di cancellazione (valore vuoto, Max-Age 0): Secure come il cookie di sessione, "
                    + "dalla configurazione o dalla richiesta HTTPS")
    public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        SessionCookieConfig config = request.getServletContext().getSessionCookieConfig();

        String nome = config != null && StringUtils.hasText(config.getName()) ? config.getName() : NOME_DEFAULT;
        String path;
        if (config != null && StringUtils.hasText(config.getPath())) {
            path = config.getPath();
        } else {
            path = StringUtils.hasText(request.getContextPath()) ? request.getContextPath() : "/";
        }

        Cookie cookie = new Cookie(nome, null);
        cookie.setPath(path);
        if (config != null && StringUtils.hasText(config.getDomain())) {
            cookie.setDomain(config.getDomain());
        }
        cookie.setMaxAge(0);
        cookie.setHttpOnly(true);
        cookie.setSecure(request.isSecure() || (config != null && config.isSecure()));
        response.addCookie(cookie);
    }
}
