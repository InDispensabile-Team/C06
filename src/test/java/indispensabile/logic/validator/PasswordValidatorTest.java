package indispensabile.logic.validator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import indispensabile.logic.exception.ValidationException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;

/**
 * Smoke PasswordValidator (RNF_F_02).
 *
 * <p>Category Partition: lunghezza (&lt;8 | 7 boundary | 8 boundary | &gt;8), maiuscola (si/no),
 * numero (si/no), speciale (si/no), null/vuota (4 violazioni).
 * Colonne CSV: password, numero violazioni attese.
 */
class PasswordValidatorTest {

    private final PasswordValidator validator = new PasswordValidator();

    @Test
    void validPasswordHasNoViolations() {
        assertTrue(validator.getViolations("P4ssw0rd45!").isEmpty());
        assertDoesNotThrow(() -> validator.validate("P4ssw0rd45!"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Ab1!xyz|1",       // 7 caratteri, boundary: solo lunghezza
            "Ab1!xyzw|0",      // 8 caratteri, boundary valido
            "p4ssw0rd45!|1",   // senza maiuscola
            "Password!!|1",    // senza numero
            "P4ssw0rd45|1",    // senza speciale
            "abcdefgh|3",      // senza maiuscola, numero, speciale
            "abc|4",           // corta e senza tutto
            "ABC12!|1"         // 6 caratteri, resto ok
    })
    void violationCountPerPartition(String password, int expected) {
        assertEquals(expected, validator.getViolations(password).size());
    }

    @ParameterizedTest
    @NullAndEmptySource
    void nullOrEmptyViolatesAllFourRules(String password) {
        List<String> v = validator.getViolations(password);
        assertEquals(4, v.size());
        assertEquals(List.of(PasswordValidator.MSG_MIN_LENGTH, PasswordValidator.MSG_UPPERCASE,
                PasswordValidator.MSG_DIGIT, PasswordValidator.MSG_SPECIAL), v);
    }

    @Test
    void validateReportsMultipleViolationsTogether() {
        ValidationException ex = assertThrows(ValidationException.class, () -> validator.validate("abc"));
        assertEquals(4, ex.getErrors().size());
        assertTrue(ex.getMessage().contains(PasswordValidator.MSG_DIGIT));
        assertThrows(UnsupportedOperationException.class, () -> validator.getViolations("abc").add("x"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"Aa1!aaaa", "Aa1@aaaa", "Aa1#aaaa", "Aa1-aaaa", "Aa1_aaaa", "Aa1?aaaa", "Aa1\\aaaa", "Aa1[aaaa"})
    void eachSpecialCharacterAccepted(String password) {
        assertTrue(validator.getViolations(password).isEmpty(), password);
    }
}
