<%@ tag pageEncoding="UTF-8" body-content="empty" %>
<header>
    <div class="wrap bar">
        <a class="brand" href="${pageContext.request.contextPath}/">
            <svg width="36" height="36" viewBox="0 0 36 36" aria-hidden="true">
                <rect width="36" height="36" rx="10" fill="#086254"/>
                <path d="M7 28V13l11-7 11 7v15h-5V17l-6-4-6 4v11zm9 0v-8l2-1.5 2 1.5v8" fill="white"/>
            </svg>
            MuniCity
        </a>
        <span>${requestScope.demonstration ? 'Données fictives' : 'Portail citoyen'}</span>
    </div>
</header>
