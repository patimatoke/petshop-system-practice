package ru.ithub.app;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@RestController
public class PetProductOrderController {
    private static final Logger log = LoggerFactory.getLogger(PetProductOrderController.class);
    private static final String CACHE_KEY = "pet-product-orders:all";
    private static final Duration CACHE_TTL = Duration.ofSeconds(30);
    private static final TypeReference<List<Order>> ORDER_LIST = new TypeReference<>() {};
    private static final RowMapper<Order> ROW = (rs, row) -> new Order(
        rs.getLong("id"), rs.getLong("buyer_id"), rs.getString("product"),
        rs.getString("brand"), rs.getInt("quantity"), rs.getBoolean("delivered")
    );

    private final JdbcTemplate db;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final RestClient buyers;
    private final RestClient notify;

    public PetProductOrderController(
        JdbcTemplate db,
        StringRedisTemplate redis,
        ObjectMapper json,
        @Value("${app.people-url}") String buyersUrl,
        @Value("${app.notify-url}") String notifyUrl
    ) {
        this.db = db;
        this.redis = redis;
        this.json = json;
        this.buyers = httpClient(buyersUrl);
        this.notify = httpClient(notifyUrl);
    }

    private static RestClient httpClient(String url) {
        var requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(Duration.ofSeconds(2));
        requests.setReadTimeout(Duration.ofSeconds(2));
        return RestClient.builder().baseUrl(url).requestFactory(requests).build();
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "service", "pet-product-orders-service");
    }

    @GetMapping("/pet-product-orders")
    public ResponseEntity<List<Order>> all() throws JsonProcessingException {
        String cached = redis.opsForValue().get(CACHE_KEY);
        if (cached != null) {
            return ResponseEntity.ok().header("X-Cache", "HIT")
                .body(json.readValue(cached, ORDER_LIST));
        }

        List<Order> orders = db.query(
            "SELECT * FROM pet_product_orders ORDER BY id", ROW
        );
        redis.opsForValue().set(CACHE_KEY, json.writeValueAsString(orders), CACHE_TTL);
        return ResponseEntity.ok().header("X-Cache", "MISS").body(orders);
    }

    @GetMapping("/pet-product-orders/{id}")
    public ResponseEntity<Order> one(@PathVariable long id) {
        return ResponseEntity.of(db.query(
            "SELECT * FROM pet_product_orders WHERE id = ?", ROW, id
        ).stream().findFirst());
    }

    @PostMapping("/pet-product-orders")
    public ResponseEntity<?> create(@RequestBody OrderInput input) {
        ResponseEntity<?> error = validate(input);
        if (error != null) {
            return error;
        }

        Long id = db.queryForObject("""
            INSERT INTO pet_product_orders (buyer_id, product, brand, quantity, delivered)
            VALUES (?, ?, ?, ?, ?) RETURNING id
            """, Long.class, input.buyerId(), input.product(), input.brand(),
            input.quantity(), input.delivered());

        redis.delete(CACHE_KEY);
        sendNotification("Создан заказ №" + id + ": " + input.product());
        return ResponseEntity.status(HttpStatus.CREATED).body(input.toOrder(id));
    }

    @PutMapping("/pet-product-orders/{id}")
    public ResponseEntity<?> update(@PathVariable long id, @RequestBody OrderInput input) {
        ResponseEntity<?> error = validate(input);
        if (error != null) {
            return error;
        }

        int changed = db.update("""
            UPDATE pet_product_orders
            SET buyer_id = ?, product = ?, brand = ?, quantity = ?, delivered = ?
            WHERE id = ?
            """, input.buyerId(), input.product(), input.brand(),
            input.quantity(), input.delivered(), id);

        if (changed == 0) {
            return ResponseEntity.notFound().build();
        }
        redis.delete(CACHE_KEY);
        return ResponseEntity.ok(input.toOrder(id));
    }

    @DeleteMapping("/pet-product-orders/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        int changed = db.update("DELETE FROM pet_product_orders WHERE id = ?", id);
        if (changed == 0) {
            return ResponseEntity.notFound().build();
        }
        redis.delete(CACHE_KEY);
        sendNotification("Удалён заказ №" + id);
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<?> validate(OrderInput input) {
        if (input.buyerId() < 1 || input.quantity() < 1
            || input.product() == null || input.product().isBlank()
            || input.brand() == null || input.brand().isBlank()) {
            return ResponseEntity.badRequest().body(
                Map.of("error", "Укажите покупателя, товар, бренд и положительное количество")
            );
        }

        try {
            buyers.get().uri("/buyers/{id}", input.buyerId()).retrieve().toBodilessEntity();
            return null;
        } catch (HttpClientErrorException.NotFound error) {
            return ResponseEntity.badRequest().body(Map.of("error", "Покупатель не найден"));
        } catch (RestClientException error) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("error", "Сервис покупателей недоступен"));
        }
    }

    private void sendNotification(String message) {
        try {
            notify.post().uri("/notify")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("message", message))
                .retrieve().toBodilessEntity();
        } catch (RestClientException error) {
            log.warn("Уведомление не отправлено: {}", error.getClass().getSimpleName());
        }
    }

    public record Order(
        long id, long buyerId, String product, String brand, int quantity, boolean delivered
    ) {}

    public record OrderInput(
        long buyerId, String product, String brand, int quantity, boolean delivered
    ) {
        Order toOrder(long id) {
            return new Order(id, buyerId, product, brand, quantity, delivered);
        }
    }
}
