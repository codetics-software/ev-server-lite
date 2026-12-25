# EV Supervision Lite: open-source EV charging supervision (OCPP 1.6 & OCPP 2.0.1)

> **Building a professional charging project?** You're welcome to explore and use this repository under its [licence](LICENSE), without having to introduce yourself. This is the **Lite version**. For the full-featured platform, with better performance and stability and ongoing updates incorporating the latest innovations, [contact Kevin Vavelin and Codetics](https://codetics.fr) to discuss your needs.

**Software to run your own network of electric-vehicle charging stations.** It connects the chargers, lets you watch and control them from a web dashboard, and lets drivers start a charge and pay for it from a phone app or by scanning a QR code.

[![Tests](https://github.com/codetics-software/ev-server-lite/actions/workflows/tests.yml/badge.svg?branch=main)](https://github.com/codetics-software/ev-server-lite/actions/workflows/tests.yml)
[![Test results](https://img.shields.io/endpoint?url=https%3A%2F%2Fcodetics-software.github.io%2Fev-server-lite%2Fbadges%2Ftests.json)](https://codetics-software.github.io/ev-server-lite/reports/)
[![Server coverage](https://img.shields.io/endpoint?url=https%3A%2F%2Fcodetics-software.github.io%2Fev-server-lite%2Fbadges%2Fserver-coverage.json)](https://codetics-software.github.io/ev-server-lite/reports/server/index.html)
[![Dashboard coverage](https://img.shields.io/endpoint?url=https%3A%2F%2Fcodetics-software.github.io%2Fev-server-lite%2Fbadges%2Fdashboard-coverage.json)](https://codetics-software.github.io/ev-server-lite/reports/dashboard/index.html)
[![Android coverage](https://img.shields.io/endpoint?url=https%3A%2F%2Fcodetics-software.github.io%2Fev-server-lite%2Fbadges%2Fandroid-coverage.json)](https://codetics-software.github.io/ev-server-lite/reports/android/index.html)
[![iOS coverage](https://img.shields.io/endpoint?url=https%3A%2F%2Fcodetics-software.github.io%2Fev-server-lite%2Fbadges%2Fios-coverage.json)](https://codetics-software.github.io/ev-server-lite/reports/)
[![Licence](https://img.shields.io/badge/licence-Codetics%20Attribution%201.0-0f6b4f)](LICENSE)

**[Français](README.fr.md)** · **[Website](https://codetics-software.github.io/ev-server-lite/)** · **[Test report](https://codetics-software.github.io/ev-server-lite/reports/)** · **[Support the project](#support-the-project)**

> **Accept the licence before copying.** Read the [Codetics Attribution License](LICENSE) before you download, clone or fork this repository. Downloading, cloning or forking it, in whole or in part, means you accept this licence. If you do not accept its terms, do not download, clone or fork it.

![Network overview in the dashboard](screenshots/02-reseau-ordinateur.png)

## What it does

On its own, a charger only delivers power. To see whether it is working, who is charging, how much to bill, or to start and stop it remotely, the charger has to be connected to a back-office server. That server is called a **charging station management system (CSMS)**. Chargers talk to it over **OCPP**, the open protocol supported by almost every charger on the market.

EV Supervision Lite is that server, together with the dashboard and apps built around it:

| Who | What they get |
| --- | --- |
| **Operators, installers, integrators, local authorities** | A web dashboard with the live state of every station and connector, remote commands, configuration and firmware, tariffs, charging sessions, payments, statistics and an audit log. Each customer gets their own isolated workspace. |
| **Drivers** | iOS and Android apps, with CarPlay and Android Auto, to find a station, start a charge, follow it live, stop it, pay and get invoices. Drivers without an account can scan the QR code on the station and pay by card with Stripe. |
| **Companies with vehicle fleets** | Charging per employee and per vehicle (workplace, home, public), usage reports and French payroll and tax exports. |
| **Roaming partners** | OCPI 2.1.1, so drivers from other networks can charge on your stations. |

It supports **OCPP 1.6 and OCPP 2.0.1**, smart charging (sharing power across sessions), and **ISO 15118 Plug & Charge** certificates. You host it on your own servers or cloud and publish the apps under your own brand. The software takes no commission on charging sessions. It is built by Kevin Vavelin, [Codetics](https://codetics.fr).

## What is in this repository

| Folder | Component | Built with |
| --- | --- | --- |
| [`ev-server/`](ev-server) | CSMS server: OCPP WebSocket endpoint for stations, REST API, tariffs and billing, Stripe, OCPI roaming | Kotlin, Spring Boot, PostgreSQL or MongoDB |
| [`ev-dashboard/`](ev-dashboard/README.md) | Web dashboard for operators, and the public QR code payment portal | Next.js, TypeScript |
| [`ev-app-ios/`](ev-app-ios/README.md) | White-label driver app with CarPlay, widgets and Live Activities | Swift, SwiftUI |
| [`ev-app-android/`](ev-app-android/README.md) | White-label driver app with Android Auto | Kotlin, Jetpack Compose |
| [`deploy/`](deploy) | Docker Compose, Kubernetes, Caddy and nginx configuration | |
| [`docs/`](docs) | Architecture, deployment, OCPP and white-label guides (in French) | |

## Screenshots

<table>
  <tr>
    <td width="50%"><img src="screenshots/04-detail-borne.png" alt="Sending an OCPP command to a station from the dashboard"></td>
    <td width="50%"><img src="screenshots/03-bornes.png" alt="List of charging stations in the dashboard"></td>
  </tr>
  <tr>
    <td align="center">Station detail and remote OCPP commands</td>
    <td align="center">Charging stations and their status</td>
  </tr>
</table>

<table>
  <tr>
    <td width="25%"><img src="screenshots/ios/01-carte-bornes.png" alt="iOS app: map of charging stations"></td>
    <td width="25%"><img src="screenshots/ios/06-charge-temps-reel.png" alt="iOS app: live charging session"></td>
    <td width="25%"><img src="screenshots/android/01-carte-bornes.png" alt="Android app: map of charging stations"></td>
    <td width="25%"><img src="screenshots/13-portail-recharge-mobile.png" alt="QR code payment portal on a phone"></td>
  </tr>
  <tr>
    <td align="center">iOS: find a station</td>
    <td align="center">iOS: live charge</td>
    <td align="center">Android: find a station</td>
    <td align="center">Pay by QR code, no account</td>
  </tr>
</table>

More in [screenshots/](screenshots/README.md). Captures use demonstration data, and the interface is shown in French.

## Contents

- [What it does](#what-it-does)
- [What is in this repository](#what-is-in-this-repository)
- [Screenshots](#screenshots)
- [Features](#features)
- [How it works](#how-it-works)
- [OCPP 2.0.1 support](#ocpp-201-support)
- [Quick start](#quick-start)
- [Deployment](#deployment)
- [Documentation](#documentation)
- [Tests and coverage](#tests-and-coverage)
- [Support the project](#support-the-project)
- [Licence](#licence)

## Features

- **Stations and connectors**: provisioning, OCPP version (auto, 1.6 or 2.0.1), passwords and security profiles 0 to 3, OCPP parameters and device model, configuration templates, charging profiles, firmware, logs, event history and auto-registration tokens.
- **Sessions**: price computed at the end of each session, consumption curve, idle time, state of charge, remote or local stop, CSV export and anomaly detection.
- **Tariffs**: scope (workspace, site, area, station, connector), validity, days, time slots, energy and duration thresholds, energy, time, parking and flat prices.
- **Multi-tenant workspaces**: each customer has its own stations, users, RFID badges, tariffs, vehicles and Stripe account. The server isolates workspaces and derives the allowed workspace from the session.
- **Public charging by QR code**: drivers pay with Stripe Checkout without an account. The final price is computed from meter values, capped at the paid credit, and the balance is refunded.
- **Driver billing and charging cards**: payment methods and Stripe invoices on each workspace's connected account, RFID card sales and activation in the mobile app.
- **Smart charging**: power shared across sessions in an area, with a 6 A minimum, building consumption and OCPP `TxProfile` profiles.
- **Energy assets**: Schneider, GreenCom, IoThink, Lacroix, WIT or direct push by token.
- **OCPI 2.1.1 roaming**: locations, tariffs, sessions and CDRs, remote commands and partner badge authorization.
- **Company fleets (B2B)**: fleet manager role scoped to their team, charging per employee and per vehicle (workplace, home, public), usage analytics and CSV export, one-step badge reassignment with holder history for HR.
- **French taxation aid**: payroll items (benefit in kind, home charging reimbursement), company car allowances, monthly VAT and quarterly public charge point electricity, with exports and dated sources.
- **Notifications, statistics and audit log** per workspace and per user.
- **White-label mobile apps**: native [iOS](ev-app-ios/README.md) and [Android](ev-app-android/README.md) apps configured with `BRAND_NAME`, `API_URL`, `PORTAL_URL` and `WORKSPACE_SLUG`, published under your own developer accounts.

## How it works

```mermaid
flowchart LR
  CS[Charging stations] -- "OCPP-J 1.6 / 2.0.1<br/>WebSocket + TLS" --> S[Kotlin server<br/>Spring Boot]
  S --- DB[(PostgreSQL<br/>or MongoDB)]
  D[Next.js dashboard] -- "server-side proxy" --> S
  A[iOS / Android apps] -- "REST API" --> S
  P[QR code portal] --> D
  S -- "Checkout, Connect, webhooks" --> ST[Stripe]
  S -- "OCPI 2.1.1" --> R[Roaming partners]
```

- Stations connect to `wss://<server>/ocpp/{workspace}/{station}` with HTTP Basic authentication or client certificates. The server negotiates `ocpp2.0.1` or `ocpp1.6` from `Sec-WebSocket-Protocol`.
- Every command sent to a station is persisted, sent one at a time per station and tracked until its response or timeout. Commands written for OCPP 1.6 are translated automatically for OCPP 2.0.1 stations.
- The dashboard never talks to stations: it calls the server API through a server-side proxy, so the Java server can stay private.
- Data lives in PostgreSQL (Flyway migrations) or MongoDB 8 (replica set, transactions), chosen from `DATABASE_URL`.

Details: [architecture](docs/architecture.md), [authentication](docs/authentication.md).

## OCPP 2.0.1 support

All 65 OCPP 2.0.1 actions are implemented with schema-level validation: 25 messages sent by stations and 40 commands sent by the server. Highlights:

- Registration with `Accepted`, `Pending` (provisioning) and `Rejected` boot responses, for OCPP 1.6 and 2.0.1.
- Boot, heartbeat, status, `TransactionEvent` (including authorize-first and plug-first flows), meter values with signed data, reservations, local authorization lists and remote start/stop.
- Device model: `NotifyReport`, `GetBaseReport`, `GetReport`, `GetVariables`, `SetVariables`, monitoring and events.
- Smart charging: `SetChargingProfile`, `GetCompositeSchedule`, `NotifyEVChargingNeeds` and charging limits.
- Security: security profiles 1 to 3, certificate signing, installation and revocation, security events and network profiles.
- ISO 15118 Plug & Charge: `Get15118EVCertificate`, `GetCertificateStatus` (OCSP) and contract certificate checks.
- OCPP-J rules: subprotocol negotiation and refusal, one outstanding call per direction, RPC framework errors, message id checks, millisecond timestamps and WebSocket ping liveness.

The full list is in [docs/ocpp-2.0.1.md](docs/ocpp-2.0.1.md).

## Quick start

Requirements: **Java 25 or later** and **Node.js 22.23.4, 24.22.1 or 26.12.1** (or a later patch release of these lines). Maven is provided by the project.

```sh
cd ev-server
SPRING_PROFILES_ACTIVE=local \
BOOTSTRAP_EMAIL=admin@example.test \
BOOTSTRAP_PASSWORD='a-local-passphrase-to-replace' \
./mvnw spring-boot:run
```

```sh
cd ev-dashboard
npm ci
npm run dev
```

Open `http://localhost:3000/auth/login`. The initial workspace identifier is `codetics`. The `local` profile uses an in-memory H2 database, whose data is lost when the server stops.

## Deployment

The server runs as a standard Java application and the dashboard as a Node.js Next.js application. No hosting platform is imposed.

```sh
cd ev-server && ./mvnw verify && java -jar target/ev-server-0.0.1-SNAPSHOT.jar
cd ev-dashboard && npm ci && npm run build && npm run start
```

In production, use HTTPS and PostgreSQL or MongoDB. The reverse proxy must forward OCPP WebSocket connections to the Java server. Ready-made Docker Compose and Kubernetes files are in [`deploy/`](deploy).

- [Deployment guide](docs/deploiement/README.md): container images, OCPP ingress, security profiles, environment variables, scaling, backups.
- Cloud guides: [Google Cloud](docs/deploiement/gcp.md), [AWS](docs/deploiement/aws.md), [Azure](docs/deploiement/azure.md), [Scaleway](docs/deploiement/scaleway.md), [Oracle Cloud](docs/deploiement/oracle-cloud.md).
- [ISO 15118 certificates](docs/deploiement/README.md#certificats-iso-15118-plug--charge) for Plug & Charge.
- [Connecting stations over `wss://`](docs/ocpp-wss.md): TLS settings that stations accept, security profiles, diagnosing refused connections.
- [Observability](docs/observability.md): OpenTelemetry traces, metrics and logs for every request and OCPP message.

**Prefer not to install it yourself?** Codetics deploys the server, dashboard, database, HTTPS, station connection and Stripe, then builds and submits the apps under your name on the App Store and Google Play, at a fixed price, on the cloud of your choice. [Learn more](https://codetics.fr/fr/supervision-recharge-lite) or [request a deployment](https://codetics.fr/fr/contact?project=mobility).

## Documentation

The detailed guides are written in French.

| Topic | Document |
| --- | --- |
| Architecture and code layout | [docs/architecture.md](docs/architecture.md) |
| Sign-in, sessions and providers | [docs/authentication.md](docs/authentication.md) |
| Deployment (all clouds) | [docs/deploiement/README.md](docs/deploiement/README.md) |
| White-label customization | [docs/marque-blanche.md](docs/marque-blanche.md) |
| OCPP 2.0.1 support | [docs/ocpp-2.0.1.md](docs/ocpp-2.0.1.md) |
| Stations over `wss://` (TLS) | [docs/ocpp-wss.md](docs/ocpp-wss.md) |
| Observability (OpenTelemetry) | [docs/observability.md](docs/observability.md) |
| Company fleets and French taxation | [docs/flotte-et-fiscalite.md](docs/flotte-et-fiscalite.md) |
| Web dashboard | [ev-dashboard/README.md](ev-dashboard/README.md) |
| iOS app | [ev-app-ios/README.md](ev-app-ios/README.md) |
| Android app | [ev-app-android/README.md](ev-app-android/README.md) |
| Screenshots | [screenshots/README.md](screenshots/README.md) |
| Rules for AI agents | [AGENTS.md](AGENTS.md) |

The API description is available to administrators at `/api/v1/openapi` on the Java server.

## Tests and coverage

Every push to `main` and every pull request runs the [Tests workflow](.github/workflows/tests.yml). It includes the licence and report checks, the server tests (JUnit and JaCoCo), the dashboard checks and tests (npm audit, ESLint, Prettier, i18n, Vitest, Playwright), the Android unit tests (Robolectric and JaCoCo) and the iOS unit tests (XCTest and Swift Testing). Results appear in each run's summary and as check runs on pull requests. On `main`, the combined report and coverage are published at **[codetics-software.github.io/ev-server-lite/reports](https://codetics-software.github.io/ev-server-lite/reports/)**, and the badges above are updated.

Run these from the repository root with Java 25, Node.js, Python 3 and the SDKs for the platforms you want to test.

```sh
bash scripts/verify-attribution.sh
python3 -B -m unittest discover -s scripts -p 'test_*.py'
(cd ev-server && ./mvnw -Dkotlin.compiler.daemon=false test)
(cd ev-dashboard && npm ci && npm audit --audit-level=high && npm run lint && \
  npm run format:check && npm run check:i18n && npm run test:coverage && npm run build)
(cd ev-app-android && ./gradlew testDebugUnitTest createDebugUnitTestCoverageReport assembleDebugAndroidTest)
(cd "ev-app-ios/EV App" && xcodebuild test -project "EV App.xcodeproj" -scheme "EV App" \
  -only-testing:"EV AppTests" -destination 'platform=iOS Simulator,name=iPhone 17' \
  -parallel-testing-enabled NO -enableCodeCoverage YES CODE_SIGNING_ALLOWED=NO)
```

For the browser suite, install Chrome on macOS or run `(cd ev-dashboard && npx playwright install chromium)` on Linux after `npm ci`. Run `bash scripts/test-dashboard-browser.sh` from the repository root. It uses a temporary directory for credentials and screenshots, an in-memory H2 database and a loopback server on port 33661. Set `EV_BROWSER_PORT` to change the port.

The Android QR test needs an emulator or device. Run `(cd ev-app-android && ./gradlew connectedDebugAndroidTest)`. For the iOS demo UI tests, replace `EV AppTests` with `EV AppUITests` in the command above.

The iOS [live driver test](ev-app-ios/EV%20App/EV%20AppTests/LiveServerTests.swift) is opt-in. It changes account preferences and starts and stops charging on connector 1. Use a dedicated test account and station. Set `TEST_RUNNER_EV_LIVE_API_URL`, `TEST_RUNNER_EV_LIVE_EMAIL`, `TEST_RUNNER_EV_LIVE_PASSWORD`, `TEST_RUNNER_EV_LIVE_WORKSPACE`, `TEST_RUNNER_EV_LIVE_BADGE` and `TEST_RUNNER_EV_LIVE_STATION` in the environment before running the iOS unit test command.

These tests cover permissions, workspace isolation, OCPP exchanges and the payment cycle with a test Stripe adapter. They do not replace tests with PostgreSQL, Stripe and real stations on your target installation.

## Support the project

EV Supervision Lite is developed and maintained by Codetics. The best way to support it is to work with us at **[codetics.fr](https://codetics.fr)**:

- a turnkey deployment on your cloud or server;
- building and publishing your white-label iOS and Android apps;
- maintenance, monitoring and updates;
- custom features and integrations (hardware, billing, roaming).

[Contact Codetics](https://codetics.fr/fr/contact?project=mobility). The **Sponsor** button of this repository also links to [codetics.fr](https://codetics.fr).

## Licence

The original code is distributed under the [Codetics Attribution License](LICENSE). Downloading, cloning or forking this repository means you accept this licence (section 7). Commercial use, modification and resale are allowed. The credit "EV Supervision Lite — built by Kevin Vavelin, Codetics" and https://codetics.fr must stay visible in the apps' **About** screen and in the dashboard and portal footer. Keep `NOTICE` and the dependency licences. Third-party legal texts keep their original version. See the [white-label guide](docs/marque-blanche.md) for what can change and what must stay.
