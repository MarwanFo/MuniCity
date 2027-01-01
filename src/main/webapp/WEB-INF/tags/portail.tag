<%@ tag pageEncoding="UTF-8" body-content="scriptless" %>
<%@ attribute name="titre" required="true" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="mc" tagdir="/WEB-INF/tags" %>
<fmt:setLocale value="${requestScope.lang}"/>
<fmt:setBundle basename="i18n.portail"/>
<c:set var="root" value="${pageContext.request.contextPath}"/>
<!doctype html>
<html lang="${requestScope.lang}">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title><fmt:message key="${titre}"/> · MuniCity</title>
    <link rel="stylesheet" href="${root}/portail.css">
    <link rel="stylesheet" href="${root}/navigation.css">
    <link rel="stylesheet" href="${root}/design-system.css">
</head>
<body>
<mc:navigation/>
<main class="wrap"><jsp:doBody/></main>
<mc:footer/>
</body>
</html>
