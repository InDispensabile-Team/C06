package indispensabile.logic;

/**
 * Observer che ha bisogno dello userId durante la notifica (Observer.update non lo trasporta).
 * {@link MealPlanControl} lo associa al thread corrente prima di {@code notifyObservers}.
 */
public interface NotifyingUserAware {

    /**
     * @pre userId > 0
     * @post update(Meal) usa userId sul thread corrente
     * @throws indispensabile.logic.exception.ValidationException se userId <= 0
     */
    void bindNotifyingUser(int userId);

    /**
     * @pre nessuna
     * @post nessun utente associato al thread corrente
     */
    void clearNotifyingUser();
}
