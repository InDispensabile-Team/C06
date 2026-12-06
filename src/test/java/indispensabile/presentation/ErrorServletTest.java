package indispensabile.presentation;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Test di {@link ErrorServlet}.
 * Category Partition: metodo {GET, POST}; status_code {assente, 404, 500, fuori range (200)}.
 * Il messaggio e' sempre generico (404 -> "Pagina non trovata").
 */
class ErrorServletTest {

    private HttpServletRequest req;
    private HttpServletResponse resp;
    private RequestDispatcher rd;

    @BeforeEach
    void setUp() {
        req = mock(HttpServletRequest.class);
        resp = mock(HttpServletResponse.class);
        rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher(ErrorServlet.VIEW)).thenReturn(rd);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NIL", value = {
        "GET,404,404,Pagina non trovata", "POST,404,404,Pagina non trovata",
        "GET,500,500,Si e' verificato un errore: riprovare piu' tardi",
        "POST,500,500,Si e' verificato un errore: riprovare piu' tardi",
        "GET,NIL,NIL,Si e' verificato un errore: riprovare piu' tardi",
        "GET,200,NIL,Si e' verificato un errore: riprovare piu' tardi"
    })
    void forwardsWithGenericMessage(String method, Integer code, Integer expectedStatus, String message)
            throws Exception {
        when(req.getAttribute("jakarta.servlet.error.status_code")).thenReturn(code);
        ErrorServlet s = new ErrorServlet();
        if ("GET".equals(method)) {
            s.doGet(req, resp);
        } else {
            s.doPost(req, resp);
        }
        if (expectedStatus == null) {
            verify(resp, never()).setStatus(anyInt());
        } else {
            verify(resp).setStatus(expectedStatus);
        }
        verify(req).setAttribute("error", message);
        verify(rd).forward(req, resp);
    }
}
