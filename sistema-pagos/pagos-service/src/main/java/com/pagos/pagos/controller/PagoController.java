package com.pagos.pagos.controller;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;

@RestController
public class PagoController {

    @Value("${server.port}")
    private int puertoLocal;

    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("status", "ok");
        resp.put("port", puertoLocal);
        resp.put("timestamp", Instant.now().toString());
        return resp;
    }

    @GetMapping("/**")
    public Map<String, Object> handleGet(HttpServletRequest request) {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("mensaje", "Procesado por backend en puerto " + puertoLocal);
        resp.put("ruta", request.getRequestURI());
        resp.put("timestamp", Instant.now().toString());
        return resp;
    }

    @PostMapping("/**")
    public Map<String, Object> handlePost(HttpServletRequest request, @RequestBody(required = false) String body) {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("mensaje", "POST procesado por backend en puerto " + puertoLocal);
        resp.put("ruta", request.getRequestURI());
        resp.put("body_recibido", body != null ? body : "");
        resp.put("timestamp", Instant.now().toString());
        return resp;
    }
}
