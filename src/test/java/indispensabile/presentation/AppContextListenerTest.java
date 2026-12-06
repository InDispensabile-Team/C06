package indispensabile.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import indispensabile.logic.AIPlanningFacade;
import indispensabile.logic.DefaultAIEngine;
import indispensabile.logic.GeminiAIEngine;
import indispensabile.logic.AuthProfileControl;
import indispensabile.logic.EconomicControl;
import indispensabile.logic.MealPlanControl;
import indispensabile.logic.Observer;
import indispensabile.logic.PantryControl;
import indispensabile.logic.ShoppingListControl;
import indispensabile.logic.Subject;
import indispensabile.persistence.InDispensabileDAO;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletContextEvent;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class AppContextListenerTest {

    private ServletContext ctx;
    private ServletContextEvent event;
    private final Map<String, Object> attrs = new HashMap<>();

    @BeforeEach
    void setUp() {
        ctx = mock(ServletContext.class);
        event = mock(ServletContextEvent.class);
        when(event.getServletContext()).thenReturn(ctx);
        org.mockito.Mockito.doAnswer(i -> attrs.put(i.getArgument(0), i.getArgument(1)))
                .when(ctx).setAttribute(any(), any());
        org.mockito.Mockito.doAnswer(i -> attrs.remove((String) i.getArgument(0)))
                .when(ctx).removeAttribute(any());
    }

    @Test
    void contextInitializedExposesAllAttributes() {
        new AppContextListener().contextInitialized(event);

        ArgumentCaptor<String> names = ArgumentCaptor.forClass(String.class);
        verify(ctx, org.mockito.Mockito.times(7)).setAttribute(names.capture(), any());
        assertEquals(7, names.getAllValues().stream().distinct().count());
        assertInstanceOf(InDispensabileDAO.class, attrs.get(AppContextListener.ATTR_DAO));
        assertInstanceOf(AuthProfileControl.class, attrs.get(AppContextListener.ATTR_AUTH_PROFILE_CONTROL));
        assertInstanceOf(PantryControl.class, attrs.get(AppContextListener.ATTR_PANTRY_CONTROL));
        assertInstanceOf(ShoppingListControl.class, attrs.get(AppContextListener.ATTR_SHOPPING_LIST_CONTROL));
        assertInstanceOf(EconomicControl.class, attrs.get(AppContextListener.ATTR_ECONOMIC_CONTROL));
        assertInstanceOf(AIPlanningFacade.class, attrs.get(AppContextListener.ATTR_AI_PLANNING_FACADE));
        assertInstanceOf(MealPlanControl.class, attrs.get(AppContextListener.ATTR_MEAL_PLAN_CONTROL));
    }

    @Test
    void observersAttachedPantryThenShopping() throws Exception {
        new AppContextListener().contextInitialized(event);

        MealPlanControl mealPlan = (MealPlanControl) attrs.get(AppContextListener.ATTR_MEAL_PLAN_CONTROL);
        Field f = Subject.class.getDeclaredField("observers");
        f.setAccessible(true);
        List<?> observers = (List<?>) f.get(mealPlan);
        assertEquals(2, observers.size());
        assertSame(attrs.get(AppContextListener.ATTR_PANTRY_CONTROL), observers.get(0));
        assertSame(attrs.get(AppContextListener.ATTR_SHOPPING_LIST_CONTROL), observers.get(1));
        assertInstanceOf(Observer.class, observers.get(0));
    }

    @Test
    void contextDestroyedRemovesAttributes() {
        AppContextListener listener = new AppContextListener();
        listener.contextInitialized(event);
        listener.contextDestroyed(event);
        assertEquals(0, attrs.size());
        verify(ctx).removeAttribute(eq(AppContextListener.ATTR_MEAL_PLAN_CONTROL));
    }

    @Test
    void aiEngineIsDefaultWithoutApiKeyAndGeminiWithKey() {
        java.time.Clock clock = java.time.Clock.systemDefaultZone();
        for (String key : new String[] {null, "", "   "}) {
            assertInstanceOf(DefaultAIEngine.class, AppContextListener.createAiEngine(clock, key, null));
        }
        assertInstanceOf(GeminiAIEngine.class, AppContextListener.createAiEngine(clock, "test-dummy-value", null));
    }
}
