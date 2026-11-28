package indispensabile.presentation;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Filtro RBAC: UserNonAutenticato (Guest) accede solo a /login, /register, /recover-password,
 * /reset-password (link di reset, RF_GPR_06), alla pagina di errore e alle risorse statiche. Ogni altra rotta richiede una sessione
 * esistente (mai creata dal filtro) con l'attributo {@link #SESSION_USER_ID}.
 * Rotte: docs/Product/1_RAD/Artifacts/NavigationalPath/md/NavigationalPath.md.
 */
@WebFilter("/*")
public class AuthFilter implements Filter {

    /** Attributo di sessione (Integer) con lo user_id dell'utente autenticato. */
    public static final String SESSION_USER_ID = "userId";

    public static final String LOGIN_PATH = "/login";
    public static final String REGISTER_PATH = "/register";
    public static final String RECOVER_PASSWORD_PATH = "/recover-password";
    public static final String RESET_PASSWORD_PATH = "/reset-password";
    public static final String ERROR_PATH = "/error";

    /** Rotte pubbliche con corrispondenza esatta. */
    public static final Set<String> PUBLIC_PATHS =
            Set.of(LOGIN_PATH, REGISTER_PATH, RECOVER_PASSWORD_PATH, RESET_PASSWORD_PATH, ERROR_PATH);

    /** Prefissi di risorse statiche pubbliche (corrispondenza per segmento intero). */
    public static final List<String> PUBLIC_STATIC_PREFIXES =
            List.of("/assets", "/css", "/js", "/img");

    /**
     * @pre request e response sono richieste HTTP
     * @post la catena prosegue solo se la rotta e' pubblica o la sessione e' autenticata;
     *       altrimenti redirect a login (401 per richieste AJAX/JSON)
     * @throws IOException errore di I/O
     * @throws ServletException errore della catena
     */
    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        if (!(req instanceof HttpServletRequest) || !(res instanceof HttpServletResponse)) {
            chain.doFilter(req, res);
            return;
        }
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;

        String path = normalizePath(request.getRequestURI(), request.getContextPath());
        if (path != null && isPublicPath(path)) {
            chain.doFilter(req, res);
            return;
        }
        HttpSession session = request.getSession(false);
        if (path != null && session != null && session.getAttribute(SESSION_USER_ID) != null) {
            chain.doFilter(req, res);
            return;
        }
        if (isAjaxRequest(request.getHeader("X-Requested-With"), request.getHeader("Accept"))) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
        } else {
            response.sendRedirect(request.getContextPath() + LOGIN_PATH);
        }
    }

    /**
     * @pre path normalizzato (vedi {@link #normalizePath})
     * @post true se la rotta e' accessibile a un Guest
     * @param path path normalizzato, non null
     * @return true se pubblica
     */
    static boolean isPublicPath(String path) {
        if (path == null) {
            return false;
        }
        if (PUBLIC_PATHS.contains(path)) {
            return true;
        }
        for (String prefix : PUBLIC_STATIC_PREFIXES) {
            if (path.startsWith(prefix + "/")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Normalizza il path: rimuove parametri ";...", context path, decodifica percent-encoding,
     * converte backslash, collassa "//", risolve "." e "..", minuscolo, senza slash finale.
     *
     * @pre nessuna
     * @post risultato inizia con "/" oppure e' null se il path non e' valido
     *       (decodifica errata, caratteri nulli, ".." oltre la radice)
     * @param requestUri URI grezzo della richiesta
     * @param contextPath context path (puo' essere vuoto o null)
     * @return path normalizzato o null se sospetto
     */
    static String normalizePath(String requestUri, String contextPath) {
        if (requestUri == null) {
            return null;
        }
        String uri = requestUri;
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        // Rimuove i path parameters (;jsessionid=...) per ciascun segmento.
        StringBuilder noParams = new StringBuilder();
        for (String seg : uri.split("/", -1)) {
            int semi = seg.indexOf(';');
            if (noParams.length() > 0 || !seg.isEmpty() || uri.startsWith("/")) {
                noParams.append('/');
            }
            noParams.append(semi >= 0 ? seg.substring(0, semi) : seg);
        }
        String decoded;
        try {
            decoded = URLDecoder.decode(noParams.toString().replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (decoded.indexOf('\0') >= 0) {
            return null;
        }
        decoded = decoded.replace('\\', '/').toLowerCase(Locale.ROOT);
        Deque<String> stack = new ArrayDeque<>();
        for (String seg : decoded.split("/")) {
            if (seg.isEmpty() || ".".equals(seg)) {
                continue;
            }
            if ("..".equals(seg)) {
                if (stack.isEmpty()) {
                    return null;
                }
                stack.removeLast();
            } else {
                stack.addLast(seg);
            }
        }
        return "/" + String.join("/", stack);
    }

    /**
     * @pre nessuna
     * @post true se la richiesta e' AJAX (X-Requested-With) o accetta application/json
     * @param xRequestedWith valore header X-Requested-With (nullable)
     * @param accept valore header Accept (nullable)
     * @return true se AJAX/JSON
     */
    static boolean isAjaxRequest(String xRequestedWith, String accept) {
        if (xRequestedWith != null && !xRequestedWith.isBlank()) {
            return true;
        }
        return accept != null && accept.toLowerCase(Locale.ROOT).contains("application/json");
    }
}
