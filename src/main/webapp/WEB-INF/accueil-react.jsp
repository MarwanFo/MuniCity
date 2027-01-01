<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" session="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!doctype html>
<html lang="${lang}">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <meta name="theme-color" content="#073d38">
    <title>MuniCity · Portail communal</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/nouveau/assets/index.css">
</head>
<body>
<div id="root"
     data-portal="true"
     data-lang="${lang}"
     data-connected="${connecte}"
     data-citizen="${citoyen}"
     data-instructor="${instructeur}"
     data-manager="${responsable}"
     data-counter="${guichet}"
     data-cashier="${regisseur}"
     data-admin="${administrateur}"
     data-technician="${technicienVoirie}"
     data-finance="${financesDisponibles}"
     data-reports="${signalementsDisponibles}"
     data-login="${connexionDisponible}"
     data-catalog="${catalogueDisponible}"
     data-booking="${reservationDisponible}"
     data-account="${compteDisponible}"
     data-admin-available="${adminDisponible}"
     data-csrf="<c:out value='${jetonPortail}'/>"></div>
<script type="module" src="${pageContext.request.contextPath}/nouveau/assets/app.js"></script>
</body>
</html>
