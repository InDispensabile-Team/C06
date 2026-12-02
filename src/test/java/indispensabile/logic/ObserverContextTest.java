package indispensabile.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import indispensabile.logic.exception.ValidationException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Test di {@link ObserverContext}.
 *
 * <p>Category Partition: userId (&lt; 0 | 0 boundary | 1 boundary | grande); stato (non associato | associato |
 * dopo clear); thread (stesso thread | thread diverso, isolamento ThreadLocal).
 */
class ObserverContextTest {

    @ParameterizedTest
    @ValueSource(ints = {-1, 0})
    void bind_invalid_throws(int userId) {
        assertThrows(ValidationException.class, () -> new ObserverContext().bind(userId));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 42, Integer.MAX_VALUE})
    void bind_valid_requireReturnsUser(int userId) {
        ObserverContext ctx = new ObserverContext();
        ctx.bind(userId);
        assertEquals(userId, ctx.require());
    }

    @Test
    void require_unbound_throws() {
        assertThrows(ValidationException.class, () -> new ObserverContext().require());
    }

    @Test
    void clear_removesBinding() {
        ObserverContext ctx = new ObserverContext();
        ctx.bind(5);
        ctx.clear();
        assertThrows(ValidationException.class, ctx::require);
    }

    @Test
    void binding_isThreadLocal() throws InterruptedException {
        ObserverContext ctx = new ObserverContext();
        ctx.bind(5);
        AtomicBoolean otherThreadThrew = new AtomicBoolean(false);
        Thread t = new Thread(() -> {
            try {
                ctx.require();
            } catch (ValidationException e) {
                otherThreadThrew.set(true);
            }
        });
        t.start();
        t.join();
        assertEquals(true, otherThreadThrew.get());
        assertEquals(5, ctx.require());
    }
}
