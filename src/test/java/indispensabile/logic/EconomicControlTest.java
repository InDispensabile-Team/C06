package indispensabile.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Balance;
import indispensabile.model.ExpenseRecord;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

/**
 * Test unitari di {@link EconomicControl} (DAO mockato, Clock fisso 2026-12-03).
 *
 * <p>Category Partition:
 * <ul>
 *   <li>userId: &lt;= 0 (0, -1: boundary) | &gt; 0 (1: boundary).</li>
 *   <li>amount: negativo | 0 (boundary valido) | positivo | NaN | infinito.</li>
 *   <li>listId: null (spesa manuale, RF_GEC_02) | &gt; 0 (checkout, RF_GEC_01) | &lt;= 0 non valido.</li>
 *   <li>Storico: vuoto | spese nei 6 mesi | spese piu' vecchie di 6 mesi (boundary 2026-07-01 incluso,
 *       2026-06-30 escluso) | filtro ultimo mese (solo dicembre 2026).</li>
 *   <li>Bilancio: presente | assente. DAO: ok | DataAccessException.</li>
 * </ul>
 */
class EconomicControlTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-03T10:00:00Z"), ZoneOffset.UTC);

    private InDispensabileDAO dao;
    private EconomicControl control;

    @BeforeEach
    void setUp() {
        dao = mock(InDispensabileDAO.class);
        control = new EconomicControl(dao, CLOCK);
    }

    private static ExpenseRecord exp(String date, double amount) {
        return new ExpenseRecord(LocalDate.parse(date), amount, 1, null);
    }

    @ParameterizedTest
    @CsvSource({"0,10.0", "-1,10.0"})
    void recordExpenseRejectsInvalidUser(int userId, double amount) {
        assertThrows(ValidationException.class, () -> control.recordExpense(userId, amount, null));
        verify(dao, never()).saveExpenseRecord(anyInt(), any());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.01, Double.NaN, Double.POSITIVE_INFINITY})
    void recordExpenseRejectsInvalidAmount(double amount) {
        assertThrows(ValidationException.class, () -> control.recordExpense(1, amount, null));
        verify(dao, never()).saveExpenseRecord(anyInt(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -3})
    void recordExpenseRejectsInvalidListId(int listId) {
        assertThrows(ValidationException.class, () -> control.recordExpense(1, 5.0, listId));
    }

    @ParameterizedTest
    @CsvSource(value = {"1,0.0,null", "1,20.0,null", "5,20.0,3"}, nullValues = "null")
    void recordExpenseDelegatesToDao(int userId, double amount, Integer listId) {
        ExpenseRecord r = control.recordExpense(userId, amount, listId);

        ArgumentCaptor<ExpenseRecord> cap = ArgumentCaptor.forClass(ExpenseRecord.class);
        verify(dao).saveExpenseRecord(org.mockito.ArgumentMatchers.eq(userId), cap.capture());
        assertSame(r, cap.getValue());
        assertEquals(amount, r.getAmount());
        assertEquals(listId, r.getShoppingListId());
        assertEquals(LocalDate.of(2026, 12, 3), r.getDate());
        assertEquals(listId == null, r.isManual());
    }

    @Test
    void recordExpensePropagatesDataAccessException() {
        doThrow(new DataAccessException("x")).when(dao).saveExpenseRecord(anyInt(), any());
        assertThrows(DataAccessException.class, () -> control.recordExpense(1, 1.0, null));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void getBalanceRejectsInvalidUser(int userId) {
        assertThrows(ValidationException.class, () -> control.getBalance(userId));
    }

    @Test
    void getBalanceReturnsBalanceOrFails() {
        Balance b = new Balance(12.5, 1);
        when(dao.findBalanceByUser(1)).thenReturn(Optional.of(b));
        when(dao.findBalanceByUser(2)).thenReturn(Optional.empty());
        assertSame(b, control.getBalance(1));
        assertThrows(ValidationException.class, () -> control.getBalance(2));
    }

    @Test
    void getBalancePropagatesDataAccessException() {
        when(dao.findBalanceByUser(1)).thenThrow(new DataAccessException("x"));
        assertThrows(DataAccessException.class, () -> control.getBalance(1));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void trendsAndAverageRejectInvalidUser(int userId) {
        assertThrows(ValidationException.class, () -> control.getSpendingTrends(userId));
        assertThrows(ValidationException.class, () -> control.getSpendingTrends(userId, true));
        assertThrows(ValidationException.class, () -> control.getMonthlyTotals(userId, false));
        assertThrows(ValidationException.class, () -> control.calculateMonthlyAverage(userId));
    }

    @Test
    void trendsKeepOnlyLastSixMonths() {
        when(dao.findExpensesByUser(1)).thenReturn(List.of(
                exp("2026-12-01", 10), exp("2026-07-01", 20), exp("2026-06-30", 99)));
        List<ExpenseRecord> out = control.getSpendingTrends(1);
        assertEquals(2, out.size());
        assertTrue(out.stream().noneMatch(e -> e.getAmount() == 99));
    }

    @Test
    void trendsLastMonthFilterKeepsCurrentMonthOnly() {
        when(dao.findExpensesByUser(1)).thenReturn(List.of(
                exp("2026-12-01", 10), exp("2026-11-30", 20)));
        List<ExpenseRecord> out = control.getSpendingTrends(1, true);
        assertEquals(1, out.size());
        assertEquals(10, out.get(0).getAmount());
    }

    @Test
    void monthlyTotalsFillsEmptyMonthsInChronologicalOrder() {
        when(dao.findExpensesByUser(1)).thenReturn(List.of(
                exp("2026-12-01", 10), exp("2026-12-02", 5), exp("2026-09-15", 20)));
        Map<YearMonth, Double> totals = control.getMonthlyTotals(1, false);
        assertEquals(6, totals.size());
        assertEquals(YearMonth.of(2026, 7), totals.keySet().iterator().next());
        assertEquals(15.0, totals.get(YearMonth.of(2026, 12)));
        assertEquals(20.0, totals.get(YearMonth.of(2026, 9)));
        assertEquals(0.0, totals.get(YearMonth.of(2026, 8)));
        assertEquals(Map.of(YearMonth.of(2026, 12), 15.0), control.getMonthlyTotals(1, true));
    }

    @Test
    void averageIsZeroWithoutExpenses() {
        when(dao.findExpensesByUser(1)).thenReturn(List.of());
        assertEquals(0.0, control.calculateMonthlyAverage(1));
    }

    @Test
    void averageDividesByMonthsSinceFirstExpense() {
        when(dao.findExpensesByUser(1)).thenReturn(List.of(
                exp("2026-12-01", 20), exp("2026-10-10", 40), exp("2026-01-01", 500)));
        // Dicembre, ottobre: finestra da ottobre = 3 mesi, totale 60 -> 20; gennaio escluso
        assertEquals(20.0, control.calculateMonthlyAverage(1), 1e-9);
    }

    @Test
    void averageSingleCurrentMonth() {
        when(dao.findExpensesByUser(1)).thenReturn(List.of(exp("2026-12-01", 20)));
        assertEquals(20.0, control.calculateMonthlyAverage(1), 1e-9);
    }
}
