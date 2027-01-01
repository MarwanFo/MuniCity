<%@ page contentType="text/html; charset=UTF-8" %>
<%@ taglib prefix="mc" tagdir="/WEB-INF/tags" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="${requestScope.lang}"/>
<fmt:setBundle basename="i18n.parcours"/>
<c:set var="root" value="${pageContext.request.contextPath}"/>
<!doctype html>
<html lang="${requestScope.lang}">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>MuniCity · <fmt:message key="document"/></title>
    <link rel="stylesheet" href="${root}/portail.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/navigation.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/design-system.css">
</head>
<body>
<mc:navigation/>
<main class="wrap">
    <section class="verification-card">
        <h1><fmt:message key="verifyDocument"/></h1>
        <form method="get" action="${root}/verifier">
            <label><fmt:message key="documentCode"/><input name="code" maxlength="36" required></label>
            <button class="bouton"><fmt:message key="verifyDocument"/></button>
        </form>
        <c:choose>
            <c:when test="${param.code == null}"></c:when>
            <c:when test="${empty verification}"><h1><fmt:message key="inconnu"/></h1></c:when>
            <c:otherwise>
                <h1><fmt:message key="valide"/></h1>
                <h2>N° <c:out value="${verification.numero()}"/></h2>
                <p><fmt:message key="date"/> <c:out value="${verification.date()}"/></p>
                <p><fmt:message key="controle"/></p>
            </c:otherwise>
        </c:choose>
    </section>
</main>
<mc:footer/>
</body>
</html>
