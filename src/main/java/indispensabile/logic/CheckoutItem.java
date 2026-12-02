package indispensabile.logic;

import java.time.LocalDate;

/**
 * Dettaglio di un prodotto acquistato al checkout della lista della spesa (UC_GLS_06).
 * Record immutabile senza validazione: quantity &gt; 0 e expirationDate &gt;= oggi sono verificati
 * da {@link ShoppingListControl#checkoutShoppingList(int, int, java.util.List, double)}
 * (TC_GLS_CHK_02, TC_GLS_CHK_03).
 *
 * @param foodId         id dell'alimento acquistato
 * @param quantity       quantita' acquistata (deve essere &gt; 0)
 * @param expirationDate data di scadenza (non nulla, &gt;= oggi)
 */
public record CheckoutItem(int foodId, double quantity, LocalDate expirationDate) {
}
