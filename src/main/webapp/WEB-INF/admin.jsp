<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%@ taglib prefix="mc" tagdir="/WEB-INF/tags" %>
<c:set var="root" value="${pageContext.request.contextPath}"/>
<c:set var="url" value="${root}/admin/${section}"/>
<!doctype html>
<html lang="fr">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>Administration · MuniCity</title>
    <link rel="stylesheet" href="${root}/admin.css">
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
        <span>Espace municipal</span>
    </div>
</header>
<main class="wrap">
    <div class="hero">
        <div><h1>Administration</h1><p>Gérez les services municipaux et les accès au portail.</p></div>
        <img src="${root}/annexe.svg" alt="">
    </div>
    <nav aria-label="Administration">
        <a href="${root}/admin/annexes" aria-current="${section == 'annexes'}">Annexes</a>
        <a href="${root}/admin/services" aria-current="${section == 'services'}">Services</a>
        <a href="${root}/admin/demarches" aria-current="${section == 'demarches'}">Démarches</a>
        <a href="${root}/admin/utilisateurs" aria-current="${section == 'utilisateurs'}">Utilisateurs et rôles</a>
    </nav>
    <c:if test="${not empty message}"><p class="notice" role="status"><c:out value="${message}"/></p></c:if>
    <c:if test="${not empty erreur}"><p class="notice error" role="alert"><c:out value="${erreur}"/></p></c:if>
    <c:choose>
        <c:when test="${section == 'utilisateurs'}">
            <div class="layout">
                <section>
                    <h2>Rechercher un compte</h2>
                    <form method="post" action="${url}">
                        <mc:adminToken/>
                        <label>Identifiant exact<input name="login" required maxlength="128"></label>
                        <button name="action" value="chercher">Rechercher</button>
                    </form>
                    <c:if test="${not empty compte}">
                        <article>
                            <h3><c:out value="${compte.login()}"/></h3>
                            <p>${compte.actif() ? 'Compte actif' : 'Compte désactivé'}</p>
                            <form method="post" action="${url}">
                                <mc:adminToken/>
                                <input type="hidden" name="id" value="${compte.id()}">
                                <button class="link" name="action" value="${compte.actif() ? 'desactiver' : 'activer'}">
                                    ${compte.actif() ? 'Désactiver' : 'Activer'} le compte
                                </button>
                            </form>
                        </article>
                        <h3>Rôles attribués directement</h3>
                        <c:forEach items="${roles}" var="droit">
                            <c:set var="present" value="${compte.roles().contains(droit)}"/>
                            <form class="row" method="post" action="${url}">
                                <mc:adminToken/>
                                <input type="hidden" name="id" value="${compte.id()}">
                                <input type="hidden" name="role" value="${droit}">
                                <span>${droit}</span>
                                <button class="link" name="action" value="${present ? 'retirer' : 'attribuer'}">
                                    ${present ? 'Retirer' : 'Attribuer'}
                                </button>
                            </form>
                        </c:forEach>
                    </c:if>
                </section>
                <section>
                    <h2>Nouveau compte</h2>
                    <p>Le compte reste désactivé jusqu’à son activation. Les mots de passe sont gérés dans Keycloak.</p>
                    <form method="post" action="${url}">
                        <mc:adminToken/>
                        <label>Identifiant<input name="login" required maxlength="128"></label>
                        <button name="action" value="creer">Créer le compte</button>
                    </form>
                </section>
            </div>
        </c:when>
        <c:otherwise>
            <c:set var="dem" value="${section == 'demarches'}"/>
            <c:set var="ann" value="${section == 'annexes'}"/>
            <c:set var="edition" value="${not empty fiche}"/>
            <div class="layout">
                <section>
                    <h2>${ann ? 'Annexes municipales' : dem ? 'Types de démarches' : 'Services municipaux'}</h2>
                    <c:set var="liste" value="${ann ? annexes : dem ? demarches : services}"/>
                    <c:if test="${empty liste}"><p>Aucune fiche enregistrée.</p></c:if>
                    <c:forEach items="${liste}" var="item">
                        <c:set var="actif" value="${ann or dem ? item.active() : item.actif()}"/>
                        <article>
                            <div class="row">
                                <small><c:out value="${item.code()}"/><c:if test="${dem}"> · v${item.revision()}</c:if></small>
                                <span class="badge ${actif ? '' : 'off'}">${actif ? 'En activité' : 'Archivé'}</span>
                            </div>
                            <h3><c:out value="${dem ? item.libelle() : item.nom()}"/></h3>
                            <c:if test="${ann}"><p><c:out value="${item.rue()}"/> · <c:out value="${item.postal()}"/> <c:out value="${item.ville()}"/></p></c:if>
                            <c:if test="${dem}"><p><c:out value="${item.nomService()}"/> · ${item.jours()} j · ${item.frais()} MAD</p></c:if>
                            <div class="actions">
                                <a href="${url}?edit=${item.id()}#fiche">${dem ? 'Nouvelle version' : 'Modifier'}</a>
                                <c:if test="${not dem or actif}">
                                    <form method="post" action="${url}">
                                        <mc:adminToken/>
                                        <input type="hidden" name="id" value="${item.id()}">
                                        <input type="hidden" name="version" value="${item.version()}">
                                        <button class="link" name="action" value="${dem ? 'archiver' : 'basculer'}">${actif ? 'Archiver' : 'Réactiver'}</button>
                                    </form>
                                </c:if>
                            </div>
                        </article>
                    </c:forEach>
                </section>
                <section id="fiche">
                    <h2>${edition ? (dem ? 'Nouvelle version' : 'Modifier la fiche') : (dem ? 'Nouvelle démarche' : ann ? 'Nouvelle annexe' : 'Nouveau service')}</h2>
                    <c:if test="${dem and empty services}"><p><a href="${root}/admin/services">Activez ou créez un service</a> pour publier une démarche.</p></c:if>
                    <form method="post" action="${url}">
                        <mc:adminToken/>
                        <c:if test="${edition}">
                            <input type="hidden" name="id" value="${fiche.id()}">
                            <input type="hidden" name="version" value="${fiche.version()}">
                        </c:if>
                        <label>Code<input name="code" maxlength="32" required ${edition ? 'readonly' : ''} value="${fn:escapeXml(fiche.code())}"></label>
                        <label>Nom<input name="nom" maxlength="160" required value="${fn:escapeXml(dem ? fiche.libelle() : fiche.nom())}"></label>
                        <c:if test="${ann}">
                            <label>Rue<input name="rue" maxlength="255" required value="${fn:escapeXml(fiche.rue())}"></label>
                            <label>Ville<input name="ville" maxlength="100" required value="${fn:escapeXml(fiche.ville())}"></label>
                            <label>Code postal<input name="postal" maxlength="10" required value="${fn:escapeXml(fiche.postal())}"></label>
                        </c:if>
                        <c:if test="${dem}">
                            <label>Service<select required name="service">
                                <option value="">Choisir un service actif</option>
                                <c:forEach items="${services}" var="s">
                                    <option value="${s.id()}" ${s.id() == fiche.service() ? 'selected' : ''}><c:out value="${s.nom()}"/></option>
                                </c:forEach>
                            </select></label>
                            <label>Délai en jours<input type="number" name="jours" min="0" required value="${fiche.jours()}"></label>
                            <label>Frais en MAD<input type="number" step="0.01" min="0" max="9999999999.99" name="frais" required value="${fiche.frais()}"></label>
                            <p>Un type de pièce par ligne. Indiquez uniquement les intitulés.</p>
                            <label>Pièces obligatoires<textarea name="obligatoires" rows="3"><c:out value="${fiche.obligatoires()}"/></textarea></label>
                            <label>Pièces facultatives<textarea name="facultatives" rows="2"><c:out value="${fiche.facultatives()}"/></textarea></label>
                        </c:if>
                        <div class="actions">
                            <button name="action" value="${dem ? 'publier' : 'enregistrer'}" ${dem and empty services ? 'disabled' : ''}>${dem ? 'Publier' : 'Enregistrer'}</button>
                            <c:if test="${edition}"><a href="${url}">Annuler</a></c:if>
                        </div>
                    </form>
                </section>
            </div>
        </c:otherwise>
    </c:choose>
</main>
</body>
</html>
