package indispensabile.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Smoke test di AuthFilter (RBAC Guest vs AuthUser, normalizzazione path, 401 AJAX vs redirect). */
class AuthFilterTest {

    private final AuthFilter filter = new AuthFilter();

    private static HttpSession stubSession(Map<String, Object> attrs) {
        return (HttpSession) Proxy.newProxyInstance(
                HttpSession.class.getClassLoader(),
                new Class<?>[]{HttpSession.class},
                (proxy, method, args) -> {
                    if ("getAttribute".equals(method.getName())) {
                        return attrs.get(args[0]);
                    }
                    return null;
                });
    }

    private static HttpServletRequest stubRequest(
            String uri, String ctx, HttpSession session, Map<String, String> headers, AtomicBoolean createCalled) {
        return (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getRequestURI":
                            return uri;
                        case "getContextPath":
                            return ctx;
                        case "getSession":
                            if (args == null || args.length == 0 || Boolean.TRUE.equals(args[0])) {
                                createCalled.set(true);
                            }
                            return session;
                        case "getHeader":
                            return headers.get(args[0]);
                        default:
                            return null;
                    }
                });
    }

    private static HttpServletResponse stubResponse(
            AtomicReference<String> redirectTarget, AtomicInteger errorCode) {
        return (HttpServletResponse) Proxy.newProxyInstance(
                HttpServletResponse.class.getClassLoader(),
                new Class<?>[]{HttpServletResponse.class},
                (proxy, method, args) -> {
                    if ("sendRedirect".equals(method.getName())) {
                        redirectTarget.set((String) args[0]);
                    } else if ("sendError".equals(method.getName())) {
                        errorCode.set((Integer) args[0]);
                    }
                    return null;
                });
    }

    private static ServletRequest nonHttpRequest() {
        return (ServletRequest) Proxy.newProxyInstance(
                ServletRequest.class.getClassLoader(),
                new Class<?>[]{ServletRequest.class},
                (p, m, a) -> null);
    }

    private static ServletResponse nonHttpResponse() {
        return (ServletResponse) Proxy.newProxyInstance(
                ServletResponse.class.getClassLoader(),
                new Class<?>[]{ServletResponse.class},
                (p, m, a) -> null);
    }

    @Test
    void nonHttpRequestsPassThrough() throws Exception {
        AtomicBoolean passed = new AtomicBoolean(false);
        FilterChain chain = (r, s) -> passed.set(true);

        filter.doFilter(nonHttpRequest(), nonHttpResponse(), chain);
        assertTrue(passed.get());

        passed.set(false);
        HttpServletRequest httpReq = stubRequest("/pantry", "", null, Map.of(), new AtomicBoolean());
        filter.doFilter(httpReq, nonHttpResponse(), chain);
        assertTrue(passed.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/login", "/register", "/recover-password", "/reset-password", "/error",
            "/assets/logo.png", "/css/style.css", "/js/app.js", "/img/bg.jpg",
            "/LOGIN", "/app/login;jsessionid=ABC123"
    })
    void publicPathsAllowedWithoutSession(String rawUri) throws Exception {
        String ctx = rawUri.startsWith("/app/") ? "/app" : "";
        AtomicBoolean passed = new AtomicBoolean(false);
        AtomicBoolean createCalled = new AtomicBoolean(false);
        AtomicReference<String> redirect = new AtomicReference<>();
        AtomicInteger error = new AtomicInteger();

        filter.doFilter(
                stubRequest(rawUri, ctx, null, Map.of(), createCalled),
                stubResponse(redirect, error),
                (r, s) -> passed.set(true));

        assertTrue(passed.get());
        assertFalse(createCalled.get());
        assertNull(redirect.get());
        assertEquals(0, error.get());
    }

    @Test
    void protectedPathRedirectsGuestToLoginWithoutCreatingSession() throws Exception {
        AtomicBoolean passed = new AtomicBoolean(false);
        AtomicBoolean createCalled = new AtomicBoolean(false);
        AtomicReference<String> redirect = new AtomicReference<>();
        AtomicInteger error = new AtomicInteger();

        filter.doFilter(
                stubRequest("/indispensabile/pantry", "/indispensabile", null, Map.of(), createCalled),
                stubResponse(redirect, error),
                (r, s) -> passed.set(true));

        assertFalse(passed.get());
        assertFalse(createCalled.get());
        assertEquals("/indispensabile/login", redirect.get());
        assertEquals(0, error.get());
    }

    @Test
    void protectedPathWithSessionMissingUserIdRedirects() throws Exception {
        AtomicBoolean passed = new AtomicBoolean(false);
        AtomicReference<String> redirect = new AtomicReference<>();
        HttpSession emptySession = stubSession(new HashMap<>());

        filter.doFilter(
                stubRequest("/pantry", "", emptySession, Map.of(), new AtomicBoolean()),
                stubResponse(redirect, new AtomicInteger()),
                (r, s) -> passed.set(true));

        assertFalse(passed.get());
        assertEquals("/login", redirect.get());
    }

    @Test
    void protectedPathWithAuthenticatedSessionPassesThrough() throws Exception {
        AtomicBoolean passed = new AtomicBoolean(false);
        HttpSession authSession = stubSession(Map.of(AuthFilter.SESSION_USER_ID, 42));

        filter.doFilter(
                stubRequest("/pantry", "", authSession, Map.of(), new AtomicBoolean()),
                stubResponse(new AtomicReference<>(), new AtomicInteger()),
                (r, s) -> passed.set(true));

        assertTrue(passed.get());
    }

    @Test
    void protectedAjaxAndJsonRequestsReturn401() throws Exception {
        AtomicInteger errorAjax = new AtomicInteger();
        filter.doFilter(
                stubRequest("/pantry", "", null, Map.of("X-Requested-With", "XMLHttpRequest"), new AtomicBoolean()),
                stubResponse(new AtomicReference<>(), errorAjax),
                (r, s) -> { });
        assertEquals(HttpServletResponse.SC_UNAUTHORIZED, errorAjax.get());

        AtomicInteger errorJson = new AtomicInteger();
        filter.doFilter(
                stubRequest("/pantry", "", null, Map.of("Accept", "Application/JSON; charset=utf-8"), new AtomicBoolean()),
                stubResponse(new AtomicReference<>(), errorJson),
                (r, s) -> { });
        assertEquals(HttpServletResponse.SC_UNAUTHORIZED, errorJson.get());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/../etc/passwd", "/pantry/%ZZ", "/pantry/%00.png"})
    void invalidPathsAreBlockedEvenWithAuthenticatedSession(String badUri) throws Exception {
        AtomicBoolean passed = new AtomicBoolean(false);
        AtomicReference<String> redirect = new AtomicReference<>();
        HttpSession authSession = stubSession(Map.of(AuthFilter.SESSION_USER_ID, 1));

        filter.doFilter(
                stubRequest(badUri, "", authSession, Map.of(), new AtomicBoolean()),
                stubResponse(redirect, new AtomicInteger()),
                (r, s) -> passed.set(true));

        assertFalse(passed.get());
        assertEquals("/login", redirect.get());
    }

    @Test
    void isPublicPathEdgeCases() {
        assertFalse(AuthFilter.isPublicPath(null));
        assertFalse(AuthFilter.isPublicPath("/assets2/file.png"));
        assertFalse(AuthFilter.isPublicPath("/login/extra"));
        assertFalse(AuthFilter.isPublicPath("/pantry"));
        assertTrue(AuthFilter.isPublicPath("/reset-password"));
        assertTrue(AuthFilter.isPublicPath("/css/main.css"));
    }

    @ParameterizedTest
    @CsvSource({
            "/app/pantry/../login, /app, /login",
            "//./CSS\\App.css, '', /css/app.css",
            "login, '', /login",
            "/a+b, /other, /a+b",
            "/login;jsessionid=999, , /login"
    })
    void normalizePathValidCases(String uri, String ctx, String expected) {
        assertEquals(expected, AuthFilter.normalizePath(uri, ctx));
    }

    @Test
    void normalizePathNullAndInvalidCases() {
        assertNull(AuthFilter.normalizePath(null, ""));
        assertNull(AuthFilter.normalizePath("/../secret", ""));
        assertNull(AuthFilter.normalizePath("/bad%2", ""));
        assertNull(AuthFilter.normalizePath("/null%00byte", ""));
    }

    @Test
    void isAjaxRequestCases() {
        assertTrue(AuthFilter.isAjaxRequest("XMLHttpRequest", null));
        assertTrue(AuthFilter.isAjaxRequest("   ", "application/json"));
        assertFalse(AuthFilter.isAjaxRequest(null, "text/html"));
        assertFalse(AuthFilter.isAjaxRequest("", null));
    }
}
