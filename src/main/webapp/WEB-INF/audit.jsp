<%@ page contentType="text/html; charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="p" tagdir="/WEB-INF/tags" %>
<fmt:setLocale value="${requestScope.lang}"/>
<fmt:setBundle basename="i18n.audit"/>
<c:set var="root" value="${pageContext.request.contextPath}"/>
<p:portail titre="admin">
    <link rel="stylesheet" href="${root}/audit.css">
    <h1><fmt:message key="titre"/></h1>
    <p><fmt:message key="aide"/></p>
    <section>
        <form method="get" class="filtres" action="${root}/audit">
            <label><fmt:message key="acteur"/>
                <input name="acteur" maxlength="255" value="<c:out value='${filtre.acteur()}'/>">
            </label>
            <label><fmt:message key="entite"/>
                <select name="entite">
                    <option value=""><fmt:message key="toutes"/></option>
                    <c:forEach items="demande,piece,document,delegation,journal,citoyen,paiement" var="type">
                        <option value="${type}" ${filtre.entite() eq type ? 'selected' : ''}><fmt:message key="${type}"/></option>
                    </c:forEach>
                </select>
            </label>
            <label><fmt:message key="reference"/>
                <input name="reference" maxlength="128" value="<c:out value='${filtre.reference()}'/>">
            </label>
            <label><fmt:message key="debut"/><input name="debut" type="date" value="${filtre.debut()}"></label>
            <label><fmt:message key="fin"/><input name="fin" type="date" value="${filtre.fin()}"></label>
            <div class="commandes">
                <button class="bouton"><fmt:message key="filtrer"/></button>
                <a href="${root}/audit"><fmt:message key="effacer"/></a>
                <button formaction="${root}/audit.csv"><fmt:message key="export"/></button>
            </div>
        </form>
    </section>
    <section class="journal">
        <c:choose>
            <c:when test="${empty lignes}"><fmt:message key="vide"/></c:when>
            <c:otherwise>
                <table>
                    <thead><tr>
                        <th><fmt:message key="date"/></th><th><fmt:message key="acteur"/> · IP</th>
                        <th><fmt:message key="action"/></th><th><fmt:message key="entite"/></th>
                        <th><fmt:message key="resultat"/></th>
                    </tr></thead>
                    <tbody>
                        <c:forEach items="${lignes}" var="l">
                            <tr>
                                <td><c:out value="${l.date()}"/><br>#${l.id()}</td>
                                <td><c:out value="${l.acteur()}"/><br><c:out value="${l.ip()}"/></td>
                                <td><c:out value="${l.action()}"/>
                                    <details><summary><fmt:message key="correlation"/></summary><c:out value="${l.correlation()}"/></details>
                                </td>
                                <td><c:out value="${l.entite()}"/><br><c:out value="${l.reference()}"/></td>
                                <td class="${l.resultat() eq 'REFUS' or l.resultat() eq 'ERREUR' ? 'refus' : ''}">
                                    <strong><c:out value="${l.resultat()}"/></strong>
                                </td>
                            </tr>
                        </c:forEach>
                    </tbody>
                </table>
            </c:otherwise>
        </c:choose>
    </section>
    <c:if test="${not empty suite}">
        <c:url value="/audit" var="suivant">
            <c:param name="avant" value="${suite}"/>
            <c:param name="acteur" value="${filtre.acteur()}"/>
            <c:param name="entite" value="${filtre.entite()}"/>
            <c:param name="reference" value="${filtre.reference()}"/>
            <c:param name="debut" value="${filtre.debut()}"/>
            <c:param name="fin" value="${filtre.fin()}"/>
        </c:url>
        <a class="bouton" href="<c:out value='${suivant}'/>"><fmt:message key="suite"/></a>
    </c:if>
</p:portail>
