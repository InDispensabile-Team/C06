package indispensabile.presentation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Test di {@link RecoverPasswordServlet}.
 *
 * <p>Category Partition: metodo (GET | POST); esito control (successo, email nota o ignota |
 * ValidationException | DataAccessException). Vincolo: il messaggio di successo e' sempre generico.
 */
class RecoverPasswordServletTest extends AuthServletTestBase {

    private RecoverPasswordServlet servlet() {
        return new RecoverPasswordServlet(control);
    }

    @Test
    void get_forwardsToView() throws Exception {
        RequestDispatcher rd = dispatcher(RecoverPasswordServlet.VIEW);
        servlet().doGet(req, resp);
        verify(rd).forward(req, resp);
    }

    @ParameterizedTest
    @CsvSource({"noto@example.org", "ignoto@example.org"})
    void post_success_genericMessage(String email) throws Exception {
        params("email", email);
        RequestDispatcher rd = dispatcher(RecoverPasswordServlet.VIEW);
        servlet().doPost(req, resp);
        verify(control).requestPasswordReset(email);
        verify(req).setAttribute("success", RecoverPasswordServlet.MSG_LINK_SENT);
        verify(rd).forward(req, resp);
    }

    @Test
    void post_validationException_forwardsWithError() throws Exception {
        params("email", "x");
        doThrow(new ValidationException("email non valida")).when(control).requestPasswordReset(any());
        RequestDispatcher rd = dispatcher(RecoverPasswordServlet.VIEW);
        servlet().doPost(req, resp);
        verify(req).setAttribute("error", "email non valida");
        verify(rd).forward(req, resp);
    }

    @Test
    void post_dataAccessException_forwardsWithDbMessage() throws Exception {
        params("email", "a@b.it");
        doThrow(new DataAccessException("db")).when(control).requestPasswordReset(any());
        RequestDispatcher rd = dispatcher(RecoverPasswordServlet.VIEW);
        servlet().doPost(req, resp);
        verify(req).setAttribute("error", AuthServletBase.DB_ERROR_MESSAGE);
        verify(rd).forward(req, resp);
    }
}
