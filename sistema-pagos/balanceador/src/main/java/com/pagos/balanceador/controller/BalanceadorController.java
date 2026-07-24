package com.pagos.balanceador.controller;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.pagos.balanceador.service.RoundRobinSelector;
import com.pagos.common.db.EstadoNodoRepository;

import jakarta.servlet.http.HttpServletRequest;

@RestController
public class BalanceadorController {

    private static final Logger log = LoggerFactory.getLogger(BalanceadorController.class);
    private final RoundRobinSelector selector;
    private final EstadoNodoRepository repo;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public BalanceadorController(RoundRobinSelector selector, EstadoNodoRepository repo) {
        this.selector = selector;
        this.repo = repo;
    }

    @GetMapping("/api/nodos")
    public java.util.List<Map<String, Object>> apiNodos() {
        return repo.findAll();
    }

    @GetMapping("/diag")
    public Map<String, Object> diag() {
        Map<String, Object> result = new HashMap<>();
        result.put("timestamp", java.time.Instant.now().toString());

        java.util.List<Map<String, Object>> allNodes = repo.findAll();
        result.put("allNodes", allNodes);

        java.util.List<Map<String, Object>> onlineNodes = repo.findOnline();
        result.put("onlineNodes", onlineNodes);

        Map<String, Object> backendTests = new HashMap<>();
        for (Map<String, Object> node : allNodes) {
            String host = (String) node.get("host");
            int puerto = ((Number) node.get("puerto")).intValue();
            String nombre = (String) node.get("nombre");
            String url = "http://" + host + ":" + puerto + "/pagos";
            Map<String, Object> test = new HashMap<>();
            test.put("url", url);
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(3))
                        .GET()
                        .build();
                HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
                test.put("status", resp.statusCode());
                test.put("body", resp.body());
            } catch (Exception e) {
                test.put("error", e.getClass().getName() + ": " + e.getMessage());
            }
            backendTests.put(nombre, test);
        }
        result.put("backendTests", backendTests);

        Map<String, Object> selectorTest = new HashMap<>();
        Map<String, Object> picked = selector.siguiente();
        selectorTest.put("siguiente", picked != null ? picked.toString() : "null");
        result.put("selectorTest", selectorTest);

        return result;
    }

    @RequestMapping("/**")
    public ResponseEntity<byte[]> proxy(HttpServletRequest request) throws Exception {
        String method = request.getMethod();
        String uri = request.getRequestURI();

        log.info("[Balanceador] Recibido {} {}", method, uri);

        byte[] body = request.getContentLength() > 0
                ? request.getInputStream().readAllBytes()
                : null;

        java.util.List<String[]> headers = new java.util.ArrayList<>();
        java.util.Set<String> forwardable = java.util.Set.of(
                "content-type", "accept", "authorization",
                "x-requested-with", "cache-control", "pragma",
                "user-agent", "referer", "origin");
        for (String key : java.util.Collections.list(request.getHeaderNames())) {
            if (forwardable.contains(key.toLowerCase())) {
                headers.add(new String[]{key, request.getHeader(key)});
            }
        }

        int intentos = 0;
        while (true) {
            Map<String, Object> backend = selector.siguiente();
            if (backend == null) {
                log.error("[Balanceador] No hay backends ONLINE en BD");
                String error = "{\"error\":\"No hay backends disponibles\"}";
                return ResponseEntity.status(503)
                        .header("Content-Type", "application/json; charset=utf-8")
                        .body(error.getBytes());
            }
            intentos++;
            String host = (String) backend.get("host");
            int puerto = ((Number) backend.get("puerto")).intValue();
            String nombre = (String) backend.get("nombre");
            String url = "http://" + host + ":" + puerto + uri;

            log.info("[Balanceador] Intento {}/10: Forwarding {} {} -> {} (backend: {})",
                    intentos, method, uri, url, nombre);

            try {
                HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(5))
                        .method(method,
                                body != null
                                        ? HttpRequest.BodyPublishers.ofByteArray(body)
                                        : HttpRequest.BodyPublishers.noBody());

                for (String[] h : headers) {
                    reqBuilder.header(h[0], h[1]);
                }

                HttpResponse<byte[]> resp = client.send(reqBuilder.build(),
                        HttpResponse.BodyHandlers.ofByteArray());
                log.info("[Balanceador] Backend {} respondió: status={}", nombre, resp.statusCode());
                return ResponseEntity.status(resp.statusCode())
                        .header("Content-Type", resp.headers().firstValue("Content-Type")
                                .orElse("application/json"))
                        .body(resp.body());
            } catch (Exception e) {
                log.error("[Balanceador] Backend {} ({}:{}) falló: {} - {}",
                        nombre, host, puerto, e.getClass().getSimpleName(), e.getMessage());
                if (intentos >= 10) {
                    String error = "{\"error\":\"Todos los backends fallaron tras multiples intentos\"}";
                    return ResponseEntity.status(502)
                            .header("Content-Type", "application/json; charset=utf-8")
                            .body(error.getBytes());
                }
            }
        }
    }
}
