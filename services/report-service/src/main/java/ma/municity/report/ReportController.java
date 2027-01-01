package ma.municity.report;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {
    private final JdbcTemplate db;
    private final Path photos;

    public ReportController(JdbcTemplate db, @org.springframework.beans.factory.annotation.Value("${REPORT_PHOTO_DIR:/var/lib/municity/reports}") String photoDir) {
        this.db = db;
        this.photos = Path.of(photoDir);
    }

    public record NewReport(@NotNull Category category, @NotBlank @Size(max=2000) String description,
                            @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
                            @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude,
                            boolean urgent) { }
    public enum Category { VOIRIE, ECLAIRAGE, PROPRETE }
    public enum Status { SIGNALE, QUALIFIE, AFFECTE, RESOLU, CLOTURE }
    public record Report(UUID id, String citizenId, Category category, String description,
                         double latitude, double longitude, String priority, Status status,
                         String assignedTo, boolean hasPhoto, OffsetDateTime createdAt) { }

    private String citizen(HttpServletRequest req) {
        if (!roles(req).contains("CITOYEN") || req.getHeader("X-Auth-Citizen-Id") == null)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return req.getHeader("X-Auth-Citizen-Id");
    }
    private Set<String> roles(HttpServletRequest req) {
        String value = req.getHeader("X-Auth-Roles");
        if (value == null || req.getHeader("X-Auth-Sub") == null)
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return new HashSet<>(Arrays.asList(value.split(",")));
    }
    private void staff(HttpServletRequest req) {
        if (!roles(req).contains("TECHNICIEN_VOIRIE") && !roles(req).contains("ADMIN"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    private Report map(ResultSet rs, int row) throws SQLException {
        return new Report(rs.getObject("id", UUID.class), rs.getString("citizen_id"),
                Category.valueOf(rs.getString("category")), rs.getString("description"),
                rs.getDouble("latitude"), rs.getDouble("longitude"), rs.getString("priority"),
                Status.valueOf(rs.getString("status")), rs.getString("assigned_to"),
                rs.getString("photo_path") != null, rs.getObject("created_at", OffsetDateTime.class));
    }
    private Report find(UUID id) {
        return db.query("SELECT * FROM report WHERE id=?", this::map, id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
    private void ownerOrStaff(HttpServletRequest req, Report report) {
        Set<String> roles = roles(req);
        if (roles.contains("ADMIN")) return;
        if (roles.contains("TECHNICIEN_VOIRIE") &&
                (report.assignedTo() == null && (report.status() == Status.SIGNALE || report.status() == Status.QUALIFIE)
                        || req.getHeader("X-Auth-Sub").equals(report.assignedTo()))) return;
        if (!roles.contains("CITOYEN") || !report.citizenId().equals(req.getHeader("X-Auth-Citizen-Id")))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    @PostMapping
    @Transactional
    public ResponseEntity<Report> create(@Valid @RequestBody NewReport body, HttpServletRequest req) {
        String citizenId = citizen(req);
        UUID id = UUID.randomUUID();
        db.update("INSERT INTO report(id,citizen_id,category,description,latitude,longitude,priority,status) VALUES (?,?,?,?,?,?,?,'SIGNALE')",
                id, citizenId, body.category().name(), body.description(), body.latitude(), body.longitude(),
                body.urgent() ? "URGENTE" : "NORMALE");
        db.update("INSERT INTO report_event(report_id,actor,to_status) VALUES (?,?,?)", id, req.getHeader("X-Auth-Sub"), "SIGNALE");
        db.update("INSERT INTO report_outbox(report_id) VALUES (?)", id);
        if (body.urgent()) db.update("INSERT INTO report_alert(report_id) VALUES (?)", id);
        return ResponseEntity.status(HttpStatus.CREATED).body(find(id));
    }

    @GetMapping
    public List<Report> list(HttpServletRequest req) {
        Set<String> roles = roles(req);
        if (roles.contains("TECHNICIEN_VOIRIE"))
            return db.query("SELECT * FROM report WHERE assigned_to=? OR (assigned_to IS NULL AND status IN ('SIGNALE','QUALIFIE')) ORDER BY CASE WHEN priority='URGENTE' THEN 0 ELSE 1 END, created_at DESC LIMIT 100", this::map, req.getHeader("X-Auth-Sub"));
        if (roles.contains("ADMIN")) return db.query("SELECT * FROM report ORDER BY CASE WHEN priority='URGENTE' THEN 0 ELSE 1 END, created_at DESC LIMIT 100", this::map);
        String citizenId = citizen(req);
        return db.query("SELECT * FROM report WHERE citizen_id=? ORDER BY created_at DESC LIMIT 100", this::map, citizenId);
    }

    @GetMapping("/{id}")
    public Report detail(@PathVariable UUID id, HttpServletRequest req) {
        Report report = find(id); ownerOrStaff(req, report); return report;
    }

    @PostMapping("/{id}/qualify")
    @Transactional
    public Report qualify(@PathVariable UUID id, HttpServletRequest req) { return move(id, Status.SIGNALE, Status.QUALIFIE, req); }

    @PostMapping("/{id}/assign")
    @Transactional
    public Report assign(@PathVariable UUID id, HttpServletRequest req) {
        staff(req);
        Report report = find(id);
        if (report.status() != Status.QUALIFIE) throw new ResponseStatusException(HttpStatus.CONFLICT);
        if (report.assignedTo() != null) throw new ResponseStatusException(HttpStatus.CONFLICT);
        int changed = db.update("UPDATE report SET assigned_to=?,status='AFFECTE',updated_at=now() WHERE id=? AND status='QUALIFIE' AND assigned_to IS NULL",
                req.getHeader("X-Auth-Sub"), id);
        if (changed != 1) throw new ResponseStatusException(HttpStatus.CONFLICT);
        event(id, req, report.status(), Status.AFFECTE);
        return find(id);
    }
    @PostMapping("/{id}/resolve")
    @Transactional
    public Report resolve(@PathVariable UUID id, HttpServletRequest req) { return move(id, Status.AFFECTE, Status.RESOLU, req); }
    @PostMapping("/{id}/close")
    @Transactional
    public Report close(@PathVariable UUID id, HttpServletRequest req) { return move(id, Status.RESOLU, Status.CLOTURE, req); }

    private Report move(UUID id, Status from, Status to, HttpServletRequest req) {
        staff(req);
        Report report = find(id);
        if (report.status() != from) throw new ResponseStatusException(HttpStatus.CONFLICT);
        if (from == Status.AFFECTE && !roles(req).contains("ADMIN")
                && !req.getHeader("X-Auth-Sub").equals(report.assignedTo()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        int changed = db.update("UPDATE report SET status=?,updated_at=now() WHERE id=? AND status=?", to.name(), id, from.name());
        if (changed != 1) throw new ResponseStatusException(HttpStatus.CONFLICT);
        event(id, req, from, to);
        return find(id);
    }
    private void event(UUID id, HttpServletRequest req, Status from, Status to) {
        db.update("INSERT INTO report_event(report_id,actor,from_status,to_status) VALUES (?,?,?,?)",
                id, req.getHeader("X-Auth-Sub"), from.name(), to.name());
    }

    @PostMapping(path="/{id}/photo", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public Report photo(@PathVariable UUID id, @RequestPart("file") MultipartFile file, HttpServletRequest req) throws IOException {
        Report report = find(id);
        if (!report.citizenId().equals(citizen(req))) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (report.status() != Status.SIGNALE) throw new ResponseStatusException(HttpStatus.CONFLICT);
        byte[] bytes = file.getBytes();
        if (bytes.length == 0 || bytes.length > 10 * 1024 * 1024) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
        String type;
        if (bytes.length > 3 && (bytes[0] & 255)==255 && (bytes[1] & 255)==216 && (bytes[2] & 255)==255) type="image/jpeg";
        else if (bytes.length > 7 && Arrays.equals(Arrays.copyOf(bytes, 8), new byte[]{(byte)137,80,78,71,13,10,26,10})) type="image/png";
        else throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        Files.createDirectories(photos);
        Path path = photos.resolve(UUID.randomUUID().toString());
        Files.write(path, bytes, StandardOpenOption.CREATE_NEW);
        db.update("UPDATE report SET photo_path=?,photo_type=?,updated_at=now() WHERE id=?", path.toString(), type, id);
        return find(id);
    }
    @GetMapping("/{id}/photo")
    public ResponseEntity<byte[]> photo(@PathVariable UUID id, HttpServletRequest req) throws IOException {
        Report report = find(id); ownerOrStaff(req, report);
        String path = db.queryForObject("SELECT photo_path FROM report WHERE id=?", String.class, id);
        if (path == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String type = db.queryForObject("SELECT photo_type FROM report WHERE id=?", String.class, id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(type)).header("Cache-Control", "no-store")
                .body(Files.readAllBytes(photos.resolve(Path.of(path).getFileName())));
    }
}
