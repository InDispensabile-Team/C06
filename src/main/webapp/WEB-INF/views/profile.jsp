<%@ page contentType="text/html;charset=UTF-8" language="java" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="activeNav" value="profile"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!DOCTYPE html>
<html lang="it">
<head>
  <title>Profilo - InDispensabile</title>
  <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
</head>
<body data-ctx="${ctx}">
<%@ include file="/WEB-INF/views/fragments/header.jspf" %>
<main class="container py-4">
  <h1 class="h2 text-forest fw-bold mb-4">Profilo &amp; Preferenze</h1>
  <c:if test="${not empty error}"><div class="alert alert-ind-error" role="alert"><c:out value="${error}"/></div></c:if>
  <c:if test="${not empty success}"><div class="alert alert-ind-success" role="alert"><c:out value="${success}"/></div></c:if>

  <div class="row g-4">
    <div class="col-lg-6">
      <section class="card-soft p-4 h-100">
        <h2 class="h5 text-forest fw-bold">Stile alimentare</h2>
        <form method="post" action="${ctx}/profile">
          <input type="hidden" name="action" value="updateDiet">
          <div class="mb-3">
            <label class="form-label" for="dietPreference">Dieta preferita</label>
            <select class="form-select form-control" id="dietPreference" name="dietPreference" required>
              <c:if test="${empty currentDiet}"><option value="" selected disabled>Seleziona...</option></c:if>
              <c:forEach var="d" items="${dietStyles}">
                <option value="<c:out value='${d}'/>" ${d == currentDiet ? 'selected' : ''}><c:out value="${d}"/></option>
              </c:forEach>
            </select>
          </div>
          <button type="submit" class="btn btn-forest">Salva stile alimentare</button>
        </form>
      </section>
    </div>

    <div class="col-lg-6">
      <section class="card-soft p-4 h-100">
        <h2 class="h5 text-forest fw-bold">Allergeni ed esclusioni</h2>
        <form method="post" action="${ctx}/profile">
          <input type="hidden" name="action" value="setExclusions">
          <fieldset class="mb-3">
            <legend class="form-label fs-6">Allergeni attuali (deseleziona per rimuovere)</legend>
            <c:if test="${empty allergens}"><p class="text-muted-soft small mb-2">Nessun allergene registrato.</p></c:if>
            <c:forEach var="a" items="${allergens}" varStatus="st">
              <div class="form-check">
                <input class="form-check-input" type="checkbox" name="allergens" id="al${st.index}" value="<c:out value='${a.name}'/>" checked>
                <label class="form-check-label" for="al${st.index}"><span class="visually-hidden">Allergene: </span><c:out value="${a.name}"/></label>
              </div>
            </c:forEach>
          </fieldset>
          <div class="mb-3">
            <label class="form-label" for="newAllergen1">Aggiungi allergeni</label>
            <input class="form-control mb-2" type="text" id="newAllergen1" name="allergens" maxlength="100" placeholder="es. Arachidi">
            <label class="visually-hidden" for="newAllergen2">Secondo allergene</label>
            <input class="form-control" type="text" id="newAllergen2" name="allergens" maxlength="100" placeholder="es. Lattosio">
          </div>
          <div class="mb-3">
            <label class="form-label" for="temporaryExclusions">Esclusioni temporanee</label>
            <textarea class="form-control" id="temporaryExclusions" name="temporaryExclusions" rows="2" maxlength="255"><c:out value="${temporaryExclusions}"/></textarea>
          </div>
          <button type="submit" class="btn btn-olive">Salva allergeni ed esclusioni</button>
        </form>
      </section>
    </div>
  </div>
</main>
<%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
