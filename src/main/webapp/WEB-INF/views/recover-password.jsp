<%@ page contentType="text/html;charset=UTF-8" language="java" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!DOCTYPE html>
<html lang="it">
<head><title>Recupero password - InDispensabile</title><%@ include file="/WEB-INF/views/fragments/head.jspf" %></head>
<body>
<div class="container"><div class="row align-items-center min-vh-100 justify-content-center">
  <div class="col-lg-5 col-md-8"><div class="card-soft p-4 p-md-5">
    <h1 class="h3 text-forest fw-bold text-center">Recupera password</h1>
    <p class="text-center text-muted-soft">Inserisci la tua email per ricevere il link di reset.</p>
    <c:if test="${not empty error}"><div class="alert alert-ind-error" role="alert"><c:out value="${error}"/></div></c:if>
    <c:if test="${not empty success}"><div class="alert alert-ind-success" role="alert"><c:out value="${success}"/></div></c:if>
    <form method="post" action="${ctx}/recover-password">
      <div class="mb-3"><label class="form-label" for="email">Email</label>
        <input class="form-control" type="email" id="email" name="email" required value="<c:out value='${param.email}'/>"></div>
      <button class="btn btn-forest w-100 py-2" type="submit">Invia link</button>
    </form>
    <p class="text-center mt-3 mb-0 small"><a href="${ctx}/login" class="text-forest">Torna al login</a></p>
  </div></div>
</div></div>
<%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
