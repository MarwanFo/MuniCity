<%@ page contentType="text/html; charset=UTF-8" %>
<%@ taglib prefix="p" tagdir="/WEB-INF/tags" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="${requestScope.lang}"/>
<fmt:setBundle basename="i18n.decisions"/>
<p:portail titre="cases">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/decisions.css">
    <h1><fmt:message key="${agent ? 'titre' : 'citoyen'}"/></h1>
    <c:if test="${not empty erreur and erreur ne 'attente'}"><p role="alert"><fmt:message key="${erreur}"/></p></c:if>
    <c:if test="${not empty sessionScope['decision.succes']}">
        <p role="status"><fmt:message key="${sessionScope['decision.succes']}"/></p>
        <c:remove var="decision.succes" scope="session"/>
    </c:if>
    <c:if test="${agent}">
        <section>
            <h2><fmt:message key="mandats"/></h2>
            <c:if test="${empty mandats}"><p><fmt:message key="aucun"/></p></c:if>
            <c:forEach var="m" items="${mandats}">
                <article>
                    <div>
                        <strong><c:out value="${m.nom()}"/></strong>
                        <div><fmt:message key="${m.offre() ? 'invitation' : 'fin'}"/> · <c:out value="${m.fin()}"/></div>
                    </div>
                    <c:if test="${chef or m.offre()}">
                        <form method="post">
                            <input type="hidden" name="csrf" value="${jetonPortail}">
                <input type="hidden" name="lang" value="${lang}">
                            <input type="hidden" name="id" value="${m.id()}">
                            <button name="action" value="${chef ? 'revoquer' : 'accepter'}">
                                <fmt:message key="${chef ? 'revoquer' : 'accepter'}"/>
                            </button>
                        </form>
                    </c:if>
                </article>
            </c:forEach>
            <c:if test="${chef}">
                <details>
                    <summary><fmt:message key="chef"/></summary>
                    <form method="post">
                        <input type="hidden" name="csrf" value="${jetonPortail}">
                <input type="hidden" name="lang" value="${lang}">
                        <label><fmt:message key="sujet"/><input name="sujet" maxlength="255" required></label>
                        <label><fmt:message key="jours"/><input name="jours" type="number" min="1" max="30" required></label>
                        <button name="action" value="inviter"><fmt:message key="inviter"/></button>
                    </form>
                </details>
            </c:if>
        </section>
    </c:if>
    <c:if test="${empty lignes}"><section><fmt:message key="vide"/></section></c:if>
    <c:forEach var="d" items="${lignes}">
        <section>
            <h2><c:out value="${d.numero()}"/> · <c:out value="${d.libelle()}"/></h2>
            <p><fmt:message key="${agent ? 'proposition' : 'nature'}"/> · <strong><fmt:message key="${d.choix()}"/></strong></p>
            <p><c:out value="${d.motif()}"/></p>
            <c:if test="${d.attente()}"><p role="alert"><fmt:message key="attente"/></p></c:if>
            <c:if test="${chef and d.libre()}">
                <form method="post">
                    <input type="hidden" name="csrf" value="${jetonPortail}">
                    <input type="hidden" name="lang" value="${lang}">
                    <input type="hidden" name="numero" value="<c:out value='${d.numero()}'/>">
                    <button name="action" value="rattacher"><fmt:message key="rattacher"/></button>
                </form>
            </c:if>
            <c:if test="${agent}">
                <form method="post">
                    <input type="hidden" name="csrf" value="${jetonPortail}">
                <input type="hidden" name="lang" value="${lang}">
                    <input type="hidden" name="numero" value="<c:out value='${d.numero()}'/>">
                    <label><fmt:message key="nature"/>
                        <select name="nature" required>
                            <option value=""><fmt:message key="choisir"/></option>
                            <c:forEach var="choix" items="ACCORD,REFUS,COMPLEMENT">
                                <option value="${choix}"><fmt:message key="${choix}"/></option>
                            </c:forEach>
                        </select>
                    </label>
                    <label><fmt:message key="motif"/><textarea name="motif" maxlength="2000" rows="3"></textarea></label>
                    <button class="bouton" name="action" value="signer"><fmt:message key="signer"/></button>
                </form>
            </c:if>
        </section>
    </c:forEach>
</p:portail>
