package ma.municity.controller;

import jakarta.annotation.security.DeclareRoles;
import jakarta.ejb.EJB;
import jakarta.json.Json;
import jakarta.json.JsonException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import ma.municity.service.PaiementsService;

import java.io.ByteArrayInputStream;
import java.io.IOException;

@WebServlet({"/api/v1/montants/*","/api/v1/suivi-paiements/*"})
@DeclareRoles("PAYMENT_SERVICE")
public class PaiementsServlet extends HttpServlet {
    @EJB
    PaiementsService service;

    private String identifiant(HttpServletRequest req,HttpServletResponse res,String chemin) throws IOException {
        res.setHeader("Cache-Control","no-store");
        if (req.getUserPrincipal()==null || !req.isUserInRole("PAYMENT_SERVICE")) {
            res.sendError(req.getUserPrincipal()==null ? 401 : 403);
            return null;
        }
        if (!chemin.equals(req.getServletPath())) {
            res.sendError(405);
            return null;
        }
        String path=req.getPathInfo();
        if (path==null || !path.matches("/[a-zA-Z0-9_:-]{1,128}")) {
            res.sendError(400);
            return null;
        }
        return path.substring(1);
    }

    @Override
    protected void doGet(HttpServletRequest req,HttpServletResponse res) throws IOException {
        String ref=identifiant(req,res,"/api/v1/montants");
        if (ref==null) return;
        var dto=service.montant(ref,req.getRemoteAddr());
        if (dto==null) res.sendError(404);
        else {
            res.setContentType("application/json;charset=UTF-8");
            res.getWriter().write(dto.toString());
        }
    }

    @Override
    protected void doPut(HttpServletRequest req,HttpServletResponse res) throws IOException {
        String id=identifiant(req,res,"/api/v1/suivi-paiements");
        if (id==null) return;
        if (req.getContentType()==null || !"application/json".equalsIgnoreCase(req.getContentType().split(";")[0])) {
            res.sendError(415);
            return;
        }
        byte[] contenu=req.getInputStream().readNBytes(8193);
        if (contenu.length>8192) {
            res.sendError(413);
            return;
        }
        try (var json=Json.createReader(new ByteArrayInputStream(contenu))) {
            res.setStatus(service.recevoir(id,json.readObject(),req.getRemoteAddr()));
        } catch (JsonException | ClassCastException e) {
            res.sendError(400);
        }
    }
}
