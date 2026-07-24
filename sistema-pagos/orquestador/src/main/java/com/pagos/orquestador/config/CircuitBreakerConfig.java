package com.pagos.orquestador.config;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.pagos.common.db.CircuitLogRepository;

@Component
public class CircuitBreakerConfig {

    private static final Logger log = LoggerFactory.getLogger(CircuitBreakerConfig.class);

    public enum Estado {
        CLOSED, OPEN, HALF_OPEN
    }

    private volatile Estado estado = Estado.CLOSED;
    private int contadorFallos = 0;
    private final int umbralFallos;
    private final long tiempoEsperaOpen;
    private AtomicLong momentoOpen = new AtomicLong(0);
    private final ReentrantLock lock = new ReentrantLock();

    private final CircuitLogRepository circuitLogRepo;

    public CircuitBreakerConfig(
            CircuitLogRepository circuitLogRepo,
            @Value("${circuit-breaker.umbral-fallos:3}") int umbralFallos,
            @Value("${circuit-breaker.tiempo-espera-segundos:10}") long tiempoEsperaSegundos) {
        this.circuitLogRepo = circuitLogRepo;
        this.umbralFallos = umbralFallos;
        this.tiempoEsperaOpen = tiempoEsperaSegundos;
        circuitLogRepo.registrar("CLOSED", "Sistema iniciado en estado CLOSED");
        log.info("[CircuitBreaker] Umbral fallos: {}, Tiempo espera OPEN: {}s", umbralFallos, tiempoEsperaSegundos);
    }

    public Object[] ejecutar(BalanceadorCall call) {
        lock.lock();
        try {
            if (estado == Estado.OPEN) {
                if (momentoOpen.get() > 0
                        && (System.currentTimeMillis() - momentoOpen.get()) >= tiempoEsperaOpen * 1000) {
                    estado = Estado.HALF_OPEN;
                    circuitLogRepo.registrar("HALF_OPEN",
                            "Timeout de " + tiempoEsperaOpen + "s transcurrido. Pasando a HALF_OPEN para prueba.");
                    log.info("[CircuitBreaker] Pasando a HALF_OPEN");
                } else {
                    log.info("[CircuitBreaker] Circuito OPEN. Rechazando peticion inmediatamente (503).");
                    return new Object[]{503, errorBody("Circuit Breaker OPEN",
                            "El servicio no esta disponible temporalmente. Intente de nuevo en unos segundos.")};
                }
            }
        } finally {
            lock.unlock();
        }

        int statusCode;
        byte[] body;
        try {
            Object[] result = call.execute();
            statusCode = (int) result[0];
            body = (byte[]) result[1];
        } catch (Exception e) {
            statusCode = 500;
            body = errorBody("Error", e.getMessage());
        }

        lock.lock();
        try {
            boolean esFallo = statusCode >= 500;

            if (estado == Estado.CLOSED) {
                if (esFallo) {
                    contadorFallos++;
                    if (contadorFallos >= umbralFallos) {
                        estado = Estado.OPEN;
                        momentoOpen.set(System.currentTimeMillis());
                        circuitLogRepo.registrar("OPEN",
                                umbralFallos + " fallos consecutivos alcanzados. Abriendo circuito.");
                        log.info("[CircuitBreaker] -> OPEN");
                    } else {
                        log.info("[CircuitBreaker] Fallo acumulado ({}/{}). Sigue CLOSED.",
                                contadorFallos, umbralFallos);
                    }
                } else {
                    if (contadorFallos > 0) {
                        log.info("[CircuitBreaker] Peticion exitosa. Reseteando contador de fallos.");
                    }
                    contadorFallos = 0;
                }
            } else if (estado == Estado.HALF_OPEN) {
                if (esFallo) {
                    estado = Estado.OPEN;
                    momentoOpen.set(System.currentTimeMillis());
                    circuitLogRepo.registrar("OPEN", "Prueba HALF_OPEN fallida. Volviendo a OPEN.");
                    log.info("[CircuitBreaker] HALF_OPEN fallo -> OPEN");
                } else {
                    estado = Estado.CLOSED;
                    contadorFallos = 0;
                    momentoOpen.set(0);
                    circuitLogRepo.registrar("CLOSED",
                            "Prueba HALF_OPEN exitosa. Circuito cerrado. Sistema recuperado.");
                    log.info("[CircuitBreaker] HALF_OPEN exito -> CLOSED");
                }
            }
        } finally {
            lock.unlock();
        }

        return new Object[]{statusCode, body};
    }

    private byte[] errorBody(String error, String mensaje) {
        String json = "{\"error\":\"" + escape(error)
                + "\",\"mensaje\":\"" + escape(mensaje)
                + "\",\"estado\":\"" + estado.name() + "\"}";
        return json.getBytes();
    }

    private String escape(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    public Estado getEstado() {
        return estado;
    }

    public interface BalanceadorCall {
        Object[] execute() throws Exception;
    }
}
