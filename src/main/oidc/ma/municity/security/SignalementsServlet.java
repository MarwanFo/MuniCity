package ma.municity.security;

import jakarta.inject.Inject;
import jakarta.security.enterprise.identitystore.openid.OpenIdContext;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.*;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Pattern;

@WebServlet("/signalements/*")
public class SignalementsServlet extends HttpServlet {
    private static final Pattern API = Pattern.compile("/(?:[0-9a-fA-F-]{36}(?:/(?:photo|qualify|assign|resolve|close))?)?");
    private static final Pattern ASSET = Pattern.compile("/ui/(?:index\\.html|reports\\.js)");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    @Inject OpenIdContext identity;
    private final HttpClient transport;
    private final String gateway;

    public SignalementsServlet() { this(HTTP, System.getenv("MUNICITY_GATEWAY_URL")); }

    SignalementsServlet(HttpClient transport, String gateway) {
        this.transport = transport;
        this.gateway = gateway;
    }

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException { forward(req, res, false); }
    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException { forward(req, res, true); }

    private void forward(HttpServletRequest req, HttpServletResponse res, boolean write) throws IOException {
        String path = req.getPathInfo() == null ? "/" : req.getPathInfo();
        res.setHeader("Cache-Control", "no-store");
        if (req.getUserPrincipal() == null) { res.sendError(401); return; }
        if (!(API.matcher(path).matches() || (!write && ASSET.matcher(path).matches()))) {
            res.sendError(404); return;
        }
        boolean citizen = req.isUserInRole("CITOYEN");
        boolean staff = req.isUserInRole("TECHNICIEN_VOIRIE") || req.isUserInRole("ADMIN");
        if (!citizen && !staff) { res.sendError(403); return; }
        if (write && (path.matches("/[0-9a-fA-F-]{36}/(?:qualify|assign|resolve|close)") ? !staff : !citizen)) {
            res.sendError(403); return;
        }
        var token = identity.getAccessToken();
        if (token == null || token.isExpired()) { res.sendError(401); return; }
        var upstream = HttpRequest.newBuilder(URI.create(gateway + "/api/v1/reports" + (path.equals("/") ? "" : path)))
                .timeout(Duration.ofSeconds(25)).header("Authorization", "Bearer " + token.getToken());
        if (write) {
            String type = req.getContentType();
            if (type == null || !(type.equalsIgnoreCase("application/json") || type.startsWith("multipart/form-data;"))) {
                res.sendError(415); return;
            }
            byte[] data = req.getInputStream().readNBytes(11 * 1024 * 1024 + 1);
            if (data.length > 11 * 1024 * 1024) { res.sendError(413); return; }
            upstream.header("Content-Type", type).POST(HttpRequest.BodyPublishers.ofByteArray(data));
        }
        try {
            var reply = transport.send(upstream.build(), HttpResponse.BodyHandlers.ofInputStream());
            try (var body = reply.body()) {
                res.setStatus(reply.statusCode());
                res.setContentType(reply.headers().firstValue("Content-Type").orElse("application/octet-stream"));
                if (path.equals("/ui/index.html") && reply.statusCode() == 200) {
                    if (staff) req.getSession().setAttribute("signalements.staff", req.getUserPrincipal().getName());
                    String html = new String(body.readAllBytes(), StandardCharsets.UTF_8);
                    String base = req.getContextPath() + "/signalements";
                    String meta = "<meta name=\"portal-base\" content=\"" + base + "\">"
                            + "<meta name=\"portal-csrf\" content=\"" + req.getSession().getAttribute("portail.csrf") + "\">"
                            + "<meta name=\"portal-staff\" content=\"" + staff + "\">";
                    res.setCharacterEncoding("UTF-8");
                    res.getWriter().write(html.replace("</head>", meta + "</head>"));
                } else body.transferTo(res.getOutputStream());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); res.sendError(503);
        } catch (IOException e) {
            if (!res.isCommitted()) res.sendError(502);
        }
    }
}
