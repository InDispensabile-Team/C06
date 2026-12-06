package indispensabile.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import indispensabile.logic.MealPlanControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Meal;
import indispensabile.model.WeeklyMenu;
import jakarta.servlet.AsyncContext;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * Test di {@link MealPlanServlet} con Mockito.
 *
 * <p>Category Partition:
 * <ul>
 *   <li>Sessione: assente | userId valido (il parametro "userId" in request va ignorato).</li>
 *   <li>Metodo/azione: GET | POST generate (sync/async) | POST consume | azione sconosciuta.</li>
 *   <li>Esito Control: successo | ValidationException | DataAccessException | fallimento asincrono.</li>
 *   <li>Parametri consume: mealId valido/non numerico; dosi valide/non numeriche.</li>
 * </ul>
 */
class MealPlanServletTest {

    private static final String CTX = "/app";
    private static final int USER = 7;

    private MealPlanControl control;
    private HttpServletRequest req;
    private HttpServletResponse resp;
    private HttpSession session;
    private MealPlanServlet servlet;

    @BeforeEach
    void setUp() {
        control = mock(MealPlanControl.class);
        req = mock(HttpServletRequest.class);
        resp = mock(HttpServletResponse.class);
        session = mock(HttpSession.class);
        when(req.getContextPath()).thenReturn(CTX);
        servlet = new MealPlanServlet(control);
    }

    private void authenticated() {
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(AuthFilter.SESSION_USER_ID)).thenReturn(USER);
    }

    @Test
    void unauthenticatedGetAndPostRedirectToLogin() throws Exception {
        servlet.doGet(req, resp);
        servlet.doPost(req, resp);
        verify(resp, org.mockito.Mockito.times(2)).sendRedirect(CTX + "/login");
        verifyNoInteractions(control);
    }

    @Test
    void getForwardsWithMenuAndDiets() throws Exception {
        authenticated();
        WeeklyMenu menu = new WeeklyMenu();
        menu.setDietPreference("VEGAN");
        when(control.getActiveWeeklyMenu(USER)).thenReturn(Optional.of(menu));
        when(control.getDietStyleCodes()).thenReturn(List.of("OMNIVORE", "VEGAN"));
        when(control.getProfileDiet(USER)).thenReturn("OMNIVORE");
        when(control.getPantryItemCount(USER)).thenReturn(1);
        RequestDispatcher rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher(MealPlanServlet.VIEW)).thenReturn(rd);
        servlet.doGet(req, resp);
        verify(req).setAttribute(MealPlanServlet.ATTR_MENU, menu);
        verify(req).setAttribute(MealPlanServlet.ATTR_DIETS, List.of("OMNIVORE", "VEGAN"));
        verify(req).setAttribute(MealPlanServlet.ATTR_CURRENT_DIET, "VEGAN");
        verify(req).setAttribute(MealPlanServlet.ATTR_PANTRY_COUNT, 1);
        verify(rd).forward(req, resp);
    }

    @Test
    void getPreselectsDietOfActiveMenuOverProfile() throws Exception {
        authenticated();
        WeeklyMenu menu = new WeeklyMenu();
        menu.setDietPreference("VEGAN");
        when(control.getActiveWeeklyMenu(USER)).thenReturn(Optional.of(menu));
        when(control.getDietStyleCodes()).thenReturn(List.of("OMNIVORE", "VEGAN"));
        when(control.getProfileDiet(USER)).thenReturn("OMNIVORE");
        when(req.getRequestDispatcher(MealPlanServlet.VIEW)).thenReturn(mock(RequestDispatcher.class));
        servlet.doGet(req, resp);
        verify(req).setAttribute(MealPlanServlet.ATTR_CURRENT_DIET, "VEGAN");
    }

    @Test
    void getFallsBackToProfileDietWithoutActiveMenu() {
        authenticated();
        when(control.getActiveWeeklyMenu(USER)).thenReturn(Optional.empty());
        when(control.getDietStyleCodes()).thenReturn(List.of("OMNIVORE", "VEGAN"));
        when(control.getProfileDiet(USER)).thenReturn("VEGAN");
        when(req.getRequestDispatcher(MealPlanServlet.VIEW)).thenReturn(mock(RequestDispatcher.class));
        servlet.doGet(req, resp);
        verify(req).setAttribute(MealPlanServlet.ATTR_CURRENT_DIET, "VEGAN");
    }

    @Test
    void getShowsErrorsFromControl() {
        authenticated();
        when(control.getActiveWeeklyMenu(USER)).thenThrow(new DataAccessException("x"));
        when(req.getRequestDispatcher(MealPlanServlet.VIEW)).thenReturn(mock(RequestDispatcher.class));
        servlet.doGet(req, resp);
        verify(req).setAttribute(MealPlanServlet.ATTR_FLASH_ERROR, ServletSupport.DB_ERROR_MESSAGE);
        doThrow(new ValidationException("bad")).when(control).getActiveWeeklyMenu(USER);
        servlet.doGet(req, resp);
        verify(req).setAttribute(MealPlanServlet.ATTR_FLASH_ERROR, "bad");
    }

    @Test
    void generateSyncUsesSessionUserAndIgnoresRequestUserId() throws Exception {
        authenticated();
        when(req.getPathInfo()).thenReturn("/generate");
        when(req.getParameter("userId")).thenReturn("999");
        when(req.getParameter("dietPreference")).thenReturn("VEGAN");
        when(req.getParameter("temporaryExclusions")).thenReturn("noci");
        when(control.generateWeeklyPlan(USER, "VEGAN", "noci"))
                .thenReturn(CompletableFuture.completedFuture(new WeeklyMenu()));
        servlet.doPost(req, resp);
        verify(session).setAttribute(MealPlanServlet.ATTR_FLASH_SUCCESS, "Piano alimentare generato");
        verify(resp).sendRedirect(CTX + "/meal-plan");
    }

    @Test
    void generateSyncMapsFailures() throws Exception {
        authenticated();
        when(req.getParameter("action")).thenReturn("generate");
        when(control.generateWeeklyPlan(eq(USER), any(), any()))
                .thenReturn(CompletableFuture.failedFuture(new ValidationException("allergeni")))
                .thenReturn(CompletableFuture.failedFuture(new DataAccessException("timeout")));
        servlet.doPost(req, resp);
        verify(session).setAttribute(MealPlanServlet.ATTR_FLASH_ERROR, "allergeni");
        servlet.doPost(req, resp);
        verify(session).setAttribute(MealPlanServlet.ATTR_FLASH_ERROR, MealPlanServlet.GENERATE_ERROR_MESSAGE);
    }

    @Test
    void generateSyncValidationThrownImmediately() throws Exception {
        authenticated();
        when(req.getPathInfo()).thenReturn("/generate");
        when(control.generateWeeklyPlan(eq(USER), any(), any())).thenThrow(new ValidationException("diet"));
        servlet.doPost(req, resp);
        verify(session).setAttribute(MealPlanServlet.ATTR_FLASH_ERROR, "diet");
        verify(resp).sendRedirect(CTX + "/meal-plan");
    }

    @Test
    void generateAsyncStartsAsyncAndCompletesOnFuture() throws Exception {
        authenticated();
        when(req.getPathInfo()).thenReturn("/generate");
        when(req.isAsyncSupported()).thenReturn(true);
        AsyncContext async = mock(AsyncContext.class);
        when(req.startAsync()).thenReturn(async);
        CompletableFuture<WeeklyMenu> future = new CompletableFuture<>();
        when(control.generateWeeklyPlan(eq(USER), any(), any())).thenReturn(future);
        servlet.doPost(req, resp);
        verify(async).setTimeout(MealPlanServlet.ASYNC_TIMEOUT_MS);
        verify(resp, never()).sendRedirect(any());
        future.complete(new WeeklyMenu());
        verify(session).setAttribute(MealPlanServlet.ATTR_FLASH_SUCCESS, "Piano alimentare generato");
        verify(resp).sendRedirect(CTX + "/meal-plan");
        verify(async).complete();
    }

    @Test
    void generateAsyncFailureStoresErrorAndSurvivesCompletedContext() throws Exception {
        authenticated();
        when(req.getPathInfo()).thenReturn("/generate");
        when(req.isAsyncSupported()).thenReturn(true);
        AsyncContext async = mock(AsyncContext.class);
        doThrow(new IllegalStateException()).when(async).complete();
        when(req.startAsync()).thenReturn(async);
        CompletableFuture<WeeklyMenu> future = new CompletableFuture<>();
        when(control.generateWeeklyPlan(eq(USER), any(), any())).thenReturn(future);
        servlet.doPost(req, resp);
        future.completeExceptionally(new DataAccessException("boom"));
        verify(session).setAttribute(MealPlanServlet.ATTR_FLASH_ERROR, MealPlanServlet.GENERATE_ERROR_MESSAGE);
    }

    @Test
    void consumePassesDosesFromParameters() throws Exception {
        authenticated();
        when(req.getPathInfo()).thenReturn("/consume");
        when(req.getParameter("mealId")).thenReturn("5");
        when(req.getParameterMap()).thenReturn(Map.of(
                "mealId", new String[] {"5"},
                "dose_11", new String[] {"1,5"},
                "dose_12", new String[] {""}));
        servlet.doPost(req, resp);
        ArgumentCaptor<Meal> meal = ArgumentCaptor.forClass(Meal.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<Integer, Double>> doses = ArgumentCaptor.forClass(Map.class);
        verify(control).recordMealConsumption(eq(USER), meal.capture(), doses.capture());
        assertEquals(5, meal.getValue().getId());
        assertEquals(Map.of(11, 1.5), doses.getValue());
        verify(session).setAttribute(MealPlanServlet.ATTR_FLASH_SUCCESS, "Pasto registrato come consumato");
        verify(resp).sendRedirect(CTX + "/meal-plan");
    }

    @Test
    void consumeMapsErrorsAndRejectsBadNumbers() throws Exception {
        authenticated();
        when(req.getPathInfo()).thenReturn("/consume");
        when(req.getParameter("mealId")).thenReturn("abc");
        servlet.doPost(req, resp);
        verify(session).setAttribute(MealPlanServlet.ATTR_FLASH_ERROR, "Pasto non valido");
        verify(control, never()).recordMealConsumption(anyInt(), any(), any());

        when(req.getParameter("mealId")).thenReturn("5");
        when(req.getParameterMap()).thenReturn(Map.of("dose_11", new String[] {"x"}));
        servlet.doPost(req, resp);
        verify(session).setAttribute(MealPlanServlet.ATTR_FLASH_ERROR, MealPlanControl.INVALID_DOSE_MESSAGE);

        when(req.getParameterMap()).thenReturn(Map.of());
        doThrow(new DataAccessException("sql")).when(control).recordMealConsumption(eq(USER), any(), any());
        servlet.doPost(req, resp);
        verify(session).setAttribute(MealPlanServlet.ATTR_FLASH_ERROR, MealPlanControl.DB_ERROR_MESSAGE);
        doThrow(new ValidationException("gia")).when(control).recordMealConsumption(eq(USER), any(), any());
        servlet.doPost(req, resp);
        verify(session).setAttribute(MealPlanServlet.ATTR_FLASH_ERROR, "gia");
    }

    @Test
    void unknownActionIsRejected() throws Exception {
        authenticated();
        when(req.getPathInfo()).thenReturn(null);
        when(req.getParameter("action")).thenReturn(null);
        servlet.doPost(req, resp);
        verify(session).setAttribute(MealPlanServlet.ATTR_FLASH_ERROR, "Azione non valida");
        verify(resp).sendRedirect(CTX + "/meal-plan");
        verifyNoInteractions(control);
    }
}
