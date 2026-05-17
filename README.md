# Ricart-Agrawala Distributed Mutual Exclusion Simulator

An educational, full-stack simulator of the **Ricart-Agrawala** distributed mutual exclusion algorithm. Multiple independent nodes coordinate access to a shared critical section by exchanging REQUEST and REPLY messages over real gRPC/TCP connections, with a live graphical interface for monitoring, interaction, and fault injection.

---

## Algorithm

The **Ricart-Agrawala algorithm** (1981) solves mutual exclusion in a distributed system without a central coordinator:

1. A node wishing to enter the critical section (CS) broadcasts a timestamped REQUEST to all peers.
2. A peer that is not in the CS and has no pending request with a lower Lamport timestamp replies immediately.
3. Otherwise it defers the reply until it leaves the CS.
4. A node enters the CS once it has collected replies from all peers.
5. On leaving the CS it sends deferred replies to all waiting nodes.

The implementation uses **Lamport logical clocks** for causally consistent request ordering and **gRPC over TCP loopback** for real inter-node communication.

---

## Prerequisites

| Tool | Version |
|------|---------|
| Java JDK | 21+ |
| Apache Maven | 3.9+ |
| Node.js | 20+ |
| npm | 10+ |
| Docker + Docker Compose | optional (SonarQube) |

---

## Quick Start

### 1. Configure secrets

Copy the example environment file and fill in real values:

```bash
cp .env.example .env
# Edit .env — replace JWT_SECRET and TOTP_AES_KEY with secure random values
```

### 2. Start the backend

```bash
cd backend
export $(cat ../.env | xargs)   # load secrets into the shell
mvn spring-boot:run              # starts on http://localhost:8080
```

gRPC servers for each simulated node bind automatically on ports **9001–9006** when a simulation is started.

### 3. Start the frontend

```bash
cd frontend
npm install
npm run dev    # dev server on http://localhost:5173
```

Open **http://localhost:5173** in a browser.

---

## Using the Simulator

1. **Register** an account (first user can choose the ADMIN role).
2. **Log in** — enter credentials, then confirm with the TOTP code from your authenticator app.
3. In the **Control Panel**, choose the number of nodes (2–6) and click **Start**.
4. Click **Żądaj** (Request CS) on any node to trigger the mutual exclusion protocol.
5. Watch the **Node Graph** (state colours), **Timeline** (space-time diagram), and **Log Panel** (event stream) update in real time.
6. Adjust the **CS duration** and **reply timeout** sliders to slow down or speed up the simulation.

### Fault Injection (ADMIN only)

Select a node and choose one of three fault types:

| Fault | Effect |
|-------|--------|
| `CRASH` | Node is removed from the algorithm; peers skip it when collecting replies |
| `NETWORK_PARTITION` | All messages to/from the node are silently dropped |
| `LATENCY` | All messages to/from the node are delayed by the configured number of milliseconds |

---

## Architecture

```
ricart-agrawala-simulator/
├── backend/        Spring Boot 3.3 — Java 21
│   └── src/main/java/edu/pswk/ricart/
│       ├── domain/         Immutable types + port interfaces (NodeTransport, SimulationEventPort …)
│       ├── algorithm/      RicartAgrawalaService — one instance per node; pure algorithm logic
│       ├── application/    SimulationService, AuthApplicationService, DTOs
│       ├── infrastructure/ gRPC transport, WebSocket adapter, persistence, security
│       ├── interfaces/     REST controllers (thin HTTP adapters)
│       ├── shared/         ApiResponse, GlobalExceptionHandler
│       └── config/         SecurityConfig, WebSocketConfig, DataInitializer
└── frontend/       React 18 + TypeScript — Vite + TailwindCSS
    └── src/
        ├── auth/           AuthContext, useAuth hook
        ├── simulation/     Types, event handler, hooks (WS, controls, fault injection)
        ├── store/          Zustand store (nodes, messages, logs)
        ├── components/     NodeGraph (ReactFlow), Timeline (SVG), ControlPanel, LogPanel
        └── pages/          LoginPage, SimulationPage
```

Nodes communicate exclusively over **gRPC/TCP** — each simulated node runs its own gRPC server on a dedicated loopback port (9001, 9002, …). There is no shared memory between nodes.

---

## Security

| Feature | Implementation |
|---------|---------------|
| Authentication | Stateless JWT (JJWT 0.12.5) — 15-min access token, 7-day refresh token |
| 2-Factor Auth | TOTP (RFC 6238) — QR code provisioning, AES-GCM encrypted secrets |
| Password storage | BCrypt |
| SQL injection | Spring Data JPA derived queries only — no raw SQL |
| XSS | Content-Security-Policy, X-Frame-Options: DENY, X-Content-Type-Options: nosniff |
| CSRF | Disabled for stateless `/api/**`; session-based routes keep CSRF protection |
| CORS | Restricted to `http://localhost:5173` |
| Secrets | Loaded from `.env` — never committed to version control |

---

## Running Tests

```bash
cd backend
mvn test          # runs 10 unit tests (algorithm, security)
mvn clean package # full build including tests
```

Test classes:

- `RicartAgrawalaServiceTest` — mutual exclusion invariant, FIFO ordering, crash handling
- `RequestQueueTest` — FIFO drain order, thread safety
- `JwtServiceTest` — token generation and validation
- `TotpServiceTest` — TOTP secret encryption / code verification

---

## Static Code Analysis (SonarQube)

```bash
docker-compose up -d sonarqube   # starts SonarQube on http://localhost:9000
cd backend
mvn sonar:sonar \
  -Dsonar.host.url=http://localhost:9000 \
  -Dsonar.login=<token>
```

---

## Environment Variables

| Variable | Description |
|----------|-------------|
| `JWT_SECRET` | HMAC-SHA256 signing key — minimum 32 characters |
| `TOTP_AES_KEY` | Base64-encoded 256-bit AES key for encrypting TOTP secrets |

See `.env.example` for the expected format.
