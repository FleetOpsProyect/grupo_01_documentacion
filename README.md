# FleetOps · Servicio de Documentación y Seguros

Microservicio de FleetOps que controla la vigencia del SOAT, la revisión tecnomecánica y la licencia de conducción, verifica que cada vehículo tenga su tarjeta de propiedad y emite alertas **antes** de que un documento venza. Sigue una **arquitectura hexagonal (puertos y adaptadores)**: el núcleo (`domain` y `application`) no conoce Spring, JPA ni AWS, y se comunica con el exterior solo mediante puertos que implementan los adaptadores de `infrastructure`. Tiene base de datos PostgreSQL propia, no llama por HTTP a otros servicios y publica sus eventos con el patrón Outbox hacia AWS SNS + SQS (DAS, secciones 3, 5 y 8).

> **Estado de esta versión:** las 12 historias del backlog (HU-DOC-01 a HU-DOC-12) están implementadas. Lo que falta está en la [sección 8](#8-limitaciones-conocidas-y-próximos-pasos).

| Historia | Endpoint o proceso | Qué hace |
| :-- | :-- | :-- |
| HU-DOC-01 y 02 | `POST /documents` | Registra el SOAT, la revisión tecnomecánica o la tarjeta de propiedad de un vehículo, o la licencia de un conductor |
| HU-DOC-03 | `GET /documents/{id}` y `GET /documents` | Consulta un documento, o los lista por páginas con filtros de propietario, tipo, estado y fecha de vencimiento |
| HU-DOC-04 | `PATCH /documents/{id}` y `POST /documents/{id}/cancellation` | Corrige un documento, o lo anula con un motivo y sin borrarlo |
| HU-DOC-05 | `POST /documents/{id}/renewals` | Renueva un documento: crea el nuevo y deja el anterior en REPLACED |
| HU-DOC-06 y 07 | Job de vigencia, a la 01:00 hora de Bogotá y al arrancar | Avisa al alcanzar cada umbral de `ALERT_THRESHOLD_DAYS` (30, 15, 7 y 1 días) y pasa a EXPIRED lo que venció |
| HU-DOC-08 | `GET /documents/expiring-soon` | Lista lo que vence en los próximos días, con la placa o el nombre del propietario |
| HU-DOC-09 | `GET /documents/compliance` | Dice si un vehículo o un conductor cumple hoy con su documentación obligatoria y qué le falta |
| HU-DOC-10 | Consumidores SQS | Mantienen las copias locales (réplicas) de vehículos y conductores |
| HU-DOC-11 | `GET /health`, logs JSON, contenedor y CI/CD | Permiten operar el servicio sin depender de otros equipos |
| HU-DOC-12 | `GET /documents/validity-check` | Lista los vehículos o conductores con toda su documentación obligatoria vigente hasta una fecha |

Cada cambio guarda el documento, su auditoría y sus eventos en una sola transacción. Después, el publicador del outbox envía los eventos al tópico SNS `fleetops_document_events`; si la mensajería está apagada (sin [perfil de Spring](#perfiles-de-spring)) o SNS no responde, esperan en `outbox_events`.

| Evento que publica | Cuándo |
| :-- | :-- |
| `document_registered_event` | Se registra un documento |
| `document_expiring_soon_event` | El job detecta que un documento alcanzó un umbral de aviso |
| `document_expired_event` | Un documento vence, se registra ya vencido o una corrección lo deja vencido |
| `document_renewed_event` | Se renueva un documento, una corrección lo saca de EXPIRED o se registra el reemplazo de uno anulado que estaba vencido |

Consume, por colas SQS propias, `vehicle_created_event` y `vehicle_deleted_event` de Vehículos, y `driver_activated_event` y `driver_deactivated_event` de Conductores.

**Referencias:** [DAS G01 v0.14](context/G01_DAS_Documentos.md) · [contrato OpenAPI](docs/openapi.yaml) · [endpoints y eventos](docs/G01_Endpoints_Documentacion.xlsx) · [historias de usuario](docs/G01_Historias_Usuario.xlsx)

---

## 1. Requisitos previos

| Herramienta | Versión |
| :-- | :-- |
| Docker Engine | 29.x o superior (probado con 29.5.3) |
| Docker Compose | v2.20 o superior |
| JDK (solo para compilar o probar sin Docker) | 21 (Temurin u Oracle) |
| Gradle | No hace falta instalarlo: se usa el wrapper (`gradlew`, Gradle 9.8.2) |

## 2. Inicio rápido con Docker

```bash
git clone <url-del-repositorio>
cd grupo_01_documentacion
cp .env.example .env        # edite DB_PASSWORD con una contraseña propia
docker compose up --build
```

Al iniciar con el volumen vacío, PostgreSQL ejecuta en orden:
1. `database/document_schema.sql`: el schema `document`, las tablas, las restricciones, los triggers y el catálogo `document_types`.
2. `database/document_seed_dev.sql`: los vehículos y conductores de prueba de las réplicas (solo para desarrollo).

El servicio espera a que la base esté sana y, al arrancar, valida que sus entidades coincidan con el esquema (`ddl-auto: validate`).

> Los scripts de `docker-entrypoint-initdb.d` **solo se ejecutan la primera vez**, con el volumen vacío. Si cambia un script, recree la base: `docker compose down -v && docker compose up --build`.

Para comprobar que el servicio está arriba:

```bash
curl -i http://localhost:8081/health
```

Si cambió `SERVICE_HOST_PORT` en `.env`, use ese puerto.

> `.env.example` trae `SPRING_PROFILES_ACTIVE=local`, que espera el [emulador de AWS](#mensajería-en-local-emulador-moto). Sin el emulador el servicio funciona igual, pero el log repite «SQS no está disponible» cada 5 s; si no lo va a usar, deje esa variable vacía.

### Flujo de ejemplo

`.env.example` trae la seguridad apagada (`SECURITY_ENABLED=false`), así que estos ejemplos no piden token. La semilla trae estos propietarios:

| Propietario | owner_id | Estado |
| :-- | :-- | :-- |
| Vehículo ABC123 | `01960000-0000-7000-8000-000000000001` | activo |
| Vehículo DEF456 | `01960000-0000-7000-8000-000000000002` | activo |
| Vehículo GHI789 | `01960000-0000-7000-8000-000000000003` | dado de baja |
| Conductor Demo Activo | `01960000-0000-7000-8000-000000000101` | activo |
| Conductor Demo Inactivo | `01960000-0000-7000-8000-000000000102` | inactivo |

Registrar el SOAT del vehículo ABC123 (responde `201 Created` con `Location: /documents/{id}`):

```bash
curl -i -X POST http://localhost:8081/documents -H "Content-Type: application/json" -d '{"document_type":"SOAT","owner_type":"VEHICLE","owner_id":"01960000-0000-7000-8000-000000000001","document_number":"AT-1300-0045-2026","issuing_entity":"Seguros Demo S.A.","issue_date":"2026-10-01","expiration_date":"2027-09-30"}'
```

Registrar su tarjeta de propiedad, que no vence:

```bash
curl -i -X POST http://localhost:8081/documents -H "Content-Type: application/json" -d '{"document_type":"PROPERTY_CARD","owner_type":"VEHICLE","owner_id":"01960000-0000-7000-8000-000000000001","document_number":"TP-998877","issuing_entity":"Transito de Cali","issue_date":"2020-05-10"}'
```

Registrar la licencia del conductor activo, con una sola categoría:

```bash
curl -i -X POST http://localhost:8081/documents -H "Content-Type: application/json" -d '{"document_type":"DRIVER_LICENSE","owner_type":"DRIVER","owner_id":"01960000-0000-7000-8000-000000000101","document_number":"LIC-1020304050","issuing_entity":"Secretaria de Movilidad de Cali","issue_date":"2024-03-01","expiration_date":"2034-03-01","license_category":"C1"}'
```

Ver los eventos que quedaron en el outbox:

```bash
docker compose exec documents-db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT event_type, status, created_at FROM document.outbox_events ORDER BY created_at"'
```

Cada registro deja un `document_registered_event`. Si el documento nace vencido, deja además un `document_expired_event`.

Consultar los documentos del vehículo (HU-DOC-03), lo que vence en el próximo año (HU-DOC-08) y si cumple con lo obligatorio (HU-DOC-09; hasta aquí le falta la tecnomecánica):

```bash
curl -s "http://localhost:8081/documents?owner_type=VEHICLE&owner_id=01960000-0000-7000-8000-000000000001"
curl -s "http://localhost:8081/documents/expiring-soon?days=365"
curl -s "http://localhost:8081/documents/compliance?owner_type=VEHICLE&owner_id=01960000-0000-7000-8000-000000000001"
```

Renovar el SOAT (HU-DOC-05). Reemplace `<id>` por el `document_id` del SOAT:

```bash
curl -i -X POST http://localhost:8081/documents/<id>/renewals -H "Content-Type: application/json" -d '{"document_number":"AT-1300-0099-2027","issuing_entity":"Seguros Demo S.A.","issue_date":"2026-12-01","expiration_date":"2028-09-30"}'
```

Corregir el SOAT nuevo y anularlo (HU-DOC-04), con su `document_id`:

```bash
curl -i -X PATCH http://localhost:8081/documents/<id> -H "Content-Type: application/json" -d '{"issuing_entity":"Seguros Ejemplo S.A."}'
curl -i -X POST http://localhost:8081/documents/<id>/cancellation -H "Content-Type: application/json" -d '{"reason":"Registrado con la placa equivocada"}'
```

Consultar qué vehículos tienen toda su documentación obligatoria vigente hasta una fecha (HU-DOC-12; ABC123 aparece
cuando tiene SOAT, tecnomecánica y tarjeta de propiedad vigentes):

```bash
curl -s "http://localhost:8081/documents/validity-check?owner_type=VEHICLE&valid_until=2027-06-30&page=0&size=20"
```

> **Windows (Git Bash o CMD):** la consola puede convertir las tildes de los argumentos de `curl` a cp1252, y el servicio responde `400 Solicitud mal formada`. Envíe el cuerpo desde un archivo UTF-8 con `--data-binary @documento.json`, o use PowerShell (`Invoke-RestMethod`). Los ejemplos de arriba evitan las tildes por eso.

Respuestas de error esperadas (todas en Problem Details, RFC 9457):

| Caso | Código |
| :-- | :-- |
| JSON mal formado, fecha o UUID con formato inválido, o un parámetro de consulta ausente o fuera de rango | 400 |
| Sin token, o con uno inválido (solo con `SECURITY_ENABLED=true`) | 401 |
| Token válido, pero sin el grupo `FLEET_ADMIN` | 403 |
| Documento que no existe, o propietario que no existe en `compliance` | 404 |
| `document_type` + `document_number` repetidos, un segundo documento activo del mismo tipo para el propietario, o corregir, anular o renovar un documento REPLACED o CANCELLED | 409 |
| Campo obligatorio ausente o con formato inválido (detalle por campo en `detalles`) | 422 |
| Tipo que no corresponde al propietario, propietario inexistente o dado de baja, `expiration_date` ausente o no permitida, `license_category` ausente o donde no aplica | 422 |
| Renovar una tarjeta de propiedad, o con un vencimiento que no es futuro o no es posterior al anterior | 422 |
| `validity-check` con `valid_until` anterior a la fecha actual | 422 |
| Base de datos o claves de Cognito no disponibles | 503 |

Para detener: `docker compose down`. Agregue `-v` para borrar también el volumen de la base de datos.

### Revisar la base de datos con un cliente

Con el stack arriba, la base queda publicada **solo en esta máquina** (`127.0.0.1`), en el puerto `DB_HOST_PORT` de `.env` (5434 por defecto). Desde otros equipos de la red no es accesible.

| Parámetro | Valor |
| :-- | :-- |
| Host | `localhost` (o `127.0.0.1`) |
| Puerto | `5434` (`DB_HOST_PORT`) |
| Base de datos | `DB_NAME` de `.env` (`fleetops_documents`) |
| Usuario / contraseña | `DB_USER` / `DB_PASSWORD` de `.env` |
| Schema | `document` |

URL JDBC para DBeaver, IntelliJ u otro cliente: `jdbc:postgresql://localhost:5434/fleetops_documents`.

Con `psql` instalado en esta máquina:

```bash
psql -h localhost -p 5434 -U documents_app -d fleetops_documents
```

> Si ya tenía un `.env` creado antes de este cambio, agréguele la línea `DB_HOST_PORT=5434`. Sin ella, `docker compose up` falla al no poder resolver el puerto.

### Documentación de la API (Swagger)

Con el servicio arriba, la documentación viva queda publicada en el mismo puerto de la API (`SERVICE_HOST_PORT`, 8081 por defecto):

| Qué | URL |
| :-- | :-- |
| Swagger UI (probar los endpoints) | `http://localhost:8081/swagger-ui.html` |
| Contrato OpenAPI 3.1 (JSON) | `http://localhost:8081/v3/api-docs` |
| Contrato OpenAPI 3.1 (YAML) | `http://localhost:8081/v3/api-docs.yaml` |
| Contrato exportado al repositorio | [`docs/openapi.yaml`](docs/openapi.yaml) |

- **Cubre los 10 endpoints**, incluido `GET /health`, con ejemplos de petición y de respuesta para cada caso. Los ejemplos de error son los mensajes reales del servicio.
- **Probar con datos de ejemplo:** los ejemplos de petición usan los vehículos y conductores de `database/` (`01960000-0000-7000-8000-000000000001` en adelante), así que «Try it out» funciona sin preparar nada. Cambie el `document_number` entre intentos: repetirlo da 409, que también está documentado.
- **Compartirla:** para quien no tenga el servicio corriendo, entregue `docs/openapi.yaml` (se abre en <https://editor.swagger.io> o se importa en Postman o Insomnia).
- **Mantenerla al día:** `OpenApiContractTest` falla si cambia un endpoint, un DTO o un ejemplo y `docs/openapi.yaml` no se regeneró. Para actualizarlo tras un cambio intencional:

  ```powershell
  $env:OPENAPI_UPDATE='true'; ./gradlew test --tests '*OpenApiContractTest'
  ```

  (en bash: `OPENAPI_UPDATE=true ./gradlew test --tests '*OpenApiContractTest'`). Revise el `git diff` de `docs/openapi.yaml` antes de confirmar.
- **Seguridad:** con `SECURITY_ENABLED=true`, los endpoints de `/documents` (salvo `validity-check`) piden un ID token de Cognito del grupo `FLEET_ADMIN`. En Swagger UI use **Authorize** y pegue el token. En local, con `SECURITY_ENABLED=false`, «Try it out» funciona sin token. Por eso, en un ambiente accesible por otras personas y con la seguridad apagada, ponga `OPENAPI_ENABLED=false`: se apagan la interfaz y el contrato, y `/swagger-ui.html` y `/v3/api-docs` responden 404.

## 3. Ejecutar sin Docker

Se necesita un PostgreSQL 18 o superior con el esquema creado. Por ejemplo, uno temporal con los mismos scripts:

```bash
cp .env.example .env
docker run -d --name documents-db-local -e POSTGRES_DB=fleetops_documents -e POSTGRES_USER=documents_app -e POSTGRES_PASSWORD=change_me_db_password -p 5432:5432 -v "$(pwd)/database/document_schema.sql:/docker-entrypoint-initdb.d/01_document_schema.sql:ro" -v "$(pwd)/database/document_seed_dev.sql:/docker-entrypoint-initdb.d/02_document_seed_dev.sql:ro" postgres:18.6-alpine3.24
```

```bash
./gradlew bootRun
```

En Windows use `gradlew.bat bootRun`. En Git Bash, si Docker no encuentra los archivos montados, anteponga `MSYS_NO_PATHCONV=1` al `docker run`.

Los valores `POSTGRES_*` deben coincidir con `DB_NAME`, `DB_USER` y `DB_PASSWORD` de su `.env`. La aplicación lee `.env` automáticamente (`spring.config.import: optional:file:.env[.properties]`).

## 4. Pruebas y cobertura

Para ejecutar todas las pruebas:

```bash
./gradlew test
```

| Tipo | Qué cubre | Necesita |
| :-- | :-- | :-- |
| Unitarias del dominio y la aplicación | Value objects, agregado `Document`, regla única de estado (incluido el caso del 20 y 21 de octubre), eventos y cada caso de uso con sus puertos simulados | Nada |
| Slice web (`@WebMvcTest`) | 201 + Location, snake_case, `X-Correlation-Id`, 400, 409, 422 con `detalles` | Nada |
| Seguridad | JWT de Cognito (firma, vencimiento, emisor, app client y grupo), respuestas 401, 403 y 503, y endpoints que no piden token | Nada |
| Contrato (`OpenApiContractTest`) | `docs/openapi.yaml` coincide con el código | Nada |
| Unitarias de adaptadores | UUIDv7, correlación por MDC, sobre del outbox sin `document_number`, traducción de restricciones únicas a 409 | Nada |
| Integración (`DocumentRegistrationIT`) | Flujo REST → PostgreSQL 18.6 real con los scripts de `database/`, `ddl-auto: validate`, outbox, auditoría, 409 y 422, y el desbloqueo al reemplazar un documento anulado | Docker |
| Integración (`DocumentListIT`) | HU-DOC-03 contra PostgreSQL real: listado con y sin rango de vencimiento | Docker |
| Integración (`ExpiringSoonIT`) | HU-DOC-08 contra PostgreSQL real: horizonte de días, filtros, placa o nombre, orden y paginación | Docker |
| Unitarias de mensajería | Traducción del sobre (campos desconocidos, -05:00, mensajes inválidos), consumidor SQS con el cliente simulado (borrado solo tras procesar, reintento si SQS cae), validación de `MessagingProperties` | Nada |
| Unitarias del job de vigencia | `AlertThresholdPolicy` (ADR-DOC-03), `CheckExpirationsService` y `EvaluateDocumentExpirationService` con los puertos simulados, adaptadores de `issued_alerts` y `scheduled_job_runs` (incluida la retoma de una ejecución caída), planificador y configuración | Nada |
| Integración (`ExpirationCheckIT`) | HU-DOC-06 contra PostgreSQL real: estado, auditoría, outbox con event\_id UUIDv7 no determinista, `issued_alerts`, segunda pasada sin eventos, umbral menor tras una caída, exclusiones y retoma de una ejecución fallida. Con `FLEETOPS_PERFORMANCE_TESTS=true` mide 10.000 documentos (criterio 1) | Docker |
| Publicador del outbox | `PublishPendingEventsService` (orden, FAILED, corte ante error transitorio), `SnsEventPublisher` (clasificación de errores), relevo, adaptador y métricas del outbox | Nada |
| Verificación de vigencia | `ValidityCheckService` (422, paginación, placa o nombre, orden del catálogo), validación de parámetros y `ValidityCheckController` (400 por parámetro, 422, respuesta en snake\_case) | Nada |
| Integración (`ValidityCheckIT`) | HU-DOC-12 contra PostgreSQL real: regla de aptitud con el catálogo (vencimiento antes de la fecha, documento faltante, propietario inactivo, documento anulado), paginación, conductores, 400, 422 y solo lectura | Docker |
| Integración (`OutboxPublicationIT`) | Registro → outbox → SNS → cola suscrita con raw delivery y `event_type`; acumulados en orden ascendente; `FOR UPDATE SKIP LOCKED` con dos publicadores; tópico inexistente (PENDING) y publicación al corregirlo, con Moto | Docker |
| Integración (`OwnerReplicaSyncIT`) | HU-DOC-10: SNS → SQS (raw delivery y FilterPolicy) → réplica en PostgreSQL → `POST /documents`; repetidos, antiguos, bajas (422) y mensaje inválido a la DLQ tras 3 recepciones, con Moto | Docker |
| Integración (`ObservabilityIT`) | Las métricas para Prometheus salen solo por el puerto de gestión (`MANAGEMENT_PORT`) y no por el de la API; `GET /health` sigue en el puerto de la API | Docker |

Todas siguen el patrón AAA (Arrange → Act → Assert). Las de integración se omiten si Docker no está disponible.

Para generar el reporte de cobertura y verificar el mínimo:

```bash
./gradlew check
```

`check` ejecuta Checkstyle y las pruebas, genera el reporte de JaCoCo y **falla si la cobertura de líneas o de ramas de `domain` y `application` es menor al 100 %**. El reporte HTML queda en `build/reports/jacoco/test/html/index.html` y el XML en `build/reports/jacoco/test/jacocoTestReport.xml`.

Las pruebas del esquema de base de datos, independientes de Java, están en `database/document_schema_tests.sql` y terminan con `ROLLBACK`. Con el stack de Docker arriba:

```bash
docker compose exec -T documents-db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v ON_ERROR_STOP=1' < database/document_schema_tests.sql
```

### Lint, typecheck e integración continua

| Comando | Qué hace |
| :-- | :-- |
| `./gradlew lint` | Checkstyle sobre `src/main` y `src/test` con [`config/checkstyle/checkstyle.xml`](config/checkstyle/checkstyle.xml); falla con cualquier violación |
| `./gradlew typecheck` | Compila el código principal y el de pruebas con `-Xlint:all -Werror`: toda advertencia del compilador es un error |
| `./gradlew test jacocoTestCoverageVerification` | Pruebas y cobertura del 100 % en el núcleo |

El workflow [`.github/workflows/ci-sonar.yml`](.github/workflows/ci-sonar.yml) ejecuta esos tres pasos y después el análisis de SonarCloud (con el XML de JaCoCo) en cada pull request y en cada push a `develop` y `main`. Publica los reportes de Checkstyle, pruebas y JaCoCo como artefacto `reportes`.

### Escaneo de seguridad con OWASP ZAP

[`security/zap/zap-scan.ps1`](security/zap/zap-scan.ps1) corre ZAP en Docker (imagen `zaproxy/zap-stable`, no hay que instalarlo). Lee el contrato del servicio en `/v3/api-docs`, prueba cada operación con el escaneo pasivo y el activo (inyecciones, XSS, path traversal, errores del servidor, cabeceras) y genera el reporte de hallazgos.

**Requisitos:** Docker en ejecución, el stack local arriba (`docker compose up -d`) y `OPENAPI_ENABLED=true`.

```powershell
# Con el ID token de un usuario de FLEET_ADMIN: si no está en $env:ZAP_TOKEN, el script lo pide sin mostrarlo
.\security\zap\zap-scan.ps1 -Label fleet-admin

# Otras variantes
.\security\zap\zap-scan.ps1 -Label sin-token -NoToken      # comprueba que todo responda 401, salvo validity-check
.\security\zap\zap-scan.ps1 -Label rapido -Passive          # solo pasivo: no envía ataques
.\security\zap\zap-scan.ps1 -Label fleet-admin -MaxMinutes 60 -RulesFile .\security\zap\zap-rules.tsv
```

Cada escaneo deja una carpeta en `security/zap/reports/<fecha>-<etiqueta>/`, que está en `.gitignore`:

| Archivo | Para qué |
|---|---|
| `reporte-hallazgos.md` | Reporte en español: resumen por riesgo, detalle de cada hallazgo (URLs, evidencia, CWE y solución) y un bloque «Análisis del equipo» para marcarlo como confirmado, falso positivo, riesgo aceptado o corregido. |
| `zap-report.html` / `.md` / `.json` | Reportes originales de ZAP. Si se edita la clasificación, el resumen se regenera con `New-ZapReport.ps1 -JsonReport <json>`. |

- **Token:** nunca va en la línea de comandos ni en los reportes. Se pasa a Docker por variable de entorno, y ZAP lo agrega como `Authorization: Bearer ...` solo en las peticiones al servicio. Para un reporte completo, corra el escaneo con un usuario de `FLEET_ADMIN` y otro sin el grupo (debe dar 403).
- **Sin token real:** para probar solo la API, levante el stack con `SECURITY_ENABLED=false`. Antes, en PowerShell: `$env:SECURITY_ENABLED='false'; docker compose up -d`.
- **Datos de prueba:** el escaneo activo crea, anula y corrige documentos con datos basura. Al terminar, `docker compose down -v` deja la base limpia.
- **Alcance:** solo contra el entorno local o uno de pruebas propio. No escanee producción, ni el API Gateway o Cognito (son de otra cuenta), sin la autorización de sus dueños.
- **Falsos positivos:** después de analizarlos, regístrelos en un archivo de reglas (TSV: `id<TAB>IGNORE`; ZAP genera la plantilla con la opción `-g`) y páselo con `-RulesFile`.

## 5. Estructura del proyecto

```
├── .github/workflows/           ci-sonar.yml: lint, typecheck, pruebas y SonarCloud · deploy.yml: despliegue a EC2
├── build.gradle                 Spring Boot 4.1.1, Java 21, JaCoCo (100 % en el núcleo), Testcontainers, Checkstyle
├── config/checkstyle/           Reglas de estilo (tabulaciones al estilo de Spring, imports explícitos)
├── Dockerfile                   Multi-stage (JDK → JRE alpine), usuario no root, imágenes con versión fija
├── docker-compose.yml           PostgreSQL 18.6 que ejecuta database/*.sql al iniciar + servicio + Caddy (solo en la EC2)
├── Caddyfile                    Proxy inverso con HTTPS para la EC2
├── .env.example                 Todas las variables documentadas
├── context/                     DAS y diagrama de arquetipo
├── database/                    DDL, semilla de desarrollo y pruebas del esquema
├── docs/                        Contrato OpenAPI, endpoints y eventos, e historias de usuario
├── infra/aws/                   Plantilla de CloudFormation (SNS, SQS y rol de la EC2) y guía de despliegue
├── infra/local-aws/             Emulador de AWS SNS + SQS (Moto) y script de provisión; compose independiente
├── infra/observability/         Prometheus, Loki, Alloy, node-exporter y Grafana con dashboards y alertas; compose independiente
├── security/zap/                Escaneo de seguridad con OWASP ZAP (script y generador del reporte de hallazgos)
└── src/main/java/co/edu/univalle/fleetops/document/service/
    ├── domain/                              NÚCLEO · Dominio (Java puro)
    │   ├── model/                           Aggregate Document · Value Objects DocumentNumber, ValidityPeriod,
    │   │                                      LicenseCategory, OwnerRef · Type Object DocumentTypeRules · enums
    │   ├── service/                         DocumentStatusCalculator: regla única de estado (ADR-DOC-01) ·
    │   │                                      AlertThresholdPolicy: qué umbral avisar (ADR-DOC-03)
    │   ├── event/                           DocumentRegistered, DocumentExpiringSoon, DocumentExpired y
    │   │                                      DocumentRenewed (sealed), sin document_number
    │   └── exception/                       Reglas de negocio (422), conflictos (409) y no encontrado (404)
    ├── application/                         NÚCLEO · Aplicación (sin Spring)
    │   ├── port/in/                         Un caso de uso por operación (RegisterDocumentUseCase, RenewDocumentUseCase…)
    │   │                                      con sus comandos, consultas y vistas
    │   ├── port/out/                        Repositorios, EventPublisher, BusinessClock, IdGenerator y
    │   │                                      CorrelationIdProvider
    │   └── service/                         La implementación de cada caso de uso (RegisterDocumentService…)
    └── infrastructure/                      ADAPTADORES
        ├── adapter/in/rest/                 DocumentController, ExpiringSoonController (/expiring-soon) y
        │                                      ValidityCheckController (/validity-check), DTOs, mapper,
        │                                      CorrelationIdFilter y GlobalExceptionHandler (RFC 9457)
        ├── adapter/in/rest/security/        Validación del JWT de Cognito y respuestas 401, 403 y 503
        ├── adapter/in/messaging/            SqsOwnerEventConsumer (una cola por productor),
        │                                      OwnerEventMessageMapper (Anti-Corruption Layer)
        ├── adapter/in/scheduler/            ExpirationCheckScheduler (job de vigencia) y OutboxRelay (dispara el
        │                                      envío de los eventos pendientes)
        ├── adapter/out/persistence/         Entidades y repositorios JPA, adaptadores, sobre y métricas del outbox
        ├── adapter/out/messaging/           SnsEventPublisher: publica el sobre con el Message Attribute
        │                                      event_type en fleetops_document_events
        ├── adapter/out/clock/               ZonedBusinessClock (America/Bogota)
        ├── adapter/out/id/                  UuidV7Generator (RFC 9562)
        ├── adapter/out/observability/       MdcCorrelationIdProvider
        └── config/                          CoreConfiguration y MessagingConfiguration (Composition Root),
                                               SecurityConfiguration, OpenApiConfiguration, decoradores
                                               transaccionales y propiedades
```

Casi todos los paquetes tienen un `package-info.java` con su rol, sus patrones y su trazabilidad al DAS.

**Regla de dependencia:** `infrastructure → application → domain`. El dominio no depende de nada.

### Flujo transaccional

```
POST /documents
 → DocumentController (Bean Validation: formato → 422)
 → TransactionalRegisterDocumentUseCase (una transacción)
 → RegisterDocumentService
     → DocumentTypeRepository (catálogo) → Document.register (reglas del tipo, estado con la fecha de Bogotá)
     → OwnerReplicaRepository (propietario activo → 422) → DocumentRepository (unicidad → 409)
     → DocumentRepository.save · AuditLogRepository (REGISTERED) · OutboxRepository (document_registered_event;
       si nace vencido, también document_expired_event; si reemplaza a uno anulado que estaba vencido, también
       document_renewed_event)
 → COMMIT → 201 Created + Location + documento con status y days_remaining
 → OutboxRelay, en otro hilo: publica los eventos en SNS (con la mensajería activa)
```

## 6. Decisiones de arquitectura clave (resumen del DAS)

| ADR | Decisión |
| :-- | :-- |
| ADR-DOC-01 | El estado (VALID / EXPIRING_SOON / EXPIRED) se calcula solo por fecha y días restantes; es una regla única compartida |
| ADR-DOC-02 | Job diario a la 01:00 hora de Bogotá, con recuperación al arrancar; las restricciones únicas de la base de datos impiden repetir avisos |
| ADR-DOC-03 | Si un documento alcanza varios umbrales sin avisar, se publica solo el menor |
| ADR-DOC-04 | La renovación crea un documento nuevo, enlazado con `previous_document_id`, y deja el anterior en REPLACED, en una sola transacción |
| ADR-DOC-05 | Patrón Outbox: el evento se guarda en la misma transacción que el cambio y el relevo lo publica en SNS («al menos una vez») |
| ADR-DOC-06 | Réplicas locales de vehículos y conductores con `is_active`; sin HTTP a otros servicios |
| ADR-DOC-07 | Una sola categoría por licencia |
| ADR-DOC-08 | Anulación lógica; la base de datos prohíbe el borrado físico |
| ADR-DOC-09 | Umbrales configurables por `ALERT_THRESHOLD_DAYS`, validados al arrancar |
| ADR-DOC-10 | Las reglas por tipo de documento viven en `document_types` (Type Object) |
| ADR-DOC-11 | Un solo documento activo por propietario y tipo (índice único parcial en la base de datos) |
| ADR-DOC-12 / 14 | Broker AWS SNS + SQS (tópico `fleetops_document_events`, Message Attribute `event_type`). Se consume desde HU-DOC-10 y se publica desde el outbox |
| ADR-DOC-13 | La fecha de negocio se calcula en America/Bogota |
| ADR-DOC-15 | Desarrollo local con el emulador Moto (no LocalStack) y perfiles de Spring `local` / `aws` |

**Convenciones agregadas por el arquetipo** (no definidas en el DAS):
- **Problem Details (RFC 9457):** formato de error estándar de la IETF, soportado de forma nativa por Spring.
- **Composition Root explícito y decorador transaccional en `infrastructure.config`:** mantienen el núcleo libre de Spring.
- **Ids UUIDv7 asignados por la aplicación (RFC 9562):** se conocen antes de persistir (Location, `aggregate_id`) y son ordenables en el tiempo, igual que los de `uuidv7()` en PostgreSQL 18.
- **`CorrelationIdProvider` como puerto:** el núcleo obtiene el `correlation_id` sin conocer el MDC.
- **`DocumentNumber.toString()` enmascarado:** un log accidental nunca expone el número completo (DAS 4.2).
- **Sin Lombok:** se prefiere lo explícito; los objetos inmutables se modelan con `record`.

## 7. Configuración

Toda la configuración se hace con variables de entorno; vea [`.env.example`](.env.example), donde cada variable tiene su comentario. No hay credenciales en el repositorio.

Los logs salen en JSON (ECS) con `@timestamp` en UTC (decisión P-08); la API, los eventos y las sesiones de la base de datos usan la hora de Bogotá (-05:00).

### Perfiles de Spring

`SPRING_PROFILES_ACTIVE` elige cómo se conecta el servicio a AWS SNS + SQS (HU-DOC-10):

| Perfil | Archivo | Mensajería | Credenciales |
| :-- | :-- | :-- | :-- |
| *(vacío)* | `application.yaml` | Apagada: las réplicas solo tienen la semilla de desarrollo | Ninguna |
| `local` | `application-local.yaml` | Emulador Moto en `MESSAGING_ENDPOINT` | Ficticias (`MESSAGING_ACCESS_KEY_ID` y `MESSAGING_SECRET_ACCESS_KEY`, valor `test`) |
| `aws` | `application-aws.yaml` | AWS real en `AWS_REGION`, sin endpoint | Cadena por defecto del SDK: el rol de la instancia EC2. Nunca claves en `.env` |

El servicio usa variables propias (`MESSAGING_ENDPOINT`, `MESSAGING_ACCESS_KEY_ID`) y no `AWS_ENDPOINT_URL` ni `AWS_ACCESS_KEY_ID`, que el SDK lee por su cuenta: así una variable del emulador nunca desvía el tráfico de producción, y una clave real de la máquina nunca termina en el emulador.

### Mensajería en local (emulador Moto)

El emulador vive en su propio docker compose, separado del servicio:

```bash
cd infra/local-aws
cp .env.example .env
docker compose up -d        # Moto + provisión de tópicos, colas, DLQ, políticas y suscripciones
```

Después arranque el servicio con `SPRING_PROFILES_ACTIVE=local` en el `.env` del proyecto (`docker compose up --build` o `./gradlew bootRun`). En el log deben aparecer dos líneas «Consumidor SQS iniciado».

Para publicar un evento como lo haría Conductores o Vehículos (ejemplos en [`infra/local-aws/events`](infra/local-aws/events)):

```bash
cd infra/local-aws
docker compose run --rm provisioner /scripts/publish.sh fleetops_driver_events driver_activated_event /events/driver_activated_event.json
docker compose run --rm provisioner /scripts/publish.sh fleetops_vehicle_events vehicle_created_event /events/vehicle_created_event.json
docker compose run --rm provisioner /scripts/publish.sh fleetops_vehicle_events vehicle_deleted_event /events/vehicle_deleted_event.json
```

En Git Bash anteponga `MSYS_NO_PATHCONV=1`, para que no convierta `/scripts/...` en una ruta de Windows. Para ver un mensaje inválido llegar a la DLQ, publique `/events/invalid_event.json` en `fleetops_driver_events` con `driver_activated_event` (no trae `event_id` ni `driver_id`): tras 3 recepciones (hasta unos 90 s con `SQS_VISIBILITY_TIMEOUT_SECONDS=30`) pasa a `fleetops_document_driver_events_dlq`.

Lo que publica el servicio llega a `fleetops_document_events_debug_queue` (solo en el emulador, sin filtro):

```bash
aws --endpoint-url http://localhost:4566 sqs receive-message --max-number-of-messages 10 --message-attribute-names All --queue-url http://localhost:4566/123456789012/fleetops_document_events_debug_queue
```

Moto guarda todo en memoria: si lo detiene, el siguiente `docker compose up -d` vuelve a ejecutar la provisión. Mientras está caído, el servicio sigue respondiendo y reintenta la lectura cada `MESSAGING_RETRY_DELAY` (criterio 7).

> **Por qué Moto y no LocalStack:** desde 2026 la imagen de LocalStack exige `LOCALSTACK_AUTH_TOKEN` (una cuenta de LocalStack) para arrancar. Moto es de código abierto, no pide cuenta y emula lo que usa este servicio (SNS, SQS, FilterPolicy, raw delivery, redrive a DLQ). No valida políticas de IAM ni de colas: eso solo se comprueba en AWS real. Ver ADR-DOC-15 en el DAS.

### Mensajería en AWS real

> **Despliegue completo en la cuenta del proyecto:** use la plantilla [`infra/aws/documents-stack.yaml`](infra/aws/documents-stack.yaml) y el paso a paso de [`infra/aws/README.md`](infra/aws/README.md). Crean tópicos, colas, DLQ, suscripciones, alarmas y el rol de la EC2, y documentan los pasos manuales. Lo que sigue resume los conceptos.

1. **Región.** Confirme la región seleccionada del proyecto en AWS Settings > View all projects > Overview > Additional Info > Region. Todos los recursos van en esa región; no cree colas ni tópicos en otra.
2. **Recursos.** Ejecute el mismo script contra AWS, sin endpoint, con una identidad que pueda crear colas y suscripciones (no la del servicio):

   ```bash
   AWS_REGION=<región del proyecto> SQS_VISIBILITY_TIMEOUT_SECONDS=30 \
   DRIVER_TOPIC_ARN=<ARN del tópico de Conductores> VEHICLE_TOPIC_ARN=<ARN del tópico de Vehículos> \
   bash infra/local-aws/scripts/provision.sh
   ```

   Sin `DRIVER_TOPIC_ARN` y `VEHICLE_TOPIC_ARN`, el script crea esos tópicos por nombre en su cuenta. Si los tópicos de los productores están en otra cuenta, ese equipo debe permitir la suscripción en la política de su tópico. Las colas quedan con long polling de 20 s, cifrado SSE-SQS, redrive a la DLQ con 3 recepciones y una política que solo deja escribir al tópico del productor (`aws:SourceArn`). Todas las suscripciones filtran solo por el Message Attribute `event_type` (nunca por el cuerpo): un mensaje sin ese atributo no llega a la cola. Volver a ejecutar el script actualiza las suscripciones existentes.
3. **Permisos del servicio.** Asigne al rol de la instancia EC2 una política mínima, solo sobre las dos colas y el tópico propio:

   ```json
   {
     "Version": "2012-10-17",
     "Statement": [{
       "Sid": "ConsumeOwnerEvents",
       "Effect": "Allow",
       "Action": ["sqs:ReceiveMessage", "sqs:DeleteMessage", "sqs:GetQueueUrl", "sqs:GetQueueAttributes"],
       "Resource": [
         "arn:aws:sqs:<región>:<cuenta>:fleetops_document_driver_events_queue",
         "arn:aws:sqs:<región>:<cuenta>:fleetops_document_vehicle_events_queue"
       ]
     }, {
       "Sid": "PublishDocumentEvents",
       "Effect": "Allow",
       "Action": "sns:Publish",
       "Resource": "arn:aws:sns:<región>:<cuenta>:fleetops_document_events"
     }]
   }
   ```

4. **Variables del servidor.** En `/opt/fleetops/documents/.env` agregue `SPRING_PROFILES_ACTIVE=aws`, `AWS_REGION`, `MESSAGING_WAIT_TIME_SECONDS=20`, `MESSAGING_MAX_MESSAGES=10`, `MESSAGING_RETRY_DELAY=5s` y `MESSAGING_DOCUMENT_TOPIC_ARN` (el ARN que imprime `provision.sh`). Al activarlo, el relevo publica en orden ascendente los eventos acumulados mientras el servicio corrió sin mensajería (decisión D-4); revise antes cuántos hay con `SELECT count(*) FROM document.outbox_events WHERE status = 'PENDING'`. No defina `MESSAGING_ENDPOINT` ni claves. Mientras no las agregue, el despliegue sigue sin mensajería.
5. **Metadatos de la instancia.** El servicio corre en un contenedor con red bridge: para que el SDK obtenga las credenciales del rol por IMDSv2, el límite de saltos de la instancia debe ser 2 (`aws ec2 modify-instance-metadata-options --instance-id <id> --http-put-response-hop-limit 2 --http-tokens required`).
6. **Vigilancia.** La plantilla de CloudFormation crea una alarma de CloudWatch por cada DLQ; si usó el script, créela usted (`ApproximateNumberOfMessagesVisible` mayor que 0). Para el outbox, Grafana ya alerta si SNS rechaza un evento o si el envío se traba (ver [Observabilidad](#observabilidad-prometheus-loki-y-grafana)). Los eventos rechazados quedan en FAILED (`SELECT event_id, last_error FROM document.outbox_events WHERE status = 'FAILED'`); para reintentarlos, vuélvalos a `PENDING`. Si la política del equipo lo pide, cambie SSE-SQS por una llave KMS administrada por el cliente (y permita a SNS usarla).

### Observabilidad (Prometheus, Loki y Grafana)

El stack de [`infra/observability`](infra/observability) muestra la salud del servicio en un dashboard de Grafana. Tiene su propio docker compose, igual que el emulador de AWS: el servicio funciona igual con o sin él.

| Herramienta | Para qué sirve |
| :-- | :-- |
| Prometheus | Lee cada 15 s las métricas del servicio (peticiones, errores, tiempos, memoria, outbox) y las guarda |
| Loki | Guarda los logs del servicio y de PostgreSQL para buscarlos desde Grafana |
| Alloy | Lee los logs de los contenedores en Docker y se los envía a Loki |
| node-exporter | Mide la máquina (CPU, RAM, disco y red); en la EC2, la instancia |
| Grafana | Muestra los dashboards, evalúa las alertas y permite buscar métricas y logs en **Explore** |

**Levantarlo en local.** Primero el servicio, porque el stack se une a su red `documents-net`:

```bash
docker compose up -d
cd infra/observability
cp .env.example .env        # cambie GRAFANA_ADMIN_PASSWORD
docker compose up -d
```

Abra http://localhost:3000 con el usuario `admin` y la contraseña del `.env`. Los dashboards están en **Dashboards → FleetOps**. Si el compose dice que falta `GRAFANA_ADMIN_PASSWORD`, defínala en el `.env`: sin ella Grafana no arranca, para no quedar con `admin`/`admin`.

**Dashboards** (cada uno enlaza al otro en la esquina superior derecha):

| Dashboard | Filas | Responde |
| :-- | :-- | :-- |
| **Salud del servicio** | Estado general · Detalle | ¿Está vivo, falla, está lento? ¿Se trabó el outbox? ¿Corrió el job de vigencia? |
| | Seguridad (JWT de Cognito) | Rechazos 401, 403 y 503 en el rango elegido, rechazos por motivo (`security.reason`) y los últimos rechazos con su `correlation_id` |
| | Base de datos y JVM | Conexiones del pool Hikari (en uso, libres, esperando), CPU, pausas de GC, p95 por endpoint y eventos del outbox |
| | Logs | Últimos WARN y ERROR, con enlace a todos los logs de la petición |
| **Infraestructura (EC2)** | Máquina · Almacenamiento | CPU, RAM, disco `/`, carga y red de la instancia; espacio y series de Prometheus |

En local, el dashboard de infraestructura muestra la máquina virtual de Docker Desktop, y «Disco (/)» sale sin datos porque esa máquina no monta `/`. En la EC2 sí aparece.

**Alertas.** [`grafana/provisioning/alerting/alert-rules.yml`](infra/observability/grafana/provisioning/alerting/alert-rules.yml) define las reglas como código. Se ven en **Alerting → Alert rules → FleetOps**, con su estado: *Normal*, *Pending* (se cumple la condición, pero aún no pasa el tiempo `for`) o *Firing*.

| Alerta | Se dispara si | Gravedad |
| :-- | :-- | :-- |
| Servicio de documentos caído | Prometheus no lee las métricas por 2 min | critical |
| Muchos errores 5xx | Más del 5 % de respuestas 5xx por 5 min | critical |
| Servicio lento | p95 > 1 s por 10 min | warning |
| Eventos del outbox rechazados por SNS | Algún evento en FAILED | critical |
| Envío de eventos trabado | El pendiente más viejo supera los 10 min (en local siempre, porque la mensajería está apagada) | warning |
| Cognito no responde | Algún 503 por no poder descargar el JWKS | critical |
| Pico de peticiones rechazadas | Más de 20 rechazos 401/403 en 10 min | warning |
| El job de vigencia no corrió en 26 h | No hay log de la verificación de la 01:00 | warning |
| Disco casi lleno / RAM casi agotada | Disco > 85 % o RAM > 90 % por 10 min | critical / warning |

Por ahora **no se envían notificaciones**: solo se ven en Grafana. Para recibirlas (por ejemplo, en Discord), cree un contact point en **Alerting → Contact points** y póngalo como predeterminado en **Notification policies**. Mientras no haya uno, Grafana intenta usar el correo por defecto y deja un error en su log («SMTP not configured»); no afecta nada más.

**Puertos.**

| Puerto | Qué es | Dónde se publica |
| :-- | :-- | :-- |
| 8082 (`MANAGEMENT_PORT`) | Métricas del servicio en `/prometheus` | En ningún lado: solo dentro de Docker |
| 9090, 3100, 12345 | Prometheus, Loki y Alloy | Solo en `127.0.0.1` (no tienen contraseña) |
| 9100 | node-exporter | En ningún lado: solo Prometheus lo consulta, por la red interna |
| 3000 | Grafana | `127.0.0.1` en local; en la EC2, según `GRAFANA_BIND_ADDRESS` |

**Cambiar la contraseña de Grafana.** `GRAFANA_ADMIN_PASSWORD` solo se aplica la primera vez que arranca Grafana; cambiarla después en el `.env` no tiene efecto. Use la interfaz (perfil del usuario) o:

```bash
docker compose exec grafana grafana cli admin reset-admin-password <nueva-contraseña>
```

**Cambiar un dashboard o una alerta.** El JSON de [`grafana/dashboards`](infra/observability/grafana/dashboards) y el YAML de las alertas son los que mandan: lo que se edite en Grafana no se guarda. Para cambiarlo: hágalo editable en la configuración del dashboard, haga los cambios, expórtelo (Share → Export → Save to file) y reemplace el JSON. Grafana recarga los dashboards en unos 30 s; las alertas, al reiniciarlo (`docker compose restart grafana`).

Para detener el stack: `docker compose down` dentro de `infra/observability` (agregue `-v` para borrar también las métricas, los logs y la configuración de Grafana).

**En la EC2.** El deploy (`deploy.yml`) levanta el stack solo, después de comprobar que el servicio está sano. Si falta el `.env` de la EC2 o el stack falla, el deploy solo escribe un aviso: el servicio se despliega igual.

Grafana queda en `http://<IP pública de la EC2>:3000`. Con una Elastic IP la dirección no cambia; sin ella, cambia cada vez que se enciende la instancia. Con la instancia detenida no hay Grafana. Si el `.env` se creó después de un deploy, vuelva a correrlo desde GitHub: **Actions → Deploy documents-service to EC2 → Run workflow**.

### Exposición a internet con HTTPS (Caddy)

En la EC2 el servicio no se publica directamente: el API Gateway (otra cuenta) llama a `https://<DOMAIN>` y **Caddy** (servicio `caddy`, perfil `edge` de `docker-compose.yml`) termina el HTTPS y reenvía a `documents-service` por la red interna de Docker. El puerto de la API (`SERVICE_HOST_PORT`) queda solo en `127.0.0.1`, que es lo que usan el healthcheck y el deploy.

```
Cliente → API Gateway (valida el JWT de Cognito, inyecta x-origin-secret) → https://DOMAIN:443 → Caddy → documents-service
```

- **HTTPS:** Caddy pide y renueva solo el certificado de Let's Encrypt de `DOMAIN` (un subdominio de DuckDNS apuntando a la Elastic IP). Necesita los puertos 80 y 443 abiertos en el security group. Los certificados viven en el volumen `caddy-data`.
- **Origen:** el [`Caddyfile`](Caddyfile) responde 403 a toda petición sin la cabecera `x-origin-secret` con el valor de `ORIGIN_SECRET`. Es la misma cabecera que el API Gateway sobrescribe en la integración (`overwrite:header.x-origin-secret`).
- **Swagger:** `/swagger-ui*` y `/v3/api-docs*` responden 404 desde internet aunque `OPENAPI_ENABLED=true`.
- **Activación:** en el `.env` de la EC2 (`/opt/fleetops/documents/.env`) defina `COMPOSE_PROFILES=edge`, `DOMAIN` y `ORIGIN_SECRET` (`openssl rand -hex 32`), y corra el deploy. Sin `COMPOSE_PROFILES=edge`, Caddy no arranca (es lo normal en local). Si falta `DOMAIN` o `ORIGIN_SECRET`, el contenedor se detiene con un mensaje en vez de arrancar sin protección.
- **Rotar el secreto:** cambie `ORIGIN_SECRET` en el `.env` y en la integración del API Gateway, y vuelva a desplegar. Entre un cambio y otro las peticiones darán 403.
- **Probar:** `curl -i https://<DOMAIN>/health` → 403; con `-H "x-origin-secret: <secreto>"` → 200.

### Seguridad: JWT de Cognito y grupo FLEET_ADMIN

Además del secreto de Caddy, el servicio valida el token de Cognito que el API Gateway reenvía en `Authorization` y exige el grupo `FLEET_ADMIN`. El user pool y el API Gateway están en **otra cuenta de AWS**, y no hace falta ningún permiso entre cuentas: las claves públicas del pool (`<emisor>/.well-known/jwks.json`) son públicas. El servicio las descarga la primera vez que llega un token y las guarda en caché.

| Petición | Qué exige |
|---|---|
| `/documents/**` (todas las operaciones del API Gateway) | JWT válido de Cognito con `FLEET_ADMIN` en `cognito:groups` |
| `GET /documents/validity-check` | Nada más: basta el secreto `x-origin-secret` que valida Caddy. El token ni se lee. |
| `/health`, `/prometheus`, Swagger, `/error` | Abiertos (operación y documentación) |

Se comprueba la firma RS256 con el JWKS del pool, que no esté vencido (`exp` y `nbf`, con 60 s de tolerancia), el emisor (`iss`), el tipo de token (`token_use`) y el app client (`aud` en el ID token, `client_id` en el access token). El encabezado acepta `Bearer <token>` y también el token solo, que es como suele llegar desde el API Gateway. Un token revocado (por ejemplo, tras cerrar sesión) se acepta hasta su vencimiento, porque la validación no consulta a Cognito.

**Variables** (en `.env`; ver [`.env.example`](.env.example)):

| Variable | Valor | Para qué |
|---|---|---|
| `SECURITY_ENABLED` | `true` (por defecto) / `false` | Encender o apagar la validación. Con `false` no se pide token y se escribe un WARN al arrancar. |
| `COGNITO_ISSUER_URI` | `https://cognito-idp.us-east-1.amazonaws.com/us-east-1_dQAlPTB23` | Emisor de los tokens; de ahí sale la URL del JWKS. |
| `COGNITO_TOKEN_USE` | `id` (por defecto) / `access` | Tipo de token que manda el API Gateway. |
| `COGNITO_CLIENT_IDS` | `2o56a6s9hml2mv078c983mqt5n` | App clients aceptados, separados por comas. |
| `SECURITY_REQUIRED_GROUP` | `FLEET_ADMIN` | Grupo de Cognito exigido. |
| `SECURITY_LOG_LEVEL` | `INFO` / `DEBUG` | Con `DEBUG` se registra cada token aceptado (usuario y grupos). |

Con la seguridad activa y sin `COGNITO_ISSUER_URI` o `COGNITO_CLIENT_IDS`, el servicio **no arranca** y lo dice en el log. Así no corre desprotegido por un `.env` incompleto. En desarrollo ponga `SECURITY_ENABLED=false`.

**Respuestas.** Todas usan Problem Details (`application/problem+json`) con `X-Correlation-Id`:

- **401 No autenticado:** falta el token o no es válido. La cabecera `WWW-Authenticate` es `Bearer` si falta, `Bearer error="invalid_request"` si `Authorization` está mal formada y `Bearer error="invalid_token"` en los demás casos.
- **403 Acceso denegado:** el token es válido, pero el usuario no está en el grupo.
- **503 Servicio no disponible:** no se pudo descargar el JWKS.

**Diagnóstico.** Cada rechazo deja un WARN (ERROR si es 503) del logger `...rest.security.SecurityFailureHandler` con el campo `security.reason`, y suma 1 a la métrica `fleetops_security_auth_failures_total{reason=...}`. El log incluye los claims del token útiles para comparar con la configuración (`token.kid`, `token.iss`, `token.token_use`, `token.client`, `token.exp`, `token.sub`). Nunca incluye el token ni el correo. Para buscarlos en Grafana (Loki): `{service="documents-service"} | json | security_reason != ""`.

| `security.reason` | Síntoma | Causa probable | Solución |
|---|---|---|---|
| `MISSING_TOKEN` | 401 en todo | El API Gateway no reenvía `Authorization`, o se llama al servicio sin pasar por el API Gateway. | Revisar el mapeo de parámetros de la integración. |
| `MALFORMED_HEADER` / `MALFORMED_TOKEN` | 401 | `Authorization` no trae un JWT (por ejemplo, `Basic ...` o el token cortado). | Revisar qué envía el cliente. |
| `ISSUER_MISMATCH` | 401 con tokens nuevos | El `token.iss` del log no coincide con `COGNITO_ISSUER_URI`. Puede ser otro pool, o una barra o región distinta. | Copiar el `iss` exacto del token. |
| `CLIENT_MISMATCH` | 401 | El `token.client` del log no está en `COGNITO_CLIENT_IDS`. | Agregar el app client. |
| `TOKEN_USE_MISMATCH` | 401 | Llega un access token y se espera un ID token, o al revés. | Ajustar `COGNITO_TOKEN_USE`. |
| `UNKNOWN_KID` | 401 | El `token.kid` no está en el JWKS del pool configurado: el token es de otro pool. | Revisar `COGNITO_ISSUER_URI`. |
| `BAD_SIGNATURE` | 401 | El token fue alterado o firmado por otra clave. | Pedir un token nuevo. |
| `EXPIRED` / `NOT_YET_VALID` | 401 tras un rato | El token venció (Cognito: 1 h por defecto), o el reloj de la EC2 está desfasado. | Refrescar el token; revisar la hora (`timedatectl`). |
| `MISSING_GROUP` | 403 | El usuario (`user.name` y `user.groups` en el log) no está en `FLEET_ADMIN`. | Agregarlo al grupo en Cognito (cuenta del API Gateway) y pedir un token nuevo. |
| `IDP_UNAVAILABLE` | 503 | La EC2 no llega a `cognito-idp.us-east-1.amazonaws.com` (salida a internet, DNS o un bloqueo). | Desde la EC2: `curl <emisor>/.well-known/jwks.json`. |

**Activación en la EC2.** Hágalo **antes** de desplegar esta versión, porque si faltan las variables el servicio no arranca:

1. En `/opt/fleetops/documents/.env` agregue `SECURITY_ENABLED=false`, `COGNITO_ISSUER_URI`, `COGNITO_TOKEN_USE=id` y `COGNITO_CLIENT_IDS`.
2. Despliegue y compruebe que todo sigue funcionando.
3. Cambie a `SECURITY_ENABLED=true` y reinicie: `docker compose up -d documents-service`. El log de arranque muestra «Seguridad activa: ...» con el emisor, el JWKS y el grupo.
4. Pruebe por el API Gateway con un usuario de `FLEET_ADMIN` (200), uno sin el grupo (403) y sin token. Sin token, el autorizador del API Gateway ya responde 401.

## 8. Limitaciones conocidas y próximos pasos

**Limitaciones de esta versión**
- Anular un documento EXPIRED no publica ningún evento: el bloqueo en Vehículos o Conductores se levanta al registrar otro del mismo tipo que no esté vencido. Si el nuevo también nace vencido, en Vehículos el bloqueo del anulado permanece aunque después se renueve.
- Conductores todavía no publica un evento de baja (`driver_deactivated_event` es un SUPUESTO, P-04): si da de baja a un conductor, en la réplica sigue activo. Tampoco se consumen las actualizaciones, así que la réplica no se entera si cambia una placa o un nombre.
- Una baja que llega antes que el alta de la misma entidad se registra como procesada sin efecto (no hay fila que desactivar); si después llega el alta, la entidad queda activa. Se resuelve cuando los productores garanticen el orden o publiquen el estado completo.
- Al eliminar un vehículo, sus documentos se conservan pero ya no requieren seguimiento: el job de vigencia (HU-DOC-06 y HU-DOC-07) los omite.
- Autorización por un solo grupo (`FLEET_ADMIN`) para todas las operaciones, salvo `GET /documents/validity-check`. Los roles finos por operación siguen por definir (DAS sec. 12, punto 15). La validación del JWT es local: un token revocado se acepta hasta que vence.
- Todo corre en una sola EC2, incluida la base de datos: si la instancia se detiene, el servicio no responde.
- Sin migraciones: los scripts de `database/` solo corren cuando el volumen de PostgreSQL está vacío. Un cambio de esquema exige recrear la base.
- `docker-compose.yml` monta `database/document_seed_dev.sql` también en el servidor (`deploy.yml` usa el mismo compose). Con las réplicas ya alimentadas por eventos, conviene sacar la semilla del compose de producción.
- Las alertas de Grafana solo se ven en Grafana: todavía no se envían a ningún canal.

**Puntos abiertos del DAS (sección 12)**
- #1: `previous_document_id` en `document_renewed_event`; el servicio ya lo envía y falta agregarlo al catálogo `fleetops-contracts`.
- #6: documento obligatorio ausente / Asignaciones.
- #9: reemplazo de la tarjeta de propiedad.
- #14: archivo digital.
- #15: roles y carga inicial.
- #19: retención de `outbox_events`.

**Próximos pasos sugeridos**
1. Migraciones versionadas del esquema, y sacar la semilla de desarrollo del compose de producción.
2. Un contact point en Grafana para recibir las alertas.
3. Roles por operación (punto abierto 15).
4. Publicar [`docs/openapi.yaml`](docs/openapi.yaml) en `fleetops-contracts` cuando exista ese repositorio (HU-DOC-11, criterio 7).
5. Definir la retención de `outbox_events` (punto abierto 19).
