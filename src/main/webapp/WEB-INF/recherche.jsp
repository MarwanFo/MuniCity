<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="mc" tagdir="/WEB-INF/tags" %>
<fmt:setLocale value="${requestScope.lang}"/>
<fmt:setBundle basename="i18n.recherche"/>
<c:set var="root" value="${pageContext.request.contextPath}"/>
<mc:portail titre="cases">
    <link rel="stylesheet" href="${root}/recherche.css">
    <h1><fmt:message key="title"/></h1>
    <section class="crit">
        <form id="recherche" action="${root}/demandes" method="get">
            <div class="champs">
                <label><fmt:message key="number"/>
                    <input name="numero" maxlength="64" value="<c:out value='${filtres.numero()}'/>" placeholder="MC-…">
                </label>
                <c:if test="${not regie}">
                    <label><fmt:message key="name"/>
                        <input name="nom" maxlength="201" value="<c:out value='${filtres.nom()}'/>">
                    </label>
                    <label><fmt:message key="process"/>
                        <input name="demarche" maxlength="160" value="<c:out value='${filtres.demarche()}'/>"
                               placeholder="<fmt:message key='placeholder'/>">
                    </label>
                    <label><fmt:message key="status"/>
                        <input name="statut" list="statuts" maxlength="40" value="<c:out value='${filtres.statut()}'/>"
                               placeholder="<fmt:message key='all'/>">
                    </label>
                    <datalist id="statuts">
                        <option value="DEPOSEE"><fmt:message key="deposee"/></option>
                        <option value="EN_COURS"><fmt:message key="en_cours"/></option>
                        <option value="EN_INSTRUCTION"><fmt:message key="en_instruction"/></option>
                        <option value="SOUS_RESERVE"><fmt:message key="sous_reserve"/></option>
                    </datalist>
                    <label><fmt:message key="office"/>
                        <input name="annexe" maxlength="160" value="<c:out value='${filtres.annexe()}'/>"
                               placeholder="<fmt:message key='placeholder'/>">
                    </label>
                    <label><fmt:message key="date"/>
                        <input name="date" type="date" value="<c:out value='${filtres.date()}'/>">
                    </label>
                </c:if>
            </div>
            <div class="actions">
                <a href="${root}/demandes"><fmt:message key="reset"/></a>
                <button class="bouton" type="submit">
                    <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true">
                        <circle cx="10" cy="10" r="7"/><path d="m15 15 6 6"/>
                    </svg>
                    <fmt:message key="search"/>
                </button>
            </div>
        </form>
    </section>
    <section class="resultats">
        <div class="total">
            <h2><fmt:message key="results"/> <span>${resultat.total()}</span></h2>
            <c:if test="${resultat.total() > 0}">
                <p><fmt:message key="page"/> ${resultat.numero()} / ${resultat.pages()}</p>
            </c:if>
        </div>
        <c:if test="${empty resultat.lignes()}"><p class="vide"><fmt:message key="empty"/></p>
            <c:if test="${instructeur}"><a class="bouton" href="${root}/instruction"><fmt:message key="claim"/></a></c:if>
        </c:if>
        <c:forEach var="d" items="${resultat.lignes()}">
            <article>
                <div class="fiche">
                    <small><c:out value="${d.numero()}"/></small>
                    <c:if test="${not regie}">
                        <h2><c:out value="${d.demarche()}"/></h2>
                        <p><c:out value="${d.annexe()}"/> · <c:out value="${d.date()}"/></p>
                    </c:if>
                </div>
                <c:if test="${not regie}">
                    <span class="statut">
                        <c:choose>
                            <c:when test="${d.statut() == 'DEPOSEE'}"><fmt:message key="deposee"/></c:when>
                            <c:when test="${d.statut() == 'EN_COURS'}"><fmt:message key="en_cours"/></c:when>
                            <c:when test="${d.statut() == 'EN_INSTRUCTION'}"><fmt:message key="en_instruction"/></c:when>
                            <c:when test="${d.statut() == 'SOUS_RESERVE'}"><fmt:message key="sous_reserve"/></c:when>
                            <c:otherwise><c:out value="${d.statut()}"/></c:otherwise>
                        </c:choose>
                    </span>
                </c:if>
                <p><fmt:message key="fees"/> · <fmt:formatNumber value="${d.frais()}" minFractionDigits="2"/> MAD</p>
                <c:if test="${fiches}">
                    <a href="${root}/demandes/<c:out value='${d.numero()}'/>"><fmt:message key="open"/> →</a>
                </c:if>
            </article>
        </c:forEach>
        <c:if test="${resultat.pages() > 1}">
            <div class="pagination">
                <button form="recherche" name="page" value="${resultat.numero()-1}"
                        ${resultat.numero() == 1 ? 'disabled' : ''}>← <fmt:message key="prev"/></button>
                <span>${resultat.numero()} / ${resultat.pages()}</span>
                <button form="recherche" name="page" value="${resultat.numero()+1}"
                        ${resultat.numero() == resultat.pages() ? 'disabled' : ''}><fmt:message key="next"/> →</button>
            </div>
        </c:if>
    </section>
</mc:portail>
