package indispensabile.logic;

import indispensabile.logic.exception.ValidationException;

/**
 * Associa al thread corrente lo userId per cui e' in corso la notifica Observer
 * (poiche' {@link Observer#update(indispensabile.model.Meal)} non porta lo userId).
 * Usato da {@link PantryControl} e {@link ShoppingListControl}.
 */
public final class ObserverContext {

    private final ThreadLocal<Integer> notifyingUser = new ThreadLocal<>();

    /**
     * @pre userId > 0
     * @post userId associato al thread corrente
     * @throws ValidationException se userId <= 0
     */
    public void bind(int userId) {
        if (userId <= 0) {
            throw new ValidationException("Utente non valido");
        }
        notifyingUser.set(userId);
    }

    /**
     * @pre nessuna
     * @post nessun utente associato al thread corrente
     */
    public void clear() {
        notifyingUser.remove();
    }

    /**
     * @pre utente associato con {@link #bind(int)} sul thread corrente
     * @post nessuna modifica di stato
     * @return lo userId associato
     * @throws ValidationException se nessun utente e' associato
     */
    public int require() {
        Integer userId = notifyingUser.get();
        if (userId == null) {
            throw new ValidationException("Utente non associato alla notifica del pasto");
        }
        return userId;
    }
}
