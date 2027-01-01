<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%@ taglib prefix="mc" tagdir="/WEB-INF/tags" %>
<!doctype html>
<html lang="fr">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title><c:out value="${fiche.libelle}"/> · MuniCity</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/catalogue.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/navigation.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/design-system.css">
</head>
<body>
<mc:navigation/>
<main class="wrap">
    <a class="back" href="${pageContext.request.contextPath}/demarches"><span aria-hidden="true">←</span> Toutes les démarches</a>
    <section class="summary">
        <p class="kicker">Fiche démarche</p>
        <h1><c:out value="${fiche.libelle}"/></h1>
        <div class="facts">
            <dl>
                <dt>Service compétent</dt>
                <dd><c:out value="${fiche.service}"/></dd>
            </dl>
            <mc:conditions fiche="${fiche}"/>
        </div>
        <c:choose>
            <c:when test="${citoyen}">
                <c:url var="depot" value="/depot"><c:param name="demarche" value="${fiche.code}"/></c:url>
                <a class="action" href="${fn:escapeXml(depot)}">Déposer une demande</a>
            </c:when>
            <c:when test="${not connecte and connexionDisponible}">
                <a class="action" href="?deposer=1">Se connecter pour déposer une demande</a>
            </c:when>
        </c:choose>
    </section>
    <section class="panel documents">
        <h2>Pièces à fournir</h2>
        <c:choose>
            <c:when test="${empty fiche.obligatoires and empty fiche.facultatives}">
                <p>Aucune pièce à fournir pour cette démarche.</p>
            </c:when>
            <c:otherwise>
                <c:forEach var="piece" items="${fiche.obligatoires}">
                    <div class="piece"><span><c:out value="${piece}"/></span><strong>Obligatoire</strong></div>
                </c:forEach>
                <c:forEach var="piece" items="${fiche.facultatives}">
                    <div class="piece"><span><c:out value="${piece}"/></span><span>Facultative</span></div>
                </c:forEach>
            </c:otherwise>
        </c:choose>
    </section>
</main>
<mc:footer/>
</body>
</html>
