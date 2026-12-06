<%@ page contentType="text/html;charset=UTF-8" language="java" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!DOCTYPE html>
<html lang="it">
<head><title>Registrati - InDispensabile</title><%@ include file="/WEB-INF/views/fragments/head.jspf" %></head>
<body>
<div class="container-fluid"><div class="row align-items-center min-vh-100">
  <div class="col-lg-6 d-none d-lg-flex auth-brand align-items-center justify-content-center">
    <div class="text-center"><div class="display-1" aria-hidden="true">&#128722;&#127807;</div>
      <h2 class="display-5 fw-bold brand-word"><span class="brand-in">In</span>Dispensabile</h2></div>
  </div>
  <div class="col-lg-6 d-flex justify-content-center py-4">
    <div class="card-soft p-4 p-md-5 w-100" style="max-width:480px">
      <h1 class="h3 text-forest fw-bold text-center">Registrati</h1>
      <p class="text-center text-muted-soft">Unisciti a InDispensabile per una spesa pi&ugrave; semplice!</p>
      <c:if test="${not empty error}"><div class="alert alert-ind-error" role="alert"><c:out value="${error}"/></div></c:if>
      <form method="post" action="${ctx}/register">
        <div class="mb-3"><label class="form-label" for="username">Username</label>
          <input class="form-control" id="username" name="username" required maxlength="50" autocomplete="username" value="<c:out value='${param.username}'/>"></div>
        <div class="mb-3"><label class="form-label" for="email">Email</label>
          <input class="form-control" type="email" id="email" name="email" required autocomplete="email" value="<c:out value='${param.email}'/>"></div>
        <div class="mb-1"><label class="form-label" for="password">Password</label>
          <div class="input-group"><input class="form-control" type="password" id="password" name="password" required data-password-rules autocomplete="new-password">
          <button class="btn btn-beige" type="button" data-toggle-password="#password" aria-label="Mostra/nascondi password">&#128065;</button></div></div>
        <div id="passwordRules" class="small text-danger mb-2" aria-live="polite"></div>
        <div class="mb-3"><label class="form-label" for="confirmPassword">Conferma password</label>
          <div class="input-group"><input class="form-control" type="password" id="confirmPassword" name="confirmPassword" required autocomplete="new-password">
          <button class="btn btn-beige" type="button" data-toggle-password="#confirmPassword" aria-label="Mostra/nascondi password">&#128065;</button></div></div>
        <div class="form-check mb-3"><input class="form-check-input" type="checkbox" id="gdpr" name="gdpr" value="true" required aria-describedby="termsLink">
          <label class="form-check-label" for="gdpr">Accetto i</label>
          <button type="button" id="termsLink" class="btn btn-link p-0 align-baseline text-forest" data-bs-toggle="modal" data-bs-target="#termsModal">Termini di Servizio e Informativa Privacy</button></div>
        <button class="btn btn-forest w-100 py-2" type="submit">Registrati</button>
      </form>
      <p class="text-center mt-3 mb-0 small">Hai gi&agrave; un account? <a href="${ctx}/login" class="text-forest">Accedi</a></p>
    </div>
  </div>
</div></div>
<div class="modal fade" id="termsModal" tabindex="-1" aria-labelledby="termsModalLabel" aria-hidden="true">
  <div class="modal-dialog modal-dialog-scrollable modal-lg">
    <div class="modal-content">
      <div class="modal-header">
        <h2 class="modal-title h5 text-forest fw-bold" id="termsModalLabel">Termini di Servizio e Informativa Privacy</h2>
        <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Chiudi"></button>
      </div>
      <div class="modal-body">
        <h3 class="h6 fw-bold">1. Finalit&agrave; del servizio</h3>
        <p>InDispensabile &egrave; un'applicazione accademica sviluppata dal Team C06 dell'Universit&agrave; degli Studi di Salerno.</p>
        <h3 class="h6 fw-bold">2. Trattamento dei dati e privacy</h3>
        <p>Email, preferenze alimentari, dispensa e movimenti di spesa sono utilizzati esclusivamente per le funzionalit&agrave; dell'app.
          Le password sono salvate con hashing sicuro BCrypt e nessun dato viene ceduto a terzi.</p>
        <h3 class="h6 fw-bold">3. Piano Alimentare IA e Allergeni</h3>
        <p>I suggerimenti generati dal motore IA hanno scopo informativo e anti-spreco e non costituiscono parere medico o nutrizionale.
          In presenza di allergie o intolleranze l'utente &egrave; tenuto a verificare sempre gli ingredienti reali dei prodotti.</p>
        <h3 class="h6 fw-bold">4. Sicurezza dell'account</h3>
        <p class="mb-0">L'utente &egrave; responsabile delle proprie credenziali; il sistema applica una protezione automatica contro accessi non autorizzati ripetuti.</p>
      </div>
      <div class="modal-footer">
        <button type="button" class="btn btn-beige" data-bs-dismiss="modal">Chiudi</button>
        <button type="button" class="btn btn-forest" id="acceptTerms" data-accept-terms="#gdpr">Ho letto e accetto</button>
      </div>
    </div>
  </div>
</div>
<%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
