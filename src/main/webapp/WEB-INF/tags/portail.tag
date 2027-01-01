<%@ tag pageEncoding="UTF-8" body-content="scriptless" %>
<%@ attribute name="titre" required="true" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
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
</head>
<body>
<header>
    <div class="wrap bar">
        <a class="brand" href="${root}/">
            <svg width="36" height="36" viewBox="0 0 36 36" aria-hidden="true">
                <rect width="36" height="36" rx="10" fill="#086254"/>
                <path d="M7 28V13l11-7 11 7v15h-5V17l-6-4-6 4v11zm9 0v-8l2-1.5 2 1.5v8" fill="white"/>
            </svg>
            MuniCity
        </a>
        <div class="outils">
            <div class="langues">
                <a href="?lang=fr" lang="fr" aria-label="Français" aria-current="${lang == 'fr'}">FR</a>
                <a href="?lang=en" lang="en" aria-label="English" aria-current="${lang == 'en'}">EN</a>
            </div>
            <c:choose>
                <c:when test="${connecte}">
                    <form method="post" action="${root}/deconnexion">
                        <input type="hidden" name="csrf" value="<c:out value='${jetonPortail}'/>">
                        <button type="submit"><fmt:message key="logout"/></button>
                    </form>
                </c:when>
                <c:when test="${connexionDisponible}">
                    <a class="bouton" href="${root}/connexion"><fmt:message key="login"/></a>
                </c:when>
            </c:choose>
        </div>
    </div>
    <nav class="wrap">
        <a href="${root}/" aria-current="${titre == 'home'}"><fmt:message key="home"/></a>
        <c:if test="${catalogueDisponible}"><a href="${root}/demarches"><fmt:message key="catalogue"/></a></c:if>
        <c:if test="${voirDemandes}"><a href="${root}/demandes" aria-current="${requestScope['jakarta.servlet.forward.servlet_path'] == '/demandes'}"><fmt:message key="cases"/></a></c:if>
        <c:if test="${citoyen}"><a href="${root}/depot" aria-current="${requestScope['jakarta.servlet.forward.servlet_path'] == '/depot'}"><fmt:message key="deposit"/></a></c:if>
        <c:if test="${citoyen}"><a href="${root}/historique" aria-current="${requestScope['jakarta.servlet.forward.servlet_path'] == '/historique'}"><fmt:message key="history"/></a></c:if>
        <c:if test="${instructeur or guichet}"><a href="${root}/instruction" aria-current="${requestScope['jakarta.servlet.forward.servlet_path'] == '/instruction'}"><fmt:message key="instruction"/></a></c:if>
        <c:if test="${citoyen or responsable or instructeur}"><a href="${root}/decisions" aria-current="${requestScope['jakarta.servlet.forward.servlet_path'] == '/decisions'}"><fmt:message key="decisions"/></a></c:if>
        <c:if test="${guichet}"><a href="${root}/delivrance" aria-current="${requestScope['jakarta.servlet.forward.servlet_path'] == '/delivrance'}"><fmt:message key="delivery"/></a></c:if>
        <c:if test="${responsable or instructeur or guichet}"><a href="${root}/delais" aria-current="${requestScope['jakarta.servlet.forward.servlet_path'] == '/delais'}"><fmt:message key="deadlines"/></a></c:if>
        <c:if test="${citoyen and reservationDisponible}"><a href="${root}/rendez-vous"><fmt:message key="book"/></a></c:if>
        <c:if test="${citoyen and compteDisponible}"><a href="${root}/mon-compte"><fmt:message key="profile"/></a></c:if>
        <c:if test="${administrateur and adminDisponible}"><a href="${root}/admin"><fmt:message key="admin"/></a></c:if>
        <c:if test="${citoyen or responsable or instructeur or guichet}"><a href="${root}/pieces"><fmt:message key="attachments"/></a></c:if>
        <c:if test="${responsable or instructeur}"><a href="${root}/completude"><fmt:message key="completeness"/></a></c:if>
        <c:if test="${financesDisponibles and (citoyen or regisseur or administrateur or responsable or instructeur)}"><a href="${root}/finances/taxes/ui/index.html"><fmt:message key="taxes"/></a></c:if>
        <c:if test="${financesDisponibles and (citoyen or regisseur or administrateur)}"><a href="${root}/finances/payments/ui/index.html"><fmt:message key="payments"/></a></c:if>
        <c:if test="${signalementsDisponibles and (citoyen or technicienVoirie or administrateur)}"><a href="${root}/signalements/ui/index.html"><fmt:message key="reports"/></a></c:if>
        <a href="${root}/verifier"><fmt:message key="verifyDocument"/></a>
    </nav>
</header>
<main class="wrap"><jsp:doBody/></main>
</body>
</html>
