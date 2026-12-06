<%@ page contentType="text/html;charset=UTF-8" language="java" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="activeNav" value="home"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!DOCTYPE html>
<html lang="it">
<head>
  <title>Home - InDispensabile</title>
  <%@ include file="/WEB-INF/views/fragments/head.jspf" %>
</head>
<body data-ctx="${ctx}" data-onboarding="${onboardingCompleted == false ? 'true' : 'false'}" data-onboarding-url="/profile">
<%@ include file="/WEB-INF/views/fragments/header.jspf" %>
<main class="container py-4">
  <c:if test="${not empty homeError}"><div class="alert alert-ind-error" role="alert"><c:out value="${homeError}"/></div></c:if>

  <section class="d-flex flex-column flex-md-row justify-content-between align-items-md-center gap-3 mb-4">
    <div>
      <h1 class="h2 text-forest fw-bold">Bentornato, <c:out value="${username}"/>! <span class="pill pill-mint fs-6">Profilo Base</span></h1>
      <p class="text-muted-soft mb-0">Configura allergeni, intolleranze e ingredienti sgraditi: il motore IA creer&agrave; un Menu Settimanale su misura, dando priorit&agrave; alle scadenze.</p>
    </div>
    <a class="btn btn-beige position-relative" style="z-index: 2;" href="${ctx}/profile">Modifica Allergeni &amp; Preferenze</a>
  </section>

  <section class="card-soft card-priority position-relative p-4 mb-5" data-onboarding-step="1" data-onboarding-text="Qui trovi il Menu Settimanale generato dall'IA per evitare sprechi.">
    <div class="row align-items-center g-3">
      <div class="col-md">
        <span class="pill pill-mint mb-2">SUGGERIMENTO PRIORITARIO</span>
        <h2 class="h4 text-forest fw-bold">Menu Settimanale &amp; Ricette IA</h2>
        <p class="mb-0 text-muted-soft">
          <c:choose>
            <c:when test="${expiringCount > 0}">Hai alimenti vicini alla scadenza. Clicca qui per scoprire il piano pasti creato apposta per consumarli oggi ed evitare sprechi!</c:when>
            <c:otherwise>Genera il tuo piano pasti settimanale su misura.</c:otherwise>
          </c:choose>
        </p>
      </div>
      <div class="col-md-auto"><a class="btn btn-forest px-4" href="${ctx}/meal-plan">Apri il Menu &rarr;</a></div>
    </div>
  </section>

  <div class="d-flex justify-content-between align-items-baseline mb-3">
    <h2 class="h6 text-uppercase text-forest fw-bold mb-0">Scegli cosa gestire</h2>
    <small class="text-muted-soft">Un click per entrare direttamente</small>
  </div>
  <div class="row row-cols-1 row-cols-md-3 g-4">
    <div class="col">
      <div class="card-soft position-relative h-100 p-4" data-onboarding-step="2" data-onboarding-text="La Dispensa mostra i prodotti che hai a casa e le scadenze.">
        <div class="d-flex justify-content-between mb-2"><span class="fs-3">&#128230;</span>
          <c:if test="${expiringCount > 0}"><span class="pill pill-red">&bull; <c:out value="${expiringCount}"/> in scadenza</span></c:if></div>
        <h3 class="h5 text-forest fw-bold">La Mia Dispensa</h3>
        <p class="text-muted-soft">Tieni d'occhio i prodotti che hai a casa, aggiorna le giacenze e segna ci&ograve; che hai cucinato.</p>
        <a class="fw-semibold text-forest stretched-link" href="${ctx}/pantry">Gestisci la Dispensa &rarr;</a>
      </div>
    </div>
    <div class="col">
      <div class="card-soft position-relative h-100 p-4" data-onboarding-step="3" data-onboarding-text="La Dashboard Salva-Euro mostra spese e risparmi.">
        <div class="d-flex justify-content-between mb-2"><span class="fs-3">&#128200;</span>
          <c:if test="${not empty savedTotal}"><span class="pill pill-mint">+<c:out value="${savedTotal}"/> &euro; salvati</span></c:if></div>
        <h3 class="h5 text-forest fw-bold">Dashboard Salva-Euro</h3>
        <p class="text-muted-soft">Analizza quanto hai risparmiato sul cibo, l'indice anti-spreco e il bilancio della spesa.</p>
        <a class="fw-semibold text-forest stretched-link" href="${ctx}/economic">Vedi statistiche &rarr;</a>
      </div>
    </div>
    <div class="col">
      <div class="card-soft position-relative h-100 p-4" data-onboarding-step="4" data-onboarding-text="La Lista della Spesa si riempie da sola quando finisci un prodotto.">
        <div class="d-flex justify-content-between mb-2"><span class="fs-3">&#128722;</span>
          <span class="pill pill-beige"><c:out value="${empty shoppingCount ? 0 : shoppingCount}"/> da comprare</span></div>
        <h3 class="h5 text-forest fw-bold">Lista della Spesa</h3>
        <p class="text-muted-soft">I prodotti terminati vengono aggiunti da soli. Spunta ci&ograve; che compri e caricalo in un click.</p>
        <a class="fw-semibold text-forest stretched-link" href="${ctx}/shopping-list">Apri la lista spesa &rarr;</a>
      </div>
    </div>
  </div>

</main>
<%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
