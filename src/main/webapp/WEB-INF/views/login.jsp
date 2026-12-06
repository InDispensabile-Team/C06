<%@ page contentType="text/html;charset=UTF-8" language="java" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!DOCTYPE html>
<html lang="it">
<head><title>Accedi - InDispensabile</title><%@ include file="/WEB-INF/views/fragments/head.jspf" %></head>
<body>
<div class="container"><div class="row align-items-center min-vh-100 justify-content-center">
  <div class="col-lg-5 col-md-8">
    <div class="card-soft p-4 p-md-5">
      <h1 class="h3 text-forest fw-bold text-center">Accedi</h1>
      <p class="text-center text-muted-soft">Bentornato su <span class="brand-word"><span class="brand-in">In</span>Dispensabile</span></p>
      <c:if test="${not empty error}"><div class="alert alert-ind-error" role="alert"><c:out value="${error}"/></div></c:if>
      <c:if test="${not empty success}"><div class="alert alert-ind-success" role="alert"><c:out value="${success}"/></div></c:if>
      <form method="post" action="${ctx}/login" novalidate>
        <div class="mb-3"><label class="form-label" for="email">Email</label>
          <input class="form-control" type="email" id="email" name="email" required autocomplete="username" value="<c:out value='${param.email}'/>"></div>
        <div class="mb-3"><label class="form-label" for="password">Password</label>
          <div class="input-group"><input class="form-control" type="password" id="password" name="password" required autocomplete="current-password">
          <button class="btn btn-beige" type="button" data-toggle-password="#password" aria-label="Mostra/nascondi password">&#128065;</button></div></div>
        <button class="btn btn-forest w-100 py-2" type="submit">Accedi</button>
      </form>
      <div class="d-flex justify-content-between mt-3 small">
        <a href="${ctx}/recover-password" class="text-forest">Password dimenticata?</a>
        <a href="${ctx}/register" class="text-forest">Non hai un account? Registrati</a>
      </div>
    </div>
  </div>
</div></div>
<%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
