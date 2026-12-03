# DevOps Guide

## Files

| File | Purpose |
|---|---|
| `backend/Dockerfile` | Multi-stage: `maven:3.9-eclipse-temurin-25` build, `eclipse-temurin:25-jre-alpine` runtime, Spring Boot layered extraction, non-root user, healthcheck |
| `backend/.dockerignore` | Keeps `target/`, IDE files and `.env` out of the build context |
| `frontend/Dockerfile` | Multi-stage: `node:20-alpine` build (`npm ci`, `npm run build`), `nginx:1.27-alpine` runtime with `frontend/nginx.conf` |
| `docker-compose.yml` | Full stack: postgres, kafka (KRaft), kafka-ui, backend, frontend |
| `.env.example` | All tunable variables with defaults. Copy to `.env` to override |
| `Jenkinsfile` | Declarative CI/CD pipeline |

## Ports

| Service | Host port | Container port | URL / notes |
|---|---|---|---|
| frontend (nginx) | 3000 | 80 | http://localhost:3000 (proxies `/api` and `/actuator` to backend) |
| backend (Spring Boot) | 8080 | 8080 | http://localhost:8080/actuator/health, http://localhost:8080/swagger-ui.html |
| postgres | 5432 | 5432 | db `oms`, user `oms`, password `oms` |
| kafka (external listener) | 9092 | 9092 | `localhost:9092` for clients on the host |
| kafka (internal listener) | - | 29092 | `kafka:29092` for containers on `oms-net` |
| kafka (controller) | - | 9093 | KRaft controller, internal only |
| kafka-ui | 8085 | 8080 | http://localhost:8085 |

Host ports can be changed in `.env` (`FRONTEND_PORT`, `BACKEND_PORT`, `POSTGRES_PORT`, `KAFKA_PORT`, `KAFKA_UI_PORT`).

## Running locally

Prerequisites: Docker Desktop / Docker Engine with Compose v2.

```bash
cp .env.example .env          # optional; defaults work without it
docker compose up --build -d  # build images and start the whole stack
docker compose ps             # wait until backend and frontend are "healthy"
open http://localhost:3000
```

Startup order is enforced with healthchecks: postgres and kafka become healthy, then backend, then frontend.

### Useful compose commands

```bash
docker compose config -q                 # validate the compose file
docker compose logs -f backend           # follow backend logs
docker compose up -d --build backend     # rebuild/restart only the backend
docker compose restart frontend
docker compose stop                      # stop, keep containers and data
docker compose down                      # remove containers, keep volumes
docker compose down -v                   # remove containers and data volumes (oms-postgres-data, oms-kafka-data)
docker compose exec postgres psql -U oms -d oms
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:29092 --list
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server kafka:29092 --topic order-events --from-beginning
```

### Infrastructure only (backend/frontend run from the IDE)

```bash
docker compose up -d postgres kafka kafka-ui
# backend defaults: DB_URL=jdbc:postgresql://localhost:5432/oms, KAFKA_BOOTSTRAP_SERVERS=localhost:9092
cd backend && mvn spring-boot:run
cd frontend && npm run dev     # http://localhost:5173, proxies /api to localhost:8080
```

### Notes

- Kafka runs as a single KRaft node (broker + controller, no ZooKeeper). Topics are auto-created
  (`order-events` is created on first publish, 3 partitions). The cluster id comes from `KAFKA_CLUSTER_ID`;
  if you change it, remove the `oms-kafka-data` volume (`docker compose down -v`).
- The backend image sets `JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=75.0 ...`, so heap scales with the container
  memory limit. Compose passes the same value and it can be overridden in `.env`.
- The backend container runs as the non-root user `spring`.
- `npm ci` in the frontend image needs `frontend/package-lock.json` to be committed.
- Images are tagged `${REGISTRY:-oms}/order-management-{backend,frontend}:${IMAGE_TAG:-latest}`. Locally that
  is `oms/order-management-backend:latest`.

## Jenkins

### Agent prerequisites

- Linux agent with **Docker Engine** and the **Docker Compose v2** plugin (`docker compose`), plus `git` and `curl`.
- The Jenkins user must be able to use Docker (member of the `docker` group).
- `/var/run/docker.sock` must exist on the agent. The backend stage mounts it so **Testcontainers** can start
  PostgreSQL/Kafka containers during `mvn verify`.
- `$HOME/.m2` on the agent is mounted into the Maven container as a dependency cache.

### Required plugins

Pipeline, Docker Pipeline (`docker-workflow`), Git, JUnit, Workspace Cleanup (`ws-cleanup`), Timestamper.
Optional: JaCoCo (coverage is published only if the plugin is installed and reports exist).

### Credentials

| ID | Type | Used for |
|---|---|---|
| `docker-registry-credentials` | Username with password | `docker login` before pushing images (main branch only) |

### Job setup

1. Create a **Multibranch Pipeline** (recommended) or Pipeline job pointing at this repository; script path `Jenkinsfile`.
2. Set the `REGISTRY` parameter (default `docker.io/your-org`) to your registry/namespace, e.g.
   `registry.example.com/oms`. The part before the first `/` is used as the `docker login` host.

### Pipeline stages

| Stage | Runs on | What it does |
|---|---|---|
| Checkout | agent | `checkout scm`; computes `IMAGE_TAG = <BUILD_NUMBER>-<short git sha>` |
| Backend Build & Test | `maven:3.9-eclipse-temurin-25` container | `mvn -B verify`; publishes surefire/failsafe JUnit reports, JaCoCo (if present), archives the jar |
| Frontend Build & Test | `node:20-alpine` container | `npm ci`, `npm test`, `npm run build` (in parallel with backend) |
| Docker Build | agent | builds both images, tagged `IMAGE_TAG` and `latest` |
| Push | agent, `main` only | logs in with `docker-registry-credentials` and pushes both tags |
| Deploy | agent, `main` only | `docker compose pull` + `docker compose up -d --no-build` with `REGISTRY`/`IMAGE_TAG` |
| Smoke Test | agent, `main` only | polls `http://localhost:8080/actuator/health` for `UP`, checks frontend on 3000 |

`post` always runs `docker logout` and `cleanWs`; failures are reported via `echo` (swap in `mail`/`slackSend` as needed).
