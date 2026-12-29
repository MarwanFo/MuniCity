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
import java.util.Set;
import java.util.regex.Pattern;

@WebServlet("/finances/*")
public class FinancesServlet extends HttpServlet {
    private static final Set<String> READ = Set.of("/payments", "/taxes/assets", "/taxes/notices");
    private static final Set<String> WRITE = Set.of("/payments", "/taxes/assets", "/taxes/notices/issue");
    private static final Pattern ASSET = Pattern.compile("/(?:payments/ui/(?:index\\.html|payments\\.(?:js|css)|annexe\\.svg)|taxes/ui/(?:index\\.html|taxes\\.(?:js|css)|annexe\\.svg))");
    private static final Pattern DETAIL = Pattern.compile("/(?:payments/[A-Za-z0-9_-]{1,64}/receipt\\.pdf|taxes/notices/[0-9a-fA-F-]{36})");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    @Inject OpenIdContext identity;
    private final HttpClient transport;
    private final String gateway;

    public FinancesServlet() { this(HTTP, System.getenv("MUNICITY_GATEWAY_URL")); }

    FinancesServlet(HttpClient transport, String gateway) {
        this.transport = transport;
        this.gateway = gateway;
    }

    @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        forward(req, res, false);
    }

    @Override protected void doPost(HttpServletRequest req, HttpServletResponse res) throws IOException {
        forward(req, res, true);
    }

    private void forward(HttpServletRequest req, HttpServletResponse res, boolean write) throws IOException {
        String path = req.getPathInfo();
        res.setHeader("Cache-Control", "no-store");
        if (req.getUserPrincipal() == null) { res.sendError(401); return; }
        if (path == null || !(write ? WRITE.contains(path) : READ.contains(path)
                || ASSET.matcher(path).matches() || DETAIL.matcher(path).matches())) { res.sendError(404); return; }
        boolean payments = path.startsWith("/payments");
        boolean manager = req.isUserInRole("ADMIN") || (payments && req.isUserInRole("REGISSEUR"));
        boolean reader = manager || req.isUserInRole("CITOYEN") || (!payments && (req.isUserInRole("INSTRUCTEUR")
                || req.isUserInRole("RESPONSABLE_SERVICE") || req.isUserInRole("REGISSEUR")));
        if (!reader || (write && !manager)) { res.sendError(403); return; }
        var access = identity.getAccessToken();
        if (access == null || access.isExpired()) { res.sendError(401); return; }
        var request = HttpRequest.newBuilder(URI.create(gateway + "/api/v1" + path))
                .timeout(Duration.ofSeconds(15)).header("Authorization", "Bearer " + access.getToken());
        if (write) {
            if (!"application/json".equalsIgnoreCase(req.getContentType())) { res.sendError(415); return; }
            byte[] body = req.getInputStream().readNBytes(16385);
            if (body.length > 16384) { res.sendError(413); return; }
            String key = req.getHeader("Idempotency-Key");
            if (key != null && payments) request.header("Idempotency-Key", key);
            request.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofByteArray(body));
        }
        try {
            var reply = transport.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
            try (var stream = reply.body()) {
                res.setStatus(reply.statusCode());
                res.setContentType(reply.headers().firstValue("Content-Type").orElse("application/octet-stream"));
                if (path.endsWith("/ui/index.html") && reply.statusCode() == 200) {
                    String csrf = (String) req.getSession().getAttribute("portail.csrf");
                    String html = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                    String meta = "<meta name=\"portal-base\" content=\"" + req.getContextPath() + "/finances\">"
                            + "<meta name=\"portal-csrf\" content=\"" + csrf + "\">"
                            + "<meta name=\"portal-write\" content=\"" + manager + "\">";
                    res.setCharacterEncoding("UTF-8");
                    res.getWriter().write(html.replace("=\"/api/v1/", "=\"" + req.getContextPath() + "/finances/")
                            .replace("</head>", meta + "</head>"));
                } else {
                    reply.headers().firstValue("Content-Disposition").ifPresent(value -> res.setHeader("Content-Disposition", value));
                    stream.transferTo(res.getOutputStream());
                }
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            res.sendError(503);
        } catch (IOException error) {
            if (!res.isCommitted()) res.sendError(502);
        }
    }
}
