package indispensabile.logic;

import indispensabile.model.Meal;
import java.sql.SQLException;

/**
 * Observer che partecipa alla transazione del Subject: opera tramite la Connection del contesto,
 * senza commit/rollback (a carico di {@code dao.executeInTransaction}).
 */
public interface TransactionalObserver extends Observer {

    /**
     * @pre ctx != null, meal != null
     * @post modifiche applicate nella transazione di ctx (non ancora committate)
     * @throws SQLException in caso di errore SQL (provoca il rollback dell'intera transazione)
     * @throws indispensabile.logic.exception.ValidationException se dati non validi
     * @throws indispensabile.logic.exception.DataAccessException in caso di errore DB
     */
    void update(MealConsumptionContext ctx, Meal meal) throws SQLException;
}
