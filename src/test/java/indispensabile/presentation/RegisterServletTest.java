package indispensabile.presentation;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import jakarta.servlet.RequestDispatcher;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Test di {@link RegisterServlet}.
 *
 * <p>Category Partition: password/conferma (uguali | diverse | password null); gdpr (true | false | assente);
 * esito control (successo | ValidationException | DataAccessException). Vincolo: mismatch o gdpr mancante
 * implicano control mai invocato.
 */
class RegisterServletTest extends AuthServletTestBase {

    private RegisterServlet servlet() {
        return new RegisterServlet(control);
    }

    @Test
    void get_forwardsToView() throws Exception {
        RequestDispatcher rd = dispatcher(RegisterServlet.VIEW);
        servlet().doGet(req, resp);
        verify(rd).forward(req, resp);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
        "Test-dummy1!, Altra-dummy2!, true, Le password non coincidono",
        "NULL, NULL, true, Le password non coincidono",
        "Test-dummy1!, Test-dummy1!, false, Devi accettare Termini e Condizioni e Privacy Policy",
        "Test-dummy1!, Test-dummy1!, NULL, Devi accettare Termini e Condizioni e Privacy Policy"})
    void post_invalidInput_forwardsWithError_controlNeverCalled(String pwd, String conf, String gdpr, String msg)
            throws Exception {
        params("password", pwd, "confirmPassword", conf, "gdpr", gdpr);
        RequestDispatcher rd = dispatcher(RegisterServlet.VIEW);
        servlet().doPost(req, resp);
        verify(req).setAttribute("error", msg);
        verify(rd).forward(req, resp);
        verify(control, never()).registerUser(any(), any(), any(), any());
    }

    @Test
    void post_success_setsFlashAndRedirectsToLogin() throws Exception {
        params("username", "dummyuser", "email", "a@b.it", "password", DUMMY_PWD,
                "confirmPassword", DUMMY_PWD, "gdpr", "true");
        when(req.getSession(true)).thenReturn(session);
        servlet().doPost(req, resp);
        verify(control).registerUser("dummyuser", "a@b.it", DUMMY_PWD, List.of());
        verify(session).setAttribute("success", RegisterServlet.MSG_REGISTERED);
        verify(resp).sendRedirect(CTX + "/login");
    }

    @Test
    void post_validationException_forwardsWithMessage() throws Exception {
        params("password", DUMMY_PWD, "confirmPassword", DUMMY_PWD, "gdpr", "true");
        when(control.registerUser(any(), any(), any(), any())).thenThrow(new ValidationException("email duplicata"));
        RequestDispatcher rd = dispatcher(RegisterServlet.VIEW);
        servlet().doPost(req, resp);
        verify(req).setAttribute("error", "email duplicata");
        verify(rd).forward(req, resp);
        verify(resp, never()).sendRedirect(any());
    }

    @Test
    void post_dataAccessException_forwardsWithDbMessage() throws Exception {
        params("password", DUMMY_PWD, "confirmPassword", DUMMY_PWD, "gdpr", "true");
        when(control.registerUser(any(), any(), any(), any())).thenThrow(new DataAccessException("db"));
        RequestDispatcher rd = dispatcher(RegisterServlet.VIEW);
        servlet().doPost(req, resp);
        verify(req).setAttribute("error", AuthServletBase.DB_ERROR_MESSAGE);
        verify(rd).forward(req, resp);
    }
}
