package indispensabile.presentation;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import indispensabile.logic.ShoppingListControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.model.ShoppingListItem;
import jakarta.servlet.RequestDispatcher;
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
 * esito DB (ok | DataAccessException).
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
}
