package ma.municity.report;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class ReportPriorityService {
    private static final Pattern HAZARD = Pattern.compile(
            "(?iu)(chauss[ée]e\\s+effondr[ée]e|c[âa]ble\\s+[àa]\\s+nu|fuite\\s+d['’ ]?eau\\s+majeure)");
    private final JdbcTemplate db;

    public ReportPriorityService(JdbcTemplate db) { this.db = db; }

    @Transactional
    public void classify(UUID id) {
        var report = db.queryForMap("SELECT citizen_id, description, latitude, longitude, priority FROM report WHERE id=?", id);
        if ("URGENTE".equals(report.get("priority"))) return;
        String description = (String) report.get("description");
        double latitude = ((Number) report.get("latitude")).doubleValue();
        double longitude = ((Number) report.get("longitude")).doubleValue();
        boolean urgent = HAZARD.matcher(description).find() || samePlaceCitizens(latitude, longitude) >= 5;
        if (urgent && db.update("UPDATE report SET priority='URGENTE',updated_at=now() WHERE id=? AND priority='NORMALE'", id) == 1)
            db.update("INSERT INTO report_alert(report_id) VALUES (?)", id);
    }

    private int samePlaceCitizens(double latitude, double longitude) {
        double latRange = 0.00046; // approximately 50 m
        double lonRange = latRange / Math.max(0.1, Math.cos(Math.toRadians(latitude)));
        Set<String> citizens = new HashSet<>();
        db.query("SELECT citizen_id,latitude,longitude FROM report WHERE created_at>=? AND latitude BETWEEN ? AND ? AND longitude BETWEEN ? AND ?",
                rs -> {
                    if (distanceMetres(latitude, longitude, rs.getDouble("latitude"), rs.getDouble("longitude")) <= 50)
                        citizens.add(rs.getString("citizen_id"));
                }, OffsetDateTime.now().minusHours(24), latitude-latRange, latitude+latRange,
                longitude-lonRange, longitude+lonRange);
        return citizens.size();
    }

    private static double distanceMetres(double aLat, double aLon, double bLat, double bLon) {
        double p1 = Math.toRadians(aLat), p2 = Math.toRadians(bLat);
        double dp = p2-p1, dl = Math.toRadians(bLon-aLon);
        double h = Math.pow(Math.sin(dp/2), 2) + Math.cos(p1)*Math.cos(p2)*Math.pow(Math.sin(dl/2), 2);
        return 12_742_000 * Math.asin(Math.min(1, Math.sqrt(h)));
    }
}
