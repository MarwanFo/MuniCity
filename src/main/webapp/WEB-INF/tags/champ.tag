<%@ tag pageEncoding="UTF-8" body-content="empty" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%@ attribute name="cle" required="true" %>
<%@ attribute name="libelle" required="true" %>
<%@ attribute name="limite" required="true" %>
<%@ attribute name="auto" %>
<%@ attribute name="numerique" %>
<c:set var="erreurChamp" value="${requestScope.erreurs[cle]}"/>
<div class="champ">
    <label for="${cle}"><c:out value="${libelle}"/></label>
    <input id="${cle}" name="${cle}" required maxlength="${limite}" autocomplete="${empty auto ? 'off' : auto}"
           inputmode="${numerique == 'oui' ? 'numeric' : 'text'}"
           value="${fn:escapeXml(requestScope.champs[cle])}"
           <c:if test="${not empty erreurChamp}">aria-invalid="true" aria-describedby="${cle}-erreur"</c:if>>
    <c:if test="${not empty erreurChamp}">
        <p class="field-error" id="${cle}-erreur"><c:out value="${erreurChamp}"/></p>
    </c:if>
</div>
