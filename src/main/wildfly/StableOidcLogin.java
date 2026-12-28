package org.wildfly.security.soteria.original;

import jakarta.enterprise.inject.spi.CDI;
import jakarta.security.enterprise.identitystore.openid.OpenIdContext;
import javax.security.auth.callback.Callback;
import javax.security.auth.callback.CallbackHandler;
import javax.security.auth.callback.UnsupportedCallbackException;
import java.io.IOException;

/** Registers the cached identity only when OIDC will not replace it in the same request. */
public final class StableOidcLogin {
    private StableOidcLogin() {}

    public static void registerCached(CallbackHandler handler, Callback[] callbacks)
            throws IOException, UnsupportedCallbackException {
        OpenIdContext context = CDI.current().select(OpenIdContext.class).get();
        if (context.getAccessToken().isExpired() || context.getIdentityToken().isExpired()) {
            // OIDC refresh validates the new tokens and registers the identity and roles once.
            return;
        }
        handler.handle(callbacks);
    }
}
