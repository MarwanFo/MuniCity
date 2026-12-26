package ma.municity.notification.api;

import jakarta.inject.Inject;
import jakarta.json.Json;
import jakarta.json.JsonArrayBuilder;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import ma.municity.notification.model.UserNotification;
import ma.municity.notification.service.NotificationHistoryService;
import ma.municity.notification.service.NotificationHistoryService.NotificationPage;
import ma.municity.notification.ws.NotificationWebSocketEndpoint;

import java.util.UUID;

@Path("/notifications")
@Produces(MediaType.APPLICATION_JSON)
public class NotificationHistoryResource {

    @Inject
    NotificationHistoryService historyService;

    @GET
    public Response listNotifications(
            @HeaderParam("X-Auth-Citizen-Id") String citizenId,
            @QueryParam("page") @DefaultValue("0") int page,
            @QueryParam("size") @DefaultValue("10") int size) {
        if (citizenId == null || citizenId.isBlank()) {
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity("{\"status\":401,\"error\":\"UNAUTHORIZED\",\"message\":\"Authentification requise.\"}")
                    .build();
        }
        NotificationPage result = historyService.listForCitizen(citizenId.trim(), page, size);
        JsonArrayBuilder itemsArr = Json.createArrayBuilder();
        for (UserNotification n : result.items()) {
            itemsArr.add(Json.createReader(new java.io.StringReader(NotificationWebSocketEndpoint.toJson(n))).readObject());
        }
        String json = Json.createObjectBuilder()
                .add("page", result.page())
                .add("size", result.size())
                .add("totalItems", result.totalItems())
                .add("unreadCount", result.unreadCount())
                .add("items", itemsArr)
                .build()
                .toString();
        return Response.ok(json).build();
    }

    @POST
    @Path("/{id}/read")
    public Response markAsRead(
            @PathParam("id") String idRaw,
            @HeaderParam("X-Auth-Citizen-Id") String citizenId) {
        if (citizenId == null || citizenId.isBlank()) {
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity("{\"status\":401,\"error\":\"UNAUTHORIZED\",\"message\":\"Authentification requise.\"}")
                    .build();
        }
        UUID id;
        try {
            id = UUID.fromString(idRaw);
        } catch (IllegalArgumentException ex) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"status\":400,\"error\":\"VALIDATION_ERROR\",\"message\":\"Identifiant invalide.\"}")
                    .build();
        }
        boolean updated = historyService.markAsRead(id, citizenId.trim());
        if (!updated) {
            return Response.status(Response.Status.FORBIDDEN)
                    .entity("{\"status\":403,\"error\":\"FORBIDDEN\",\"message\":\"Accès interdit à cette notification.\"}")
                    .build();
        }
        return Response.ok("{\"status\":\"READ\",\"id\":\"" + id + "\"}").build();
    }
}

