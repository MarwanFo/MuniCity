<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="mc" tagdir="/WEB-INF/tags" %>
<fmt:setLocale value="${requestScope.lang}"/>
<fmt:setBundle basename="i18n.portail"/>
<c:set var="root" value="${pageContext.request.contextPath}"/>
<mc:portail titre="cases">
    <c:if test="${not liste}"><a href="${root}/demandes">← <fmt:message key="back"/></a></c:if>
    <h1><fmt:message key="${liste ? 'cases' : 'case'}"/></h1>
    <section>
        <c:if test="${empty demandes}"><p><fmt:message key="empty"/></p></c:if>
        <c:forEach items="${demandes}" var="d">
            <article>
                <div>
                    <small><fmt:message key="number"/> <c:out value="${d.numero()}"/></small>
                    <c:if test="${not empty d.demarche()}">
                        <h2><c:out value="${d.demarche()}"/></h2>
                        <p><fmt:message key="status"/> ·
                            <c:choose>
                                <c:when test="${d.statut() == 'EN_COURS'}"><fmt:message key="inProgress"/></c:when>
                                <c:otherwise><c:out value="${d.statut()}"/></c:otherwise>
                            </c:choose>
                        </p>
                    </c:if>
                    <p><fmt:message key="amount"/> · <fmt:formatNumber value="${d.frais()}" minFractionDigits="2"/> MAD</p>
                </div>
                <c:if test="${liste}">
                    <a class="bouton" href="${root}/demandes/<c:out value='${d.numero()}'/>"><fmt:message key="open"/> →</a>
                </c:if>
            </article>
        </c:forEach>
    </section>
</mc:portail>
