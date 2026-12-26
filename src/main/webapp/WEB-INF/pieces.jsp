<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<c:set var="root" value="${pageContext.request.contextPath}"/>
<fmt:setLocale value="${lang == 'en' ? 'en' : 'fr'}"/>
<fmt:setBundle basename="i18n.pieces"/>
<!doctype html>
<html lang="${lang == 'en' ? 'en' : 'fr'}">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title><fmt:message key="title"/> · MuniCity</title>
    <link rel="stylesheet" href="${root}/pieces.css">
</head>
<body>
<header>
    <div class="wrap bar">
        <a class="brand" href="${root}/">
            <svg width="36" height="36" viewBox="0 0 36 36" aria-hidden="true">
                <rect width="36" height="36" rx="10" fill="#086254"/>
                <path d="M7 28V13l11-7 11 7v15h-5V17l-6-4-6 4v11zm9 0v-8l2-1.5 2 1.5v8" fill="white"/>
            </svg>
            MuniCity
        </a>
        <a href="${root}/"><fmt:message key="home"/></a>
    </div>
</header>
<main class="wrap">
    <div class="hero">
        <div>
            <h1><fmt:message key="title"/></h1>
            <p><fmt:message key="intro"/></p>
        </div>
        <img src="${root}/annexe.svg" alt="">
    </div>
    <c:if test="${succes}"><p role="status"><fmt:message key="saved"/></p></c:if>
    <c:if test="${not empty erreurPiece}"><p role="alert"><fmt:message key="error${erreurPiece}"/></p></c:if>
    <c:choose>
        <c:when test="${empty dossier}">
            <section>
                <h2><fmt:message key="choose"/></h2>
                <c:if test="${empty demandes}"><p><fmt:message key="none"/></p></c:if>
                <c:forEach items="${demandes}" var="d">
                    <article>
                        <div>
                            <small><c:out value="${d.numero()}"/></small>
                            <h3><c:out value="${d.demarche()}"/></h3>
                        </div>
                        <a class="button" href="${root}/pieces?demande=<c:out value='${d.numero()}'/>"><fmt:message key="open"/> →</a>
                    </article>
                </c:forEach>
            </section>
        </c:when>
        <c:otherwise>
            <a href="${root}/pieces">← <fmt:message key="back"/></a>
            <h2><c:out value="${dossier.demande().numero()}"/> · <c:out value="${dossier.demande().demarche()}"/></h2>
            <div class="layout">
                <c:if test="${dossier.depotAutorise()}">
                    <section>
                        <h3><fmt:message key="add"/></h3>
                        <c:choose>
                            <c:when test="${empty dossier.types()}"><p><fmt:message key="noTypes"/></p></c:when>
                            <c:otherwise>
                                <form method="post" enctype="multipart/form-data" action="${root}/pieces">
                                    <input type="hidden" name="csrf" value="<c:out value='${csrfPiece}'/>">
                                    <input type="hidden" name="demande" value="<c:out value='${dossier.demande().numero()}'/>">
                                    <label><fmt:message key="type"/>
                                        <select name="type" required>
                                            <option value=""><fmt:message key="select"/></option>
                                            <c:forEach items="${dossier.types()}" var="t">
                                                <option value="${t.id()}"><c:out value="${t.libelle()}"/> · <fmt:message key="${t.obligatoire() ? 'required' : 'optional'}"/></option>
                                            </c:forEach>
                                        </select>
                                    </label>
                                    <label><fmt:message key="file"/>
                                        <input type="file" name="fichier" required accept=".pdf,.png,.jpg,.jpeg" aria-describedby="limite">
                                    </label>
                                    <p id="limite"><fmt:message key="limits"/></p>
                                    <label><fmt:message key="expiry"/><input type="date" name="expiration"></label>
                                    <button type="submit"><fmt:message key="submit"/></button>
                                </form>
                            </c:otherwise>
                        </c:choose>
                    </section>
                </c:if>
                <section>
                    <h3><fmt:message key="stored"/></h3>
                    <c:if test="${empty dossier.pieces()}"><p><fmt:message key="empty"/></p></c:if>
                    <c:forEach items="${dossier.pieces()}" var="p">
                        <article>
                            <div>
                                <strong><c:out value="${p.libelle()}"/></strong>
                                <p><c:out value="${p.mime()}"/> · <fmt:formatNumber value="${p.taille() / 1024}" maxFractionDigits="1"/> <fmt:message key="kb"/></p>
                                <c:if test="${not empty p.expiration()}">
                                    <small><fmt:message key="until"/> <c:out value="${p.expiration()}"/></small>
                                </c:if>
                            </div>
                            <a href="${root}/pieces/${p.id()}" download><fmt:message key="download"/></a>
                        </article>
                    </c:forEach>
                </section>
            </div>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
