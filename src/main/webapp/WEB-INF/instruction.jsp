<%@ page contentType="text/html; charset=UTF-8" %>
<%@ taglib prefix="p" tagdir="/WEB-INF/tags" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="${requestScope.lang}"/>
<fmt:setBundle basename="i18n.instruction"/>
<p:portail titre="cases">
    <link rel="stylesheet" href="${pageContext.request.contextPath}/instruction.css">
    <h1><fmt:message key="titre"/></h1>
    <c:if test="${not empty erreur}"><p role="alert"><fmt:message key="${erreur}"/></p></c:if>
    <c:if test="${sessionScope['instruction.succes']}">
        <p role="status"><fmt:message key="ok"/></p>
        <c:remove var="instruction.succes" scope="session"/>
    </c:if>
    <c:if test="${instructeur}">
        <section>
            <h2><fmt:message key="prendre"/></h2>
            <form method="post">
                <input type="hidden" name="csrf" value="${jetonPortail}">
                <input type="hidden" name="lang" value="${lang}">
                <label><fmt:message key="numero"/>
                    <input name="numero" required maxlength="64" autocomplete="off">
                </label>
                <button class="bouton" name="action" value="prendre"><fmt:message key="prendre"/></button>
            </form>
        </section>
        <section>
            <h2><fmt:message key="suivi"/></h2>
            <c:if test="${empty dossiers}"><p><fmt:message key="vide"/></p></c:if>
            <c:forEach items="${dossiers}" var="d">
                <article>
                    <strong><c:out value="${d[0]}"/> · <c:out value="${d[1]}"/></strong>
                    <c:if test="${not empty d[2]}"><div><c:out value="${d[2]}"/> · <c:out value="${d[3]}"/></div></c:if>
                    <c:if test="${not empty d[4]}"><div><fmt:message key="${d[4]}"/> · <c:out value="${d[5]}"/></div></c:if>
                </article>
            </c:forEach>
        </section>
        <div class="actions">
        <section>
            <h2><fmt:message key="avis"/></h2>
            <form method="post">
                <input type="hidden" name="csrf" value="${jetonPortail}">
                <input type="hidden" name="lang" value="${lang}">
                <label><fmt:message key="numero"/>
                    <input name="numero" required maxlength="64" autocomplete="off">
                </label>
                <label><fmt:message key="service"/><input name="service" required maxlength="32"></label>
                <label><fmt:message key="texte"/><textarea name="texte" rows="3" maxlength="2000" required></textarea></label>
                <button class="bouton" name="action" value="avis"><fmt:message key="avis"/></button>
            </form>
        </section>
        <section>
            <h2><fmt:message key="proposer"/></h2>
            <form method="post">
                <input type="hidden" name="csrf" value="${jetonPortail}">
                <input type="hidden" name="lang" value="${lang}">
                <label><fmt:message key="numero"/>
                    <input name="numero" required maxlength="64" autocomplete="off">
                </label>
                <label><fmt:message key="choix"/>
                    <select name="choix">
                        <c:forEach var="type" items="ACCORD,REFUS,COMPLEMENT">
                            <option value="${type}"><fmt:message key="${type}"/></option>
                        </c:forEach>
                    </select>
                </label>
                <label><fmt:message key="texte"/><textarea name="texte" rows="3" maxlength="2000" required></textarea></label>
                <button class="bouton" name="action" value="proposer"><fmt:message key="proposer"/></button>
            </form>
        </section>
        </div>
    </c:if>
    <c:if test="${guichet}">
        <section>
            <h2><fmt:message key="absence"/></h2>
            <form method="post">
                <input type="hidden" name="csrf" value="${jetonPortail}">
                <input type="hidden" name="lang" value="${lang}">
                <label><fmt:message key="rdv"/>
                    <input name="numero" required maxlength="64" autocomplete="off">
                </label>
                <button class="bouton" name="action" value="absence"><fmt:message key="absence"/></button>
            </form>
        </section>
    </c:if>
</p:portail>
