<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="mc" tagdir="/WEB-INF/tags" %>
<!doctype html>
<html lang="fr">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Mon compte · MuniCity</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/compte.css">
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
            <p class="kicker">Espace citoyen</p>
            <h1>Mon compte</h1>
            <c:if test="${not archive}">
                <p>${version == -1 ? 'Complétez votre profil pour accéder aux services municipaux.' : 'Mettez à jour vos informations personnelles et celles de votre foyer.'}</p>
            </c:if>
        </div>
        <img src="${pageContext.request.contextPath}/annexe.svg" alt="" width="320" height="155">
    </section>
    <c:if test="${not empty erreur}">
        <p class="notice error" role="alert"><c:out value="${erreur}"/></p>
    </c:if>
    <c:if test="${not empty succes}">
        <p class="notice success" role="status"><c:out value="${succes}"/></p>
    </c:if>
    <c:choose>
        <c:when test="${archive}">
            <section class="panel" role="status">
                <h2>Votre compte est archivé</h2>
                <p>Votre historique est conservé. Vous ne pouvez plus modifier ce profil ni prendre de nouveau rendez-vous.</p>
            </section>
        </c:when>
        <c:otherwise>
            <form method="post" action="${pageContext.request.contextPath}/mon-compte">
                <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
                <input type="hidden" name="version" value="${version}">
                <input type="hidden" name="action" value="enregistrer">
                <section class="panel">
                    <h2>Identité</h2>
                    <p>Tous les champs sont obligatoires. Reprenez les informations de votre carte nationale.</p>
                    <div class="fields">
                        <mc:champ cle="prenom" libelle="Prénom" limite="100" auto="given-name"/>
                        <mc:champ cle="nom" libelle="Nom" limite="100" auto="family-name"/>
                        <mc:champ cle="cin" libelle="Numéro de CIN" limite="32"/>
                    </div>
                </section>
                <section class="panel">
                    <h2>Adresse de résidence</h2>
                    <div class="fields">
                        <mc:champ cle="rue" libelle="Numéro, rue et quartier" limite="255" auto="address-line1"/>
                        <mc:champ cle="ville" libelle="Ville" limite="100" auto="address-level2"/>
                        <mc:champ cle="codePostal" libelle="Code postal (5 chiffres)" limite="5" auto="postal-code" numerique="oui"/>
                    </div>
                </section>
                <section class="panel">
                    <h2>Composition du foyer</h2>
                    <p>Comptez toutes les personnes de votre foyer, vous compris. Indiquez 0 si nécessaire.</p>
                    <div class="fields">
                        <mc:champ cle="adultes" libelle="Nombre d’adultes" limite="9" numerique="oui"/>
                        <mc:champ cle="mineurs" libelle="Nombre de mineurs" limite="9" numerique="oui"/>
                    </div>
                </section>
                <div class="actions">
                    <button type="submit">${version == -1 ? 'Créer mon compte' : 'Enregistrer les modifications'}</button>
                </div>
            </form>
            <c:if test="${version >= 0}">
                <details class="panel">
                    <summary>Archiver mon compte</summary>
                    <p>Votre historique sera conservé. Vous ne pourrez plus modifier ce profil ni prendre de nouveau rendez-vous.</p>
                    <form method="post" action="${pageContext.request.contextPath}/mon-compte">
                        <input type="hidden" name="csrf" value="<c:out value='${csrf}'/>">
                        <input type="hidden" name="version" value="${version}">
                        <input type="hidden" name="action" value="archiver">
                        <label class="confirmation"><input type="checkbox" name="confirmation" value="oui" required>
                            Je confirme l’archivage de mon compte citoyen.</label>
                        <button type="submit" class="secondary">Confirmer l’archivage</button>
                    </form>
                </details>
            </c:if>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
