package ma.municity.controller;

import jakarta.annotation.security.DeclareRoles;
import jakarta.ejb.EJB;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import ma.municity.audit.LectureAudit;
import ma.municity.audit.LectureAudit.Filtre;
import ma.municity.audit.LectureAudit.Ligne;

import java.io.IOException;
import java.io.PrintWriter;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

@WebServlet({"/audit","/audit.csv"})
@DeclareRoles("ADMIN")
public class AuditServlet extends HttpServlet {
    private static final int PAGE=50;
    private static final int LOT=500;
    @EJB
    LectureAudit lecture;

    @Override
    protected void doGet(HttpServletRequest req,HttpServletResponse res) throws IOException,ServletException {
        res.setHeader("Cache-Control","private, no-store");
        res.setHeader("Referrer-Policy","no-referrer");
        res.setHeader("X-Content-Type-Options","nosniff");
        if (req.getUserPrincipal()==null || !req.isUserInRole("ADMIN")) {
            res.sendError(req.getUserPrincipal()==null ? 401 : 403);
            return;
        }
        Filtre f;
        long avant;
        try {
            String type=param(req,"entite",32);
            if (!Set.of("","demande","piece","document","delegation","journal","citoyen","paiement").contains(type))
                throw new IllegalArgumentException();
            f=new Filtre(param(req,"acteur",255),type,param(req,"reference",128),
                    date(param(req,"debut",10)),date(param(req,"fin",10)));
            String curseur=param(req,"avant",19);
            avant=curseur.isEmpty() ? 0 : Long.parseLong(curseur);
            if (avant<0 || (f.debut()!=null && f.fin()!=null && f.fin().isBefore(f.debut())))
                throw new IllegalArgumentException();
        } catch (DateTimeException | IllegalArgumentException e) {
            res.sendError(400);
            return;
        }
        boolean export="/audit.csv".equals(req.getServletPath());
        lecture.noter(export);
        if (export) {
            res.setContentType("text/csv;charset=UTF-8");
            res.setHeader("Content-Disposition","attachment; filename=\"audit-municity.csv\"");
            exporter(f,res.getWriter());
            return;
        }
        var lignes=lecture.page(f,avant,PAGE+1);
        if (lignes.size()>PAGE) {
            lignes=lignes.subList(0,PAGE);
            req.setAttribute("suite",lignes.getLast().id());
        }
        req.setAttribute("filtre",f);
        req.setAttribute("lignes",lignes);
        req.getRequestDispatcher("/WEB-INF/audit.jsp").forward(req,res);
    }

    private static String param(HttpServletRequest req,String nom,int max) {
        String valeur=req.getParameter(nom);
        if (valeur==null) return "";
        if (valeur.length()>max || valeur.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException();
        return valeur.strip();
    }

    private static LocalDate date(String texte) {
        return texte.isEmpty() ? null : LocalDate.parse(texte);
    }

    private void exporter(Filtre f,PrintWriter sortie) {
        sortie.write("\ufeffId;Date (Africa/Casablanca);Acteur;Action;Entité;Référence;IP;Résultat;Corrélation\r\n");
        long avant=0;
        while (true) {
            List<Ligne> lot=lecture.page(f,avant,LOT);
            for (Ligne l:lot) {
                sortie.write(String.join(";",Long.toString(l.id()),csv(l.date()),csv(l.acteur()),csv(l.action()),
                        csv(l.entite()),csv(l.reference()),csv(l.ip()),csv(l.resultat()),csv(l.correlation()))+"\r\n");
            }
            if (lot.size()<LOT || sortie.checkError()) return;
            avant=lot.getLast().id();
        }
    }

    static String csv(String valeur) {
        String texte=valeur.replaceAll("[\\p{Cc}\\p{Cf}]"," ").strip();
        if (!texte.isEmpty() && "=+-@".indexOf(texte.charAt(0))>=0) texte="'"+texte;
        return "\""+texte.replace("\"","\"\"")+"\"";
    }
}
