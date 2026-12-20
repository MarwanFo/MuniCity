<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="fr">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Rendez-vous au guichet · MuniCity</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/reservation.css">
</head>
<body>
<header>
    <div class="wrap bar">
        <a class="brand" href="${pageContext.request.contextPath}/">
            <svg width="36" height="36" viewBox="0 0 36 36" aria-hidden="true">
                <rect width="36" height="36" rx="10" fill="#086254"/>
                <path d="M7 28V13l11-7 11 7v15h-5V17l-6-4-6 4v11zm9 0v-8l2-1.5 2 1.5v8" fill="white"/>
            </svg>
            MuniCity
        </a>
        <span>Portail citoyen</span>
    </div>
</header>
<main class="wrap">
    <section class="intro">
        <div>
            <p class="kicker">Bienvenue sur MuniCity</p>
            <h1>Rendez-vous au guichet</h1>
            <p>Choisissez une annexe et l’horaire qui vous convient.</p>
        </div>
        <img src="${pageContext.request.contextPath}/annexe.svg" alt="" width="320" height="155">
    </section>

    <c:choose>
        <c:when test="${not empty erreur}">
            <p class="notice error" role="alert"><c:out value="${erreur}"/></p>
        </c:when>
        <c:when test="${not empty confirmation}">
            <section class="notice success" role="status">
                <strong>Votre rendez-vous est enregistré.</strong>
                <c:forEach items="${creneaux}" var="slot">
                    <c:if test="${slot.id eq creneauReserve}">
                        <p><c:out value="${slot.annexe}"/> · ${slot.jour} · ${slot.horaire}</p>
                    </c:if>
                </c:forEach>
                <p>Référence <code><c:out value="${confirmation}"/></code></p>
            </section>
        </c:when>
        <c:when test="${empty csrf and not empty creneaux}">
            <p class="notice">La réservation nécessite un compte citoyen connecté.</p>
        </c:when>
    </c:choose>

    <div class="section-title">
        <h2>Prochains créneaux</h2>
        <span>Heure du Maroc</span>
    </div>
    <c:choose>
        <c:when test="${empty creneaux}">
            <section class="empty">
                <svg width="54" height="54" viewBox="0 0 54 54" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" aria-hidden="true">
                    <rect x="7" y="10" width="40" height="36" rx="7"/>
                    <path d="M7 21h40M17 6v9M37 6v9M20 33h14"/>
                </svg>
                <h3>Aucun créneau prévu</h3>
                <p>Les nouveaux horaires apparaîtront ici dès leur publication par les annexes.</p>
                <a href="${pageContext.request.contextPath}/rendez-vous">Actualiser les horaires</a>
            </section>
        </c:when>
        <c:otherwise>
            <form method="post" action="${pageContext.request.contextPath}/rendez-vous">
                <c:if test="${not empty csrf}">
                    <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
                </c:if>
                <c:forEach items="${creneaux}" var="slot" varStatus="row">
                    <article aria-labelledby="slot-${row.index}">
                        <div id="slot-${row.index}" class="detail">
                            <div><h3><c:out value="${slot.annexe}"/></h3><c:out value="${slot.ville}"/></div>
                            <div><strong>${slot.horaire}</strong>${slot.jour}</div>
                        </div>
                        <c:choose>
                            <c:when test="${slot.reserve}"><span class="booked">Déjà réservé</span></c:when>
                            <c:when test="${slot.restantes le 0}"><span>Complet</span></c:when>
                            <c:otherwise>
                                <span class="free">${slot.restantes} ${slot.restantes == 1 ? 'place libre' : 'places libres'}</span>
                                <c:if test="${not empty csrf}">
                                    <button type="submit" name="creneau" value="${slot.id}" aria-describedby="slot-${row.index}">Réserver</button>
                                </c:if>
                            </c:otherwise>
                        </c:choose>
                    </article>
                </c:forEach>
            </form>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
