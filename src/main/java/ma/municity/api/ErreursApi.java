package ma.municity.api;

import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

@Provider
public class ErreursApi implements ExceptionMapper<Exception> {
    public record Erreur(int status, String message) {}

    @Override
    public Response toResponse(Exception cause) {
        Response.ResponseBuilder reponse;
        int statut;
        if (cause instanceof WebApplicationException http) {
            statut = http.getResponse().getStatus();
            reponse = Response.fromResponse(http.getResponse());
        } else {
            statut = 500;
            reponse = Response.serverError();
        }
        var code = Response.Status.fromStatusCode(statut);
        return reponse.type(MediaType.APPLICATION_JSON_TYPE)
                .entity(new Erreur(statut, code == null ? "Erreur" : code.getReasonPhrase())).build();
    }
}
