package indispensabile.presentation;

import static indispensabile.presentation.ServletSupport.safeForward;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Servlet /home: pagina iniziale dell'utente autenticato. La rotta e' protetta da {@link AuthFilter}
 * (un Guest viene reindirizzato a /login); lo user_id, se serve, e' letto solo dalla sessione.
 */
@WebServlet("/home")
public class HomeServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    static final String VIEW = "/WEB-INF/views/home.jsp";

    /**
     * @pre sessione autenticata (garantita da AuthFilter)
     * @post forward a home.jsp
     */
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) {
        safeForward(req, resp, VIEW);
    }
}
