<%@ page contentType="text/html;charset=UTF-8" language="java" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="activeNav" value="pantry"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!DOCTYPE html>
<html lang="it">
<head>
  <title>Dispensa - InDispensabile</title>
  <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
</head>
<body data-ctx="${ctx}" data-onboarding="${onboardingCompleted == false ? 'true' : 'false'}" data-onboarding-url="/profile">
<%@ include file="/WEB-INF/views/fragments/header.jspf" %>
<main class="container py-4">
  <h1 class="h2 text-forest fw-bold mb-3">La Mia Dispensa</h1>
  <c:if test="${not empty pantryError}"><div class="alert alert-ind-error" role="alert"><c:out value="${pantryError}"/></div></c:if>
  <c:if test="${not empty pantrySuccess}"><div class="alert alert-ind-success" role="alert"><c:out value="${pantrySuccess}"/></div></c:if>
  <c:if test="${not empty expiringItems}">
    <div class="alert alert-ind-error" role="alert">
      <strong>In scadenza entro 24 ore:</strong>
      <c:forEach var="e" items="${expiringItems}" varStatus="s"><c:out value="${e.food.name}"/><c:if test="${!s.last}">, </c:if></c:forEach>
    </div>
  </c:if>

  <section class="card-soft p-4 mb-4" data-onboarding-step="1" data-onboarding-text="Aggiungi qui i prodotti che hai a casa, con quantita' e scadenza.">
    <h2 class="h5 text-forest fw-bold">Aggiungi alimento</h2>
    <form method="post" action="${ctx}/pantry" class="row g-3 align-items-end" data-food-autocomplete>
      <input type="hidden" name="action" value="add">
      <div class="col-6 col-md-2"><label class="form-label" for="pantryCategory">Tipologia <span class="text-muted-soft small">(facoltativo)</span></label>
          <select class="form-select" id="pantryCategory" data-fa-category>
            <option value="all">Tutte</option><option value="verdure">Verdure</option><option value="frutta">Frutta</option>
            <option value="pasta">Pasta e Cereali</option><option value="carne">Carne</option><option value="pesce">Pesce</option>
            <option value="latticini">Latticini e Uova</option><option value="legumi">Legumi</option><option value="dispensa">Dispensa</option>
          </select></div>
      <div class="col-6 col-md-3 fa-wrap"><label class="form-label" for="foodName">Alimento</label>
        <input class="form-control" type="text" id="foodName" name="foodName" required maxlength="100" autocomplete="off" autocorrect="off" autocapitalize="off" spellcheck="false" data-lpignore="true" data-form-type="other" role="combobox" aria-autocomplete="list" aria-expanded="false" aria-controls="foodSuggestions" placeholder="Cerca alimento (es. Pasta, Latte...)" data-fa-name>
        <ul id="foodSuggestions" class="fa-menu" role="listbox" aria-label="Suggerimenti alimenti" hidden data-fa-list></ul></div>
      <div class="col-6 col-md-3"><label class="form-label" for="quantity">Quantit&agrave;</label>
        <div class="input-group">
          <input class="form-control" type="number" id="quantity" name="quantity" required min="0.01" step="any" placeholder="es. 250" aria-describedby="quantityUnit" data-fa-quantity>
          <span class="input-group-text" id="quantityUnit" data-fa-unit>g</span>
        </div></div>
      <div class="col-6 col-md-2"><label class="form-label" for="expirationDate">Scadenza</label>
        <input class="form-control" type="date" id="expirationDate" name="expirationDate" required></div>
      <div class="col-md-2"><button type="submit" class="btn btn-forest w-100">Aggiungi</button></div>
    </form>
  </section>

  <section class="card-soft p-4" data-onboarding-step="2" data-onboarding-text="Gli alimenti in rosso scadono entro 24 ore: usali per primi o eliminali se avariati.">
    <h2 class="h5 text-forest fw-bold">Giacenze</h2>
    <c:if test="${empty pantryItems}"><p class="text-muted-soft mb-0">La tua dispensa &egrave; vuota.</p></c:if>
    <c:if test="${not empty pantryItems}">
      <div class="table-responsive">
        <table class="table align-middle">
          <thead><tr><th>Alimento</th><th>Quantit&agrave;</th><th>Scadenza</th><th class="text-end">Azioni</th></tr></thead>
          <tbody>
          <c:forEach var="p" items="${pantryItems}">
            <c:set var="isExp" value="${false}"/>
            <c:forEach var="e" items="${expiringItems}"><c:if test="${e.id == p.id}"><c:set var="isExp" value="${true}"/></c:if></c:forEach>
            <tr class="${isExp ? 'table-danger' : ''}">
              <td><c:out value="${p.food.name}"/>
                <c:if test="${isExp}"><span class="pill pill-red ms-1">In scadenza</span></c:if></td>
              <td colspan="2">
                <form method="post" action="${ctx}/pantry" class="row g-2 align-items-center">
                  <input type="hidden" name="action" value="update">
                  <input type="hidden" name="itemId" value="<c:out value='${p.id}'/>">
                  <div class="col-6"><input class="form-control form-control-sm" type="number" name="quantity" min="0" step="any" required value="<c:out value='${p.quantity}'/>" aria-label="Quantit&agrave;"></div>
                  <div class="col-6"><input class="form-control form-control-sm" type="date" name="expirationDate" required value="<c:out value='${p.expirationDate}'/>" aria-label="Scadenza"></div>
                  <div class="col-12"><button type="submit" class="btn btn-sm btn-olive">Salva modifica</button></div>
                </form>
              </td>
              <td class="text-end">
                <form method="post" action="${ctx}/pantry" class="d-inline" onsubmit="return confirm('Eliminare questo alimento avariato?');">
                  <input type="hidden" name="action" value="delete">
                  <input type="hidden" name="itemId" value="<c:out value='${p.id}'/>">
                  <button type="submit" class="btn btn-sm btn-terracotta">Elimina</button>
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
<%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
<script src="${ctx}/assets/js/food-autocomplete.js?v=3"></script>
</body>
</html>
