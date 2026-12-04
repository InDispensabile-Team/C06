package indispensabile.logic;

import indispensabile.model.Meal;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Superclasse astratta Subject (GoF Observer Pattern - Push Model, ODD 1.7.2).
 * Mantiene l'ordine di registrazione degli Observer (1o PantryControl, 2o ShoppingListControl).
 */
public abstract class Subject {

    private final List<Observer> observers = new CopyOnWriteArrayList<>();

    /**
     * Registra un observer preservando l'ordine di inserimento.
     *
     * @pre o != null
     * @post o e' presente nella lista degli observer
     */
    public void attach(Observer o) {
        Objects.requireNonNull(o, "observer non puo' essere null");
        if (!observers.contains(o)) {
            observers.add(o);
        }
    }

    /**
     * Rimuove un observer registrato.
     *
     * @pre o != null
     * @post o non e' piu' presente nella lista degli observer
     */
    public void detach(Observer o) {
        Objects.requireNonNull(o, "observer non puo' essere null");
        observers.remove(o);
    }

    /**
     * Observer registrati, in ordine di registrazione (vista non modificabile).
     *
     * @pre nessuna
     * @post nessuna modifica
     */
    protected List<Observer> getObservers() {
        return java.util.Collections.unmodifiableList(observers);
    }

    /**
     * Notifica sequenzialmente tutti gli observer registrati in modalita' Push.
     *
     * @pre meal != null
     * @post update(meal) invocato su ogni observer nell'ordine di registrazione
     */
    public void notifyObservers(Meal meal) {
        Objects.requireNonNull(meal, "meal non puo' essere null");
        for (Observer o : observers) {
            o.update(meal);
        }
    }
}
