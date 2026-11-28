package indispensabile.logic.validator;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import indispensabile.logic.exception.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Smoke DateValidator con Clock fisso (oggi = 2030-06-10).
 *
 * <p>Category Partition: scadenza (null | ieri = rifiutata | oggi = boundary valido | domani valido);
 * intervallo (null | start&lt;end | start==end boundary valido | start&gt;end rifiutato);
 * parse (null/vuoto/blank | ISO valido | formato errato | data impossibile 2030-02-30).
 */
class DateValidatorTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-06-10T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2030, 6, 10);
    private final DateValidator validator = new DateValidator(CLOCK);

    @ParameterizedTest
    @CsvSource({"-1,false", "0,true", "1,true", "30,true", "-30,false"})
    void expirationDatePartitions(int offsetDays, boolean valid) {
        LocalDate d = TODAY.plusDays(offsetDays);
        if (valid) {
            assertDoesNotThrow(() -> validator.validateExpirationDate(d));
        } else {
            ValidationException ex = assertThrows(ValidationException.class, () -> validator.validateExpirationDate(d));
            assertEquals(DateValidator.MSG_EXPIRATION_PAST, ex.getMessage());
        }
    }

    @Test
    void expirationDateNullRejected() {
        ValidationException ex = assertThrows(ValidationException.class, () -> validator.validateExpirationDate(null));
        assertEquals(DateValidator.MSG_EXPIRATION_NULL, ex.getMessage());
    }

    @Test
    void dateRangePartitions() {
        assertDoesNotThrow(() -> validator.validateDateRange(TODAY, TODAY.plusDays(6)));
        assertDoesNotThrow(() -> validator.validateDateRange(TODAY, TODAY));
        assertEquals(DateValidator.MSG_RANGE_ORDER, assertThrows(ValidationException.class,
                () -> validator.validateDateRange(TODAY.plusDays(1), TODAY)).getMessage());
        assertEquals(DateValidator.MSG_RANGE_NULL, assertThrows(ValidationException.class,
                () -> validator.validateDateRange(null, TODAY)).getMessage());
        assertEquals(DateValidator.MSG_RANGE_NULL, assertThrows(ValidationException.class,
                () -> validator.validateDateRange(TODAY, null)).getMessage());
    }

    @ParameterizedTest
    @CsvSource({"2030-06-10,2030-06-10", "' 2030-01-31 ',2030-01-31"})
    void parseValidIso(String text, LocalDate expected) {
        assertEquals(expected, validator.parse(text));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void parseEmptyRejected(String text) {
        assertEquals(DateValidator.MSG_DATE_EMPTY,
                assertThrows(ValidationException.class, () -> validator.parse(text)).getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"10/06/2030", "2030-13-01", "2030-02-30", "abc", "2030-6-1"})
    void parseInvalidFormatRejected(String text) {
        assertEquals(DateValidator.MSG_DATE_FORMAT,
                assertThrows(ValidationException.class, () -> validator.parse(text)).getMessage());
    }

    @Test
    void constructorRejectsNullClockAndDefaultWorks() {
        assertThrows(IllegalArgumentException.class, () -> new DateValidator(null));
        assertDoesNotThrow(() -> new DateValidator().validateExpirationDate(LocalDate.now().plusDays(1)));
    }
}
