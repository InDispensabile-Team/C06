package indispensabile.presentation;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import indispensabile.logic.ShoppingListControl;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.ShoppingListItem;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.ServletConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Test di {@link HomeServlet}: forward a home.jsp e contatore reale delle voci da acquistare.
 *
 * <p>Category Partition: sessione (assente | userId valido); lista (vuota | voci miste acquistate/da acquistare);
 * esito DB (ok | DataAccessException | ValidationException); attributo userId (assente | tipo errato | Integer);
 * controller (iniettato | nel ServletContext | attributo assente o di tipo errato | senza ServletConfig).
 */
class HomeServletTest {

    private static final int USER = 7;

    private ShoppingListControl shopping;
    private HttpServletRequest req;
    private HttpServletResponse resp;
    private RequestDispatcher rd;
    private HomeServlet servlet;

    @BeforeEach
    void setUp() {
        shopping = mock(ShoppingListControl.class);
        req = mock(HttpServletRequest.class);
        resp = mock(HttpServletResponse.class);
        rd = mock(RequestDispatcher.class);
        when(req.getRequestDispatcher(HomeServlet.VIEW)).thenReturn(rd);
        servlet = new HomeServlet(shopping);
    }

    private void authenticated() {
        HttpSession session = mock(HttpSession.class);
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(AuthFilter.SESSION_USER_ID)).thenReturn(USER);
    }

    private static ShoppingListItem item(boolean bought) {
        ShoppingListItem i = new ShoppingListItem();
        i.setBought(bought);
        return i;
    }

    @Test
    void getWithoutSessionForwardsWithoutQueryingList() throws Exception {
        servlet.doGet(req, resp);
        verifyNoInteractions(shopping);
        verify(rd).forward(req, resp);
    }

    @Test
    void getCountsOnlyItemsStillToBuy() throws Exception {
        authenticated();
        when(shopping.getActiveShoppingListItems(USER))
                .thenReturn(List.of(item(false), item(true), item(false)));
        servlet.doGet(req, resp);
        verify(req).setAttribute(HomeServlet.ATTR_SHOPPING_COUNT, 2L);
        verify(rd).forward(req, resp);
    }

    @Test
    void getWithEmptyListSetsZero() throws Exception {
        authenticated();
        when(shopping.getActiveShoppingListItems(USER)).thenReturn(List.of());
        servlet.doGet(req, resp);
        verify(req).setAttribute(HomeServlet.ATTR_SHOPPING_COUNT, 0L);
        verify(rd).forward(req, resp);
    }

    @Test
    void getOnDbErrorShowsMessageAndStillForwards() throws Exception {
        authenticated();
        when(shopping.getActiveShoppingListItems(USER)).thenThrow(new DataAccessException("dummy"));
        servlet.doGet(req, resp);
        verify(req).setAttribute(HomeServlet.ATTR_HOME_ERROR, HomeServlet.HOME_ERROR_MESSAGE);
        verify(req, never()).setAttribute(org.mockito.ArgumentMatchers.eq(HomeServlet.ATTR_SHOPPING_COUNT),
                org.mockito.ArgumentMatchers.any());
        verify(rd).forward(req, resp);
    }

    private static ShoppingListControl controllerOf(HomeServlet s) throws Exception {
        java.lang.reflect.Field f = HomeServlet.class.getDeclaredField("shoppingControl");
        f.setAccessible(true);
        return (ShoppingListControl) f.get(s);
    }

    private static ServletConfig configWith(Object contextValue) {
        ServletConfig config = mock(ServletConfig.class);
        ServletContext ctx = mock(ServletContext.class);
        when(config.getServletContext()).thenReturn(ctx);
        when(ctx.getAttribute(AppContextListener.ATTR_SHOPPING_LIST_CONTROL)).thenReturn(contextValue);
        return config;
    }

    @Test
    void getOnValidationErrorShowsMessageAndStillForwards() throws Exception {
        authenticated();
        when(shopping.getActiveShoppingListItems(USER)).thenThrow(new ValidationException("dummy"));
        servlet.doGet(req, resp);
        verify(req).setAttribute(HomeServlet.ATTR_HOME_ERROR, HomeServlet.HOME_ERROR_MESSAGE);
        verify(rd).forward(req, resp);
    }

    @Test
    void getWithSessionWithoutUserIdSkipsQuery() throws Exception {
        HttpSession session = mock(HttpSession.class);
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(AuthFilter.SESSION_USER_ID)).thenReturn(null);
        servlet.doGet(req, resp);
        verifyNoInteractions(shopping);
        verify(rd).forward(req, resp);
    }

    @Test
    void getWithNonIntegerUserIdSkipsQuery() throws Exception {
        HttpSession session = mock(HttpSession.class);
        when(req.getSession(false)).thenReturn(session);
        when(session.getAttribute(AuthFilter.SESSION_USER_ID)).thenReturn("7");
        servlet.doGet(req, resp);
        verifyNoInteractions(shopping);
        verify(req, never()).setAttribute(org.mockito.ArgumentMatchers.eq(HomeServlet.ATTR_SHOPPING_COUNT),
                org.mockito.ArgumentMatchers.any());
        verify(rd).forward(req, resp);
    }

    @Test
    void getWithNullControllerForwardsWithoutCount() throws Exception {
        authenticated();
        new HomeServlet().doGet(req, resp);
        verify(req, never()).setAttribute(org.mockito.ArgumentMatchers.eq(HomeServlet.ATTR_SHOPPING_COUNT),
                org.mockito.ArgumentMatchers.any());
        verify(rd).forward(req, resp);
    }

    @Test
    void initKeepsInjectedController() throws Exception {
        servlet.init();
        assertSame(shopping, controllerOf(servlet));
    }

    @Test
    void initResolvesControllerFromServletContext() throws Exception {
        ShoppingListControl fromCtx = mock(ShoppingListControl.class);
        HomeServlet s = new HomeServlet();
        s.init(configWith(fromCtx));
        assertSame(fromCtx, controllerOf(s));
    }

    @Test
    void initFallsBackToNewControllerWhenContextAttributeMissing() throws Exception {
        HomeServlet s = new HomeServlet();
        s.init(configWith(null));
        assertNotNull(controllerOf(s));
        assertNotSame(shopping, controllerOf(s));
    }

    @Test
    void initFallsBackToNewControllerWhenContextAttributeHasWrongType() throws Exception {
        HomeServlet s = new HomeServlet();
        s.init(configWith("not-a-controller"));
        assertNotNull(controllerOf(s));
    }

    @Test
    void initWithoutServletConfigFallsBackToNewController() throws Exception {
        HomeServlet s = new HomeServlet();
        s.init();
        assertNotNull(controllerOf(s));
    }
}
