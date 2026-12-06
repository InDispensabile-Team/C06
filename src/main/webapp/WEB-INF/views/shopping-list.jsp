<%@ page contentType="text/html;charset=UTF-8" language="java" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="activeNav" value="shopping"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!DOCTYPE html>
<html lang="it">
<head>
  <title>Lista Spesa - InDispensabile</title>
  <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
</head>
<body data-ctx="${ctx}">
<%@ include file="/WEB-INF/views/fragments/header.jspf" %>
<main class="container py-4">
  <h1 class="h2 text-forest fw-bold mb-3">Lista della Spesa</h1>
  <c:if test="${not empty shoppingListError}"><div class="alert alert-ind-error" role="alert"><c:out value="${shoppingListError}"/></div></c:if>
  <c:if test="${not empty shoppingListSuccess}"><div class="alert alert-ind-success" role="status"><c:out value="${shoppingListSuccess}"/></div></c:if>

  <section class="card-soft p-4 mb-4">
    <h2 class="h5 text-forest fw-bold">+ Aggiungi prodotto</h2>
    <form method="post" action="${ctx}/shopping-list" class="row g-3 align-items-end" data-food-autocomplete>
      <input type="hidden" name="action" value="add">
      <div class="col-md-3"><label class="form-label" for="shoppingCategory">Tipologia <span class="text-muted-soft small">(facoltativo)</span></label>
          <select class="form-select" id="shoppingCategory" data-fa-category>
            <option value="all">Tutte</option><option value="verdure">Verdure</option><option value="frutta">Frutta</option>
            <option value="pasta">Pasta e Cereali</option><option value="carne">Carne</option><option value="pesce">Pesce</option>
            <option value="latticini">Latticini e Uova</option><option value="legumi">Legumi</option><option value="dispensa">Dispensa</option>
          </select></div>
      <div class="col-md-4 fa-wrap"><label class="form-label" for="productName">Alimento</label>
        <input class="form-control" type="text" id="productName" name="productName" required maxlength="100" autocomplete="off" autocorrect="off" autocapitalize="off" spellcheck="false" data-lpignore="true" data-form-type="other" role="combobox" aria-autocomplete="list" aria-expanded="false" aria-controls="productSuggestions" placeholder="Cerca alimento (es. Pasta, Latte...)" data-fa-name>
        <ul id="productSuggestions" class="fa-menu" role="listbox" aria-label="Suggerimenti alimenti" hidden data-fa-list></ul></div>
      <div class="col-6 col-md-3"><label class="form-label" for="quantity">Quantit&agrave;</label>
        <div class="input-group">
          <input class="form-control" type="number" id="quantity" name="quantity" required min="0.01" step="any" placeholder="es. 250" aria-describedby="quantityUnit" data-fa-quantity>
          <span class="input-group-text" id="quantityUnit" data-fa-unit>g</span>
        </div></div>
      <div class="col-6 col-md-2"><button type="submit" class="btn btn-forest w-100">Aggiungi</button></div>
    </form>
  </section>

  <section class="card-soft p-4">
    <div class="d-flex justify-content-between align-items-center flex-wrap gap-2 mb-2">
      <h2 class="h5 text-forest fw-bold mb-0">Prodotti da acquistare</h2>
      <button type="button" class="btn btn-olive" data-bs-toggle="modal" data-bs-target="#checkoutModal"
              <c:if test="${empty shoppingListItems or empty shoppingList}">disabled</c:if>>Concludi spesa</button>
    </div>
    <c:if test="${empty shoppingListItems}">
      <p class="text-muted-soft mb-0"><c:out value="${empty shoppingListMessage ? 'La tua lista è vuota.' : shoppingListMessage}"/></p>
    </c:if>
    <c:if test="${not empty shoppingListItems}">
      <div class="table-responsive">
        <table class="table align-middle">
          <thead><tr><th>Prodotto (cod.)</th><th>Quantit&agrave;</th><th class="text-end">Azioni</th></tr></thead>
          <tbody>
          <c:forEach var="it" items="${shoppingListItems}">
            <tr>
              <td>#<c:out value="${it.foodId}"/></td>
              <td><c:out value="${it.quantityToBuy}"/></td>
              <td class="text-end">
                <form method="post" action="${ctx}/shopping-list" class="d-inline" onsubmit="return confirm('Rimuovere questo prodotto dalla lista?');">
                  <input type="hidden" name="action" value="remove">
                  <input type="hidden" name="itemId" value="<c:out value='${it.id}'/>">
                  <button type="submit" class="btn btn-sm btn-terracotta">Rimuovi</button>
                </form>
              </td>
            </tr>
          </c:forEach>
          </tbody>
        </table>
      </div>
    </c:if>
  </section>
</main>

<c:if test="${not empty shoppingListItems and not empty shoppingList}">
<div class="modal fade" id="checkoutModal" tabindex="-1" aria-labelledby="checkoutModalLabel" aria-hidden="true">
  <div class="modal-dialog modal-lg modal-dialog-scrollable">
    <form method="post" action="${ctx}/shopping-list" class="modal-content">
      <input type="hidden" name="action" value="checkout">
      <input type="hidden" name="listId" value="<c:out value='${shoppingList.id}'/>">
      <div class="modal-header">
        <h2 class="modal-title h5 text-forest fw-bold" id="checkoutModalLabel">Concludi spesa</h2>
        <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Chiudi"></button>
      </div>
      <div class="modal-body">
        <div class="mb-3">
          <label class="form-label" for="totalSpent">Totale speso (&euro;)</label>
          <div class="input-group">
            <input class="form-control" type="number" id="totalSpent" name="totalSpent" required min="0" step="0.01" data-price-input>
            <button type="button" class="btn btn-beige" data-calc-open data-calc-target="#totalSpent" aria-label="Apri calcolatrice">&#129518;</button>
          </div>
          <div class="mt-2 fw-semibold text-forest" aria-live="polite">Totale stimato: &euro; <span id="estimatedTotal">0.00</span></div>
          <div class="form-text">Facoltativo: inserisci il prezzo di ogni riga per calcolare il totale stimato.</div>
        </div>
        <c:forEach var="it" items="${shoppingListItems}" varStatus="s">
          <div class="row g-2 align-items-end mb-2">
            <input type="hidden" name="foodId" value="<c:out value='${it.foodId}'/>">
            <div class="col-12 col-md-3"><span class="fw-semibold">Prodotto #<c:out value="${it.foodId}"/></span></div>
            <div class="col-6 col-md-3"><label class="form-label small" for="pq${s.index}">Quantit&agrave; acquistata</label>
              <input class="form-control form-control-sm" type="number" id="pq${s.index}" name="purchasedQuantity" required min="0" step="any" value="<c:out value='${it.quantityToBuy}'/>"></div>
            <div class="col-6 col-md-3"><label class="form-label small" for="lp${s.index}">Prezzo riga (&euro;)</label>
              <div class="input-group input-group-sm">
                <input class="form-control" type="number" id="lp${s.index}" min="0" step="0.01" data-price-input data-line-price>
                <button type="button" class="btn btn-beige" data-calc-open data-calc-target="#lp${s.index}" aria-label="Apri calcolatrice">&#129518;</button>
              </div></div>
            <div class="col-6 col-md-3"><label class="form-label small" for="ed${s.index}">Scadenza</label>
              <input class="form-control form-control-sm" type="date" id="ed${s.index}" name="expirationDate"></div>
          </div>
        </c:forEach>
      </div>
      <div class="modal-footer">
        <button type="button" class="btn btn-beige" data-bs-dismiss="modal">Annulla</button>
        <button type="submit" class="btn btn-forest">Conferma e trasferisci in dispensa</button>
      </div>
    </form>
  </div>
</div>
</c:if>
<%@ include file="/WEB-INF/views/fragments/calculator-modal.jspf" %>
<%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
<script src="${ctx}/assets/js/food-autocomplete.js?v=3"></script>
<script src="${ctx}/assets/js/calculator.js?v=3"></script>
</body>
</html>
