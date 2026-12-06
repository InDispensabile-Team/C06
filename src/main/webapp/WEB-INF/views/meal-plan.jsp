<%@ page contentType="text/html;charset=UTF-8" language="java" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<c:set var="activeNav" value="meal"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<c:set var="nl" value="
"/>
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
      <c:if test="${not empty mealPlanError}"><div class="alert alert-ind-error" role="alert"><c:out value="${mealPlanError}"/><c:if test="${mealPlanError == 'Impossibile recuperare gli ingredienti: verificare la dispensa'}"> <a href="${ctx}/shopping-list" class="alert-link">Vai alla Lista della Spesa</a></c:if></div></c:if>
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
      <c:set var="pantryTooSmall" value="${not empty pantryCount and pantryCount < 2}"/>
      <c:if test="${pantryTooSmall}">
        <div class="alert alert-ind-error" role="alert" id="pantryWarning">
          Aggiungi almeno 2 alimenti in dispensa prima di generare il piano alimentare.
          <a href="${ctx}/pantry" class="alert-link">Vai alla Dispensa</a>
        </div>
      </c:if>
      <form id="generateForm" method="post" action="${ctx}/meal-plan/generate" class="row g-3 align-items-end">
        <div class="col-md-4">
          <label for="dietPreference" class="form-label">Stile alimentare</label>
          <select id="dietPreference" name="dietPreference" class="form-select">
            <c:forEach var="diet" items="${dietStyles}">
              <option value="<c:out value='${diet}'/>"<c:if test="${not empty currentDiet and diet == currentDiet}"> selected</c:if>><c:out value="${diet}"/></option>
            </c:forEach>
          </select>
        </div>
        <div class="col-md-5">
          <label for="temporaryExclusions" class="form-label">Esclusioni temporanee (facoltativo)</label>
          <input id="temporaryExclusions" name="temporaryExclusions" type="text" maxlength="200" class="form-control" placeholder="es. funghi, tonno">
        </div>
        <div class="col-md-3 d-grid">
          <button id="generateBtn" type="submit" class="btn btn-forest"<c:if test="${pantryTooSmall}"> disabled aria-disabled="true"</c:if>>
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
                      <c:set var="dish" value="piatto-unico"/>
                      <c:set var="hasMeat" value="${false}"/><c:set var="hasFish" value="${false}"/>
                      <c:set var="hasEgg" value="${false}"/><c:set var="onlyVeg" value="${not empty meal.ingredients}"/>
                      <c:forEach var="ing" items="${meal.ingredients}">
                        <c:if test="${ing.food.category == 'MEAT'}"><c:set var="hasMeat" value="${true}"/></c:if>
                        <c:if test="${ing.food.category == 'FISH'}"><c:set var="hasFish" value="${true}"/></c:if>
                        <c:if test="${fn:containsIgnoreCase(ing.food.name, 'uova')}"><c:set var="hasEgg" value="${true}"/></c:if>
                        <c:if test="${ing.food.category != 'VEGETABLE' and ing.food.category != 'FRUIT'}"><c:set var="onlyVeg" value="${false}"/></c:if>
                      </c:forEach>
                      <c:choose>
                        <c:when test="${fn:containsIgnoreCase(meal.name, 'pasta') or fn:containsIgnoreCase(meal.name, 'spaghetti') or fn:containsIgnoreCase(meal.name, 'penne') or fn:containsIgnoreCase(meal.name, 'fusilli') or fn:containsIgnoreCase(meal.name, 'rigatoni') or fn:containsIgnoreCase(meal.name, 'tagliatelle')}"><c:set var="dish" value="pasta"/></c:when>
                        <c:when test="${hasFish}"><c:set var="dish" value="pesce"/></c:when>
                        <c:when test="${hasMeat}"><c:set var="dish" value="carne"/></c:when>
                        <c:when test="${hasEgg}"><c:set var="dish" value="colazione-uova"/></c:when>
                        <c:when test="${onlyVeg}"><c:set var="dish" value="verdure"/></c:when>
                      </c:choose>
                      <div class="meal-slot border-top pt-2 mt-2" data-meal-id="${meal.id}" data-meal-name="<c:out value='${meal.name}'/>">
                        <div class="d-flex justify-content-between align-items-start gap-2">
                          <img class="meal-thumb" src="${ctx}/assets/img/dishes/${dish}.svg" alt="" width="56" height="56" loading="lazy">
                          <div class="flex-grow-1">
                            <span class="pill pill-beige"><c:out value="${t == 'LUNCH' ? 'Pranzo' : 'Cena'}"/></span>
                            <div class="fw-semibold"><c:out value="${meal.name}"/></div>
                            <small class="text-muted-soft"><fmt:formatNumber value="${meal.totalKcal}" maxFractionDigits="0"/> kcal</small>
                          </div>
                          <c:choose>
                            <c:when test="${meal.consumed}"><button type="button" class="btn btn-success btn-sm" disabled aria-label="Pasto cucinato">&#10003; Cucinato</button></c:when>
                            <c:otherwise><button type="button" class="btn btn-outline-secondary btn-sm js-cooked" title="Segna questo pasto come cucinato">Segna cucinato</button></c:otherwise>
                          </c:choose>
                        </div>
                        <c:if test="${not empty meal.recipeProcedure or not empty meal.ingredients}">
                          <details class="mt-1 meal-recipe"><summary class="small text-forest">Ricetta</summary>
                            <c:if test="${not empty meal.ingredients}">
                              <p class="small fw-semibold mb-1 mt-2">Ingredienti</p>
                              <ul class="small mb-2">
                                <c:forEach var="ing" items="${meal.ingredients}">
                                  <li><c:out value="${ing.food.name}"/>: <fmt:formatNumber value="${ing.requiredQuantity}" maxFractionDigits="3"/>
                                    <c:choose>
                                      <c:when test="${ing.food.unitType == 'GRAMS'}">g</c:when>
                                      <c:when test="${ing.food.unitType == 'KILOGRAMS'}">kg</c:when>
                                      <c:when test="${ing.food.unitType == 'MILLILITERS'}">ml</c:when>
                                      <c:when test="${ing.food.unitType == 'LITERS'}">l</c:when>
                                      <c:otherwise>pz</c:otherwise>
                                    </c:choose></li>
                                </c:forEach>
                              </ul>
                            </c:if>
                            <c:if test="${not empty meal.recipeProcedure}">
                              <p class="small fw-semibold mb-1">Procedimento</p>
                              <c:choose>
                                <c:when test="${fn:startsWith(meal.recipeProcedure, '1. ')}">
                                  <ol class="small mb-0">
                                    <c:forTokens var="step" items="${meal.recipeProcedure}" delims="${nl}"><li><c:out value="${fn:substringAfter(step, '. ')}"/></li></c:forTokens>
                                  </ol>
                                </c:when>
                                <c:otherwise><p class="small mb-0"><c:out value="${meal.recipeProcedure}"/></p></c:otherwise>
                              </c:choose>
                            </c:if>
                          </details>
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
