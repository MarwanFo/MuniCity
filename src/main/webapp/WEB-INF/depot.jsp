<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%@ taglib prefix="mc" tagdir="/WEB-INF/tags" %>
<c:set var="root" value="${pageContext.request.contextPath}"/>
<c:set var="n" value="${vue.etape()}"/>
<c:set var="locale" value="${lang}"/>
<fmt:setLocale value="${locale}"/>
<fmt:setBundle basename="i18n.depot"/>
<!doctype html>
<html lang="${locale}">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title><fmt:message key="step${n}"/> · MuniCity</title>
    <link rel="stylesheet" href="${root}/depot.css">
</head>
<body>
<header>
    <div class="wrap row">
        <a class="brand" href="${root}/">
            <svg width="36" height="36" viewBox="0 0 36 36" aria-hidden="true">
                <rect width="36" height="36" rx="10" fill="#086254"/>
                <path d="M7 28V13l11-7 11 7v15h-5V17l-6-4-6 4v11zm9 0v-8l2-1.5 2 1.5v8" fill="white"/>
            </svg>MuniCity
        </a>
        <nav><a href="?lang=fr" lang="fr" aria-current="${locale == 'fr'}">FR</a><a href="?lang=en" lang="en" aria-current="${locale == 'en'}">EN</a></nav>
    </div>
</header>
<main class="wrap">
    <div class="hero">
        <div>
            <small><fmt:message key="portal"/></small>
            <h1><fmt:message key="${n == 7 ? 'step7' : 'title'}"/></h1>
            <p><fmt:message key="${n == 7 ? 'received' : 'intro'}"/></p>
        </div>
        <img src="${root}/annexe.svg" alt="">
    </div>
    <c:if test="${n < 7}">
        <ol>
            <c:forEach begin="1" end="6" var="i">
                <li class="${i < n ? 'done' : ''}" aria-current="${n == i ? 'step' : 'false'}">
                    <span>${i < n ? '✓' : i}</span><fmt:message key="step${i}"/>
                </li>
            </c:forEach>
        </ol>
    </c:if>
    <c:if test="${not empty erreur}">
        <p class="notice" role="alert"><fmt:message key="error.${erreur}"/></p>
    </c:if>
    <section>
        <c:if test="${n < 7}">
            <small><fmt:message key="step"/> ${n} / 6</small>
            <h2><fmt:message key="step${n}"/></h2>
        </c:if>
        <c:if test="${n == 4}">
            <p><fmt:message key="${empty vue.types() ? 'noFiles' : 'limits'}"/></p>
            <c:forEach items="${vue.types()}" var="t">
                <article>
                    <div class="row">
                        <h3><c:out value="${t.nom()}"/></h3>
                        <small><fmt:message key="${t.obligatoire() ? 'required' : 'optional'}"/></small>
                    </div>
                    <c:set var="fourni" value="${false}"/>
                    <c:forEach items="${vue.pieces()}" var="p">
                        <c:if test="${p.type().id() == t.id()}">
                            <c:set var="fourni" value="${true}"/>
                            <div class="row">
                                <p>✓ <fmt:message key="attached_button"/> · <c:out value="${fn:toUpperCase(p.format())}"/>
                                    <c:if test="${not empty p.expiration()}"> · <fmt:message key="until"/> <c:out value="${p.expiration()}"/></c:if>
                                </p>
                                <form method="post" action="${root}/depot">
                                    <mc:jetonDepot/>
                                    <input type="hidden" name="choix" value="${t.id()}">
                                    <button class="secondary" name="action" value="retirer"><fmt:message key="remove"/></button>
                                </form>
                            </div>
                        </c:if>
                    </c:forEach>
                    <c:if test="${not fourni}">
                        <form class="upload" method="post" action="${root}/depot" enctype="multipart/form-data">
                            <mc:jetonDepot/>
                            <input type="hidden" name="type" value="${t.id()}">
                            <div>
                                <label for="file-${t.id()}"><fmt:message key="file"/></label>
                                <input type="file" required name="fichier" id="file-${t.id()}" accept=".jpg,.jpeg,.png,.pdf">
                            </div>
                            <div>
                                <label for="expiry-${t.id()}"><fmt:message key="expiry"/></label>
                                <input type="date" name="expiration" id="expiry-${t.id()}">
                            </div>
                            <button name="action" value="joindre"><fmt:message key="attach"/></button>
                        </form>
                    </c:if>
                </article>
            </c:forEach>
        </c:if>
        <form method="post" action="${root}/depot">
            <mc:jetonDepot/>
            <c:choose>
                <c:when test="${n == 1}">
                    <c:if test="${empty vue.demarches() or empty vue.annexes()}"><p><fmt:message key="empty"/></p></c:if>
                    <div class="grid">
                        <div>
                            <label for="choix"><fmt:message key="procedure"/></label>
                            <select id="choix" name="choix" required>
                                <option value=""><fmt:message key="choose"/></option>
                                <c:forEach items="${vue.demarches()}" var="d">
                                    <option value="${d.id()}" ${(empty param.demarche ? d.id() == vue.demarche().id() : d.code() == param.demarche) ? 'selected' : ''}><c:out value="${d.libelle()}"/> · <c:out value="${d.service()}"/></option>
                                </c:forEach>
                            </select>
                        </div>
                        <div>
                            <label for="annexe"><fmt:message key="office"/></label>
                            <select id="annexe" name="annexe" required>
                                <option value=""><fmt:message key="choose"/></option>
                                <c:forEach items="${vue.annexes()}" var="a">
                                    <option value="${a.id()}" ${a.id() == vue.annexe().id() ? 'selected' : ''}><c:out value="${a.nom()}"/> · <c:out value="${a.ville()}"/></option>
                                </c:forEach>
                            </select>
                        </div>
                    </div>
                    <c:if test="${not empty vue.pieces()}"><p><fmt:message key="change"/></p></c:if>
                </c:when>
                <c:when test="${n == 2 or n == 6}">
                    <c:if test="${n == 2}"><p><fmt:message key="identity"/></p></c:if>
                    <dl>
                        <dt><fmt:message key="procedure"/></dt><dd><c:out value="${vue.demarche().libelle()}"/> · v${vue.demarche().revision()}</dd>
                        <dt><fmt:message key="office"/></dt><dd><c:out value="${vue.annexe().nom()}"/> · <c:out value="${vue.annexe().ville()}"/></dd>
                        <dt><fmt:message key="step2"/></dt><dd><c:out value="${vue.citoyen().prenom()}"/> <c:out value="${vue.citoyen().nom()}"/></dd>
                        <dt><fmt:message key="email"/></dt><dd><c:out value="${vue.citoyen().email()}"/></dd>
                        <c:if test="${n == 6}">
                            <dt><fmt:message key="step3"/></dt><dd class="details"><c:out value="${vue.informations()}"/></dd>
                            <dt><fmt:message key="step4"/></dt>
                            <dd>
                                <c:if test="${empty vue.pieces()}"><fmt:message key="none"/></c:if>
                                <c:forEach items="${vue.pieces()}" var="p">
                                    <div><c:out value="${p.type().nom()}"/> · <c:out value="${fn:toUpperCase(p.format())}"/></div>
                                </c:forEach>
                            </dd>
                            <dt><fmt:message key="step5"/></dt><dd><fmt:formatNumber value="${vue.demarche().frais()}" minFractionDigits="2"/> MAD</dd>
                            <dt><fmt:message key="delay"/></dt><dd>${vue.demarche().jours()} <fmt:message key="days"/></dd>
                        </c:if>
                    </dl>
                </c:when>
                <c:when test="${n == 3}">
                    <label for="infos"><fmt:message key="details"/></label>
                    <p id="hint"><fmt:message key="hint"/></p>
                    <textarea id="infos" aria-describedby="hint" name="informations" maxlength="2000" required rows="6"><c:out value="${vue.informations()}"/></textarea>
                </c:when>
                <c:when test="${n == 5}">
                    <h3><c:out value="${vue.demarche().libelle()}"/></h3>
                    <strong class="amount"><fmt:formatNumber value="${vue.demarche().frais()}" minFractionDigits="2"/> MAD</strong>
                    <p><fmt:message key="fees"/></p>
                </c:when>
                <c:when test="${n == 7}">
                    <small><fmt:message key="reference"/></small>
                    <h2><c:out value="${vue.recu().numero()}"/></h2>
                    <p><fmt:message key="due"/> · <c:out value="${vue.recu().echeance()}"/></p>
                </c:when>
            </c:choose>
            <div class="row actions">
                <c:choose>
                    <c:when test="${n == 7}">
                        <a href="${root}/"><fmt:message key="home"/></a>
                        <button name="action" value="recommencer"><fmt:message key="another"/></button>
                    </c:when>
                    <c:otherwise>
                        <c:choose>
                            <c:when test="${n == 1}"><a href="${root}/"><fmt:message key="home"/></a></c:when>
                            <c:otherwise><button class="secondary" name="action" value="retour" formnovalidate>← <fmt:message key="back"/></button></c:otherwise>
                        </c:choose>
                        <button name="action" value="${n == 6 ? 'confirmer' : 'suivant'}" ${n == 1 and (empty vue.demarches() or empty vue.annexes()) ? 'disabled' : ''}><fmt:message key="${n == 6 ? 'confirm' : 'next'}"/> →</button>
                    </c:otherwise>
                </c:choose>
            </div>
        </form>
    </section>
    <c:if test="${n < 7}">
        <details>
            <summary><fmt:message key="reset"/></summary>
            <p><fmt:message key="warning"/></p>
            <form method="post" action="${root}/depot">
                <mc:jetonDepot/>
                <button class="secondary" name="action" value="recommencer"><fmt:message key="clear"/></button>
            </form>
        </details>
    </c:if>
</main>
</body>
</html>
