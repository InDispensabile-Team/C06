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
        <div class="form-check mb-3"><input class="form-check-input" type="checkbox" id="gdpr" name="gdpr" value="true" required>
          <label class="form-check-label" for="gdpr">Accetto i Termini e Condizioni e la Privacy Policy</label></div>
        <button class="btn btn-forest w-100 py-2" type="submit">Registrati</button>
      </form>
      <p class="text-center mt-3 mb-0 small">Hai gi&agrave; un account? <a href="${ctx}/login" class="text-forest">Accedi</a></p>
    </div>
  </div>
</div></div>
<%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
