package com.pagos.orquestador.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.pagos.orquestador.client.BalanceadorClient;
import com.pagos.orquestador.config.CircuitBreakerConfig;

@RestController
public class ClienteController {

    private static final Logger log = LoggerFactory.getLogger(ClienteController.class);
    private final CircuitBreakerConfig circuit;
    private final BalanceadorClient client;

    public ClienteController(CircuitBreakerConfig circuit, BalanceadorClient client) {
        this.circuit = circuit;
        this.client = client;
    }

    @GetMapping("/proxy")
    public ResponseEntity<byte[]> proxy() throws Exception {
        log.info("[Orquestador] Proxy peticion -> /pagos");

        Object[] result = circuit.ejecutar(() -> client.enviar("/pagos"));

        int statusCode = (int) result[0];
        byte[] body = (byte[]) result[1];

        return ResponseEntity.status(statusCode)
                .header("Content-Type", "application/json; charset=utf-8")
                .body(body);
    }
}
