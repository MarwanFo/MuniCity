package ma.municity.api;

import jakarta.ejb.EJB;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.SecurityContext;
import ma.municity.dto.FicheDemarche;
import ma.municity.dto.TableauBord;
import ma.municity.service.CacheMunicipal;

import java.util.List;

@Path("/")
@Produces(MediaType.APPLICATION_JSON)
public class Referentiels {
    @EJB CacheMunicipal cache;

    @GET
    @Path("demarches")
    public List<FicheDemarche> demarches() {
        return cache.demarches();
    }

    @GET
    @Path("admin/tableau")
    public TableauBord tableau(@Context SecurityContext utilisateur) {
        if (utilisateur.getUserPrincipal() == null) throw new NotAuthorizedException("Bearer");
        if (!utilisateur.isUserInRole("ADMIN")) throw new ForbiddenException();
        return cache.tableau();
    }
}
