<%@ tag pageEncoding="UTF-8" body-content="empty" %>
<%@ attribute name="fiche" type="ma.municity.dto.FicheDemarche" required="true" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<fmt:setLocale value="fr_FR"/>
<dl class="conditions">
    <div>
        <dt>Délai légal</dt>
        <dd>
            <c:choose>
                <c:when test="${fiche.delaiJours == 0}">Le jour même</c:when>
                <c:otherwise>${fiche.delaiJours} ${fiche.delaiJours == 1 ? 'jour' : 'jours'}</c:otherwise>
            </c:choose>
        </dd>
    </div>
    <div>
        <dt>Frais</dt>
        <dd>
            <c:choose>
                <c:when test="${fiche.gratuite}">Gratuit</c:when>
                <c:otherwise><fmt:formatNumber value="${fiche.fraisMad}" minFractionDigits="2" maxFractionDigits="2"/> MAD</c:otherwise>
            </c:choose>
        </dd>
    </div>
</dl>
