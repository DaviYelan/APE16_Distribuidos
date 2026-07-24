package com.pagos.balanceador.heartbeat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.pagos.common.db.EstadoNodoRepository;

@Component
@ConfigurationProperties(prefix = "heartbeat")
public class HeartbeatThread {

    private static final Logger log = LoggerFactory.getLogger(HeartbeatThread.class);
    private final EstadoNodoRepository repo;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(1))
            .build();

    private List<Map<String, String>> nodos = new ArrayList<>();

    public HeartbeatThread(EstadoNodoRepository repo) {
        this.repo = repo;
    }

    public void setNodos(List<Map<String, String>> nodos) {
        this.nodos = nodos;
    }

    public List<Map<String, String>> getNodos() {
        return nodos;
    }

    @Scheduled(fixedDelayString = "${heartbeat.interval-ms:5000}")
    public void heartbeat() {
        for (Map<String, String> nodo : nodos) {
            String nombre = nodo.get("nombre");
            String host = nodo.get("host");
            int puerto = Integer.parseInt(nodo.get("puerto"));

            Map<String, Object> nodoDb = repo.findByPuerto(puerto);
            if (nodoDb == null) {
                log.warn("[Heartbeat] Backend {} ({}:{}) no encontrado en BD. Saltando.", nombre, host, puerto);
                continue;
            }
            int nodoId = ((Number) nodoDb.get("id")).intValue();

            String url = "http://" + host + ":" + puerto + "/health";
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(1))
                        .GET()
                        .build();
                HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() == 200) {
                    repo.updateEstado(nodoId, "ONLINE");
                    log.info("[Heartbeat] {} ({}:{}) -> ONLINE", nombre, host, puerto);
                } else {
                    repo.updateEstado(nodoId, "OFFLINE");
                    log.info("[Heartbeat] {} ({}:{}) -> OFFLINE (status {})", nombre, host, puerto, resp.statusCode());
                }
            } catch (Exception e) {
                repo.updateEstado(nodoId, "OFFLINE");
                log.info("[Heartbeat] {} ({}:{}) -> OFFLINE ({})", nombre, host, puerto, e.getMessage());
            }
        }
    }
}
