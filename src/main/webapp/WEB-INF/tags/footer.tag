<%@ tag pageEncoding="UTF-8" body-content="empty" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<footer class="mc-footer">
    <div class="mc-footer-inner">
        <div>
            <a class="mc-footer-brand" href="${pageContext.request.contextPath}/">Muni<span>City</span></a>
            <p><c:choose><c:when test="${lang == 'en'}">Municipal services made simpler and closer.</c:when><c:otherwise>Des services communaux plus simples et plus proches.</c:otherwise></c:choose></p>
        </div>
        <nav aria-label="Footer">
            <a href="${pageContext.request.contextPath}/"><c:choose><c:when test="${lang == 'en'}">Home</c:when><c:otherwise>Accueil</c:otherwise></c:choose></a>
            <a href="${pageContext.request.contextPath}/demarches"><c:choose><c:when test="${lang == 'en'}">Services</c:when><c:otherwise>Démarches</c:otherwise></c:choose></a>
            <a href="${pageContext.request.contextPath}/verifier"><c:choose><c:when test="${lang == 'en'}">Verify a document</c:when><c:otherwise>Vérifier un document</c:otherwise></c:choose></a>
        </nav>
        <p class="mc-footer-note"><c:choose><c:when test="${lang == 'en'}">Your data stays protected in your personal space.</c:when><c:otherwise>Vos données restent protégées dans votre espace personnel.</c:otherwise></c:choose></p>
    </div>
</footer>
