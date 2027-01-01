<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%@ taglib prefix="mc" tagdir="/WEB-INF/tags" %>
<!doctype html>
<html lang="fr">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Catalogue des démarches · MuniCity</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/catalogue.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/navigation.css">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/design-system.css">
</head>
<body>
<mc:navigation/>
<main class="wrap">
    <section class="intro">
        <div>
            <p class="kicker">Services municipaux</p>
            <h1>Catalogue des démarches</h1>
            <p>Consultez les pièces à fournir, les délais et les frais avant de préparer votre dossier.</p>
        </div>
        <img src="${pageContext.request.contextPath}/annexe.svg" alt="" width="320" height="155">
    </section>
    <c:url var="catalogue" value="/demarches"/>
    <c:choose>
        <c:when test="${empty fiches}">
            <section class="panel empty">
                <h2>Aucune démarche publiée</h2>
                <p>Les fiches apparaîtront ici dès leur publication par les services municipaux.</p>
                <a href="${catalogue}">Actualiser le catalogue</a>
            </section>
        </c:when>
        <c:otherwise>
            <nav class="filters" aria-label="Filtrer par service">
                <a href="${catalogue}" aria-current="${empty filtre ? 'page' : 'false'}">Tous les services</a>
                <c:forEach items="${services}" var="service">
                    <c:url var="lien" value="/demarches"><c:param name="service" value="${service.key}"/></c:url>
                    <a href="${fn:escapeXml(lien)}" aria-current="${filtre eq service.key ? 'page' : 'false'}">
                        <c:out value="${service.value}"/>
                    </a>
                </c:forEach>
            </nav>
            <h2>${fn:length(fiches)} ${fn:length(fiches) == 1 ? 'démarche' : 'démarches'}</h2>
            <c:forEach items="${fiches}" var="fiche">
                <article class="panel row">
                    <div class="identity">
                        <svg width="44" height="44" viewBox="0 0 44 44" aria-hidden="true">
                            <rect width="44" height="44" rx="12" fill="#e0f1e9"/>
                            <path d="M14 11h11l6 6v16H14z M25 11v7h6 M18 23h9 M18 27h6"
                                  fill="none" stroke="#086254" stroke-width="1.7" stroke-linejoin="round" stroke-linecap="round"/>
                        </svg>
                        <div>
                            <h3><c:out value="${fiche.libelle}"/></h3>
                            <p><c:out value="${fiche.service}"/></p>
                        </div>
                    </div>
                    <mc:conditions fiche="${fiche}"/>
                    <c:url var="ficheUrl" value="/demarches/${fiche.code}"/>
                    <a class="action" href="${ficheUrl}" aria-label="Voir la fiche de la démarche ${fn:escapeXml(fiche.libelle)}">
                        Voir la fiche <span aria-hidden="true">→</span>
                    </a>
                </article>
            </c:forEach>
        </c:otherwise>
    </c:choose>
</main>
<mc:footer/>
</body>
</html>
