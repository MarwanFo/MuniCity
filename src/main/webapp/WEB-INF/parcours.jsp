<%@ page contentType="text/html; charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="${requestScope.lang}"/>
<fmt:setBundle basename="i18n.parcours"/>
<c:set var="root" value="${pageContext.request.contextPath}"/>
<%@ taglib prefix="p" tagdir="/WEB-INF/tags" %>
<p:portail titre="cases">
    <link rel="stylesheet" href="${root}/parcours.css">
    <h1><fmt:message key="${delivrance ? 'delivrance' : 'historique'}"/></h1>
    <p><fmt:message key="${delivrance ? 'guichet' : 'aide'}"/></p>
    <c:if test="${not delivrance}"><div id="notifications-citoyen"></div></c:if>
    <c:if test="${paiementsIndisponibles}">
        <p role="status"><fmt:message key="paiementsIndisponibles"/></p>
    </c:if>
    <section>
        <c:if test="${empty lignes and empty dossiers}"><fmt:message key="vide"/></c:if>
        <c:forEach items="${dossiers}" var="d">
            <article>
                <div><strong><c:out value="${d.numero()}"/></strong> · <c:out value="${d.libelle()}"/></div>
                <c:choose>
                    <c:when test="${empty d.document()}">
                        <form method="post">
                            <input type="hidden" name="csrf" value="${jetonPortail}">
                            <input type="hidden" name="numero" value="<c:out value='${d.numero()}'/>">
                            <button class="bouton"><fmt:message key="generer"/></button>
                        </form>
                    </c:when>
                    <c:otherwise>
                        <a href="${root}/document?id=${d.document()}"><fmt:message key="pdf"/></a>
                    </c:otherwise>
                </c:choose>
            </article>
        </c:forEach>
        <c:forEach items="${lignes}" var="l">
            <article class="operation">
                <div>
                    <div class="date"><fmt:message key="${l.categorie()}"/> · <c:out value="${l.date()}"/></div>
                    <h2><c:out value="${l.reference()}"/></h2>
                    <div><c:out value="${l.detail()}"/></div>
                    <c:if test="${not empty l.quittance()}">
                        <c:choose>
                            <c:when test="${financesDisponibles and l.etat() == 'PAID'}">
                                <a href="${root}/finances/payments/<c:out value='${l.detail()}'/>/receipt.pdf"><fmt:message key="quittance"/> · <c:out value="${l.quittance()}"/></a>
                            </c:when>
                            <c:otherwise><strong><fmt:message key="quittance"/> · <c:out value="${l.quittance()}"/></strong></c:otherwise>
                        </c:choose>
                    </c:if>
                </div>
                <div class="etat">
                    <span><fmt:message key="${l.etat()}"/></span>
                    <c:if test="${not empty l.montant()}">
                        <strong><fmt:formatNumber value="${l.montant()}" minFractionDigits="2" maxFractionDigits="2"/> MAD</strong>
                    </c:if>
                    <c:if test="${not empty l.document()}">
                        <a href="${root}/document?id=${l.document()}"><fmt:message key="pdf"/></a>
                        <a href="${root}/verifier?code=${l.codeVerification()}"><fmt:message key="verifyDocument"/></a>
                    </c:if>
                </div>
            </article>
        </c:forEach>
    </section>
</p:portail>
