# Symulator wzajemnego wykluczania Ricarta-Agrawali

Edukacyjny symulator algorytmu wzajemnego wykluczania **Ricarta-Agrawali** w systemach rozproszonych. Niezależne węzły koordynują dostęp do wspólnej sekcji krytycznej, wymieniając komunikaty REQUEST i REPLY przez prawdziwe połączenia gRPC/TCP. Graficzny interfejs w czasie rzeczywistym umożliwia monitorowanie, sterowanie oraz wstrzykiwanie błędów.

---

## Algorytm

Algorytm **Ricarta-Agrawali** (1981) rozwiązuje problem wzajemnego wykluczania w systemie rozproszonym bez centralnego koordynatora:

1. Węzeł chcący wejść do sekcji krytycznej rozgłasza oznakowane czasem żądanie REQUEST do wszystkich pozostałych węzłów.
2. Węzeł, który nie przebywa w sekcji krytycznej i nie ma oczekującego żądania o niższym znaczniku czasu Lamporta, odpowiada natychmiast komunikatem REPLY.
3. W przeciwnym razie odkłada odpowiedź do czasu opuszczenia sekcji krytycznej.
4. Węzeł wchodzi do sekcji krytycznej dopiero po zebraniu odpowiedzi REPLY od wszystkich pozostałych węzłów.
5. Po wyjściu z sekcji krytycznej wysyła odłożone odpowiedzi do wszystkich oczekujących węzłów.

Implementacja korzysta z **zegarów logicznych Lamporta** do przyczynowo spójnego porządkowania żądań oraz z **gRPC po TCP loopback** jako prawdziwego kanału komunikacji między węzłami.

---

## Wymagania

| Narzędzie | Wersja |
|-----------|--------|
| Java JDK | 21+ |
| Apache Maven | 3.9+ |
| Node.js | 20+ |
| npm | 10+ |

---

## Szybki start

### 1. Skonfiguruj zmienne środowiskowe

Skopiuj plik przykładowy i uzupełnij wartości:

```bash
cp .env.example .env
# Edytuj .env — zastąp JWT_SECRET i TOTP_AES_KEY bezpiecznymi losowymi wartościami
```

### 2. Uruchom backend

```bash
cd backend
export $(cat ../.env | xargs)   # załaduj zmienne do powłoki
mvn spring-boot:run              # serwer startuje na http://localhost:8080
```

Serwery gRPC dla każdego symulowanego węzła uruchamiają się automatycznie na portach **9001–9006** po rozpoczęciu symulacji.

### 3. Uruchom frontend

```bash
cd frontend
npm install
npm run dev    # serwer deweloperski na http://localhost:5173
```

Otwórz **http://localhost:5173** w przeglądarce.

---

## Obsługa symulatora

1. **Zarejestruj** konto (pierwszy użytkownik może wybrać rolę ADMIN).
2. **Zaloguj się** — podaj dane, a następnie potwierdź kodem TOTP z aplikacji uwierzytelniającej.
3. W **Panelu sterowania** wybierz liczbę węzłów (2–6) i kliknij **Start**.
4. Kliknij **Żądaj** na dowolnym węźle, aby uruchomić protokół wzajemnego wykluczania.
5. Obserwuj aktualizacje **Grafu węzłów** (kolory stanów), **Osi czasu** (diagram czasoprzestrzenny) oraz **Panelu logów** (strumień zdarzeń) w czasie rzeczywistym.
6. Suwaki **Czas trwania SK** i **Limit czasu odpowiedzi** pozwalają spowalniać lub przyspieszać symulację.

### Wstrzykiwanie błędów (tylko ADMIN)

Wybierz węzeł i wskaż jeden z pięciu typów błędów:

| Typ błędu | Działanie |
|-----------|-----------|
| `CRASH` | Węzeł przechodzi w stan `Crashed`; przestaje odpowiadać na REQUEST i ignoruje oczekujące REPLY |
| `NETWORK_PARTITION` | Wszystkie wiadomości do/od węzła są cichо blokowane na poziomie infrastruktury |
| `LATENCY` | Do każdej wiadomości wychodzącej dodawane jest skonfigurowane opóźnienie (ms) |
| `BYZANTINE` | Węzeł wysyła celowo błędne lub sprzeczne odpowiedzi REPLY (fałszywe znaczniki Lamporta) |
| `CASCADE` | Sekwencja kilku błędów wstrzykiwanych kolejno; demonstruje propagację awarii |

Każdy błąd posiada dedykowany mechanizm odtwarzania dostępny z panelu sterowania lub przez API.

---

## Architektura

```
ricart-agrawala-simulator/
├── backend/        Spring Boot 3.3 — Java 21
│   └── src/main/java/edu/pswk/ricart/
│       ├── domain/         Niemutowalne typy i interfejsy portów (NodeTransport, SimulationEventPort …)
│       ├── algorithm/      RicartAgrawalaService — jedna instancja na węzeł; czysta logika algorytmu
│       ├── application/    SimulationService, AuthApplicationService, DTO
│       ├── infrastructure/ Transport gRPC, adapter WebSocket, warstwa trwałości, bezpieczeństwo
│       ├── interfaces/     Kontrolery REST (cienkie adaptery HTTP)
│       ├── shared/         ApiResponse, GlobalExceptionHandler
│       └── config/         SecurityConfig, WebSocketConfig, DataInitializer
└── frontend/       React 18 + TypeScript — Vite + TailwindCSS
    └── src/
        ├── auth/           AuthContext, hook useAuth
        ├── simulation/     Typy, handler zdarzeń, hooki (WS, sterowanie, wstrzykiwanie błędów)
        ├── store/          Zustand store (węzły, wiadomości, logi)
        ├── components/     NodeGraph (ReactFlow), Timeline (SVG), ControlPanel, LogPanel
        └── pages/          LoginPage, SimulationPage
```

Węzły komunikują się wyłącznie przez **gRPC/TCP** — każdy symulowany węzeł uruchamia własny serwer gRPC na dedykowanym porcie loopback (9001, 9002, …). Między węzłami nie ma współdzielonej pamięci.

---

## Bezpieczeństwo

| Funkcja | Implementacja |
|---------|---------------|
| Uwierzytelnianie | Bezstanowe JWT (JJWT 0.12.5) — token dostępu 15 min, token odświeżania 7 dni |
| Weryfikacja e-mail | Link weryfikacyjny wysyłany przy rejestracji (SMTP/Brevo); bez weryfikacji konto pozostaje nieaktywne |
| Uwierzytelnianie dwuskładnikowe | TOTP (RFC 6238) — provisioning QR, sekrety szyfrowane AES-GCM |
| Przechowywanie haseł | BCrypt |
| SQL injection | Tylko zapytania pochodne Spring Data JPA — bez surowego SQL |
| XSS | Content-Security-Policy, X-Frame-Options: DENY, X-Content-Type-Options: nosniff |
| CSRF | Wyłączone dla bezstanowych tras `/api/**`; trasy sesyjne zachowują ochronę CSRF |
| CORS | Ograniczone do `http://localhost:5173` |
| Sekrety | Ładowane z `.env` — nigdy nie trafiają do repozytorium |

---

## Testy

```bash
cd backend
mvn test          # uruchamia testy jednostkowe
mvn clean package # pełna budowa wraz z testami
```

Klasy testowe:

- `RicartAgrawalaServiceTest` — niezmiennik wzajemnego wykluczania, porządek FIFO, obsługa awarii
- `RequestQueueTest` — kolejność opróżniania FIFO, bezpieczeństwo wątkowe
- `JwtServiceTest` — generowanie i walidacja tokenów
- `TotpServiceTest` — szyfrowanie sekretu TOTP i weryfikacja kodów

Pokrycie kodu testami jest mierzone przez JaCoCo (raport w `backend/target/site/jacoco/`).

---

## Analiza statyczna (SonarQube)

Uruchom instancję SonarQube (lokalnie lub na serwerze), a następnie:

```bash
cd backend
mvn sonar:sonar \
  -Dsonar.host.url=http://localhost:9000 \
  -Dsonar.login=<token>
```

Token generuje się w SonarQube: **My Account → Security → Generate Token**.

---

## Zmienne środowiskowe

| Zmienna | Opis |
|---------|------|
| `JWT_SECRET` | Klucz podpisujący HMAC-SHA256 — minimum 32 znaki |
| `TOTP_AES_KEY` | Klucz AES 256-bit zakodowany w Base64 do szyfrowania sekretów TOTP |
| `ADMIN_USERNAME` | Nazwa użytkownika konta administratora tworzonego przy starcie |
| `ADMIN_PASSWORD` | Hasło konta administratora |
| `ADMIN_TOTP_SECRET` | Sekret TOTP konta administratora (Base32) |
| `APP_CORS_ALLOWED_ORIGIN` | Dozwolone źródło CORS backendu (domyślnie `http://localhost:5173`) |
| `APP_FRONTEND_BASE_URL` | Bazowy adres frontendu używany w linkach weryfikacyjnych |
| `VITE_API_BASE_URL` | Bazowy adres API backendu dla frontendu |
| `SONAR_TOKEN` | Token uwierzytelniający do SonarQube |
| `MAIL_HOST` | Host SMTP do wysyłania e-maili weryfikacyjnych |
| `MAIL_PORT` | Port SMTP (domyślnie 587) |
| `MAIL_USERNAME` | Login SMTP |
| `MAIL_PASSWORD` | Hasło SMTP |
| `MAIL_FROM` | Adres nadawcy e-maili |

Szczegółowy format i przykładowe wartości — patrz `.env.example`.
