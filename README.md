# Ricart–Agrawala Mutual Exclusion Simulator

An educational simulator of the **Ricart–Agrawala** mutual exclusion algorithm for distributed systems. Independent nodes coordinate access to a shared critical section by exchanging REQUEST and REPLY messages over real gRPC/TCP connections. A real-time graphical interface allows monitoring, control, and fault injection.

---

## Algorithm

The **Ricart–Agrawala** algorithm (1981) solves the mutual exclusion problem in a distributed system without a central coordinator:

1. A node wanting to enter the critical section broadcasts a timestamped REQUEST to all other nodes.
2. A node that is not in the critical section and has no pending request with a lower Lamport timestamp replies immediately with a REPLY message.
3. Otherwise, it defers its reply until it leaves the critical section.
4. A node enters the critical section only after collecting REPLY messages from all other nodes.
5. After leaving the critical section, it sends out any deferred replies to all waiting nodes.

The implementation uses **Lamport logical clocks** for causally consistent request ordering and **gRPC over TCP loopback** as a genuine communication channel between nodes.

---

## Requirements

| Tool | Version |
|------|---------|
| Java JDK | 21+ |
| Apache Maven | 3.9+ |
| Node.js | 20+ |
| npm | 10+ |

---

## Quick start

### 1. Configure environment variables

Copy the example file and fill in the values:

```bash
cp .env.example .env
# Edit .env — replace JWT_SECRET and TOTP_AES_KEY with secure random values
```

### 2. Run the backend

```bash
cd backend
export $(cat ../.env | xargs)   # load the variables into the shell
mvn spring-boot:run              # server starts on http://localhost:8080
```

gRPC servers for each simulated node start automatically on ports **9001–9006** once the simulation begins.

### 3. Run the frontend

```bash
cd frontend
npm install
npm run dev    # dev server on http://localhost:5173
```

Open **http://localhost:5173** in your browser.

---

## Using the simulator

1. **Register** an account (the first user can choose the ADMIN role).
2. **Log in** — enter your credentials, then confirm with a TOTP code from an authenticator app.
3. In the **Control Panel**, choose the number of nodes (2–6) and click **Start**.
4. Click **Request** on any node to trigger the mutual exclusion protocol.
5. Watch real-time updates in the **Node Graph** (state colors), the **Timeline** (space-time diagram), and the **Log Panel** (event stream).
6. The **CS Duration** and **Reply Timeout** sliders let you slow down or speed up the simulation.

### Fault injection (ADMIN only)

Select a node and choose one of five fault types:

| Fault type | Behavior |
|------------|----------|
| `CRASH` | The node transitions to `Crashed` state; stops responding to REQUESTs and ignores pending REPLYs |
| `NETWORK_PARTITION` | All messages to/from the node are silently dropped at the infrastructure level |
| `LATENCY` | A configured delay (ms) is added to every outgoing message |
| `BYZANTINE` | The node deliberately sends incorrect or contradictory REPLY messages (falsified Lamport timestamps) |
| `CASCADE` | A sequence of several faults injected in succession, demonstrating failure propagation |

Each fault type has a dedicated recovery mechanism, accessible from the control panel or via the API.

---

## Architecture

```
ricart-agrawala-simulator/
├── backend/        Spring Boot 3.3 — Java 21
│   └── src/main/java/edu/pswk/ricart/
│       ├── domain/         Immutable types and port interfaces (NodeTransport, SimulationEventPort …)
│       ├── algorithm/      RicartAgrawalaService — one instance per node; pure algorithm logic
│       ├── application/    SimulationService, AuthApplicationService, DTOs
│       ├── infrastructure/ gRPC transport, WebSocket adapter, persistence layer, security
│       ├── interfaces/     REST controllers (thin HTTP adapters)
│       ├── shared/         ApiResponse, GlobalExceptionHandler
│       └── config/         SecurityConfig, WebSocketConfig, DataInitializer
└── frontend/       React 18 + TypeScript — Vite + TailwindCSS
    └── src/
        ├── auth/           AuthContext, useAuth hook
        ├── simulation/     Types, event handler, hooks (WS, control, fault injection)
        ├── store/          Zustand store (nodes, messages, logs)
        ├── components/     NodeGraph (ReactFlow), Timeline (SVG), ControlPanel, LogPanel
        └── pages/          LoginPage, SimulationPage
```

Nodes communicate exclusively via **gRPC/TCP** — each simulated node runs its own gRPC server on a dedicated loopback port (9001, 9002, …). There is no shared memory between nodes.

---

## Security

| Feature | Implementation |
|---------|----------------|
| Authentication | Stateless JWT (JJWT 0.12.5) — 15-min access token, 7-day refresh token |
| Email verification | Verification link sent on registration (SMTP/Brevo); account stays inactive without verification |
| Two-factor authentication | TOTP (RFC 6238) — QR provisioning, secrets encrypted with AES-GCM |
| Password storage | BCrypt |
| SQL injection | Only Spring Data JPA derived queries — no raw SQL |
| XSS | Content-Security-Policy, X-Frame-Options: DENY, X-Content-Type-Options: nosniff |
| CSRF | Disabled for stateless `/api/**` routes; session-based routes retain CSRF protection |
| CORS | Restricted to `http://localhost:5173` |
| Secrets | Loaded from `.env` — never committed to the repository |

---

## Testing

```bash
cd backend
mvn test          # runs unit tests
mvn clean package # full build including tests
```

Test classes:

- `RicartAgrawalaServiceTest` — mutual exclusion invariant, FIFO ordering, fault handling
- `RequestQueueTest` — FIFO drain order, thread safety
- `JwtServiceTest` — token generation and validation
- `TotpServiceTest` — TOTP secret encryption and code verification

Code coverage is measured with JaCoCo (report at `backend/target/site/jacoco/`).

---

## Static analysis (SonarQube)

Start a SonarQube instance (locally or on a server), then:

```bash
cd backend
mvn sonar:sonar \
  -Dsonar.host.url=http://localhost:9000 \
  -Dsonar.login=<token>
```

Generate the token in SonarQube: **My Account → Security → Generate Token**.

---

## Environment variables

| Variable | Description |
|----------|--------------|
| `JWT_SECRET` | HMAC-SHA256 signing key — minimum 32 characters |
| `TOTP_AES_KEY` | Base64-encoded 256-bit AES key for encrypting TOTP secrets |
| `ADMIN_USERNAME` | Username of the admin account created at startup |
| `ADMIN_PASSWORD` | Admin account password |
| `ADMIN_TOTP_SECRET` | Admin account TOTP secret (Base32) |
| `APP_CORS_ALLOWED_ORIGIN` | Allowed CORS origin for the backend (default `http://localhost:5173`) |
| `APP_FRONTEND_BASE_URL` | Frontend base URL used in verification links |
| `VITE_API_BASE_URL` | Backend API base URL for the frontend |
| `SONAR_TOKEN` | SonarQube authentication token |
| `MAIL_HOST` | SMTP host for sending verification emails |
| `MAIL_PORT` | SMTP port (default 587) |
| `MAIL_USERNAME` | SMTP login |
| `MAIL_PASSWORD` | SMTP password |
| `MAIL_FROM` | Sender email address |

For the exact format and example values, see `.env.example`.