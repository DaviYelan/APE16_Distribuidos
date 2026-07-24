package com.pagos.orquestador.client;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class BalanceadorClient {

    private static final Logger log = LoggerFactory.getLogger(BalanceadorClient.class);
    private final String balanceadorUrl;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public BalanceadorClient(
            @Value("${balanceador.host:192.168.1.12}") String host,
            @Value("${balanceador.port:8080}") int port) {
        this.balanceadorUrl = "http://" + host + ":" + port;
        log.info("[BalanceadorClient] URL configurada: {}", balanceadorUrl);
    }

    public Object[] enviar(String path) throws Exception {
        String url = balanceadorUrl + path;
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        HttpResponse<byte[]> resp = client.send(req, HttpResponse.BodyHandlers.ofByteArray());
        return new Object[]{resp.statusCode(), resp.body()};
    }
}
