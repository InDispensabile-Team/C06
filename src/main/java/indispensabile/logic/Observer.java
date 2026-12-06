package indispensabile.logic;

import indispensabile.model.Meal;

/**
 * Interfaccia Observer (GoF Behavioral Pattern - Push Model, ODD 1.7.2).
 */
public interface Observer {

    /**
     * Riceve la notifica del consumo di un pasto.
     *
     * @pre meal != null
     * @post stato dell'observer aggiornato in coerenza con il pasto consumato
     * @param meal pasto appena registrato come consumato
     */
    void update(Meal meal);
}
