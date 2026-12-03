<%@ page contentType="text/html;charset=UTF-8" language="java" isELIgnored="false" isErrorPage="true" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!DOCTYPE html>
<html lang="it">
<head><title>Errore - InDispensabile</title><%@ include file="/WEB-INF/views/fragments/head.jspf" %></head>
<body>
<div class="container"><div class="row align-items-center min-vh-100 justify-content-center">
  <div class="col-lg-6 col-md-8"><div class="card-soft p-4 p-md-5 text-center">
    <div class="display-4" aria-hidden="true">&#9888;</div>
    <h1 class="h3 fw-bold" style="color:var(--color-accent-red)">Si &egrave; verificato un errore</h1>
    <p class="text-muted-soft">
      <c:choose>
        <c:when test="${not empty error}"><c:out value="${error}"/></c:when>
        <c:otherwise>Errore di aggiornamento dispensa: riprovare</c:otherwise>
      </c:choose>
    </p>
    <a class="btn btn-forest px-4" href="${ctx}/home">Torna alla Home</a>
  </div></div>
</div></div>
<%@ include file="/WEB-INF/views/fragments/footer.jspf" %>
</body>
</html>
