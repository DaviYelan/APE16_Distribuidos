# Guia Completa: Sistema Distribuido - Balanceador + Circuit Breaker

**Asignatura:** Sistemas Distribuidos - 6to Ciclo - FEIRNNR - UNL
**Practicas:** APE Guia 015 (Heartbeat y Failover) + APE Guia 016 (Circuit Breaker)
**Docente:** Jose O. Guaman Q.

---

## Indice

1. [Requisitos previos](#1-requisitos-previos)
2. [Conexion fisica de red](#2-conexion-fisica-de-red)
3. [Configuracion de IPs estaticas](#3-configuracion-de-ips-estaticas)
4. [Configuracion de firewall](#4-configuracion-de-firewall)
5. [Verificacion de conectividad](#5-verificacion-de-conectividad)
6. [Instalacion de Java y Maven](#6-instalacion-de-java-y-maven)
7. [Compilacion del proyecto](#7-compilacion-del-proyecto)
8. [Distribucion de archivos en cada PC](#8-distribucion-de-archivos-en-cada-pc)
9. [Ejecucion de servicios](#9-ejecucion-de-servicios)
10. [Prueba 1: Flujo completo](#10-prueba-1-flujo-completo)
11. [Prueba 2: Round Robin](#11-prueba-2-round-robin)
12. [Prueba 3: Failover - Apagar un backend](#12-prueba-3-failover---apagar-un-backend)
13. [Prueba 4: Reactivar backend](#13-prueba-4-reactivar-backend)
14. [Prueba 5: Inspeccionar SQLite](#14-prueba-5-inspeccionar-sqlite)
15. [Prueba 6: Forzar Circuit Breaker OPEN](#15-prueba-6-forzar-circuit-breaker-open)
16. [Prueba 7: Transicion HALF_OPEN](#16-prueba-7-transicion-half_open)
17. [Prueba 8: Recuperacion automatica](#17-prueba-8-recuperacion-automatica)
18. [Prueba 9: Respuesta rapida 503](#18-prueba-9-respuesta-rapida-503)
19. [Prueba 10: Desconexion fisica](#19-prueba-10-desconexion-fisica)
20. [Tabla de verificacion final](#20-tabla-de-verificacion-final)
21. [Solucion de problemas](#21-solucion-de-problemas)
22. [Roles del equipo](#22-roles-del-equipo)

---

## 1. Requisitos previos

### Hardware

| Recurso | Cantidad | Descripcion |
|---------|----------|-------------|
| Laptops | 5 | Con tarjeta de red Ethernet |
| Switch | 1 | TP-Link LS1005G (5 puertos, no administrable) |
| Cables Ethernet | 5 | Cat5e o Cat6, un cable por laptop al switch |

### Software

| Software | Version minima | Donde se necesita |
|----------|---------------|-------------------|
| Java JDK | 17+ | Todas las PCs |
| Maven | 3.8+ | Solo PC-2 (para compilar) |
| sqlite3 | cualquier | Solo PC-2 (para inspeccionar BD) |
| curl | cualquier | PC-5 (cliente) o cualquier PC |

---

## 2. Conexion fisica de red

### Diagrama de conexion

```
                ┌─────────────────────────────────┐
                │    SWITCH TP-Link LS1005G         │
                │    (5 puertos, no administrable)  │
                └──┬──────┬──────┬──────┬──────┬───┘
                   │      │      │      │      │
    ┌──────────────┘  ┌───┘  ┌───┘  ┌───┘  ┌──┘
    ▼                 ▼      ▼      ▼      ▼
  PC-1             PC-2   PC-3   PC-4   PC-5
  Orquestador    Balanc. Pagos1 Pagos2  Cliente
  9001           8080    9001   9002    (curl)
                             Pagos3
                              9003
```

### Pasos

1. Conectar **cada laptop** por un cable Ethernet a un puerto del switch.
2. Verificar que los LED del switch parpadeen en cada puerto conectado.
3. **No desconectar ningun cable** durante la practica.

> **NOTA:** El switch LS1005G es un punto unico de falla (SPOF). Si se apaga, toda la red cae.

---

## 3. Configuracion de IPs estaticas

### Asignacion de IPs

| PC | Servicio | IP | Mascara | Puerto(s) |
|----|----------|-----|---------|-----------|
| PC-1 | Orquestador | 192.168.1.11 | 255.255.255.0 | 8081 |
| PC-2 | Balanceador | 192.168.1.12 | 255.255.255.0 | 8080 |
| PC-3 | Pagos 1 | 192.168.1.13 | 255.255.255.0 | 9001 |
| PC-4 | Pagos 2 + Pagos 3 | 192.168.1.14 | 255.255.255.0 | 9002, 9003 |
| PC-5 | Cliente | 192.168.1.15 | 255.255.255.0 | - |

### Linux (todas las PCs)

```bash
# Ver interfaces de red disponibles
ip link show

# Configurar IP estatica (reemplazar <INTERFAZ> por el nombre real, ej. enp0s3, eth0)
sudo ip addr add 192.168.1.X/24 dev <INTERFAZ>

# Activar la interfaz si esta apagada
sudo ip link set <INTERFAZ> up

# Verificar
ip addr show <INTERFAZ>
```

**Ejemplo para PC-1 (Orquestador):**
```bash
sudo ip addr add 192.168.1.11/24 dev enp0s3
sudo ip link set enp0s3 up
```

**Ejemplo para PC-2 (Balanceador):**
```bash
sudo ip addr add 192.168.1.12/24 dev enp0s3
sudo ip link set enp0s3 up
```

**Ejemplo para PC-3 (Pagos 1):**
```bash
sudo ip addr add 192.168.1.13/24 dev enp0s3
sudo ip link set enp0s3 up
```

**Ejemplo para PC-4 (Pagos 2+3):**
```bash
sudo ip addr add 192.168.1.14/24 dev enp0s3
sudo ip link set enp0s3 up
```

**Ejemplo para PC-5 (Cliente):**
```bash
sudo ip addr add 192.168.1.15/24 dev enp0s3
sudo ip link set enp0s3 up
```

### Windows

1. Abrir **Panel de Control** > **Red e Internet** > **Centro de redes y recursos compartidos**.
2. Hacer clic en **Cambiar configuracion del adaptador**.
3. Clic derecho en el adaptador Ethernet > **Propiedades**.
4. Seleccionar **Protocolo de Internet version 4 (TCP/IPv4)** > **Propiedades**.
5. Seleccionar **Usar la siguiente direccion IP**:
   - Direccion IP: `192.168.1.X` (segun la PC)
   - Mascara de subred: `255.255.255.0`
   - Puerta de enlace predeterminada: **dejar vacio**
6. Clic **Aceptar** > **Cerrar**.

---

## 4. Configuracion de firewall

### Linux (ufw)

```bash
# PC-1 (Orquestador)
sudo ufw allow 8081/tcp

# PC-2 (Balanceador)
sudo ufw allow 8080/tcp

# PC-3 (Pagos 1)
sudo ufw allow 9001/tcp

# PC-4 (Pagos 2 + Pagos 3)
sudo ufw allow 9002/tcp
sudo ufw allow 9003/tcp

# PC-5 (Cliente) - no necesita abrir puertos
```

### Windows

1. Abrir **Windows Defender Firewall** > **Reglas de puerto**.
2. **Nueva regla** > **Puerto** > **TCP** > **Puertos especificos**.
3. Ingresar el numero de puerto (ej. `8081`).
4. **Permitir la conexion** > Siguiente > Siguiente > Finalizar.
5. Repetir para cada puerto necesario.

### Alternativa rapida (solo para practica)

```bash
# Desactivar temporalmente (NO recomendado en produccion)
sudo ufw disable
```

---

## 5. Verificacion de conectividad

Desde **cada PC**, hacer ping a todas las demas:

```bash
# Desde cualquier PC, verificar que todas responden
ping -c 4 192.168.1.11    # Orquestador
ping -c 4 192.168.1.12    # Balanceador
ping -c 4 192.168.1.13    # Pagos 1
ping -c 4 192.168.1.14    # Pagos 2+3
ping -c 4 192.168.1.15    # Cliente
```

**Si algun ping falla:**
1. Verificar que el cable Ethernet este bien conectado (ambos extremos).
2. Verificar que la IP este correctamente configurada.
3. Verificar que la mascara de subred sea `255.255.255.0` en todas las PCs.
4. Verificar que el LED del puerto del switch este encendido.
5. Verificar que el firewall no este bloqueando ICMP.

---

## 6. Instalacion de Java y Maven

### Java JDK 17+

**Ubuntu/Debian:**
```bash
sudo apt update
sudo apt install -y openjdk-17-jdk
java -version
```

**Fedora/RHEL:**
```bash
sudo dnf install -y java-17-openjdk-devel
java -version
```

**Windows:**
1. Descargar JDK 17+ desde https://adoptium.net/
2. Ejecutar el instalador.
3. Verificar: `java -version`

### Maven (solo PC-2)

**Ubuntu/Debian:**
```bash
sudo apt update
sudo apt install -y maven
mvn --version
```

**Windows:**
1. Descargar desde https://maven.apache.org/download.cgi
2. Extraer a `C:\apache-maven-3.9.x`
3. Agregar `C:\apache-maven-3.9.x\bin` al PATH del sistema.
4. Verificar: `mvn --version`

### Verificacion final

En todas las PCs:
```bash
java -version
# Debe mostrar java version "17.x" o superior
```

En PC-2:
```bash
mvn --version
# Debe mostrar Apache Maven 3.8.x o superior
```

---

## 7. Compilacion del proyecto

**Solo se compila UNA vez** en cualquiera de las PCs (recomendado en PC-2 que tiene Maven). Luego se copian los `.jar` a las demas PCs.

### Opcion A: Compilar y copiar JARs

```bash
# En la PC donde esta el codigo fuente (ej. PC-2)
cd sistema-pagos

# Compilar todo
mvn clean package -DskipTests

# Esto genera los JARs en:
#   common-db/target/common-db-1.0.0.jar
#   orquestador/target/orquestador-1.0.0.jar
#   balanceador/target/balanceador-1.0.0.jar
#   pagos-service/target/pagos-service-1.0.0.jar
```

### Opcion B: Copiar el proyecto completo a cada PC

```bash
# Desde la PC con el codigo, copiar a cada PC via SCP
scp -r sistema-pagos/ user@192.168.1.11:/home/user/
scp -r sistema-pagos/ user@192.168.1.12:/home/user/
scp -r sistema-pagos/ user@192.168.1.13:/home/user/
scp -r sistema-pagos/ user@192.168.1.14:/home/user/
```

> **NOTA:** Si copias el proyecto completo, necesitas Maven en todas las PCs para compilar. Si solo copias los JARs, necesitas Java en todas las PCs.

---

## 8. Distribucion de archivos en cada PC

### PC-1 (Orquestador - 192.168.1.11)

```
/home/user/sistema-pagos/
├── orquestador/target/orquestador-1.0.0.jar
├── common-db/target/common-db-1.0.0.jar
└── orquestador/src/main/resources/application.yml
```

### PC-2 (Balanceador - 192.168.1.12)

```
/home/user/sistema-pagos/
├── balanceador/target/balanceador-1.0.0.jar
├── common-db/target/common-db-1.0.0.jar
└── balanceador/src/main/resources/application.yml
```

### PC-3 (Pagos 1 - 192.168.1.13)

```
/home/user/sistema-pagos/
├── pagos-service/target/pagos-service-1.0.0.jar
└── pagos-service/src/main/resources/application.yml
```

### PC-4 (Pagos 2 + Pagos 3 - 192.168.1.14)

```
/home/user/sistema-pagos/
├── pagos-service/target/pagos-service-1.0.0.jar
└── pagos-service/src/main/resources/application.yml
```

### PC-5 (Cliente - 192.168.1.15)

```
Solo necesita curl instalado. No necesita archivos del proyecto.
```

---

## 9. Ejecucion de servicios

### Orden de inicio (IMPORTANTE)

```
1. Pagos 1    (PC-3)
2. Pagos 2    (PC-4)
3. Pagos 3    (PC-4)
4. Balanceador (PC-2)
5. Orquestador (PC-1)
```

> **Regla:** Los backends primero, luego el balanceador, luego el orquestador.

### PC-3: Pagos 1 (terminal 1)

```bash
cd /home/user/sistema-pagos
java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9001
```

**Salida esperada:**
```
  .   ____          _            __ _ _
 /\\ / ___'_ __ _ _(_)_ __  __ _ \ \ \ \
( ( )\___ | '_ | '_| | '_ \/ _` | \ \ \ \
 \\/  ___)| |_)| | | | | || (_| |  ) ) ) )
  '  |____| .__|_| |_|_| |_\__, | / / / /
 =========|_|==============|___/=/_/_/_/
 :: Spring Boot ::                (v3.3.5)
...
Tomcat started on port(s): 9001
```

### PC-4: Pagos 2 (terminal 1)

```bash
cd /home/user/sistema-pagos
java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9002
```

### PC-4: Pagos 3 (terminal 2, en otra terminal)

```bash
cd /home/user/sistema-pagos
java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9003
```

### PC-2: Balanceador (terminal 1)

```bash
cd /home/user/sistema-pagos
java -jar balanceador/target/balanceador-1.0.0.jar
```

**Salida esperada:**
```
:: Spring Boot ::                (v3.3.5)
...
[CircuitBreaker] Umbral fallos: 3, Tiempo espera OPEN: 10s
...
Tomcat started on port(s): 8080
[Heartbeat] Hilo de heartbeat iniciado. Intervalo: 5000ms
[Heartbeat] Pagos1 (192.168.1.13:9001) -> ONLINE
[Heartbeat] Pagos2 (192.168.1.14:9002) -> ONLINE
[Heartbeat] Pagos3 (192.168.1.14:9003) -> ONLINE
```

### PC-1: Orquestador (terminal 1)

```bash
cd /home/user/sistema-pagos
java -jar orquestador/target/orquestador-1.0.0.jar
```

**Salida esperada:**
```
:: Spring Boot ::                (v3.3.5)
...
[CircuitBreaker] Umbral fallos: 3, Tiempo espera OPEN: 10s
...
Tomcat started on port(s): 8081
```

---

## 10. Prueba 1: Flujo completo

### Desde PC-5 (o cualquier PC)

```bash
curl -v http://192.168.1.11:8081/pagos
```

**Respuesta esperada (200 OK):**
```json
{
  "mensaje": "Procesado por backend en puerto 9001",
  "ruta": "/pagos",
  "timestamp": "2026-07-23T..."
}
```

**Verificar en terminal del Balanceador:**
```
[Balanceador] Backend Pagos1 (192.168.1.13:9001) seleccionado (round-robin)
```

**Verificar en terminal del Backend elegido:**
```
[Backend] GET /pagos from 192.168.1.12 - 200 OK
```

---

## 11. Prueba 2: Round Robin

### Ejecutar 6 requests seguidas

```bash
for i in 1 2 3 4 5 6; do
  echo "=== Request $i ==="
  curl -s http://192.168.1.11:8081/pagos | python3 -m json.tool
done
```

**Salida esperada (rotacion entre backends):**
```
=== Request 1 ===
{ "mensaje": "Procesado por backend en puerto 9001", ... }

=== Request 2 ===
{ "mensaje": "Procesado por backend en puerto 9002", ... }

=== Request 3 ===
{ "mensaje": "Procesado por backend en puerto 9003", ... }

=== Request 4 ===
{ "mensaje": "Procesado por backend en puerto 9001", ... }

=== Request 5 ===
{ "mensaje": "Procesado por backend en puerto 9002", ... }

=== Request 6 ===
{ "mensaje": "Procesado por backend en puerto 9003", ... }
```

Los puertos deben rotar: 9001, 9002, 9003, 9001, 9002, 9003.

---

## 12. Prueba 3: Failover - Apagar un backend

### Paso 1: En la terminal de Pagos 1 (PC-3), presionar `Ctrl+C`

```
^C
[Backend] Detenido manualmente (puerto 9001).
```

### Paso 2: Esperar 6 segundos (5s intervalo heartbeat + 1s timeout)

### Paso 3: Verificar en terminal del Balanceador

```
[Heartbeat] Pagos1 (192.168.1.13:9001) -> OFFLINE (Connection refused)
```

### Paso 4: Hacer requests desde PC-5

```bash
for i in 1 2 3 4; do
  echo "=== Request $i ==="
  curl -s http://192.168.1.11:8081/pagos | python3 -m json.tool
done
```

**Salida esperada (solo 9002 y 9003):**
```
=== Request 1 ===
{ "mensaje": "Procesado por backend en puerto 9002", ... }

=== Request 2 ===
{ "mensaje": "Procesado por backend en puerto 9003", ... }

=== Request 3 ===
{ "mensaje": "Procesado por backend en puerto 9002", ... }

=== Request 4 ===
{ "mensaje": "Procesado por backend en puerto 9003", ... }
```

El puerto 9001 **NO debe aparecer**. El cliente no nota la falla.

---

## 13. Prueba 4: Reactivar backend

### Paso 1: En PC-3, reiniciar Pagos 1

```bash
cd /home/user/sistema-pagos
java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9001
```

### Paso 2: Esperar 6 segundos

### Paso 3: Verificar en terminal del Balanceador

```
[Heartbeat] Pagos1 (192.168.1.13:9001) -> ONLINE
```

### Paso 4: Hacer requests

```bash
for i in 1 2 3 4 5 6; do
  echo "=== Request $i ==="
  curl -s http://192.168.1.11:8081/pagos | python3 -m json.tool
done
```

**Salida esperada:** Los 3 puertos vuelven a aparecer en rotacion: 9002, 9003, 9001, 9002, 9003, 9001.

---

## 14. Prueba 5: Inspeccionar SQLite

### En PC-2 (Balanceador)

```bash
# Ver estado de nodos
sqlite3 nodos.db "SELECT nombre, host, puerto, estado, ultima_revision FROM estado_nodos;"

# Salida esperada:
# Pagos1|192.168.1.13|9001|ONLINE|2026-07-23T...
# Pagos2|192.168.1.14|9002|ONLINE|2026-07-23T...
# Pagos3|192.168.1.14|9003|ONLINE|2026-07-23T...
```

### En PC-1 (Orquestador)

```bash
# Ver log del circuit breaker
sqlite3 nodos.db "SELECT * FROM circuit_log ORDER BY id DESC LIMIT 5;"

# Salida esperada:
# 1|CLOSED|2026-07-23T...|Sistema iniciado en estado CLOSED
```

---

## 15. Prueba 6: Forzar Circuit Breaker OPEN

### Estrategia: Apagar TODOS los backends + el balanceador

**Paso 1: Apagar los 3 backends** (Ctrl+C en cada terminal de Pagos)

**Paso 2: Apagar el Balanceador** (Ctrl+C en PC-2)

**Paso 3: Hacer 3 requests fallidas desde PC-5**

```bash
curl http://192.168.1.11:8081/pagos
# Error de conexion (el balanceador esta caido)

curl http://192.168.1.11:8081/pagos
# Error de conexion

curl http://192.168.1.11:8081/pagos
# Error de conexion
```

**Paso 4: Verificar en terminal del Orquestador**

```
[CircuitBreaker] Fallo acumulado (1/3). Sigue CLOSED.
[CircuitBreaker] Fallo acumulado (2/3). Sigue CLOSED.
[CircuitBreaker] -> OPEN
```

**Paso 5: Verificar en PC-1 (SQLite)**

```bash
sqlite3 nodos.db "SELECT * FROM circuit_log ORDER BY id DESC LIMIT 5;"
# Debe mostrar:
# 2|OPEN|...|3 fallos consecutivos alcanzados. Abriendo circuito.
```

---

## 16. Prueba 7: Transicion HALF_OPEN

### Paso 1: Esperar 10 segundos (tiempo configurado en CB)

### Paso 2: Hacer 1 request

```bash
curl http://192.168.1.11:8081/pagos
```

**Si el balanceador sigue caido:** recibes 503 + el CB vuelve a OPEN.

**Salida en terminal del Orquestador:**
```
[CircuitBreaker] Pasando a HALF_OPEN
[CircuitBreaker] Circuito OPEN. Rechazando peticion inmediatamente (503).
```

o

```
[CircuitBreaker] Pasando a HALF_OPEN
[CircuitBreaker] HALF_OPEN fallo -> OPEN
```

### Paso 3: Verificar SQLite

```bash
sqlite3 nodos.db "SELECT * FROM circuit_log ORDER BY id DESC LIMIT 5;"
# Debe mostrar:
# 3|HALF_OPEN|...|Timeout de 10s transcurrido. Pasando a HALF_OPEN para prueba.
# 4|OPEN|...|Prueba HALF_OPEN fallida. Volviendo a OPEN.
```

---

## 17. Prueba 8: Recuperacion automatica

### Paso 1: **Antes** de que el CB vuelva a HALF_OPEN, reiniciar el Balanceador

```bash
# En PC-2
cd /home/user/sistema-pagos
java -jar balanceador/target/balanceador-1.0.0.jar
```

### Paso 2: Reiniciar los 3 backends (en sus respectivas PCs)

```bash
# PC-3
java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9001

# PC-4 (terminal 1)
java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9002

# PC-4 (terminal 2)
java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9003
```

### Paso 3: Esperar a que el CB transicione a HALF_OPEN (10 segundos)

### Paso 4: Hacer 1 request

```bash
curl http://192.168.1.11:8081/pagos
```

**Salida esperada:**
```json
{
  "mensaje": "Procesado por backend en puerto 9001",
  "ruta": "/pagos",
  "timestamp": "..."
}
```

**Salida en terminal del Orquestador:**
```
[CircuitBreaker] Pasando a HALF_OPEN
[CircuitBreaker] HALF_OPEN exito -> CLOSED
```

El CB se recupero **automaticamente** sin intervencion humana.

### Paso 5: Verificar SQLite

```bash
sqlite3 nodos.db "SELECT * FROM circuit_log ORDER BY id DESC LIMIT 5;"
# Debe mostrar:
# ...|HALF_OPEN|...|Timeout de 10s transcurrido. Pasando a HALF_OPEN para prueba.
# ...|CLOSED|...|Prueba HALF_OPEN exitosa. Circuito cerrado. Sistema recuperado.
```

---

## 18. Prueba 9: Respuesta rapida 503

### Paso 1: Verificar que el CB esta CLOSED

```bash
curl http://192.168.1.11:8081/pagos
# Debe responder 200 OK
```

### Paso 2: Apagar Balanceador + todos los backends

### Paso 3: Forzar CB a OPEN (3 requests fallidas)

```bash
curl http://192.168.1.11:8081/pagos
curl http://192.168.1.11:8081/pagos
curl http://192.168.1.11:8081/pagos
```

### Paso 4: Medir tiempo de respuesta con OPEN

```bash
time curl -s http://192.168.1.11:8081/pagos
```

**Salida esperada:**
```json
{
  "error": "Circuit Breaker OPEN",
  "mensaje": "El servicio no esta disponible temporalmente. Intente de nuevo en unos segundos.",
  "estado": "OPEN"
}
```

**Tiempo:** Muy rapido (< 1ms). El CB **no intenta** contactar al balanceador.

### Comparar con tiempo cuando el balanceador falla

```bash
# Si el balanceador esta caido pero CB esta CLOSED:
time curl -s http://192.168.1.11:8081/pagos
# Tiempo: ~5 segundos (timeout de conexion)
```

**Diferencia clave:** CB OPEN = respuesta inmediata vs. CB CLOSED con balanceador caido = timeout lento.

---

## 19. Prueba 10: Desconexion fisica

### Paso 1: Desconectar el cable Ethernet de PC-3 (Pagos 1) del switch

### Paso 2: Esperar 6 segundos

### Paso 3: Verificar en Balanceador

```
[Heartbeat] Pagos1 (192.168.1.13:9001) -> OFFLINE (Connection refused)
```

### Paso 4: Hacer requests

```bash
for i in 1 2 3; do
  curl -s http://192.168.1.11:8081/pagos | python3 -m json.tool
done
```

Solo aparecen 9002 y 9003.

### Paso 5: Reconectar el cable

### Paso 6: Esperar 6 segundos y verificar

```
[Heartbeat] Pagos1 (192.168.1.13:9001) -> ONLINE
```

Los 3 backends vuelven a estar disponibles.

---

## 20. Tabla de verificacion final

| # | Prueba | Resultado esperado | OK? |
|---|--------|-------------------|-----|
| 1 | Flujo completo | 200 OK con respuesta del backend | [ ] |
| 2 | Round Robin | 6 requests rotan: 9001, 9002, 9003, 9001, 9002, 9003 | [ ] |
| 3 | Failover backend | Apagar Pagos1, los otros 2 siguen respondiendo | [ ] |
| 4 | Reactivar backend | Pagos1 vuelve, los 3 rotan de nuevo | [ ] |
| 5 | SQLite estado_nodos | Muestra 3 nodos con estado ONLINE/OFFLINE | [ ] |
| 6 | CB CLOSED | Request exitosa, contador de fallos en 0 | [ ] |
| 7 | CB CLOSED->OPEN | 3 fallos consecutivos, CB abre | [ ] |
| 8 | CB OPEN->HALF_OPEN | 10 segundos despues, CB permite 1 prueba | [ ] |
| 9 | CB HALF_OPEN->CLOSED | Prueba exitosa, CB cierra | [ ] |
| 10 | CB HALF_OPEN->OPEN | Prueba fallida, CB vuelve a abrir | [ ] |
| 11 | Respuesta rapida 503 | CB OPEN responde instantaneamente | [ ] |
| 12 | Recuperacion automatica | CB se recupera solo sin intervencion humana | [ ] |
| 13 | Desconexion fisica | Desconectar cable = OFFLINE, reconectar = ONLINE | [ ] |
| 14 | Heartbeat detecta falla | Deteccion en ~6 segundos (5s + 1s timeout) | [ ] |
| 15 | CB no abre por 1 backend | Si 1 backend falla, el heartbeat lo maneja, CB no abre | [ ] |

---

## 21. Solucion de problemas

### "Connection refused" al hacer curl al Orquestador

- Verificar que el Orquestador este corriendo en PC-1.
- Verificar que el firewall permita el puerto 8081.
- Verificar la IP: `curl http://192.168.1.11:8081/pagos` (no `localhost`).

### "Connection refused" al hacer curl al Balanceador

- Verificar que el Balanceador este corriendo en PC-2.
- Verificar que el firewall permita el puerto 8080.

### Balanceador dice "No hay backends disponibles"

- Verificar que los backends esten corriendo.
- Verificar que el Balanceador pueda hacer ping a los backends.
- Verificar que el heartbeat este funcionando (mirar logs del Balanceador).
- Verificar que `nodos.db` exista y tenga datos:
  ```bash
  sqlite3 nodos.db "SELECT * FROM estado_nodos;"
  ```

### Heartbeat no detecta cambios

- Verificar que el intervalo de heartbeat este configurado (5 segundos).
- Verificar que el backend tenga el endpoint `/health` funcionando:
  ```bash
  curl http://192.168.1.13:9001/health
  ```
- Verificar que el timeout de heartbeat sea suficiente (1 segundo).

### Circuit Breaker no abre despues de 3 fallos

- Verificar que el Orquestador este conectado al Balanceador.
- Verificar que la IP del Balanceador en `application.yml` sea correcta.
- Verificar que `nodos.db` del Orquestador tenga la tabla `circuit_log`:
  ```bash
  sqlite3 nodos.db "SELECT * FROM circuit_log;"
  ```

### Maven no compila

- Verificar que Java 17+ este instalado: `java -version`
- Verificar que Maven este instalado: `mvn --version`
- Si hay error de dependencias: `mvn clean install -DskipTests`

### "Permission denied" al configurar IP

- Usar `sudo` para los comandos de red:
  ```bash
  sudo ip addr add 192.168.1.11/24 dev enp0s3
  ```

### Dos backends en la misma PC (PC-4)

- Usar puertos distintos:
  ```bash
  # Terminal 1
  java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9002

  # Terminal 2
  java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9003
  ```

---

## 22. Roles del equipo

| # | Margo | Laptop | IP | Servicio |
|---|-------|--------|-----|----------|
| 1 | `orquestador` | PC-1 | 192.168.1.11 | Circuit Breaker |
| 2 | `balanceador` + `database` | PC-2 | 192.168.1.12 | Proxy + Heartbeat + SQLite |
| 3 | `pagos-service` (9001) | PC-3 | 192.168.1.13 | Backend Pagos 1 |
| 4 | `pagos-service` (9002 + 9003) | PC-4 | 192.168.1.14 | Backend Pagos 2 + 3 |
| 5 | Cliente + integracion | PC-5 | 192.168.1.15 | curl + documentacion |

---

## Resumen de comandos rapidos

```bash
# === PC-1: Orquestador ===
cd sistema-pagos
java -jar orquestador/target/orquestador-1.0.0.jar

# === PC-2: Balanceador ===
cd sistema-pagos
java -jar balanceador/target/balanceador-1.0.0.jar

# === PC-3: Pagos 1 ===
cd sistema-pagos
java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9001

# === PC-4: Pagos 2 ===
cd sistema-pagos
java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9002

# === PC-4: Pagos 3 (otra terminal) ===
cd sistema-pagos
java -jar pagos-service/target/pagos-service-1.0.0.jar --server.port=9003

# === PC-5: Cliente ===
# Flujo completo
curl http://192.168.1.11:8081/pagos

# Round Robin (6 requests)
for i in 1 2 3 4 5 6; do curl -s http://192.168.1.11:8081/pagos | python3 -m json.tool; done

# Inspeccionar BD (en PC-2)
sqlite3 nodos.db "SELECT nombre, puerto, estado FROM estado_nodos;"
sqlite3 nodos.db "SELECT * FROM circuit_log ORDER BY id DESC LIMIT 5;"
```
