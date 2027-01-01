<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="mc" tagdir="/WEB-INF/tags" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<c:set var="root" value="${pageContext.request.contextPath}"/>
<fmt:setLocale value="${lang}"/>
<fmt:setBundle basename="i18n.completude"/>
<!doctype html>
<html lang="${lang}">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title><fmt:message key="title"/> · MuniCity</title>
    <link rel="stylesheet" href="${root}/completude.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/navigation.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/design-system.css">
</head>
<body>
<mc:navigation/>
<main class="wrap">
    <div class="hero row">
        <div>
            <small><fmt:message key="portal"/></small>
            <h1><fmt:message key="title"/></h1>
            <p><fmt:message key="intro"/></p>
        </div>
        <img src="${root}/annexe.svg" alt="">
    </div>
    <c:if test="${not empty erreur}"><p role="alert"><fmt:message key="${erreur}"/></p></c:if>
    <c:if test="${empty dossier}"><p><fmt:message key="empty"/></p></c:if>
    <c:if test="${not empty dossier}">
        <form class="choix" method="get">
            <label for="numero"><fmt:message key="dossier"/></label>
            <select id="numero" name="numero">
                <c:forEach items="${numeros}" var="num">
                    <option ${num == dossier.numero() ? 'selected' : ''}><c:out value="${num}"/></option>
                </c:forEach>
            </select>
            <button><fmt:message key="open"/></button>
        </form>
        <c:if test="${dossier.alerte()}">
            <aside role="status"><strong><fmt:message key="alerte"/></strong> <fmt:message key="avis"/></aside>
        </c:if>
        <section>
            <c:set var="etat" value="${dossier.reserve() ? 'reserve' : dossier.complet() ? 'complet' : 'bloque'}"/>
            <div class="row">
                <div>
                    <small><c:out value="${dossier.numero()}"/></small>
                    <h2><c:out value="${dossier.demarche()}"/></h2>
                </div>
                <strong class="badge ${etat}"><fmt:message key="${etat}"/></strong>
            </div>
            <c:set var="controle" value="${dossier.controle()}"/>
            <c:if test="${empty controle.pieces()}"><p><fmt:message key="aucune"/></p></c:if>
            <ul>
                <c:forEach var="piece" items="${controle.pieces()}">
                    <c:set var="statut" value="${piece.etat(controle.jour())}"/>
                    <li class="row">
                        <div>
                            <strong><c:out value="${piece.libelle()}"/></strong>
                            <p><fmt:message key="${piece.obligatoire() ? 'requis' : 'option'}"/>
                                <c:if test="${not empty piece.expiration()}">
                                    · <fmt:message key="expiration"/> <c:out value="${piece.expiration()}"/>
                                </c:if>
                            </p>
                        </div>
                        <span class="badge ${statut}"><fmt:message key="${statut}"/></span>
                    </li>
                </c:forEach>
            </ul>
            <c:choose>
                <c:when test="${dossier.reserve()}"><p><fmt:message key="suite"/></p></c:when>
                <c:when test="${dossier.bloque() and not dossier.responsable()}"><p><fmt:message key="attente"/></p></c:when>
                <c:when test="${dossier.bloque() and not dossier.affecte()}">
                    <c:if test="${erreur ne 'sansAgent'}"><p><fmt:message key="sansAgent"/></p></c:if>
                </c:when>
                <c:when test="${dossier.bloque()}">
                    <form method="post" action="${root}/completude">
                        <input type="hidden" name="csrf" value="<c:out value='${jeton}'/>">
                        <input type="hidden" name="numero" value="<c:out value='${dossier.numero()}'/>">
                        <input type="hidden" name="version" value="${dossier.version()}">
                        <label for="motif"><fmt:message key="justif"/></label>
                        <p id="aide"><fmt:message key="hint"/></p>
                        <textarea name="motif" id="motif" rows="3" required maxlength="1000" aria-describedby="aide"></textarea>
                        <button><fmt:message key="action"/></button>
                    </form>
                </c:when>
            </c:choose>
        </section>
    </c:if>
</main>
<mc:footer/>
</body>
</html>
