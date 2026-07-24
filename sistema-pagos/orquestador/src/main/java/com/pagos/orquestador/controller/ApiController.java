package com.pagos.orquestador.controller;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pagos.orquestador.config.CircuitBreakerConfig;

@RestController
@RequestMapping("/api")
public class ApiController {

    private final CircuitBreakerConfig circuit;
    private final JdbcTemplate jdbc;
    private final String balanceadorUrl;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ApiController(
            CircuitBreakerConfig circuit,
            JdbcTemplate jdbc,
            @Value("${balanceador.host:localhost}") String host,
            @Value("${balanceador.port:8080}") int port) {
        this.circuit = circuit;
        this.jdbc = jdbc;
        this.balanceadorUrl = "http://" + host + ":" + port;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of(
            "estado", circuit.getEstado().name(),
            "timestamp", java.time.Instant.now().toString()
        );
    }

    @GetMapping("/circuit-log")
    public List<Map<String, Object>> circuitLog() {
        return jdbc.queryForList(
            "SELECT * FROM circuit_log ORDER BY id DESC LIMIT 20");
    }

    @GetMapping("/nodos")
    public List<Map<String, Object>> nodos() {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(balanceadorUrl + "/api/nodos"))
                    .timeout(Duration.ofSeconds(3))
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            return objectMapper.readValue(resp.body(), new TypeReference<>() {});
        } catch (Exception e) {
            return List.of(Map.of("error", e.getMessage()));
        }
    }
}
