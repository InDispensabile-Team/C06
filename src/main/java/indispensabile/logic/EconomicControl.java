package indispensabile.logic;

import indispensabile.model.Balance;
import indispensabile.model.ExpenseRecord;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.util.List;

/**
 * Controller economico "Salva-Euro" (UC_GEC_*). Scheletro Onda 1.
 */
public class EconomicControl {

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
     * Registra una spesa (DAO.saveExpenseRecord). Se listId e' null la spesa e' manuale (RF_GEC_02).
     *
     * @pre userId > 0, amount > 0, listId null o > 0
     * @post ExpenseRecord salvato e balance aggiornato
     * @throws indispensabile.logic.exception.ValidationException se importo non valido
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public ExpenseRecord recordExpense(int userId, double amount, Integer listId) {
        throw new UnsupportedOperationException("TODO Onda 1");
    }

    /**
     * Saldo dell'utente (DAO.findBalanceByUser).
     *
     * @pre userId > 0
     * @post nessuna modifica di stato
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public Balance getBalance(int userId) {
        throw new UnsupportedOperationException("TODO Onda 1");
    }

    /**
     * Andamento delle spese per la dashboard (DAO.findExpensesByUser).
     *
     * @pre userId > 0
     * @post nessuna modifica di stato
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public List<ExpenseRecord> getSpendingTrends(int userId) {
        throw new UnsupportedOperationException("TODO Onda 1");
    }

    /**
     * Media mensile delle spese.
     *
     * @pre userId > 0
     * @post nessuna modifica di stato; 0.0 se nessuna spesa
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    public double calculateMonthlyAverage(int userId) {
        throw new UnsupportedOperationException("TODO Onda 1");
    }
}
