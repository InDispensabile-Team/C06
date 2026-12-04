<%@ page contentType="text/html;charset=UTF-8" language="java" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="activeNav" value="meal"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!DOCTYPE html>
<html lang="it">
<head>
  <title>Menu Settimanale - InDispensabile</title>
  <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
</head>
<body data-ctx="${ctx}">
<%@ include file="/WEB-INF/views/fragments/header.jspf" %>
<main class="container py-4">
  <div id="mealPlanRoot">
    <div id="mealPlanFlash" aria-live="polite">
      <c:if test="${not empty mealPlanSuccess}"><div class="alert alert-ind-success" role="status"><c:out value="${mealPlanSuccess}"/></div></c:if>
      <c:if test="${not empty mealPlanError}"><div class="alert alert-ind-error" role="alert"><c:out value="${mealPlanError}"/></div></c:if>
    </div>

    <section class="d-flex flex-column flex-md-row justify-content-between align-items-md-center gap-3 mb-4">
      <div>
        <h1 class="h2 text-forest fw-bold">Menu Settimanale &amp; Ricette IA</h1>
        <c:if test="${not empty weeklyMenu}">
          <p class="text-muted-soft mb-0">
            Dal <c:out value="${weeklyMenu.startDate}"/> al <c:out value="${weeklyMenu.endDate}"/>
            <span class="pill pill-mint ms-2"><c:out value="${weeklyMenu.dietPreference}"/></span>
          </p>
        </c:if>
      </div>
    </section>

    <section class="card-soft p-4 mb-4">
      <h2 class="h5 text-forest fw-bold">Genera il piano settimanale</h2>
      <form id="generateForm" method="post" action="${ctx}/meal-plan/generate" class="row g-3 align-items-end">
        <div class="col-md-4">
          <label for="dietPreference" class="form-label">Stile alimentare</label>
          <select id="dietPreference" name="dietPreference" class="form-select">
            <c:forEach var="diet" items="${dietStyles}">
              <option value="<c:out value='${diet}'/>"><c:out value="${diet}"/></option>
            </c:forEach>
          </select>
        </div>
        <div class="col-md-5">
          <label for="temporaryExclusions" class="form-label">Esclusioni temporanee (facoltativo)</label>
          <input id="temporaryExclusions" name="temporaryExclusions" type="text" maxlength="200" class="form-control" placeholder="es. funghi, tonno">
        </div>
        <div class="col-md-3 d-grid">
          <button id="generateBtn" type="submit" class="btn btn-forest">
            <span class="spinner-border spinner-border-sm spinner-ai me-2" role="status" aria-hidden="true" id="generateSpinner"></span>
            <span id="generateLabel">Genera Piano IA</span>
          </button>
        </div>
      </form>
      <p id="generateWait" class="text-muted-soft small mt-3 mb-0 d-none" role="status">Generazione in corso&hellip; puoi continuare a consultare la pagina (max 30 secondi).</p>
    </section>

    <c:choose>
      <c:when test="${empty weeklyMenu or empty weeklyMenu.meals}">
        <section class="card-soft p-5 text-center">
          <p class="h5 text-forest mb-2">Nessun piano alimentare attivo</p>
          <p class="text-muted-soft mb-0">Scegli uno stile alimentare e genera il tuo primo Menu Settimanale.</p>
        </section>
      </c:when>
      <c:otherwise>
        <div class="row row-cols-1 row-cols-md-2 row-cols-xl-3 g-4" id="mealGrid">
          <c:forTokens var="d" items="MONDAY,TUESDAY,WEDNESDAY,THURSDAY,FRIDAY,SATURDAY,SUNDAY" delims=",">
            <div class="col">
              <div class="card-soft h-100 p-3">
                <h3 class="h6 text-uppercase text-forest fw-bold meal-day" data-day="${d}"><c:out value="${d}"/></h3>
                <c:forTokens var="t" items="LUNCH,DINNER" delims=",">
                  <c:forEach var="meal" items="${weeklyMenu.meals}">
                    <c:if test="${meal.day == d and meal.time == t}">
                      <div class="meal-slot border-top pt-2 mt-2" data-meal-id="${meal.id}" data-meal-name="<c:out value='${meal.name}'/>">
                        <div class="d-flex justify-content-between align-items-start gap-2">
                          <div>
                            <span class="pill pill-beige"><c:out value="${t == 'LUNCH' ? 'Pranzo' : 'Cena'}"/></span>
                            <div class="fw-semibold"><c:out value="${meal.name}"/></div>
                            <small class="text-muted-soft"><c:out value="${meal.totalKcal}"/> kcal</small>
                          </div>
                          <c:choose>
                            <c:when test="${meal.consumed}"><span class="pill pill-mint">Consumato</span></c:when>
                            <c:otherwise><button type="button" class="btn btn-forest btn-sm js-cooked">Cucinato</button></c:otherwise>
                          </c:choose>
                        </div>
                        <c:if test="${not empty meal.recipeProcedure}">
                          <details class="mt-1"><summary class="small text-forest">Ricetta</summary><p class="small mb-0"><c:out value="${meal.recipeProcedure}"/></p></details>
                        </c:if>
                        <ul class="d-none meal-ingredients">
                          <c:forEach var="ing" items="${meal.ingredients}">
                            <li data-food-id="${ing.foodId}" data-qty="${ing.requiredQuantity}" data-name="<c:out value='${empty ing.food ? "" : ing.food.name}'/>" data-unit="<c:out value='${empty ing.food ? "" : ing.food.unitType}'/>"></li>
                          </c:forEach>
                        </ul>
                      </div>
                    </c:if>
                  </c:forEach>
                </c:forTokens>
              </div>
            </div>
          </c:forTokens>
        </div>
      </c:otherwise>
    </c:choose>
  </div>

  <%-- ConsumedForm: modale riepilogo/rettifica dosi (UC_GIA_02) --%>
  <div class="modal fade" id="consumedModal" tabindex="-1" aria-labelledby="consumedModalTitle" aria-hidden="true">
    <div class="modal-dialog modal-dialog-centered">
      <form id="consumedForm" class="modal-content" method="post" action="${ctx}/meal-plan/consume">
        <div class="modal-header">
          <h2 class="modal-title h5 text-forest" id="consumedModalTitle">Riepilogo pasto</h2>
          <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Chiudi"></button>
        </div>
        <div class="modal-body">
          <input type="hidden" name="mealId" id="consumedMealId" value="">
          <p class="mb-2">Verifica o rettifica le dosi realmente utilizzate:</p>
          <div id="consumedIngredients"></div>
        </div>
        <div class="modal-footer">
          <button type="button" class="btn btn-beige" data-bs-dismiss="modal">Annulla</button>
          <button type="submit" class="btn btn-forest">Conferma Consumo</button>
        </div>
      </form>
    </div>
  </div>
</main>
<%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
<script src="${ctx}/assets/js/meal-plan.js"></script>
</body>
</html>
