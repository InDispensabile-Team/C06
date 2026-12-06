package indispensabile.logic;

import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Balance;
import indispensabile.model.ExpenseRecord;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller economico "Salva-Euro" (UC_GEC_*, RF_GEC_01..03, SC_GEC_11, SC_GEC_12).
 */
public class EconomicControl {

    /** Numero di mesi dello storico mostrato in dashboard. */
    public static final int HISTORY_MONTHS = 6;
    public static final String INVALID_DATA_MESSAGE = "Dati inseriti invalidi, riprovare";
    public static final String BALANCE_NOT_FOUND_MESSAGE = "Bilancio inesistente";

    private final InDispensabileDAO dao;
    private final Clock clock;

    /**
     * @pre dao != null e clock != null
     * @post controller inizializzato
     * @throws IllegalArgumentException se una dipendenza e' null
     */
    public EconomicControl(InDispensabileDAO dao, Clock clock) {
        if (dao == null || clock == null) {
            throw new IllegalArgumentException("dao e clock non possono essere null");
        }
        this.dao = dao;
        this.clock = clock;
    }

    /**
     * Registra una spesa (DAO.saveExpenseRecord). Se listId e' null la spesa e' manuale (RF_GEC_02),
     * altrimenti e' una spesa da checkout (RF_GEC_01 / SC_GEC_11). La data e' quella odierna del Clock.
     *
     * @pre userId > 0, amount >= 0 e finito, listId null o > 0
     * @post ExpenseRecord salvato e balance aggiornato
     * @throws ValidationException se userId, importo o listId non validi
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public ExpenseRecord recordExpense(int userId, double amount, Integer listId) {
        requireUser(userId);
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount < 0) {
            throw new ValidationException(INVALID_DATA_MESSAGE);
        }
        if (listId != null && listId <= 0) {
            throw new ValidationException(INVALID_DATA_MESSAGE);
        }
        ExpenseRecord record = new ExpenseRecord(LocalDate.now(clock), amount, 0, listId);
        dao.saveExpenseRecord(userId, record);
        return record;
    }

    /**
     * Saldo dell'utente (DAO.findBalanceByUser).
     *
     * @pre userId > 0
     * @post nessuna modifica di stato
     * @throws ValidationException se userId non valido o bilancio inesistente
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public Balance getBalance(int userId) {
        requireUser(userId);
        return dao.findBalanceByUser(userId)
                .orElseThrow(() -> new ValidationException(BALANCE_NOT_FOUND_MESSAGE));
    }

    /**
     * Spese degli ultimi 6 mesi (mese corrente incluso), dalla piu' recente.
     *
     * @pre userId > 0
     * @post nessuna modifica di stato
     * @throws ValidationException se userId non valido
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public List<ExpenseRecord> getSpendingTrends(int userId) {
        return getSpendingTrends(userId, false);
    }

    /**
     * Come {@link #getSpendingTrends(int)} con filtro opzionale "ultimo mese" (SC_GEC_12): se
     * lastMonthOnly e' true restano solo le spese del mese corrente del Clock.
     *
     * @pre userId > 0
     * @post nessuna modifica di stato
     * @throws ValidationException se userId non valido
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public List<ExpenseRecord> getSpendingTrends(int userId, boolean lastMonthOnly) {
        requireUser(userId);
        YearMonth current = YearMonth.now(clock);
        YearMonth from = lastMonthOnly ? current : current.minusMonths(HISTORY_MONTHS - 1L);
        List<ExpenseRecord> out = new ArrayList<>();
        for (ExpenseRecord e : dao.findExpensesByUser(userId)) {
            YearMonth m = YearMonth.from(e.getDate());
            if (!m.isBefore(from) && !m.isAfter(current)) {
                out.add(e);
            }
        }
        return out;
    }

    /**
     * Totali mensili per il grafico a colonne: una voce per ognuno degli ultimi 6 mesi (o solo il mese
     * corrente con lastMonthOnly), in ordine cronologico, 0.0 per i mesi senza spese.
     *
     * @pre userId > 0
     * @post nessuna modifica di stato; mappa non vuota
     * @throws ValidationException se userId non valido
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public Map<YearMonth, Double> getMonthlyTotals(int userId, boolean lastMonthOnly) {
        List<ExpenseRecord> expenses = getSpendingTrends(userId, lastMonthOnly);
        YearMonth current = YearMonth.now(clock);
        int months = lastMonthOnly ? 1 : HISTORY_MONTHS;
        Map<YearMonth, Double> totals = new LinkedHashMap<>();
        for (int i = months - 1; i >= 0; i--) {
            totals.put(current.minusMonths(i), 0.0);
        }
        for (ExpenseRecord e : expenses) {
            totals.merge(YearMonth.from(e.getDate()), e.getAmount(), Double::sum);
        }
        return totals;
    }

    /**
     * Media mensile delle spese negli ultimi 6 mesi: totale diviso il numero di mesi trascorsi dal primo
     * mese con spese (incluso) al mese corrente (incluso), con un massimo di 6.
     *
     * @pre userId > 0
     * @post nessuna modifica di stato; 0.0 se nessuna spesa
     * @throws ValidationException se userId non valido
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public double calculateMonthlyAverage(int userId) {
        List<ExpenseRecord> expenses = getSpendingTrends(userId, false);
        if (expenses.isEmpty()) {
            return 0.0;
        }
        YearMonth current = YearMonth.now(clock);
        YearMonth first = current;
        double total = 0.0;
        for (ExpenseRecord e : expenses) {
            total += e.getAmount();
            YearMonth m = YearMonth.from(e.getDate());
            if (m.isBefore(first)) {
                first = m;
            }
        }
        long months = ChronoUnit.MONTHS.between(first, current) + 1;
        return total / months;
    }

    private static void requireUser(int userId) {
        if (userId <= 0) {
            throw new ValidationException("Utente non valido");
        }
    }
}
