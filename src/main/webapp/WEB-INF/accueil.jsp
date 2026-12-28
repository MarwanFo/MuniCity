<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="mc" tagdir="/WEB-INF/tags" %>
<fmt:setLocale value="${requestScope.lang}"/>
<fmt:setBundle basename="i18n.portail"/>
<c:set var="root" value="${pageContext.request.contextPath}"/>
<mc:portail titre="home">
    <c:if test="${administrateur}">
        <p><a href="${root}/audit">${lang == 'en' ? 'Audit log' : 'Journal d’audit'}</a></p>
    </c:if>
    <div class="hero">
        <div>
            <small><fmt:message key="portal"/></small>
            <h1><fmt:message key="welcome"/></h1>
            <p><fmt:message key="${connecte ? 'connected' : 'intro'}"/></p>
            <c:choose>
                <c:when test="${citoyen}">
                    <a class="bouton" href="${root}/depot"><fmt:message key="deposit"/> →</a>
                </c:when>
                <c:when test="${instructeur}">
                    <a class="bouton" href="${root}/instruction"><fmt:message key="instruction"/> →</a>
                </c:when>
                <c:when test="${responsable}">
                    <a class="bouton" href="${root}/decisions"><fmt:message key="decisions"/> →</a>
                </c:when>
                <c:when test="${guichet}">
                    <a class="bouton" href="${root}/delivrance"><fmt:message key="delivery"/> →</a>
                </c:when>
                <c:when test="${regisseur and financesDisponibles}">
                    <a class="bouton" href="${root}/finances/payments/ui/index.html"><fmt:message key="payments"/> →</a>
                </c:when>
                <c:when test="${voirDemandes}">
                    <a class="bouton" href="${root}/demandes"><fmt:message key="cases"/> →</a>
                </c:when>
                <c:when test="${administrateur and adminDisponible}">
                    <a class="bouton" href="${root}/admin"><fmt:message key="admin"/> →</a>
                </c:when>
                <c:when test="${not connecte and connexionDisponible}">
                    <a class="bouton" href="${root}/connexion"><fmt:message key="login"/> →</a>
                </c:when>
                <c:when test="${not connecte}"><p><fmt:message key="offline"/></p></c:when>
            </c:choose>
        </div>
        <img src="${root}/annexe.svg" alt="">
    </div>
    <section class="info">
        <svg width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" aria-hidden="true">
            <path d="M12 2 3 6v5q0 7 9 11 9-4 9-11V6zM8 12l3 3 5-6"/>
        </svg>
        <div><h2><fmt:message key="privacy"/></h2><p><fmt:message key="privacyText"/></p></div>
    </section>
</mc:portail>
