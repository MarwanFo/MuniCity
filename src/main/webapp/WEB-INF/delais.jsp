<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="mc" tagdir="/WEB-INF/tags" %>
<fmt:setLocale value="${requestScope.lang}"/>
<fmt:setBundle basename="i18n.delais"/>
<c:set var="root" value="${pageContext.request.contextPath}"/>
<mc:portail titre="cases">
    <link rel="stylesheet" href="${root}/delais.css">
    <small><fmt:message key="desk"/> · ${suivi.jour()}</small>
    <h1><fmt:message key="title"/></h1>
    <form class="filtres" method="get" action="${root}/delais">
        <input type="hidden" name="lang" value="${requestScope.lang}">
        <label><fmt:message key="procedure"/>
            <input name="demarche" maxlength="32" placeholder="ACTE" value="<c:out value='${code}'/>">
        </label>
        <label><input name="retard" type="checkbox" value="1" ${retard ? 'checked' : ''}>
            <fmt:message key="lateOnly"/></label>
        <button class="bouton" type="submit"><fmt:message key="apply"/></button>
        <a href="${root}/delais?lang=${requestScope.lang}"><fmt:message key="reset"/></a>
    </form>
    <section>
        <div class="bilan">
            <h2><fmt:message key="results"/> (${suivi.lignes().size()})</h2>
            <span class="etat tard"><fmt:message key="late"/> · ${suivi.retards()}</span>
            <span class="etat jour"><fmt:message key="today"/> · ${suivi.urgents()}</span>
        </div>
        <c:if test="${empty suivi.lignes()}"><p><fmt:message key="empty"/></p></c:if>
        <c:forEach items="${suivi.lignes()}" var="d">
            <article>
                <div>
                    <small><c:out value="${d.numero()}"/> · <c:out value="${d.code()}"/></small>
                    <h2><c:out value="${d.demarche()}"/></h2>
                    <p><fmt:message key="filed"/> <time>${d.depot()}</time></p>
                </div>
                <div>
                    <p><fmt:message key="due"/> <strong><time>${d.limite()}</time></strong></p>
                    <c:choose>
                        <c:when test="${d.ecart() gt 0}">
                            <span class="etat tard"><fmt:message key="late"/> · +${d.ecart()} <fmt:message key="days"/></span>
                        </c:when>
                        <c:when test="${d.ecart() eq 0}">
                            <span class="etat jour"><fmt:message key="today"/></span>
                        </c:when>
                        <c:otherwise>
                            <span class="etat"><fmt:message key="left"/> · ${-d.ecart()} <fmt:message key="days"/></span>
                        </c:otherwise>
                    </c:choose>
                </div>
            </article>
        </c:forEach>
    </section>
</mc:portail>
