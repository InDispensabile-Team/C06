<%@ page contentType="text/html;charset=UTF-8" language="java" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!DOCTYPE html>
<html lang="it">
<head><title>Reset password - InDispensabile</title><%@ include file="/WEB-INF/views/fragments/head.jspf" %></head>
<body>
<div class="container"><div class="row align-items-center min-vh-100 justify-content-center">
  <div class="col-lg-5 col-md-8"><div class="card-soft p-4 p-md-5">
    <h1 class="h3 text-forest fw-bold text-center">Nuova password</h1>
    <c:if test="${not empty error}"><div class="alert alert-ind-error" role="alert"><c:out value="${error}"/></div></c:if>
    <form method="post" action="${ctx}/reset-password">
      <input type="hidden" name="token" value="<c:out value='${empty token ? param.token : token}'/>">
      <div class="mb-1"><label class="form-label" for="password">Nuova password</label>
        <div class="input-group"><input class="form-control" type="password" id="password" name="password" required data-password-rules autocomplete="new-password">
        <button class="btn btn-beige" type="button" data-toggle-password="#password" aria-label="Mostra/nascondi password">&#128065;</button></div></div>
      <div id="passwordRules" class="small text-danger mb-2" aria-live="polite"></div>
      <div class="mb-3"><label class="form-label" for="confirmPassword">Conferma password</label>
        <input class="form-control" type="password" id="confirmPassword" name="confirmPassword" required autocomplete="new-password"></div>
      <button class="btn btn-forest w-100 py-2" type="submit">Reimposta password</button>
    </form>
    <p class="text-center mt-3 mb-0 small"><a href="${ctx}/login" class="text-forest">Torna al login</a></p>
  </div></div>
</div></div>
<%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
