package indispensabile.presentation;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;

/** Test di {@link HomeServlet}: GET -> forward a home.jsp (autenticazione demandata ad AuthFilter). */
class HomeServletTest {

    @Test
    void get_forwardsToHomeView() throws Exception {
        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse resp = mock(HttpServletResponse.class);
        RequestDispatcher rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher(HomeServlet.VIEW)).thenReturn(rd);
        new HomeServlet().doGet(req, resp);
        verify(rd).forward(req, resp);
    }
}
