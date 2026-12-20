package ru.ithub.app;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.bind.annotation.*;

@RestController
public class BuyerController {
    private static final RowMapper<Buyer> ROW = (rs, row) ->
        new Buyer(rs.getLong("id"), rs.getString("full_name"), rs.getString("phone"));

    private final JdbcTemplate db;

    public BuyerController(JdbcTemplate db) {
        this.db = db;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "service", "buyers-service");
    }

    @GetMapping("/buyers")
    public List<Buyer> all() {
        return db.query("SELECT id, full_name, phone FROM buyers ORDER BY id", ROW);
    }

    @GetMapping("/buyers/{id}")
    public ResponseEntity<Buyer> one(@PathVariable long id) {
        return ResponseEntity.of(db.query(
            "SELECT id, full_name, phone FROM buyers WHERE id = ?", ROW, id
        ).stream().findFirst());
    }

    @PostMapping("/buyers")
    public ResponseEntity<?> create(@RequestBody BuyerInput input) {
        if (!input.valid()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Укажите имя и телефон"));
        }
        Long id = db.queryForObject(
            "INSERT INTO buyers (full_name, phone) VALUES (?, ?) RETURNING id",
            Long.class, input.fullName(), input.phone()
        );
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(new Buyer(id, input.fullName(), input.phone()));
    }

    @PutMapping("/buyers/{id}")
    public ResponseEntity<?> update(@PathVariable long id, @RequestBody BuyerInput input) {
        if (!input.valid()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Укажите имя и телефон"));
        }
        int changed = db.update(
            "UPDATE buyers SET full_name = ?, phone = ? WHERE id = ?",
            input.fullName(), input.phone(), id
        );
        if (changed == 0) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(new Buyer(id, input.fullName(), input.phone()));
    }

    @DeleteMapping("/buyers/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        int changed = db.update("DELETE FROM buyers WHERE id = ?", id);
        return changed == 0 ? ResponseEntity.notFound().build() : ResponseEntity.noContent().build();
    }

    public record Buyer(long id, String fullName, String phone) {}

    public record BuyerInput(String fullName, String phone) {
        boolean valid() {
            return fullName != null && !fullName.isBlank() && phone != null && !phone.isBlank();
        }
    }
}
