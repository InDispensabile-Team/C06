<%@ page contentType="text/html;charset=UTF-8" language="java" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<c:set var="activeNav" value="economic"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!DOCTYPE html>
<html lang="it">
<head>
  <title>Dashboard Salva-Euro - InDispensabile</title>
  <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
</head>
<body data-ctx="${ctx}">
<%@ include file="/WEB-INF/views/fragments/header.jspf" %>
<main class="container py-4">
  <div class="d-flex justify-content-between align-items-center flex-wrap gap-2 mb-3">
    <h1 class="h2 text-forest fw-bold mb-0">Dashboard Salva-Euro</h1>
    <button type="button" class="btn btn-beige" data-calc-open><span aria-hidden="true">&#129518;</span> Calcolatrice Spesa</button>
  </div>
  <c:if test="${not empty economicError}"><div class="alert alert-ind-error" role="alert"><c:out value="${economicError}"/></div></c:if>
  <c:if test="${not empty economicSuccess}"><div class="alert alert-ind-success" role="status"><c:out value="${economicSuccess}"/></div></c:if>

  <div class="row g-3 mb-4">
    <c:if test="${not empty balance}">
    <div class="col-md-6"><div class="card-soft p-4 h-100">
      <div class="text-muted-soft">Saldo / totale speso</div>
      <div class="h3 text-forest fw-bold mb-0">&euro; <fmt:formatNumber value="${balance.totalSpent}" minFractionDigits="2" maxFractionDigits="2"/></div>
    </div></div>
    </c:if>
    <c:if test="${not empty monthlyAverage}">
    <div class="col-md-6"><div class="card-soft p-4 h-100">
      <div class="text-muted-soft">Media mensile</div>
      <div class="h3 text-forest fw-bold mb-0">&euro; <fmt:formatNumber value="${monthlyAverage}" minFractionDigits="2" maxFractionDigits="2"/></div>
    </div></div>
    </c:if>
  </div>

  <section class="card-soft p-4 mb-4">
    <h2 class="h5 text-forest fw-bold">Aggiungi spesa manuale</h2>
    <form method="post" action="${ctx}/economic" class="row g-3 align-items-end">
      <input type="hidden" name="action" value="addExpense">
      <div class="col-8 col-md-4"><label class="form-label" for="amount">Importo (&euro;)</label>
        <div class="input-group">
          <input class="form-control" type="number" id="amount" name="amount" required min="0.01" step="0.01">
          <button type="button" class="btn btn-beige" data-calc-open data-calc-target="#amount" aria-label="Apri calcolatrice">&#129518;</button>
        </div></div>
      <div class="col-4 col-md-2"><button type="submit" class="btn btn-forest w-100">Aggiungi</button></div>
    </form>
  </section>

  <section class="card-soft p-4">
    <div class="d-flex justify-content-between align-items-center flex-wrap gap-2 mb-3">
      <h2 class="h5 text-forest fw-bold mb-0">Spese mensili</h2>
      <div class="dropdown">
        <button class="btn btn-beige dropdown-toggle" type="button" data-bs-toggle="dropdown" aria-expanded="false">Filtra</button>
        <ul class="dropdown-menu dropdown-menu-end">
          <li><a class="dropdown-item" href="${ctx}/economic?filter=lastMonth">Mostra ultimo mese</a></li>
          <li><a class="dropdown-item" href="${ctx}/economic">Mostra ultimi 6 mesi</a></li>
        </ul>
      </div>
    </div>
    <div style="position:relative;min-height:280px">
      <canvas id="economicChart" aria-label="Grafico a colonne delle spese mensili" role="img"
              data-chart="<c:out value='${chartJson}'/>"></canvas>
    </div>
    <p id="economicChartEmpty" class="text-muted-soft mb-0 d-none"></p>
  </section>
</main>
<%@ include file="/WEB-INF/views/fragments/calculator-modal.jspf" %>
<%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
<script src="https://cdn.jsdelivr.net/npm/chart.js@4.4.3/dist/chart.umd.min.js"
        integrity="sha384-JUh163oCRItcbPme8pYnROHQMC6fNKTBWtRG3I3I0erJkzNgL7uxKlNwcrcFKeqF" crossorigin="anonymous"></script>
<script src="${ctx}/assets/js/economic.js?v=3"></script>
<script src="${ctx}/assets/js/calculator.js?v=3"></script>
</body>
</html>
