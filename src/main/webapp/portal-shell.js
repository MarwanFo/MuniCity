// The service UIs are separate applications; load the same role-aware portal shell.
fetch('/municity/navigation', { credentials: 'same-origin' })
    .then(response => {
        if (!response.ok) throw new Error('navigation unavailable');
        return response.text();
    })
    .then(markup => {
        const fragment = new DOMParser().parseFromString(markup, 'text/html');
        const header = fragment.querySelector('.mc-header');
        const footer = fragment.querySelector('.mc-footer');
        if (header) {
            const oldHeader = document.querySelector('body > header');
            const serviceLanguageToggle = oldHeader?.querySelector('#lang-toggle');
            if (serviceLanguageToggle) {
                header.querySelector('.mc-languages')?.replaceWith(serviceLanguageToggle);
            }
            for (const link of header.querySelectorAll('.mc-nav a')) {
                link.setAttribute('aria-current', new URL(link.getAttribute('href'), location.origin).pathname === location.pathname ? 'true' : 'false');
            }
            oldHeader?.replaceWith(header);
        }
        if (footer && !document.querySelector('body > .mc-footer')) document.body.append(footer);
    })
    .catch(() => {
        // Keep the service's own header if the portal is temporarily unavailable.
    });
