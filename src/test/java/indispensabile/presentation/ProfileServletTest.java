package indispensabile.presentation;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import indispensabile.logic.exception.AuthenticationException;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Allergen;
import indispensabile.model.User;
import jakarta.servlet.RequestDispatcher;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Test di {@link ProfileServlet}.
 *
 * <p>Category Partition: sessione (assente | senza userId | valida); metodo (GET | POST); azione (updateDiet |
 * setExclusions con/senza allergeni | sconosciuta | null); esito control (successo | ValidationException |
 * DataAccessException); completeOnboarding (AJAX: X-Requested-With | Accept json | nessuno; esito ok | errore).
 * Vincolo: senza sessione control mai invocato.
 */
class ProfileServletTest extends AuthServletTestBase {

    private ProfileServlet servlet() {
        return new ProfileServlet(control);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST"})
    void noSession_redirectsToLogin(String method) throws Exception {
        when(req.getSession(false)).thenReturn(null);
        if ("GET".equals(method)) {
            servlet().doGet(req, resp);
        } else {
            servlet().doPost(req, resp);
        }
        verify(resp).sendRedirect(CTX + "/login");
        verifyNoInteractions(control);
    }

    @Test
    void get_sessionWithoutUserId_redirectsToLogin() throws Exception {
        when(req.getSession(false)).thenReturn(session);
        servlet().doGet(req, resp);
        verify(resp).sendRedirect(CTX + "/login");
        verifyNoInteractions(control);
    }

    @Test
    void get_authenticated_forwardsWithAttributes() throws Exception {
        authenticated();
        List<Allergen> allergens = List.of(org.mockito.Mockito.mock(Allergen.class));
        List<String> diets = List.of("MEDITERRANEAN");
        when(control.getUserAllergens(SESSION_USER)).thenReturn(allergens);
        when(control.getDietStyleCodes()).thenReturn(diets);
        User profile = new User();
        profile.setDietPreference("VEGAN");
        profile.setTemporaryExclusions("funghi");
        when(control.getDietaryProfile(SESSION_USER)).thenReturn(profile);
        when(session.getAttribute("error")).thenReturn("flash");
        RequestDispatcher rd = dispatcher(ProfileServlet.VIEW);
        servlet().doGet(req, resp);
        verify(req).setAttribute("allergens", allergens);
        verify(req).setAttribute("dietStyles", diets);
        verify(req).setAttribute("currentDiet", "VEGAN");
        verify(req).setAttribute("temporaryExclusions", "funghi");
        verify(req).setAttribute("error", "flash");
        verify(rd).forward(req, resp);
    }

    @Test
    void get_nullExclusions_exposedAsEmptyString() throws Exception {
        authenticated();
        when(control.getUserAllergens(SESSION_USER)).thenReturn(List.of());
        when(control.getDietaryProfile(SESSION_USER)).thenReturn(new User());
        RequestDispatcher rd = dispatcher(ProfileServlet.VIEW);
        servlet().doGet(req, resp);
        verify(req).setAttribute("temporaryExclusions", "");
        verify(req).setAttribute("currentDiet", "OMNIVORE");
        verify(rd).forward(req, resp);
    }

    @Test
    void get_profileNotFound_setsError() throws Exception {
        authenticated();
        when(control.getDietaryProfile(SESSION_USER)).thenThrow(new AuthenticationException("Utente non trovato"));
        RequestDispatcher rd = dispatcher(ProfileServlet.VIEW);
        servlet().doGet(req, resp);
        verify(req).setAttribute("error", "Utente non trovato");
        verify(rd).forward(req, resp);
    }

    @Test
    void post_completeOnboarding_nonAjax_redirectsPrg() throws Exception {
        authenticated();
        params("action", "completeOnboarding");
        servlet().doPost(req, resp);
        verify(control).completeOnboarding(SESSION_USER);
        verify(session).setAttribute("onboardingCompleted", Boolean.TRUE);
        verify(resp).sendRedirect(CTX + "/profile");
        verify(resp, never()).setStatus(204);
    }

    @ParameterizedTest
    @CsvSource({"X-Requested-With,XMLHttpRequest", "Accept,application/json"})
    void post_completeOnboarding_ajax_returns204(String header, String value) throws Exception {
        authenticated();
        params("action", "completeOnboarding");
        when(req.getHeader(header)).thenReturn(value);
        servlet().doPost(req, resp);
        verify(control).completeOnboarding(SESSION_USER);
        verify(session).setAttribute("onboardingCompleted", Boolean.TRUE);
        verify(resp).setStatus(204);
        verify(resp, never()).sendRedirect(any());
    }

    @Test
    void post_completeOnboarding_dbError_ajax_returns500() throws Exception {
        authenticated();
        params("action", "completeOnboarding");
        when(req.getHeader("X-Requested-With")).thenReturn("XMLHttpRequest");
        doThrow(new DataAccessException("db")).when(control).completeOnboarding(anyInt());
        servlet().doPost(req, resp);
        verify(resp).setStatus(500);
        verify(session, never()).setAttribute("onboardingCompleted", Boolean.TRUE);
    }

    @Test
    void post_completeOnboarding_validationError_nonAjax_flashesAndRedirects() throws Exception {
        authenticated();
        params("action", "completeOnboarding");
        doThrow(new ValidationException("Utente non valido")).when(control).completeOnboarding(anyInt());
        servlet().doPost(req, resp);
        verify(session).setAttribute("error", "Utente non valido");
        verify(resp).sendRedirect(CTX + "/profile");
    }

    static Stream<Arguments> getFailures() {
        return Stream.of(
                Arguments.of(new ValidationException("utente non trovato"), "utente non trovato"),
                Arguments.of(new DataAccessException("db"), AuthServletBase.DB_ERROR_MESSAGE));
    }

    @ParameterizedTest
    @MethodSource("getFailures")
    void get_controlFailure_setsErrorAndForwards(RuntimeException ex, String expected) throws Exception {
        authenticated();
        when(control.getUserAllergens(anyInt())).thenThrow(ex);
        RequestDispatcher rd = dispatcher(ProfileServlet.VIEW);
        servlet().doGet(req, resp);
        verify(req).setAttribute("error", expected);
        verify(rd).forward(req, resp);
    }

    @Test
    void post_updateDiet_success() throws Exception {
        authenticated();
        params("action", "updateDiet", "dietPreference", "MEDITERRANEAN");
        servlet().doPost(req, resp);
        verify(control).updateDietPreference(SESSION_USER, "MEDITERRANEAN");
        verify(session).setAttribute("success", ProfileServlet.MSG_DIET_UPDATED);
        verify(resp).sendRedirect(CTX + "/profile");
    }

    @Test
    void post_setExclusions_withValues() throws Exception {
        authenticated();
        params("action", "setExclusions", "temporaryExclusions", "funghi");
        when(req.getParameterValues("allergens")).thenReturn(new String[] {"GLUTEN", "MILK"});
        servlet().doPost(req, resp);
        verify(control).setExclusions(SESSION_USER, List.of("GLUTEN", "MILK"), "funghi");
        verify(session).setAttribute("success", ProfileServlet.MSG_EXCLUSIONS_UPDATED);
        verify(resp).sendRedirect(CTX + "/profile");
    }

    @Test
    void post_setExclusions_nullValues_usesDefaults() throws Exception {
        authenticated();
        params("action", "setExclusions");
        servlet().doPost(req, resp);
        verify(control).setExclusions(SESSION_USER, List.of(), "");
        verify(session).setAttribute("success", ProfileServlet.MSG_EXCLUSIONS_UPDATED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"boh", ""})
    void post_unknownAction_flashesInvalidAction(String action) throws Exception {
        authenticated();
        params("action", action);
        servlet().doPost(req, resp);
        verify(session).setAttribute("error", ProfileServlet.MSG_INVALID_ACTION);
        verify(resp).sendRedirect(CTX + "/profile");
        verify(control, never()).updateDietPreference(anyInt(), anyString());
        verify(control, never()).setExclusions(anyInt(), anyList(), anyString());
    }

    @Test
    void post_nullAction_flashesInvalidAction() throws Exception {
        authenticated();
        servlet().doPost(req, resp);
        verify(session).setAttribute("error", ProfileServlet.MSG_INVALID_ACTION);
        verify(resp).sendRedirect(CTX + "/profile");
    }

    static Stream<Arguments> postFailures() {
        return Stream.of(
                Arguments.of(new ValidationException("stile non valido"), "stile non valido"),
                Arguments.of(new DataAccessException("db"), AuthServletBase.DB_ERROR_MESSAGE));
    }

    @ParameterizedTest
    @MethodSource("postFailures")
    void post_controlFailure_flashesErrorAndRedirects(RuntimeException ex, String expected) throws Exception {
        authenticated();
        params("action", "updateDiet", "dietPreference", "X");
        doThrow(ex).when(control).updateDietPreference(anyInt(), any());
        servlet().doPost(req, resp);
        verify(session).setAttribute("error", expected);
        verify(session, never()).setAttribute("success", ProfileServlet.MSG_DIET_UPDATED);
        verify(resp).sendRedirect(CTX + "/profile");
    }

    @Test
    void init_keepsInjectedControl() throws Exception {
        ProfileServlet s = servlet();
        s.init();
        assertSame(control, s.control);
    }
}
