# Sistema Distribuido: Balanceador con Heartbeat/Failover + Orquestador con Circuit Breaker

**Asignatura:** Sistemas Distribuidos — 6to Ciclo — FEIRNNR — UNL
**Practicas:** APE Guia 015 (Heartbeat y Failover) + APE Guia 016 (Circuit Breaker)
**Docente:** Jose O. Guaman Q.
**Modalidad:** Red fisica real con switch TP-Link LS1005G
**Stack:** Java 17 + Spring Boot 3.3 + SQLite

## Arquitectura

```
Cliente (curl / Postman / navegador)
        │
        │  http://<IP_ORQUESTADOR>:8081/
        ▼
┌─────────────────────────────────────┐
│  ORQUESTADOR (Puerto 8081)          │  ← Circuit Breaker (CLOSED/OPEN/HALF_OPEN)
└───────────────┬─────────────────────┘
                │ http://<IP_BALANCEADOR>:8080/
                ▼  (por LAN, a traves del switch)
┌─────────────────────────────────────┐
│  BALANCEADOR (Puerto 8080)          │  ← Round Robin + Heartbeat
│  Hilo Proxy + Hilo Heartbeat        │
└──────┬──────────┬───────────┬───────┘
       ▼          ▼           ▼       (por LAN, cables al switch)
   Backend 1  Backend 2  Backend 3
   (9001)     (9002)     (9003)
```

## Topologia fisica de red

```
                     ┌───────────────────────────────┐
                     │   SWITCH TP-Link LS1005G        │
                     │   (5 puertos, no administrable) │
                     └──┬───────┬───────┬───────┬─────┘
                        │       │       │       │
      ┌─────────────────┘   ┌───┘    ┌──┘    ┌──┘
      ▼                     ▼        ▼       ▼
 PC-1 (Orquestador)   PC-2 (Bal.) PC-3 (BE1) PC-4 (BE2+BE3)
 192.168.1.11:8081    .12:8080   .13:9001   .14:9002/.14:9003
```

## Estructura del proyecto

```
proyecto_distribuidos/
├── sistema-pagos/                    # Proyecto Java (Maven multi-module)
│   ├── pom.xml                       # Parent POM
│   ├── common-db/                    # Modulo compartido: acceso SQLite
│   │   └── src/main/java/.../db/
│   │       ├── SqliteConfig.java
│   │       ├── EstadoNodoRepository.java
│   │       └── CircuitLogRepository.java
│   ├── orquestador/                  # Circuit Breaker (puerto 8081)
│   │   └── src/main/java/.../orquestador/
│   │       ├── OrquestadorApplication.java
│   │       ├── config/CircuitBreakerConfig.java
│   │       ├── client/BalanceadorClient.java
│   │       └── controller/ClienteController.java
│   ├── balanceador/                  # Round Robin + Heartbeat (puerto 8080)
│   │   └── src/main/java/.../balanceador/
│   │       ├── BalanceadorApplication.java
│   │       ├── service/RoundRobinSelector.java
│   │       ├── heartbeat/HeartbeatThread.java
│   │       └── controller/BalanceadorController.java
│   ├── pagos-service/                # Backend simulado (puertos 9001-9003)
│   │   └── src/main/java/.../pagos/
│   │       ├── PagosApplication.java
│   │       └── controller/PagoController.java
│   ├── database/
│   │   └── schema.sql
│   └── GUIA_COMPLETA_PRACTICA.md     # Guia paso a paso para la practica
├── docs/
│   ├── preguntas_control_015.md
│   ├── preguntas_control_016.md
│   ├── tabla_observaciones_015.md
│   ├── tabla_observaciones_016.md
│   └── topologia_red.md
├── tests/
│   └── pruebas_manual.md
└── README.md                         # Este archivo
```

## Dependencias

**Java 17+**, **Maven 3.8+**, **SQLite** (incluido via `sqlite-jdbc`).

Todas las dependencias se resuelven automaticamente con Maven:
- `spring-boot-starter-web` (servidor HTTP embedido)
- `spring-boot-starter-jdbc` + `sqlite-jdbc` (acceso a SQLite)
- `spring-boot-starter-actuator` (endpoint `/health`)

## Puertos

| Proceso | Puerto | Descripcion |
|---|---|---|
| Pagos 1 | 9001 | Primer nodo de procesamiento |
| Pagos 2 | 9002 | Segundo nodo de procesamiento |
| Pagos 3 | 9003 | Tercer nodo de procesamiento |
| Balanceador | 8080 | Proxy Round Robin + Heartbeat |
| Orquestador | 8081 | Circuit Breaker (punto de entrada unico) |

## Compilacion

```bash
cd sistema-pagos
mvn clean package -DskipTests
```

## Ejecucion

Abrir **una terminal por cada laptop** y ejecutar en este orden:

```bash
# PC-3: Pagos 1
java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9001

# PC-4: Pagos 2 (terminal 1)
java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9002

# PC-4: Pagos 3 (terminal 2)
java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9003

# PC-2: Balanceador
java -jar balanceador/target/balanceador-1.0.0.jar

# PC-1: Orquestador
java -jar orquestador/target/orquestador-1.0.0.jar
```

## Pruebas rapidas

```bash
# Flujo completo
curl http://192.168.1.11:8081/pagos

# Round Robin (6 requests)
for i in 1 2 3 4 5 6; do curl -s http://192.168.1.11:8081/pagos; echo; done

# Inspeccionar SQLite (en PC-2)
sqlite3 nodos.db "SELECT nombre, puerto, estado FROM estado_nodos;"
sqlite3 nodos.db "SELECT * FROM circuit_log ORDER BY id DESC LIMIT 5;"
```

Ver `sistema-pagos/GUIA_COMPLETA_PRACTICA.md` para la guia completa con 10 pruebas.

## Roles del equipo

| # | Modulo a cargo | Laptop fisica | IP asignada |
|---|---|---|---|
| 1 | `orquestador` (Circuit Breaker) | PC-1 | 192.168.1.11 |
| 2 | `balanceador` (Proxy + Round Robin + Heartbeat) + `common-db` | PC-2 | 192.168.1.12 |
| 3 | `pagos-service` (9001) | PC-3 | 192.168.1.13 |
| 4 | `pagos-service` (9002 + 9003) | PC-4 | 192.168.1.14 |
| 5 | Cliente + integracion + documentacion | PC-5 | 192.168.1.15 |

## Repositorio Git

```bash
git init
git add sistema-pagos/ && git commit -m "Sistema de pagos Java: Maven multi-module"
git add docs/ tests/ README.md && git commit -m "Documentacion de practicas"
git remote add origin <URL_DEL_REPO>
git push -u origin main
```
