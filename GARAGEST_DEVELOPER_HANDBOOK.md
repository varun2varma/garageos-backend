# GarageST Developer Handbook

Living engineering reference for GarageST (Flutter app + Spring Boot backend). It describes the system **as implemented**. This edition (**2026-12-17**) refreshes the 2026-09-30 edition: it keeps every September section that is still accurate (corrected in place where superseded, marked *Updated 17 Dec 2026*), adds Part II for everything built from October to 17 December 2026, a migration register (Appendix A) and an endpoint index generated from the controllers (Appendix B). It never contains secrets — configuration is referred to by variable **name** only.

## Document control

| Item | Value |
|---|---|
| Version | **2026-12-17** (previous: 2026-09-30) |
| Date | 17 December 2026 |
| Owner | TVASTRI · Engineering |
| Source of truth | this file, `GARAGEST_DEVELOPER_HANDBOOK.md` (backend repo root). `GARAGEST_DEVELOPER_HANDBOOK.pdf` is a rendering of it; if they differ, the Markdown file and the code win. |
| Previous editions | `docs/history/GARAGEST_DEVELOPER_HANDBOOK_2026-09-30.md` / `.pdf` / `_b.pdf` (the PDF that sat at the repo root until 17 Dec), `…_2026-10-02.md` / `.pdf` and `…_2026-10-05.pdf` (October notification revisions kept in history only) |
| Backend repo | `garageos-backend`, branch `main`, last commit `203684b` (28 Oct 2026). The 17 Dec work is in the working tree, **not committed**. |
| App repo | `garagest_flutter`, branch `main`, last commits `a1797ea` and `af89eb2` (17 Dec 2026) plus uncommitted 17 Dec work; `pubspec.yaml` version `1.0.48+50` (last released build 1.0.48+48). |
| Secrets | none. Only environment variable / property **names** are documented. |

## Status convention

Every feature, endpoint and migration in Part II and the appendices carries one of these labels.

| Label | Meaning |
|---|---|
| **Released** | In the app builds up to **1.0.48** and the backend deployed from commit `203684b` (all before November 2026). |
| **Built · final testing** | Implemented on 17 Dec 2026 (uncommitted working tree) or committed on 17 Dec 2026 (app commits `a1797ea`, `af89eb2`); not in any released build yet. |
| **Planned** | Not implemented. Never described as current behaviour. |

iOS: the iOS release build is prepared (Podfile, entitlements, export options, config validation — app commit `a1797ea`); **App Store release pending**. Android remains the tested and released target.

The September legend is still used inside Part I: *Implemented* · *Legacy* (kept for compatibility, do not extend) · *Declared-only* (enum/column exists, nothing writes it) · *Not implemented* · *Config-dependent* · *Manual-only* (needs a device).

## What changed in this edition

- **October 2026 (Released, previously undocumented here):** notifications with outbox + FCM push (V62), garage logo (V63), OTP challenges (V64), final service report (V65), My Garages / default garage (V66), payment ledger (V67), inventory v1 (V68), parts/services catalogue and GST tax snapshots (V69–V70), trip-media idempotency and capture metadata (V71, V74), chat (V72), stable handover codes (V73), return-to-me delivery preference (V75), garage time zone (V76), mobile and e-mail verification (V77, V88), final-report privacy and media-key integrity (V78–V80), Owner credit authorisation (V81), quality inspector + job attribution (V82), invoice signature/stamp (V83), rate limiting (V84), Emergency Assist (V85), garage brand colours (V86), garage bank account (V87), Super Admin Overview/Garages, Owner given the Manager's workflow authority (decision D06).
- **17 December 2026 (Built · final testing):** test-mode platform settlement (V89); inventory phases 1–3 — three stock levels, job usage, Code 128 barcodes and label PDFs, scanner, photos, suppliers, receipts with weighted-average cost, reports (V90–V93); People (EMP) attendance and work metrics (V94–V95); accountant read-only portal; Service Advisor persona; job-card revisions — estimate revisions and supplementary estimates, named go-back actions with immutable workflow events (V97), QC attempt history (V98), invoice cancel/replace versions (V99) and `GET /invoices/{id}/items`; customer-safe progress note; chat / notification / job-history / estimate-builder UI redesign; Super Admin 8-section console; typed sign-up and account setup; UTC time handling in the app.
- **Corrected in place:** technology stack, repositories, Flutter architecture (personas), security, estimate states, OTP expiry, navigation (auto-arrival), Flyway (V62–V99, V96 unused), API reference pointers, deployment runbook, environment names, testing, rules, change log.

## Change history

| Version | Date | Change |
|---|---|---|
| 2026-09-30 | 30 Sep 2026 | Workflow + trip/navigation architecture edition (V61 baseline), 43 sections. Archived in `docs/history/`. |
| 2026-10-02 / 2026-10-05 | 2–5 Oct 2026 | Push-notification revisions (PDF/PPTX and one Markdown copy); kept in `docs/history/` only — the root Markdown stayed at 2026-09-30. |
| **2026-12-17** | 17 Dec 2026 | This edition: front matter and status convention, environment matrix, §27N, Part II (§44–§60), migration register V62–V99, generated endpoint index, 17 Dec test evidence, change log for October and December. |

## Environment matrix

| | Local development (this Mac) | Production |
|---|---|---|
| Backend | Spring Boot jar run locally; the JVM runs in **UTC**; settings from an env file kept **outside both repos** (`~/Development/garagest-local/backend.env`, names only) | Render web service built from the backend `Dockerfile` (`./mvnw clean package -DskipTests`), `server.port=${PORT}`; API `https://garagest-backend.onrender.com` |
| Database | **Postgres.app, PostgreSQL 17** (17.12); Flyway history shows V62–V95 and V97–V99 applied, no V96 (checked 17 Dec) | Render PostgreSQL. Migrations up to V88 shipped with the 24–28 Oct backend; V89–V99 are not deployed (not verified against the production database from this machine). |
| Media | R2 **not configured** → job-card media upload is refused (`MEDIA_STORAGE_NOT_CONFIGURED`); inventory photos and garage assets fall back to local disk | Cloudflare **R2** private bucket, presigned URLs (`R2_*`) |
| Push | off (`NOTIFICATIONS_ENABLED` unset): in-app history only | Firebase Cloud Messaging (`NOTIFICATIONS_ENABLED=true`, `FIREBASE_CREDENTIALS_BASE64`); iOS/APNs settings are uncommitted (6–7 Nov) |
| Settlement | test mode only when `GARAGEST_SETTLEMENT_MODE=SIMULATED` | off unless the same variable is set; **no real money is ever moved** |
| App | `flutter run` against the local backend via `--dart-define` (`EnvConfig`); journey scripts in `~/Development/garagest-local/` talk only to localhost | Android release build 1.0.48 (Released); iOS build prepared (App Store release pending) |
| Staging | — no staging environment is configured in either repository | — |

## Table of contents

**Part I — Core architecture (September baseline, updated):** 1 Overview · 2 Repositories · 3 Stack · 4 System architecture · 5 Flutter architecture · 6 Backend architecture · 7 Security · 8 Who owns the state · 9 State machines · 10 JobCard vs RepairTask · 11 Approval vs manager confirmation · 12 Guided workflow engine · 13 Service ownership · 14 Coupling rules · 15 Booking · 16 Pickup · 17 Delivery · 18 Delivery location · 19 Navigation · 20 OTP · 21 Trip ↔ Booking ↔ JobCard · 22 Customer journey · 23 Media · 24 Trip media vs JobCard media · 25 Database + V61 · 26 Flyway · 27 API reference · 27N October 2026 release-hardening additions · 28 WebSocket · 29 Screen/route map · 30 Key code paths · 31 Sequence diagrams · 32 Error handling · 33 Transaction boundaries · 34 Legacy matrix · 35 Deployment runbook · 36 Render / R2 / environment · 37 Testing + test evidence · 38 Manual test matrix · 39 Debugging runbook · 40 Architectural rules · 41 ADRs · 42 Change log · 43 How to maintain this handbook

**Part II — October–December 2026 additions:** 44 Identity, accounts and persona switching · 45 Garage configuration · 46 Notifications · 47 Chat · 48 Payments, credit and test-mode settlement · 49 Inventory · 50 People (EMP): attendance and metrics · 51 Accountant portal · 52 Service Advisor persona · 53 Job-card revisions · 54 Customer-safe progress note · 55 UI redesign · 56 Super Admin console · 57 Time handling · 58 Security rules · 59 Emergency Assist · 60 Known issues and open risks

**Appendices:** A Migration register V62–V99 · B Endpoint index

---

# Part I — Core architecture

## 1. Project Overview

GarageST runs a vehicle-service garage end to end: a customer books a service (optionally with pickup), the garage inspects, estimates, repairs, invoices and delivers; drivers move the vehicle with live navigation, OTP handover and photo evidence.

- **Users (roles):** Owner, Manager, Service Advisor, Technician, Driver, Accountant, Cashier, Customer (`RoleCode` on the backend, `UserRole` in Flutter; Flutter intentionally omits `SUPER_ADMIN`/`USER`).
- **Capabilities:** booking, job-card workflow (inspection → estimate → approval → repair → QC → invoice → payment → delivery), pickup and delivery trips with live map, OTP-verified handover, evidence photos/videos, customer portal with live vehicle journey.
- **Runtime:** Flutter (Android is the tested and released target; iOS release build prepared — App Store release pending) → REST `/api/v1` + STOMP `/ws` → Spring Boot → PostgreSQL. Media bytes go straight to Cloudflare R2. Hosting: Render (Docker).

> **Updated 17 Dec 2026:** roles now also include **Inventory Manager** and the server-provisioned platform **Super Admin** (§44, §56). Push notifications go through Firebase Cloud Messaging (§46). Capabilities added since September — notifications, chat, payment ledger and credit, inventory, GST catalogue, Emergency Assist, People/attendance, accountant and advisor portals, job-card revisions — are summarised in §27N and described in Part II. In September the runtime line read "Android is the tested target; iOS parked".

## 2. Repository Structure

| Repo | Layout |
|---|---|
| Flutter | `lib/app` (composition root `app.dart`, `routes/`, splash) · `lib/core` (ApiClient, EnvConfig, secure storage, location/geocoding, utils) · `lib/features/<feature>/{models,services,screens,state,widgets}` · `lib/shared` · `android/app/src/main/kotlin/com/garagest/app` (`MainActivity`, `EvidenceVideoProcessor`) · `test/` mirrors `lib/` |
| Backend | `src/main/java/com/garageos/core` (enums, exceptions, security, audit base) · `modules/<module>/{controller,service(+impl),repository,entity,dto,mapper,validator}` · `src/main/resources/db/migration` (Flyway) · `Dockerfile` |

Flutter features that matter here: `workflow`, `jobcard`, `estimate`, `repair`, `booking`, `navigation`, `handover`, `media`, `customer_portal`, `auth`. Backend modules: `serviceworkflow`, `jobcard`, `estimate`, `estimateitem`, `repairtask`, `jobassignment`, `qualitycheck`, `invoice`, `delivery`, `booking`, `navigation`, `handover`, `media`, `customer`, `audit`, `identity`.

> **Updated 17 Dec 2026:** the repositories now live on the development Mac at `~/Development/garagest_flutter` and `~/Development/garageos-backend` (September: `D:\garagest_flutter`, `D:\garageos-backend`). The backend has **44 modules**; added since September — Released: `bankaccount`, `catalog`, `chat`, `credit`, `emergency`, `finalreport`, `inventory`, `notification`, `otp`, `payment`, `platform`; Built · final testing: `accountant`, `attendance`, `employee`, `settlement`. The app has **35 features** — added: `accountant`, `bank_account`, `cashier`, `catalog`, `chat`, `credit`, `emergency`, `final_report`, `inventory`, `notification`, `otp`, `payment`, `platform`, `return_preference` (Released) and `employees`, `service_advisor` (Built · final testing) — plus `lib/app/persona/` and `lib/personas/manager/`.

## 3. Technology Stack

Only technologies present in the code (verified against `pom.xml`, `pubspec.yaml` and `android/app/build.gradle.kts` on 17 Dec 2026):

| Layer | Technology |
|---|---|
| Backend runtime | **Java 17**, **Spring Boot 4.0.7** — webmvc, security + OAuth2 resource server, data-jpa, websocket, validation, actuator, flyway, mail |
| Data | **PostgreSQL** (production on Render; local Postgres.app 17) + **Flyway** (`flyway-database-postgresql`), `spring.jpa.hibernate.ddl-auto=validate` |
| Backend libraries | MapStruct 1.6.3, Lombok, JJWT 0.12.7, springdoc-openapi 2.8.9 (off unless `SWAGGER_ENABLED`), AWS SDK S3 2.29.52 (Cloudflare R2), **Firebase Admin 9.9.0** (FCM push), **OpenPDF 2.0.3** (invoice, final report, inventory label PDFs; Code 128 drawn by OpenPDF), Google Drive client + google-auth (legacy media) |
| Build / hosting | **Docker** (`eclipse-temurin:17-jdk`, `./mvnw clean package -DskipTests`), **Render** |
| App | **Flutter** (SDK 3.41.8 stable on the development Mac; Dart `>=3.3.0 <4.0.0`), app version `1.0.48+50` |
| App packages | `provider`, `http`, `flutter_secure_storage`, `intl`, `timezone` (direct), `image_picker`, `mime`, `google_maps_flutter`, `flutter_map` + `latlong2`, `geolocator`, `geocoding`, `stomp_dart_client`, `video_player`, `cached_network_image`, `flutter_cache_manager`, `path_provider`, `url_launcher`, `share_plus`, `firebase_core`, `firebase_messaging`, `flutter_local_notifications`, **`mobile_scanner ^7.5.1`** (added 17 Dec, Built · final testing), `flutter_compress` (unused, §34) |
| Native Android | **Media3 Transformer 1.4.1** (`android/app/build.gradle.kts`) |
| Integrations | Google Routes (when configured) with OSRM fallback, Google Places, Cloudflare R2, Firebase Cloud Messaging, SMS OTP provider (config-dependent) |

**No Kafka** anywhere. No payment gateway (settlement is simulated, §48).

> **Updated 17 Dec 2026:** the September line listed only web/security/data-jpa/websocket/validation, springdoc, the S3 client and Drive; FCM, OpenPDF, JJWT, `mobile_scanner`, `timezone`, Firebase and `share_plus` were added October–December.

## 4. System Architecture

```
Flutter ──REST /api/v1 (Bearer JWT)──▶ Spring Boot ──JPA──▶ PostgreSQL
   │  └── STOMP  /ws  (/app/location/update, /topic/trips/{id}/location) ──▶ location relay
   ├── direct HTTPS PUT (presigned) ─────────────────────────▶ Cloudflare R2 (private bucket)
   └── Spring Boot ─▶ R2 (server-side evidence rendering)   Spring Boot ─▶ Google Routes / OSRM
```

**Responsibility split:** the backend owns business state, validation and authorization; Flutter renders that state and never invents it; R2 owns media bytes; PostgreSQL is the source of truth.

> **Updated 17 Dec 2026:** two more outbound integrations exist: Spring Boot → **Firebase Cloud Messaging** (push, via the notification outbox worker, §46) and Spring Boot → SMS OTP provider (config-dependent). STOMP is still used only for live trip location.

## 5. Flutter Architecture

- **Composition root:** `lib/app/app.dart` (`GarageSTApp`, one `MultiProvider`). Services take `ApiClient` in their constructor and are registered once; screens use `context.read/watch`. No screen constructs an `ApiClient`.
- **Routing:** `Routes.*` constants in `app/routes/app_routes_data.dart` (60 routes on 17 Dec); builders in `app/routes/app_router.dart`. Some screens are pushed directly (`TripEvidenceCaptureScreen`, `LocationPickerScreen`, `RegisterScreen`, and the inventory `ScanButton` → scanner).
- **State:** `provider` only. `AuthState`, `WorkflowState` (deliberately a mutable bag — legacy JS port), `MediaUploadQueueService`, `LiveTripState`. Feature-local UI state stays in `StatefulWidget`s.
- **Personas:** splash redirect by role through `app/routes/role_home_resolver.dart` to one home per persona — Customer, Owner, Manager (`EmployeeHomeScreen`: Dashboard/Jobs/Customers/Vehicles + "+ Workflow" FAB), Service Advisor, Technician, Driver, Accountant, Cashier, Inventory Manager, Super Admin — via `lib/app/persona/` (`PersonaRegistry`, `PersonaShell`, `PersonaSwitcher`, `ActivePersonaState`). See §44.
  > **Updated 17 Dec 2026:** in September only `EmployeeHomeScreen` (technician/driver as dashboard branches), `OwnerHome`, `CustomerHomeScreen` and `DriverHomeScreen` existed.
- **Session:** tokens in `SecureStorageService` only. Role gating in `Permissions` is presentation only (§7).

## 6. Backend Architecture

`Controller → Service (interface + Impl) → Repository → Entity`, DTOs + MapStruct mappers. Cross-module rules of thumb: a module writes its own aggregate's status; where several services write `JobCard.status` they all pass through `JobCardStatusValidator`. Orchestration lives in `ServiceWorkflowServiceImpl` (thin: it delegates to the owning services). Garage scoping is enforced in services, not only by URL.

## 7. Security

**Authentication:** JWT bearer (access token ~1 h, refresh ~7 d; configured under `security.jwt.*`). Public (`SecurityConfig.permitAll`): `/api/v1/auth/**`, `/api/v1/otp/send`, `/api/v1/health/**`, the two Google Drive OAuth redirects, the Emergency Assist public routes (`/api/v1/emergency/verify/**`, `/garages/search`, `/requests`, `/requests/**`) and the compliance pages (`/`, `/privacy-policy`, `/delete-account`). Swagger/OpenAPI only when `SWAGGER_ENABLED=true`. Everything else needs authentication. Flutter never auto-refreshes (known gap, CLAUDE.md §5).

> **Updated 17 Dec 2026:** September listed only auth, health and "static frontend paths"; the legacy MVP pages are no longer packaged or whitelisted. December security rules (step-up, masking, rate limiting, SUPER_ADMIN) are in §58.

**Authorization layers (all server-side):**

| Layer | Where | Examples |
|---|---|---|
| Role | `@PreAuthorize` on controllers | `WORKFLOW/JOBCARD/DELIVERY/ASSIGNMENT_OPERATIONAL_ROLES` = MANAGER, SERVICE_ADVISOR, OWNER; `acceptInvoice` = CUSTOMER |
| Garage scoping | services | `JobCardServiceImpl.authorizeJobCardGarage`, `DeliveryServiceImpl.authorizeDeliveryAction`, `NavigationTripServiceImpl.requireOperationalStaffOfGarage`, `NavigationRequestServiceImpl` |
| **Manager gate** | `JobCardServiceImpl.authorizeProceedToRepair` (MANAGER only); `EstimateServiceImpl.authorizeEmployeeEstimateApproval` (MANAGER only, employee approval path) | repair start |
| Technician scope | `RepairTaskServiceImpl.authorizeRepairTaskAction` | technician may act only on their own non-cancelled assignment in their garage |
| Driver ownership | `NavigationTripServiceImpl.requireCallerIsDriver` / `getDriverTrip` | the `?driverId=` parameter must equal the authenticated user; driver must be an active DRIVER of the garage (`requireDriverOfGarage`) |
| Customer ownership | `HandoverServiceImpl`, `NavigationTripAccessGuard.authorizeViewer`, `EstimateServiceImpl.getOwnedCustomerEstimate`, portal services | not-found instead of forbidden, so existence is not leaked |
| OTP | `HandoverServiceImpl` | see §20 |
| Media | `R2MediaStorageProvider` | private bucket, short-lived presigned URLs, server-generated keys |

**What Flutter UI gating does NOT protect:** hiding a button (`Permissions.*`, `WorkflowStepDefinition.roles`, `allowedActions`) is cosmetic. Every rule that matters is re-checked by the backend; never rely on the UI to prevent an action. Several workflow endpoints have no `@PreAuthorize` and rely on service-level checks — do not assume a role check exists on a controller method without reading the service.

**Secrets:** environment variables only (§36). *Updated 17 Dec 2026:* the September limitation is resolved in this checkout — `security.jwt.secret`, `otp.hash-secret`, `handover.code-secret` and `garagest.field-encryption.key` have **empty** defaults, and there is no `src/test/resources` test-properties file. (September: a default JWT secret and a local test DB password were in source control and had to be rotated.)

## 8. Who Owns the State

| State | Owner (only writer of record) | Authorization of the transition |
|---|---|---|
| `JobCard.status` | `JobCardServiceImpl` for most; also `EstimateServiceImpl` (`WAITING_FOR_APPROVAL`, `REPAIR_PENDING`), `RepairTaskServiceImpl`/`JobAssignmentServiceImpl.completeJob` (`REPAIR_COMPLETED`), `ServiceWorkflowServiceImpl.performQualityCheck` (`QUALITY_CHECK`), `QualityCheckServiceImpl`, `InvoiceServiceImpl`, `DeliveryServiceImpl` (`DELIVERED`). All call `JobCardStatusValidator.validate`. | per operation (§13) |
| `Estimate.status` | `EstimateServiceImpl` (`DRAFT`, `APPROVED`, `REJECTED`), `EstimateItemServiceImpl` (`WAITING_FOR_APPROVAL` when totals are recalculated) | customer owner for approve/reject |
| `RepairTask.status` | `RepairTaskServiceImpl`, `JobAssignmentServiceImpl` (start/complete of the linked task) | assigned technician or operational staff |
| `JobAssignment.status` | `JobAssignmentServiceImpl` (+ `RepairTaskServiceImpl.syncLinkedJobAssignment`) | assignee / assignment roles |
| `Booking.status` | `BookingServiceImpl`; `JobCardServiceImpl.createJobCard` sets `COMPLETED` | customer (cancel), staff (confirm/reject) |
| `NavigationRequest.status` | `NavigationRequestServiceImpl` (`REQUESTED`), `NavigationTripServiceImpl` (`ASSIGNED`, `IN_PROGRESS`, `COMPLETED`) | garage staff (assign), driver (start/complete) |
| `NavigationTrip.status/currentLeg/arrivedAt` | `NavigationTripServiceImpl` | the driver (`requireCallerIsDriver`) |
| `VehicleHandover.status` | `HandoverServiceImpl` | customer generates, driver verifies |
| `Delivery.status` | `DeliveryServiceImpl` (only `DELIVERED` is written) | operational roles (manual) or the driver's verified trip |
| workflow `completedSteps`/`nextStep`/`progress` | `ServiceWorkflowServiceImpl.getWorkflowStatus` (pure projection of `JobCardStatus`) | read-only |
| Flutter `currentStep` | `WorkflowController` (derives from backend `completedSteps`) | none — presentation |

## 9. State Machines

### 9.1 JobCard (`JobCardStatusValidator` is the single rule set)

| Current | Allowed next | Trigger / API | Actor | Owner method | Validation | Auto? |
|---|---|---|---|---|---|---|
| `OPEN` | `INSPECTION_PENDING`, `CANCELLED` | `POST /workflow/{n}/inspection/start` (Flutter chains it after create) | staff | `JobCardServiceImpl.startInspection` (via `ServiceWorkflowServiceImpl.startInspection`) | transition | manual (client chains) |
| `INSPECTION_PENDING` | `INSPECTION_COMPLETED`, `CANCELLED` | `POST /workflow/{n}/inspection/complete` (one request per complaint) | staff | `JobCardServiceImpl.completeInspection` | inspections count = complaints | manual |
| `INSPECTION_COMPLETED` | `ESTIMATE_PENDING`, `CANCELLED` | `POST /workflow/{n}/estimate` | staff | `JobCardServiceImpl.prepareEstimate` | transition | manual |
| `ESTIMATE_PENDING` | `WAITING_FOR_APPROVAL`, `CANCELLED` | `PUT /estimates/{id}` ("finish") | staff | `EstimateServiceImpl.updateEstimate` (only when job is `ESTIMATE_PENDING`) | transition | manual |
| `WAITING_FOR_APPROVAL` | `REPAIR_PENDING`, `CANCELLED` | `PUT /estimates/{id}/approve` | **customer** | `EstimateServiceImpl.approveEstimateCanonical` | ownership; estimate not already approved | manual (customer) |
| `REPAIR_PENDING` | `REPAIR_IN_PROGRESS`, `CANCELLED` | `POST /workflow/{n}/repair/start` (= `/jobcards/{n}/repair/start`) | **manager** | `JobCardServiceImpl.startRepair` | MANAGER role, estimate `APPROVED`, transition; idempotent | manual (**manager gate**) |
| `REPAIR_IN_PROGRESS` | `REPAIR_COMPLETED`, `CANCELLED` | last RepairTask completes | technician | `RepairTaskServiceImpl.completeRepair` / `JobAssignmentServiceImpl.completeJob` | all tasks `COMPLETED`; job must be `REPAIR_IN_PROGRESS` | **automatic** |
| `REPAIR_COMPLETED` | `QUALITY_CHECK`, `REPAIR_PENDING`, `CANCELLED` | `POST /workflow/{n}/quality-check` | manager/staff | `ServiceWorkflowServiceImpl.performQualityCheck` | transition | manual |
| `QUALITY_CHECK` | `READY_FOR_INVOICE`, `REPAIR_PENDING` (QC fail / rework) | `POST /jobcards/{n}/quality-check/pass` / `/fail` | staff | `QualityCheckServiceImpl` | QC body | manual |
| `READY_FOR_INVOICE` | `INVOICE_GENERATED`, `CANCELLED` | `POST /workflow/{n}/invoice` | staff | `InvoiceServiceImpl.generateInvoice` | transition | manual |
| `INVOICE_GENERATED` | `READY_FOR_DELIVERY`, `CANCELLED` | `POST /workflow/{n}/payment` | staff/customer | `InvoiceServiceImpl.receivePayment` | invoice accepted; customer ownership | manual |
| `READY_FOR_DELIVERY` | `DELIVERED`, `CANCELLED` | **delivery trip completion** (primary) or `POST /deliveries` (garage collection only) | driver / staff | `DeliveryServiceImpl.completeDeliveryFromTrip` / `createDelivery` | invoice `GENERATED` + `PAID`; see §17 | automatic on trip complete |
| `DELIVERED` | `CLOSED` | `PUT /jobcards/{n}/close` (`POST /workflow/{n}/close`) | operational roles | `JobCardServiceImpl.closeJobCard` | transition | manual |
| `CLOSED`, `CANCELLED` | — | terminal | | | | |

> **Updated 17 Dec 2026:** **Built · final testing** — backward moves now exist, but only through named actions validated by `JobCardStatusValidator.validateRollback` (`ROLLBACK_TRANSITIONS`): INSPECTION_COMPLETED / ESTIMATE_PENDING / WAITING_FOR_APPROVAL → INSPECTION_PENDING; WAITING_FOR_APPROVAL → ESTIMATE_PENDING; REPAIR_COMPLETED / QUALITY_CHECK / READY_FOR_INVOICE → REPAIR_PENDING; INVOICE_GENERATED → READY_FOR_INVOICE (invoice cancel). Each writes an immutable workflow event (§53). The `INVOICE_GENERATED → READY_FOR_DELIVERY` row still accepts a **CUSTOMER** caller — open issue K1 (§60).

*Legacy source states* (never written by canonical code; kept so old rows can move forward): `ESTIMATE_APPROVED → REPAIR_PENDING`, `WORK_COMPLETED → READY_FOR_INVOICE`, `INVOICED/PAYMENT_PENDING/PAYMENT_COMPLETED → READY_FOR_DELIVERY`.
*Workflow projection* (`resolveCompleted`): see §12 — `APPROVAL` is completed only from `REPAIR_IN_PROGRESS` onward.

### 9.2 Estimate

| State | How reached | Written by |
|---|---|---|
| `DRAFT` | created empty by `EstimateServiceImpl.createEstimate(jobCardNumber)` | `EstimateServiceImpl` |
| `WAITING_FOR_APPROVAL` | estimate totals recalculated after items are added | `EstimateItemServiceImpl` |
| `APPROVED` | customer `PUT /estimates/{id}/approve` (or manager path `POST /workflow/{n}/estimate/approve`, UI disconnected) | `EstimateServiceImpl.approveEstimateCanonical` |
| `REJECTED` | customer `PUT /estimates/{id}/reject` | `EstimateServiceImpl.rejectEstimate` |
| `SUPERSEDED` | a newer REVISION replaced it (Built · final testing, V97) | `EstimateServiceImpl` |
| `SENT_FOR_APPROVAL`, `EXPIRED` | *Declared-only* | — |

> **Updated 17 Dec 2026:** estimates now carry `estimate_type` ORIGINAL / REVISION / SUPPLEMENTARY (V97). An APPROVED estimate is never rewritten; additional work after approval is a separate SUPPLEMENTARY estimate with its own customer decision (§53).

### 9.3 RepairTask

| State | Trigger | Actor | Notes |
|---|---|---|---|
| `PENDING` | created on customer approval (`RepairTaskServiceImpl.createRepairTasks`) | system | one per authorised estimate scope |
| `ASSIGNED` | `POST /job-assignments` (`JobAssignmentServiceImpl.assignJob`) | manager/SA/owner | |
| `IN_PROGRESS` | `PUT /job-assignments/{id}/start` or `PUT /repair-tasks/{id}/start` | assigned technician | **refused unless the JobCard is `REPAIR_IN_PROGRESS`** |
| `COMPLETED` | `PUT /job-assignments/{id}/complete` or `PUT /repair-tasks/{id}/complete` | assigned technician | requires JobCard `REPAIR_IN_PROGRESS`; when all done the job moves to `REPAIR_COMPLETED` |
| `ON_HOLD`, `CANCELLED` | *Declared-only* | | |

### 9.4 JobAssignment

`ASSIGNED → ACCEPTED (accept) → IN_PROGRESS (start) → COMPLETED (complete)`; `CANCELLED` via reassignment. `ON_HOLD`, `QC_PENDING`, `QC_FAILED`, `REWORK` are *Declared-only*. `startJob` requires `ACCEPTED` and (technician type) task `ASSIGNED` + job `REPAIR_IN_PROGRESS`, and **does not touch the JobCard**. `JobAssignmentType.DRIVER` is *Legacy* (§34).

### 9.5 Booking

`REQUESTED → CONFIRMED` (`confirmBooking`, creates the PICKUP request when pickup was asked) · `REQUESTED → REJECTED` · `REQUESTED/CONFIRMED → CANCELLED` (customer) · `CONFIRMED → COMPLETED` **only** when a Job Card is created with that `bookingId` (`JobCardServiceImpl.createJobCard`). Trip completion does not change the booking.

### 9.6 NavigationRequest

| State | Written when | By |
|---|---|---|
| `REQUESTED` | request created (booking confirm for PICKUP; `POST /navigation/requests` for DELIVERY) | `NavigationRequestServiceImpl.createRequest` |
| `ASSIGNED` | driver assigned | `NavigationTripServiceImpl.assignDriver` |
| `IN_PROGRESS` | `startTrip` | `NavigationTripServiceImpl.setRequestStatus` |
| `COMPLETED` | `completeTrip` | `NavigationTripServiceImpl.setRequestStatus` |
| `CANCELLED` | *Declared-only* (no cancel workflow) | — |

### 9.7 NavigationTrip

`ASSIGNED` (assignDriver) → `ACCEPTED` (`/accept`) → `IN_PROGRESS` (`/start`) → `COMPLETED` (`/complete`). Sub-state: `arrivedAt` (`/arrive`), `currentLeg` `GARAGE_TO_CUSTOMER → CUSTOMER_TO_GARAGE` (pickup only, `/continue`, which also resets `arrivedAt`). `CANCELLED` is *Declared-only*.

### 9.8 VehicleHandover

`PENDING` (customer generates code) → `VERIFIED` (driver verifies) · `PENDING → EXPIRED` (30 min, 5 failed attempts, or superseded by a new/renewed code). *Updated 17 Dec 2026: expiry is 30 minutes since the October stable-code change (V73); September: 10 minutes.* `CANCELLED` is *Declared-only*.

### 9.9 Delivery

Entity states declared: `PENDING`, `READY_FOR_DELIVERY`, `DELIVERED`. **Only `DELIVERED` is ever written** (`DeliveryServiceImpl.createDelivery` / `completeDeliveryFromTrip`). One `Delivery` row per JobCard and per Invoice (unique).

## 10. JobCard vs RepairTask

**JobCard = the overall vehicle/service lifecycle. RepairTask = one unit of repair work. RepairTask state must never be substituted for JobCard state.**

- Creation: RepairTasks appear when the customer approves (`createRepairTasks`, inside the approval transaction).
- Assignment: `JobAssignment` links a technician to a task (`assignJob`); RepairTask `PENDING → ASSIGNED`.
- Technician start/complete: only after the manager has moved the JobCard to `REPAIR_IN_PROGRESS`; both `JobAssignmentServiceImpl.startJob` and `RepairTaskServiceImpl.startRepair` throw *"A manager must proceed this Job Card to repair before a Repair Task can be started."* otherwise. Completing a task requires the job to be `REPAIR_IN_PROGRESS`.
- The only task→job coupling: when **every** task of the job is `COMPLETED`, the job becomes `REPAIR_COMPLETED` (validated). Task start never changes the job.
- QC failure sends the job back to `REPAIR_PENDING`; the manager must confirm again.

## 11. Customer Approval vs Manager Confirmation

**Customer approval does NOT equal manager confirmation.**

```
Customer approves → Estimate APPROVED → RepairTasks created → JobCard REPAIR_PENDING
        (Approval step still PENDING in the workflow projection)
Manager taps "Proceed to Repair" → POST /workflow/{n}/repair/start → JobCardServiceImpl.startRepair
        → JobCard REPAIR_IN_PROGRESS → Approval step COMPLETED → Repair is the next step
```

- Authoritative gate: `JobCardServiceImpl.startRepair` — `authorizeProceedToRepair` (MANAGER), estimate must be `APPROVED`, `JobCardStatusValidator` (`REPAIR_PENDING → REPAIR_IN_PROGRESS`); already-`REPAIR_IN_PROGRESS` returns the current state (idempotent).
- Entry points that converge on it: `POST /workflow/{n}/repair/start`, `POST /jobcards/{n}/repair/start`, Job Card screen action `start_repair` (hidden from non-managers by `JobCardProjectionServiceImpl`).
- The pending state is *not* a new JobCard status: it is `REPAIR_PENDING` interpreted by the projection (ADR-004).

## 12. Guided Workflow Engine

**Flutter:** `WorkflowShellScreen` (`_steps()`: search, job, inspection, completed [SA only], estimate, estimateItems, estimateSummary, approval, repair, quality, invoice, payment, delivery — 12 visible for a manager), `WorkflowStepDefinition(id, roles, screenBuilder)`, `WorkflowController`, `WorkflowState`, `WorkflowService`.

**Backend projection:** `GET /workflow/{n}/status` → `WorkflowStatusResponse{jobCardNumber, status, nextStep, progress, completedSteps}` from `ServiceWorkflowServiceImpl.getWorkflowStatus` (`resolveCompleted`, `resolveStep`, `resolveProgress`). `completedSteps` per job status (each row also contains everything above it):

| JobCard status | completedSteps adds |
|---|---|
| any | `CUSTOMER`, `VEHICLE`, `JOB_CARD` |
| `INSPECTION_COMPLETED`, `ESTIMATE_PENDING` | `INSPECTION` |
| `WAITING_FOR_APPROVAL` | `ESTIMATE`, `ESTIMATE_ITEMS`, `ESTIMATE_SUMMARY` |
| **`REPAIR_PENDING`, `ESTIMATE_APPROVED`** | *(nothing more — `APPROVAL` still pending)* |
| `REPAIR_IN_PROGRESS` | `APPROVAL` |
| `REPAIR_COMPLETED` | *(same; `REPAIR` intentionally not complete — manager reviews then proceeds to QC)* |
| `QUALITY_CHECK` | `REPAIR` |
| `READY_FOR_INVOICE` | `QUALITY_CHECK` |
| `INVOICE_GENERATED`… | `INVOICE` |
| `PAYMENT_COMPLETED`, `READY_FOR_DELIVERY` | `PAYMENT` |
| `DELIVERED`, `CLOSED` | `DELIVERY` |

`nextStep` uses the shell numbering (Approval 8, Repair 9, QC 10, Invoice 11, Payment 12, Delivery 13) and is informational; Flutter does **not** use it.

**Position derivation:** `WorkflowController._resolveCurrentStepFromCompletedSteps` picks the first *visible* step whose backend id (`_backendStepIdByLocalId`) is not in `completedSteps` (`search` is skipped once a job exists). It re-runs whenever `workflowStatus` changes (`_onWorkflowStateChanged`) or on `initializeFromWorkflowStatus()`.
**Rules for screens:** after a mutation that calls `refreshWorkflowStatus()`, do not call `nextStep()` (it double-advances) — call `initializeFromWorkflowStatus()` (see `EstimateSummaryScreen`, `ApprovalScreen`). Prefer `resumeWorkflow` when other actors (customer) may have changed data.
**Resume:** `WorkflowService.resumeWorkflow(n)` → `GET /workflow/{n}/resume` → `syncWorkflowState` (customer, vehicle, job, complaints, inspections, estimate + items, repair tasks, invoice). Entry points: "+ Workflow" FAB (`WorkflowState.reset()`, no API), Job Card "Resume Workflow"/navigate actions (argument = job number), **Booking → Create Job Card** (`WorkflowStartAtJobStep`: customer/vehicle/`bookingId` pre-loaded, starts on the Job Card step via `WorkflowController.goToStepById('job')`).
**Job Card detail screen** uses server-driven actions (`JobCardProjectionServiceImpl.allowedActions` → `JobCardActionService`); its actions call the same backend operations as the shell. *Navigate*-kind actions open the shell.
**Retained quirks (CLAUDE.md §11):** `WorkflowState.reset()` does not clear `workflowStatus/complaints/repairTasks/assignments`; `closeJob()`/`assignTechnician()` don't refresh status; the employee "Approve Estimate" button is disconnected. `WorkflowState.bookingId` (new) **is** cleared by `reset()`.

## 13. Backend Service Ownership

| Business operation | Controller | Service | Authoritative method | Entity | State written |
|---|---|---|---|---|---|
| Job creation | `ServiceWorkflowController.createJob` (`POST /workflow/job`) | `ServiceWorkflowServiceImpl` → `JobCardServiceImpl` | `createJobCard` | `JobCard`, `Complaint` | `OPEN`; Booking `COMPLETED`; pickup request `jobCardId` |
| Inspection start | `POST /workflow/{n}/inspection/start` | `ServiceWorkflowServiceImpl.startInspection` | `InspectionService.startInspection` + `JobCardServiceImpl.startInspection` | `Inspection`, `JobCard` | `INSPECTION_PENDING` |
| Inspection completion | `POST /workflow/{n}/inspection/complete` | `ServiceWorkflowServiceImpl.completeInspection(list)` (`@Transactional`) | `InspectionService.completeInspection` + `JobCardServiceImpl.completeInspection` | `Inspection`, `JobCard` | `INSPECTION_COMPLETED` |
| Estimate creation | `POST /estimates` (+ `POST /workflow/{n}/estimate` for job state) | `EstimateServiceImpl.createEstimate`; `JobCardServiceImpl.prepareEstimate` | same | `Estimate`(DRAFT) | `ESTIMATE_PENDING` |
| Estimate finish | `PUT /estimates/{id}` | `EstimateServiceImpl` | `updateEstimate` | `Estimate`, `JobCard` | `WAITING_FOR_APPROVAL` |
| Customer approval | `PUT /estimates/{id}/approve` | `EstimateServiceImpl` | `approveEstimate(Long)` → `approveEstimateCanonical` | `Estimate`, `RepairTask`, `JobCard` | Estimate `APPROVED`, tasks `PENDING`, job `REPAIR_PENDING` |
| **Manager repair confirmation** | `POST /workflow/{n}/repair/start`, `POST /jobcards/{n}/repair/start` | `JobCardServiceImpl` | `startRepair` | `JobCard` | `REPAIR_IN_PROGRESS` |
| Repair task start | `PUT /repair-tasks/{id}/start`, `PUT /job-assignments/{id}/start` | `RepairTaskServiceImpl`, `JobAssignmentServiceImpl` | `startRepair`, `startJob` | `RepairTask`, `JobAssignment` | task/assignment `IN_PROGRESS` (never the job) |
| Repair task completion | `PUT /repair-tasks/{id}/complete`, `PUT /job-assignments/{id}/complete` | same | `completeRepair`, `completeJob` | same + `JobCard` | task `COMPLETED`; job `REPAIR_COMPLETED` when all done |
| QC | `POST /workflow/{n}/quality-check`; `/jobcards/{n}/quality-check[/pass\|/fail]` | `ServiceWorkflowServiceImpl.performQualityCheck`; `QualityCheckServiceImpl` | `passQualityCheck`, `failQualityCheck` | `QualityCheck`, `JobCard` | `QUALITY_CHECK` → `READY_FOR_INVOICE` / `REPAIR_PENDING` |
| Invoice generation | `POST /workflow/{n}/invoice` | `InvoiceServiceImpl` | `generateInvoice` | `Invoice`, `JobCard` | `INVOICE_GENERATED` |
| Payment | `POST /workflow/{n}/payment` | `InvoiceServiceImpl` | `receivePayment` | `Invoice`, `JobCard` | invoice `PAID`; job `READY_FOR_DELIVERY` |
| Pickup request | `POST /bookings/{id}/confirm` | `BookingServiceImpl` → `NavigationRequestService` | `confirmBooking` | `Booking`, `NavigationRequest` | Booking `CONFIRMED`; request `REQUESTED` |
| Pickup trip | `POST /navigation/trips` + `/accept /start /arrive /continue /complete` | `NavigationTripServiceImpl` | `assignDriver … completeTrip` | `NavigationTrip`, `NavigationRequest` | §9.6–9.7 |
| Pickup handover | `GET/POST /navigation/trips/{id}/handover/*` | `HandoverServiceImpl` | `getOrCreateActiveCode`, `verify` | `VehicleHandover` | `PENDING`, `VERIFIED` |
| Pickup completion | `POST /navigation/trips/{id}/complete` | `NavigationTripServiceImpl.completeTrip` | same | trip, request | trip/request `COMPLETED` |
| Delivery request | `POST /navigation/requests?customerId=` | `NavigationRequestServiceImpl` | `createRequest` → `validateDeliveryRequest` | `NavigationRequest` | `REQUESTED` + `jobCardId`, address, coordinates |
| Delivery trip | `POST /navigation/trips` … | `NavigationTripServiceImpl` | as pickup | trip | as pickup (no return leg) |
| Delivery handover | `…/handover/*` | `HandoverServiceImpl` | as pickup, `direction=DELIVERY` | `VehicleHandover` | |
| Delivery completion | `POST /navigation/trips/{id}/complete` | `NavigationTripServiceImpl.completeTrip` → `DeliveryServiceImpl.completeDeliveryFromTrip` | same | `Delivery`, `JobCard`, trip, request | Delivery `DELIVERED`, job `DELIVERED` |
| Job delivery (manual) | `POST /deliveries` | `DeliveryServiceImpl` | `createDelivery` | `Delivery`, `JobCard` | same, only when no delivery request exists |
| Job closure | `PUT /jobcards/{n}/close`, `POST /workflow/{n}/close` | `JobCardServiceImpl` | `closeJobCard` | `JobCard` | `CLOSED` |

## 14. Workflow Coupling Rules

| Connection | Who calls whom | Trigger | State change | Auto/explicit | Transactional | Reversible |
|---|---|---|---|---|---|---|
| Job create → inspection start | Flutter `WorkflowService.createJob` → two REST calls | job created | `OPEN → INSPECTION_PENDING` | client-chained | **two** transactions (the create, then the start) | no |
| Inspection → estimate | Flutter `createEstimate` → `/inspection/complete` then `/estimate` | user taps Create Estimate | `→ INSPECTION_COMPLETED → ESTIMATE_PENDING` | client-chained | inspection+job atomic (`completeInspection`); estimate prep separate | no |
| Estimate → customer | `EstimateServiceImpl.updateEstimate` | manager finish | `→ WAITING_FOR_APPROVAL` | explicit | yes | no |
| Customer approval → repair pending | `EstimateServiceImpl.approveEstimateCanonical` → `RepairTaskServiceImpl.createRepairTasks`, `JobCardRepository` | customer approve | Estimate `APPROVED`, tasks, job `REPAIR_PENDING` | explicit (customer) | **one transaction** | no (no un-approve) |
| Manager confirm → repair | `JobCardServiceImpl.startRepair` | manager | `→ REPAIR_IN_PROGRESS` | **explicit manager** | yes | no |
| Task start/complete → job | `JobAssignmentServiceImpl` / `RepairTaskServiceImpl` | technician | task state; job `REPAIR_COMPLETED` on last task | explicit (task) / **automatic** (aggregate) | yes | no |
| QC fail → rework | `QualityCheckServiceImpl` | QC fail | job `REPAIR_PENDING` (manager must confirm again) | explicit | yes | yes (loop) |
| Payment → deliverable | `InvoiceServiceImpl.receivePayment` | payment | job `READY_FOR_DELIVERY` | explicit | yes | no |
| Booking confirm → pickup request | `BookingServiceImpl.confirmBooking` → `NavigationRequestService` | staff confirm | request `REQUESTED` | **automatic** on confirm when pickup requested | yes | via cancel (no request cancel) |
| Booking → job | `JobCardServiceImpl.createJobCard` (`resolveBooking`) | job created with `bookingId` | Booking `COMPLETED`; request `jobCardId` | explicit | yes | no |
| Driver assignment → trip | `NavigationTripServiceImpl.assignDriver` | staff | trip `ASSIGNED`; request `ASSIGNED` | explicit | yes (+ DB unique index backstop) | no |
| Trip start/complete → request | `NavigationTripServiceImpl.setRequestStatus` | driver | request `IN_PROGRESS`/`COMPLETED` | **automatic** | same transaction as the trip | no |
| Delivery trip complete → Delivery + job | `NavigationTripServiceImpl.completeTrip` → `DeliveryService.completeDeliveryFromTrip` | driver, after evidence + OTP | Delivery row, job `DELIVERED` | **automatic** | **one transaction** with the trip completion | no |
| Trip ↔ Workflow UI | none (Delivery screen buttons only) | — | — | — | — | — |
| Journey ← all | `CustomerVehicleJourneyServiceImpl` (read-only) | customer opens journey | none | derived | read-only | n/a |

## 15. Booking Architecture

`BookingController` (`/api/v1/bookings`): customer `POST`, staff `POST /phone` (operational roles), `GET /my`, `GET /garage`, `GET /{id}`, `POST /{id}/confirm|reject|cancel`. `BookingSource`: `CUSTOMER_APP`, `PHONE`. Confirm with `pickupRequested` builds a PICKUP `NavigationRequest` (address + coordinates copied) and stores `navigationRequestId`.
**Booking → Job Card:** `BookingDetailScreen` shows **Create Job Card** for staff when `canCreateJobCardFromBooking` (status `CONFIRMED` and either no pickup or its trip is `COMPLETED`; UI gate only). It preloads customer (`CustomerService.getById`) and vehicle (`VehicleRepository.getById`) into `WorkflowState`, sets `bookingId`, and pushes `Routes.employeeWorkflow` with `WorkflowStartAtJobStep`. `JobStepScreen` sends `CreateJobCardRequest.bookingId`. Backend `JobCardServiceImpl.resolveBooking` requires: booking exists, same garage (else not-found), `CONFIRMED`, same vehicle, customer matches vehicle owner, no other job already uses it. Then it sets `JobCard.bookingId`, Booking `COMPLETED`, and `NavigationRequest.jobCardId` of the booking's pickup request. Walk-in jobs omit `bookingId` and are unchanged.

## 16. Pickup Architecture (deep)

```
Booking(REQUESTED) ─confirm─▶ Booking(CONFIRMED) + NavigationRequest(PICKUP, REQUESTED)
 ─ staff "Assign Driver" (AssignDriverSheet → POST /navigation/trips) ─▶ Trip ASSIGNED, request ASSIGNED
 ─ driver Accept ─▶ Trip ACCEPTED ─ Start ─▶ Trip IN_PROGRESS (leg GARAGE_TO_CUSTOMER), request IN_PROGRESS
 ─ GPS stream + route to customer ─ "I Have Arrived" ─▶ arrivedAt set
 ─ 5 BEFORE_PICKUP photos (FRONT, REAR, LEFT, RIGHT, ODOMETER) ─ customer generates OTP ─ driver verifies ─▶ handover VERIFIED
 ─ "Start Return to Garage" ─▶ POST /continue: leg CUSTOMER_TO_GARAGE, arrivedAt=null, destinationAddress="GARAGE"
 ─ GPS + route to garage ─ "I Have Arrived" ─▶ arrivedAt set
 ─ "Complete Pickup Trip" ─▶ POST /complete: Trip COMPLETED, request COMPLETED
 ─ staff Create Job Card from the booking (job linked, booking COMPLETED, request.jobCardId set)
```

- **Completion preconditions** (`NavigationTripServiceImpl.completeTrip`, pickup): trip `IN_PROGRESS`; leg `CUSTOMER_TO_GARAGE` ("Pickup trip must return to garage before completion."); `arrivedAt != null` ("Mark arrival at the garage before completing the pickup trip."); all required `BEFORE_PICKUP` photos; verified PICKUP handover (re-checked defensively).
- **No garage-side OTP, by design:** custody transfer is confirmed once, at the customer (OTP + photos) before the return leg. At the garage there is no counter-party in the app to generate a code; the driver's arrival plus the earlier verified handover is the completion condition. `HandoverServiceImpl` therefore *refuses* code generation/verification for a pickup trip already on the return leg.
- **Return-leg destination detail:** the backend sets `destinationAddress` to the literal `"GARAGE"` and `NavigationTripResponse.destinationLatitude/Longitude` keep pointing at the customer's pickup coordinates. `ActiveTripScreen` resolves the real garage via `GET /garages/{id}` (`GarageService`, user's own `garageId`) and uses it for return-leg arrival/route. Anything else consuming a trip's destination on the return leg must do the same. *Updated 17 Dec 2026 (Built · final testing): the driver UI now shows the garage's real address instead of the literal `GARAGE`; the backend still writes `GARAGE`.*
- **Driver UI:** `DriverDashboard._TripCard` renders `NavigationTrip.nextDriverAction` (`accept`, `start`, `arrive`, `evidenceAndHandover`, `completePickup`, `none`); `isPickupReturnLeg` = `tripType=='PICKUP' && currentLeg=='CUSTOMER_TO_GARAGE'`. `ActiveTripScreen` hides "View Confirmation Code" on the return leg.
- **Customer journey:** `DRIVER_ASSIGNED → DRIVER_EN_ROUTE → DRIVER_ARRIVED → EN_ROUTE_TO_GARAGE`; once the booking's job exists (request linked to job) the job-card stage takes over (§22).

## 17. Delivery Architecture (deep)

```
JobCard READY_FOR_DELIVERY
 → Delivery step (DeliveryScreen) restores state: GET /navigation/requests/job-card/{id}/delivery (404 = none)
 → "Request Delivery & Assign Driver": CreateDeliveryRequestSheet → LocationPickerScreen (map) → POST /navigation/requests?customerId=
      NavigationRequest(DELIVERY, jobCardId, deliveryAddress, deliveryLatitude, deliveryLongitude, REQUESTED)
 → AssignDriverSheet → POST /navigation/trips → Trip ASSIGNED, request ASSIGNED
 → driver Accept → Start → GPS/route to delivery coordinates → Arrive → 5 DELIVERY photos → customer OTP → driver verifies
 → POST /{trip}/complete:
      validateRequiredMedia(DELIVERY) + requireVerifiedHandover(DELIVERY)
      Trip COMPLETED; request COMPLETED
      DeliveryServiceImpl.completeDeliveryFromTrip(request.jobCardId, driverName, "Customer (OTP verified)")
          → Delivery(DELIVERED, deliveredBy, receivedBy) ; JobCard READY_FOR_DELIVERY → DELIVERED   (same transaction)
 → manager Close Job → CLOSED
```

- **Request rules** (`NavigationRequestServiceImpl.validateDeliveryRequest`): `jobCardId` required; address **and** both coordinates required; job in caller's garage and the request's garage; job `READY_FOR_DELIVERY`; request vehicle/customer must match the job's; no other non-cancelled DELIVERY request for the job. DB backstop: partial unique index (V61).
- **`completeDeliveryFromTrip` rules:** garage match; no existing Delivery; invoice found via `InvoiceRepository.findByEstimateJobCardId`; invoice `GENERATED` and `PAID`; then create Delivery and `JobCardStatusValidator` + set `DELIVERED`. Any failure rolls back the trip completion (same `@Transactional` boundary).
- **Why manual `POST /deliveries` still exists:** a customer who collects the car at the garage has no delivery trip. It is now **rejected** when any DELIVERY request exists for the job ("A delivery trip exists for this Job Card…") and when the invoice belongs to another job. The Delivery screen hides "Mark Vehicle Delivered (collected at garage)" once a request exists.
- **Delivery step UI states:** loading → *no request* (button "Request Delivery & Assign Driver") → `REQUESTED` ("Assign Delivery Driver") → `ASSIGNED/IN_PROGRESS` ("Track Delivery") → `COMPLETED` ("View Delivery"; job is `DELIVERED`, "Close Job" enabled). Returning from `ActiveTripScreen` calls `_refreshDelivery` (reload request + `resumeWorkflow`).
- **Legacy:** delivery requests created before V61 have `job_card_id = NULL`; their trip completes but touches no job.
- **Not implemented:** automatic driver selection, workload balancing, driver rejection, reassignment, delivery/trip cancellation.

## 18. Delivery Location

`CreateDeliveryRequestSheet` (bottom sheet, `show(context, customerId, vehicleId, garageId, jobCardId)`) offers **Select location on map** (pushes the existing `LocationPickerScreen` with `LocationPickerMode.delivery` and a `LocationSearchService`) and the older **current device location** shortcut (`PickupLocationProvider`). The picker returns a `PickupLocation{latitude, longitude, address?}`; the sheet fills coordinates and an editable address field. `resolveDeliveryAddress` keeps the address if present, otherwise `"<lat>, <lng>"` (6 decimals). Submit requires coordinates. `NavigationTripService.createDeliveryRequest` sends `requestType=DELIVERY, jobCardId, deliveryAddress, deliveryLatitude, deliveryLongitude, scheduledAt(now+2 min)`. Persistence: `navigation_request.delivery_address/latitude/longitude`; consumed by `NavigationTripServiceImpl.toResponse` as the trip destination for DELIVERY trips → `NavigationTrip.destinationLatitude/Longitude` → `ActiveTripScreen`/`LiveTripState` route.

## 19. Navigation Architecture

- **Driver GPS:** `DriverLocationTracker.start` — `Geolocator.getPositionStream`, high accuracy, **`distanceFilter: 10` m**, Android foreground-service notification. Started by `ActiveTripScreen._maybeStartDriverGps` for the driver; runs only while that screen is open.
- **Publish:** `LocationSocketService.publishLocation` → STOMP `/app/location/update` → `LocationWebSocketController` → `DriverLocationServiceImpl` (saves `DriverCurrentLocation`, appends `DriverLocationHistory` (`driver_location_history`), broadcasts via `SimpMessagingTemplate`).
- **Subscribe:** `/topic/trips/{tripId}/location` (customer, manager, driver), guarded by `TripLocationTopicInterceptor`. Socket: endpoint `/ws`, `reconnectDelay` 5 s, connection timeout 10 s, topics re-subscribed after reconnect.
- **REST fallback:** `LiveTripState` polls `GET /navigation/trips/{id}` every **10 s** (`_statusPollInterval`) and reads `GET /navigation/trips/{id}/location` when no recent socket fix.
- **Route:** `RouteService` → `POST /navigation/routes` (`RouteRequest{origin,destination}`) → `NavigationRouteServiceImpl`: Google Routes when configured (`GOOGLE_MAPS_ROUTES_API_KEY`), else OSRM. Recomputed only after the driver moved ≥ **150 m** since the last route (`_routeRecalculationDistanceMeters`).
- **Arrival:** the backend gate is the driver's `POST /arrive`; a 10 m GPS test (`kArrivalRadiusMeters`) drives only display labels.
  > **Updated 17 Dec 2026:** **Built · final testing** — GPS auto-arrival: `navigation/state/arrival_detector.dart` calls the same `POST /arrive` once per leg after **3 consecutive** fresh fixes (≤ 20 s old) with accuracy ≤ 15 m inside **25 m** (`kAutoArrivalRadiusMeters`) of the destination; the manual button remains. Driver trip board and trip panel (`driver_trip_board.dart`, `driver_trip_step.dart`), Google Maps deep link.
- **Destination selection:** pickup outbound = request pickup coordinates; delivery = request delivery coordinates; pickup return leg = garage from `/garages/{id}` (§16). No coordinates → map shows the driver but no destination pin/route (`hasDestinationCoordinates`).
- **Screens:** `ActiveTripScreen` (driver/customer/manager), `ManagerFleetMapScreen` (`GET /navigation/trips/garage/{id}/fleet`), `DriverTripHistoryScreen`. Maps: `google_maps_flutter` on Android, `flutter_map` elsewhere.

## 20. OTP Architecture

`HandoverServiceImpl` (`VehicleHandover`, `V38`, `V39` = at most one pending per trip):

| Aspect | Behaviour |
|---|---|
| Generation | **customer** `GET /navigation/trips/{tripId}/handover/code` (`getOrCreateActiveCode`); allowed only if the caller owns the request, `trip.arrivedAt != null`, trip `IN_PROGRESS`, and the trip is not a pickup already on its return leg |
| Code | 6 digits; since V73 (Oct) the code is re-derived as an HMAC of a random per-row nonce under `handover.code-secret`, so reopening the screen shows the **same** code until it expires; the plaintext is never persisted; audit events never include the code. `POST …/handover/code/renew` issues a new one. (September: `SecureRandom` code, `PasswordEncoder` hash only.) |
| Delivery to the driver | shown in the customer app, read out to the driver — not sent by SMS/e-mail |
| Expiry | **30 minutes** (`EXPIRY_MINUTES`; September: 10); renewing marks the old pending one `EXPIRED`; at most one PENDING per trip (unique index, V73) |
| Verification | **driver** `POST …/handover/verify` `{code}` (`VerifyHandoverRequest.code`); trip must be the driver's own and in the driver's garage; needs a `PENDING`, unexpired code |
| Attempts | `MAX_FAILED_ATTEMPTS = 5`; wrong code increments; at 5 the code is `EXPIRED` and a new one is needed |
| Direction | `direction = trip.tripType` (PICKUP or DELIVERY) — identical flow |
| Effects | `VERIFIED` + `verifiedAt/verifiedByDriverId`; audit `OTP_VERIFIED` and custody event. The trip does **not** move by itself: the driver presses "Start Return to Garage" (`continue`, pickup) or "Complete Delivery" (`complete`, delivery) in `HandoverVerifyScreen._advance` |
| Gate | `continueTrip` (pickup) and `completeTrip` (delivery; and pickup, re-checked) call `requireVerifiedHandover` |
| Status | `GET …/handover/status` (garage staff) returns latest handover |

## 21. Trip ↔ Booking ↔ JobCard Relationships

```
Booking ──navigationRequestId──▶ NavigationRequest(PICKUP) ──unique──▶ NavigationTrip ──▶ VehicleHandover
   │                                    │ jobCardId (set when the job is created from the booking)   └▶ NavigationTripMedia
   └── JobCard.bookingId ──▶ JobCard ◀──┘
                             ├─ Estimate ─ EstimateItem ─▶ RepairTask ─ JobAssignment
                             ├─ Invoice(estimate) ─▶ Delivery(jobCard 1:1, invoice 1:1)
                             └─ NavigationRequest(DELIVERY).jobCardId ──unique per live request──▶ NavigationTrip
```

The only reference added by the latest change is `navigation_request.job_card_id` (V61). Trips still have no direct FK to a JobCard; they reach it through their request. Vehicle-based heuristics remain only as a fallback in the customer journey.

## 22. Customer Journey Logic

`CustomerVehicleJourneyServiceImpl.getActiveJourneys()` (customer portal `GET /customer/vehicle-journeys/active`, screen `LiveVehicleJourneyScreen`). Per vehicle of the authenticated customer it batch-loads: latest **CONFIRMED booking**, latest **REQUESTED navigation request**, latest **ASSIGNED/ACCEPTED/IN_PROGRESS trip**, latest **non-`CLOSED/CANCELLED` job card** (note `DELIVERED` is still "active" and shows `COMPLETED`). Selection (`deriveStage`):

1. active trip → `deriveFromTrip` (`DRIVER_ASSIGNED`, `DRIVER_EN_ROUTE`, `DRIVER_ARRIVED`, `EN_ROUTE_TO_GARAGE` for pickup; `HANDOVER` for delivery);
2. else job card → `deriveFromJobCard` (`ARRIVED_AT_GARAGE`, `INSPECTION`, `ESTIMATE_PENDING`, `CUSTOMER_APPROVAL_REQUIRED`, `REPAIR_PENDING`, `REPAIR_IN_PROGRESS`, `QUALITY_CHECK`, `PAYMENT_PENDING`, `VEHICLE_READY`, `COMPLETED`);
3. else pending request → `BOOKING_CONFIRMED` ("arranging your pickup driver");
4. else confirmed booking → `BOOKING_CONFIRMED`.

**Direct-link rule (new):** if the active trip is a PICKUP whose `NavigationRequest.jobCardId` equals the vehicle's job card, the trip is ignored for stage selection (the vehicle is at the garage; the job card is the truth). A DELIVERY trip keeps priority (the customer must see the handover). Trips without the link (legacy, or before the job is created) keep the old "trip wins" behaviour.
**Edge cases:** a pickup trip left uncompleted and not yet linked still shows `EN_ROUTE_TO_GARAGE`; the vehicle-based selection can mis-pair records when a vehicle has overlapping active records; a stuck trip never auto-expires (no cancellation workflow).

## 23. Media Architecture

**Direct-to-R2, private bucket, presigned URLs. Spring never proxies media bytes; the old multipart limit was not raised.**

### New image
`MediaPickerSheet` (image_picker, optimized at pick) → capture metadata taken **at pick time** (`capturedAt`, one-shot GPS + reverse-geocoded address, sent with the offset via `isoWithLocalOffset`) → `MediaUploadQueueService.enqueue` (persistent queue) → `POST /job-cards/{id}/media/upload-intent` (`MediaServiceImpl.createUploadIntent`: row `evidence_only=true`, `captured_by` from the authenticated user, storage key `…_source.jpg`) → direct PUT → `POST /media/{id}/complete` → `MediaProcessingScheduler` (15 s poll) renders `…_evidence.jpg` (full resolution + footer: stage, captured time, captured-by, address, `Lat/Lng`, accuracy, GarageST) and `…_thumbnail.jpg` (320 px longest edge, from the evidence), sets `storage_key = evidence_key`, saves `COMPLETED`, **then** deletes the `_source` object. Retry: failures keep the row `UPLOADED`, `retry_count++`, `FAILED` after 5 (source kept); a lost save after rendering is detected and not re-rendered.

### New video
Pick/record → `MediaOptimizationService.renderEvidenceVideo` → Android `EvidenceVideoProcessor` (Media3 Transformer, **single pass**): reads rotation and computes the target in the video's own orientation (long edge ≤ 1920, short edge ≤ 1080, even dimensions, never squeezed into a landscape frame), bitrate = 80 % of the source (`qualityPercent = 80`, H.264/AAC MP4), draws the footer as a full-frame bitmap overlay, then extracts a JPEG (≤ 480 px longest edge) from the **finished** file → upload intent (returns two presigned URLs: `…_evidence.mp4`, `…_thumbnail.jpg`) → PUT both → `/complete {thumbnailUploaded:true, durationSeconds}` (backend verifies the thumbnail object exists). Evidence text is built on-device from persisted queue-item metadata (`buildEvidenceLines`) and mirrors `MediaEvidenceText` on the backend (same literals asserted in both test suites). Local outputs live in `<temp>/media_optimized/{localId}.mp4|.jpg`, are re-used on retry (never re-rendered once the paths are persisted), deleted after completion, and orphans are swept at app start. A crashed render restarts from the untouched original.

### Keys, access, cache, TTL

- Key convention: `GarageST/{garageCode}/{jobCardNumber}/{stage}/{jobCardNumber}_{stage}_{seq}_{source|evidence|thumbnail}.{ext}` (`MediaKeys.derive`); sequence from `getNextSequence`; no per-media folders.
- Access: `GET /media/{id}/access?variant=evidence|thumbnail` (employee) and `GET /customer/jobcards/{n}/media/{id}/access` (customer). `evidence_only` rows always resolve to the evidence (also for a stale `original`), and an image still being processed is `available=false` — the staging source is never signed.
- TTL: upload URL `R2_UPLOAD_URL_TTL_MINUTES` (default 15), playback `R2_PLAYBACK_URL_TTL_MINUTES` (default 10).
- Flutter cache keys: `media-video-{mediaId}` (stable, never the URL), `media-evidence-{id}`, `media-thumb-{id}`.
- Failure model: `MEDIA_STORAGE_NOT_CONFIGURED` is non-retryable; network/5xx retry with backoff (30 s, 2 m, 5 m, 15 m, 30 m); an upload URL that expired is re-requested (which creates a new row — known pre-existing behaviour).
- **Legacy compatibility:** Google Drive rows (proxied `/content`), and R2 rows with original + thumbnail/evidence keep working; the `evidence` variant falls back to the stored original when no evidence exists. Nothing was migrated or deleted. R2 delete removes a row's storage, evidence and thumbnail objects.
- **There is no separate original asset for NEW media.**

## 24. Trip Media vs JobCard Media

`JobCardMedia` ≠ `NavigationTripMedia`.

| | JobCardMedia | NavigationTripMedia |
|---|---|---|
| Owner | a JobCard | a NavigationTrip |
| Storage | Cloudflare R2 (Drive for legacy) | `CloudAwareMediaStorageService` (*Updated 17 Dec 2026*, Released 28 Oct): R2 when configured — an image of a job-linked trip is stored as evidence + thumbnail under the job-card key convention; otherwise local disk (`garageos.media.storage-path`, *Config-dependent durability on Render*). September: local disk only. |
| Upload | presigned direct PUT + queue | multipart through Spring (`POST /navigation/trips/{id}/media`) |
| Processing | evidence footer + thumbnail | none |
| Metadata | captured-by/at, lat/lng, accuracy, address | shot type, stage, lat/lng, capturedBy/At |
| Purpose | inspection/repair evidence for the job | pickup/delivery condition evidence; required shot set gates trip continue/complete |

Intentionally separate; connect only by ids if ever needed. The latest change did not touch either.

## 25. Database Architecture

Key entities: `User`(garage, role) · `Garage` · `Customer` · `Vehicle` · `Booking`(customerId, vehicleId, garageId, navigationRequestId) · `JobCard`(garage, vehicle, customer, `bookingId`, status) · `Complaint` · `Inspection` · `Estimate`(jobCard) · `EstimateItem`(selected) · `RepairTask`(jobCard, jobAssignment) · `JobAssignment`(user, repairTask, type) · `QualityCheck` · `Invoice`(estimate 1:1) · `Delivery`(jobCard 1:1, invoice 1:1, deliveredBy, receivedBy) · `NavigationRequest`(customerId, vehicleId, garageId, requestType, pickup/delivery address + coordinates, **`jobCardId`**, status) · `NavigationTrip`(navigationRequestId unique, driverId, tripType, currentLeg, status, source/destinationAddress, accepted/started/arrived/completedAt) · `VehicleHandover`(tripId, direction, codeHash, status, expiresAt, failedAttempts) · `NavigationTripMedia` · `JobCardMedia`(evidence_only, storage/thumbnail/evidence keys, capture metadata) · `AuditEvent`.
`spring.jpa.hibernate.ddl-auto=validate`: an entity field without a migrated column fails startup.

### V61 — `V61__add_navigation_request_job_card_reference.sql`

- **Table:** `navigation_request`. **Column:** `job_card_id BIGINT`, **nullable**, no default. **No foreign-key constraint** (the entity stores a plain `Long`; V61 declares none); integrity is enforced in services.
- **Indexes:** `idx_navigation_request_job_card (job_card_id)`; and **partial unique** `idx_navigation_request_one_delivery_per_job ON navigation_request (job_card_id) WHERE request_type = 'DELIVERY' AND status <> 'CANCELLED' AND job_card_id IS NOT NULL`.
- **Why the partial index:** database backstop for "at most one live delivery request per job card", so two concurrent "request delivery" submissions cannot create two deliveries for one job. Cancelled requests and legacy rows (NULL) are excluded; PICKUP rows are excluded entirely.
- **Who requires `job_card_id`:** new DELIVERY requests (service-level, `validateDeliveryRequest`). PICKUP requests have it set later, when the job is created from their booking; otherwise NULL.
- **Legacy rows:** all NULL; they remain valid; their delivery trips complete without a job effect.
- **Rollback:** the column is additive and nullable, so an older backend build runs fine against the new schema (it ignores the column). The reverse is not true (new build on the old schema fails `validate`). To undo the schema, create the next free version that drops the index/column (September: "V62"; V62–V99 are now taken, so this would be **V100**) — never edit V61 once applied. Dropping the column loses the delivery↔job link.
- **Flyway:** applied automatically at application start (`spring.flyway.enabled=true`, `spring.flyway.locations=classpath:db/migration`) before JPA validation; recorded in `flyway_schema_history`.
- *Other schema changes in this line of work:* `V60` `job_card_media.evidence_only BOOLEAN NOT NULL DEFAULT FALSE`. (`V59`, `V58` are the earlier media migrations.)
- **Not verified here:** V61 was not executed against a PostgreSQL instance in this environment (*Environment required*). *Updated 17 Dec 2026: V61 and V62–V99 (no V96) are applied on the local PostgreSQL 17 database.*

> **Updated 17 Dec 2026:** new tables and columns since September are listed per feature in Appendix A and described in Part II (notifications, chat, payments, credit, settlement, inventory, attendance, revisions, QC attempts, invoice versions, branding, bank account, OTP, emergency).

## 26. Flyway Migrations

Location `src/main/resources/db/migration`, names `V{n}__snake_case_description.sql`, strictly increasing. **Never modify an applied migration.** New columns: nullable or with a default; prefer partial/unique indexes as backstops for service rules. Test on PostgreSQL (partial indexes are PostgreSQL syntax). Recent (September): V57 account deletion · V58 media provider fields · V59 media audit metadata · V60 media evidence flag · V61 navigation_request job reference.

> **Updated 17 Dec 2026:** the latest migration is **V99**; V62–V88 are Released, V89–V95 and V97–V99 are Built · final testing (untracked files), and **V96 does not exist** (reserved for the accountant module, never needed — never create it later). Full register: Appendix A. Triggers are used for append-only tables (V95, V97, V98); V99 replaces a unique constraint with a partial unique index.

## 27. API Reference (business-critical)

Base `/api/v1`. "Auth" lists the enforced restriction; *svc* = enforced in the service, not by annotation. Errors surface as `ApiException.message` in Flutter.

> **Updated 17 Dec 2026:** this section keeps the September business-critical detail. The **complete endpoint index** — 399 handlers in 66 REST controllers with their `@PreAuthorize` roles and Released / Built · final testing status, generated from the controllers — is **Appendix B**. New endpoints are explained in Part II.

### Workflow — `ServiceWorkflowController` `/workflow`
| Method & path | Auth | Purpose / inputs | State change | Notable failures |
|---|---|---|---|---|
| `POST /job` | authenticated, garage user | create job (`CreateJobCardRequest`: vehicleId, odometer, complaints[], estimatedDeliveryDate, remarks, **bookingId?**) | `OPEN`; Booking `COMPLETED` if bookingId | "User is not associated with a garage."; booking rules (§15) |
| `POST /{n}/inspection/start` | authenticated (svc garage scope) | creates inspection rows | `INSPECTION_PENDING` | invalid transition |
| `POST /{n}/inspection/complete` | authenticated | body: one `CreateInspectionRequest` per complaint | `INSPECTION_COMPLETED` | size mismatch |
| `POST /{n}/estimate` | authenticated | prepare estimate stage | `ESTIMATE_PENDING` | invalid transition |
| `POST /{n}/estimate/approve` | MANAGER (svc) | employee-side approval (UI disconnected) | as customer approval | "Only a Manager can approve this estimate." |
| `POST /{n}/repair/start` | **MANAGER (svc)** | manager confirmation | `REPAIR_IN_PROGRESS` | "Only a Manager can proceed a Job Card to repair."; "Estimate must be customer-approved before repair can start."; invalid transition |
| `POST /{n}/repair/complete` | authenticated | *Legacy* check-only wrapper | none | — |
| `POST /{n}/quality-check` | M/SA/OWNER | start QC | `QUALITY_CHECK` | invalid transition |
| `POST /{n}/invoice`, `/invoice/accept` | M/SA/OWNER ; CUSTOMER | generate / accept | `INVOICE_GENERATED` | |
| `POST /{n}/payment` | M/SA/OWNER/CUSTOMER (customer ownership svc) | receive payment | invoice `PAID`, `READY_FOR_DELIVERY` | "Invoice must be accepted before payment can be received." — **open issue K1:** a customer can mark the whole balance paid with no payment taken (§60) |
| `POST /{n}/delivery` | authenticated | `readyForDelivery` (UI unused) | `READY_FOR_DELIVERY` | — |
| `POST /{n}/close` | M/SA/OWNER | close | `CLOSED` | invalid transition |
| `GET /{n}/status` | authenticated | `WorkflowStatusResponse` | none | |
| `GET /{n}/resume` | authenticated | full snapshot for `WorkflowState` | none | |
| `GET /{n}/repair-tasks` | authenticated | tasks | none | |

### JobCard — `JobCardController` `/jobcards`
`GET /{id}/view` (role-dependent projection: customer / technician / operational; `allowedActions`, `visibleSections`) · `POST /{n}/inspection/start|complete`, `/estimate/prepare`, `/estimate/approve`, **`/repair/start`** (same `startRepair`), `/quality-check`, `/quality-check/pass|fail` (M/SA/OWNER), `PUT /{n}/ready-for-delivery`, **`PUT /{n}/close`** (M/SA/OWNER).

### Estimate — `EstimateController` `/estimates`
`PUT /{id}` finish (staff; `ESTIMATE_PENDING → WAITING_FOR_APPROVAL`) · `PUT /{id}/approve` and `/reject` (**CUSTOMER owner only**; not-found otherwise; "Estimate is already approved.").

### Repair — `/repair-tasks`, `/job-assignments`
`PUT /repair-tasks/{id}/assign` (M/SA/OWNER) · `PUT /repair-tasks/{id}/start|complete` (assigned technician or operational staff) · `POST /job-assignments` (M/SA/OWNER) · `PUT /job-assignments/{id}/accept|start|complete` (the assignee) · `PUT /job-assignments/{id}/reassign` (M/SA/OWNER). Start/complete guards in §10.

### Booking — `/bookings`
`POST /` (customer) · `POST /phone` (M/SA/OWNER) · `GET /my`, `/garage`, `/{id}` · `POST /{id}/confirm|reject|cancel`. Job linkage is via `POST /workflow/job` `bookingId`, not a booking endpoint.

### Navigation — `/navigation`
| Method & path | Caller | Purpose | Key validation / state |
|---|---|---|---|
| `POST /requests?customerId=` | garage staff | create request (`CreateNavigationRequest`) | DELIVERY: §17 rules; PICKUP created by booking confirm |
| `GET /requests/{id}`, `/customer/{id}`, `/garage/{id}`, `/{id}/trip` | per svc | lookups | `/trip` restricted to customer/driver/garage staff |
| `GET /requests/job-card/{jobCardId}/delivery` | garage staff | rediscover a job's delivery request | 404 if none / other garage |
| `POST /trips` | garage staff | assign driver (`{navigationRequestId, driverId}`) | request `REQUESTED`; driver active DRIVER of the garage; unique trip per request → trip `ASSIGNED`, request `ASSIGNED` |
| `POST /trips/{id}/accept?driverId=` | that driver | | trip `ASSIGNED → ACCEPTED` |
| `POST /trips/{id}/start?driverId=` | that driver | | `ACCEPTED → IN_PROGRESS`; request `IN_PROGRESS` |
| `POST /trips/{id}/arrive?driverId=` | that driver | sets `arrivedAt` | trip `IN_PROGRESS` |
| `POST /trips/{id}/continue?driverId=` | that driver | pickup outbound → return leg | pickup only; outbound leg; required `BEFORE_PICKUP` photos; verified PICKUP handover |
| `POST /trips/{id}/complete?driverId=` | that driver | finish | pickup: return leg + arrival + photos + handover; delivery: photos + handover + `completeDeliveryFromTrip`; request `COMPLETED` |
| `GET /trips/{id}`, `/{id}/location` | customer owner / driver / garage staff (`NavigationTripAccessGuard`) | trip / last location | not-found otherwise |
| `GET /trips/driver/{id}`, `/driver/{id}/history`, `/garage/{id}/fleet` | driver (self) / garage staff | lists | |
| `POST /routes` | authenticated | route between two points | Google → OSRM fallback |
| `POST /trips/{id}/media`, `GET …/media`, `…/media/{stage}`, `…/media/{mediaId}/content` | driver upload; viewers | trip evidence | upload only `IN_PROGRESS` and after arrival |

### Handover — `/navigation/trips/{tripId}/handover`
`GET /code` (customer owner) · `POST /verify` `{code}` (driver) · `GET /status` (garage staff) · `POST /evidence-viewed` (customer). Rules §20.

### Delivery — `/deliveries`
`POST /` (M/SA/OWNER) `CreateDeliveryRequest{jobCardId, invoiceId, deliveredBy?, receivedBy?, remarks?}` — garage collection only; rejected if a delivery request exists, if the invoice isn't the job's, if invoice not `GENERATED`+`PAID`, or a Delivery already exists. Trip-driven completion has no endpoint of its own: it happens inside `POST /navigation/trips/{id}/complete`. `GET /deliveries/{id}`, `GET /deliveries` are lookups.

### Media
`POST /job-cards/{id}/media/upload-intent` (`UploadIntentRequest`: stage, contentType, fileSize, repairTaskId?, capturedAt, latitude, longitude, locationAccuracyMeters, locationName) → `UploadIntentResponse` (mediaId, uploadUrl, requiredHeaders, storageKey, uploadSessionId, **thumbnailUploadUrl/thumbnailRequiredHeaders for VIDEO**) · direct `PUT` to R2 · `POST /media/{id}/complete` (`uploadSessionId`, durationSeconds?, `thumbnailUploaded?`) idempotent · `GET /media/{id}/access?variant=` (employee) · `GET /customer/jobcards/{n}/media/{id}/access` (customer) · `GET /job-cards/{id}/media` · `PUT /job-cards/{id}/media/{mediaId}/visibility` · `DELETE /media/{id}` (privileged) · `POST /job-cards/{id}/media` (*Legacy* multipart). Failure: `MEDIA_STORAGE_NOT_CONFIGURED`.

## 27N. October 2026 Release-Hardening Additions

> **Added 17 Dec 2026.** The app's `CLAUDE.md` (§27) refers to "backend handbook §27N" for credit, invoice signature/stamp, quality inspector, stage media capture and test counts; that section did not exist in the September copy. This is it. Everything here is **Released** (backend 1–28 Oct, app builds 1.0.41–1.0.48) unless marked otherwise. Larger October topics have their own Part II chapters (notifications §46, chat §47, payments and credit §48, inventory v1 §49, branding and bank account §45, Super Admin §56, Emergency Assist §59).

| Topic | What it does | Where | Migration |
|---|---|---|---|
| **Owner = Manager authority (D06)** | The OWNER has the Manager's operational workflow authority; every Manager workflow step and `Permissions.canCreateJobCard … canDelivery` include OWNER; backend gates accept MANAGER or OWNER. Credit is the exception (OWNER only). | `Permissions`, `workflow_shell_screen.dart`, backend role constants | — |
| **Owner credit (pay-later)** | An Owner may authorise credit on an unpaid invoice so the vehicle can be released. Never changes `invoice.payment_status`; repayments are ordinary `payment` rows; the authorisation becomes `SETTLED` when the invoice is fully paid. Amount ≤ outstanding balance, due date in the future, at most one active per invoice. | `credit/` — `POST /invoices/{id}/credit`, `/credit/revoke`, `GET /invoices/{id}/credit`, `GET /credits/active`; app `Routes.creditOverview` | V81 |
| **Invoice signature + stamp** | Garage-owned private images printed on the final invoice PDF; the PDF is refused with an actionable message until both exist (legacy-invoice cut-over `garagest.invoice.authorization-cutover`). | `GarageAuthorizationAssetController` (`/garages/{id}/authorization[/signature\|/stamp\|/combined]`, OWNER), `InvoicePdfServiceImpl`; app `Routes.garageAuthorization` | V83 |
| **Quality inspector + attribution** | QC records the inspecting user (`inspected_by_user_id`, name snapshot kept); job cards record creator id/roles/name; estimate/invoice record who generated them. Legacy rows are not back-filled. | `GET /quality-inspectors`, `qualitycheck/` | V82 |
| **Stage media capture + customer visibility** | Staff capture photos/videos per stage; each item has an explicit customer visibility (`PUT /job-cards/{id}/media/{mediaId}/visibility`); trip evidence carries `customer_visible`. | `StageMediaCapture`, `MediaController` | V79 |
| **Media key integrity (D04)** | Atomic per (job card, stage) counter and unique keys stop two concurrent uploads overwriting one object; staging source key persisted and swept. | `job_card_media_counter` | V80 |
| **Final service report** | Customer and owner PDFs; issued versions are immutable (regeneration inserts a new row); built only from customer-visible media; older owner reports withheld. | `/job-cards/{id}/final-report[/customer\|/owner\|/regenerate]`; app `Routes.finalReport` | V65, V78 |
| **Return-to-me preference** | Customer chooses collect-at-garage vs driver delivery; a delivery choice is mirrored into the DELIVERY `navigation_request`; staff can schedule it (`PUT /navigation/requests/{id}/schedule`). | `ReturnPreferenceController` | V75 |
| **GST catalogue + tax snapshot** | Central parts/services catalogue with HSN/SAC and effective-dated GST rules; every estimate/invoice line freezes its tax snapshot; review queue for unclassified lines. HSN/SAC and rates are **NOT_VERIFIED**; the 703-row catalogue import is prepared but not run; consumables GST-inclusive at the 18 % configured fallback is an unconfirmed decision. | `catalog/` (`/catalog/**`, Super Admin), `GET /catalog/tax-policy` | V69, V70 |
| **OTP challenges + verification** | Server-side OTP challenges bound to (destination, purpose), only an HMAC stored, at most one live per destination+purpose; mobile (V77) and e-mail (V88) verification record the verified value. SMS recovery only to a verified number. | `otp/`, `POST /otp/send`, `/auth/mobile/verify`, `/account/email-verification/*` | V64, V77, V88 |
| **Login identifier** | Login accepts username, e-mail or mobile as typed; the backend resolves it (`LoginIdentifierResolver`). The app never normalises it. | `POST /auth/login` | — |
| **Single progress calculator** | One progress % for customer and staff (e.g. DELIVERED 94 %, CLOSED 100 %). | `GET /customer/repair-tracking/{n}` | — |

**Test counts referenced by the app `CLAUDE.md` §27:** the current counts are in §37 (17 Dec 2026: backend 212 tests, 0 failures; Flutter 1,598 passed, 6 skipped, 0 failed).

## 28. WebSocket Architecture

`WebSocketConfig`: endpoint `/ws` (plain and SockJS, all origins), application prefix `/app`, simple broker `/topic`. Publish `/app/location/update` (`DriverLocationRequest`: driverId, tripId, lat/lng, speed, heading, accuracy). Subscribe `/topic/trips/{tripId}/location`. Authorization per subscription: `TripLocationTopicInterceptor` → `NavigationTripAccessGuard.authorizeViewer`. Client: `LocationSocketService` (singleton), 5 s reconnect, resubscribe on connect; if the socket is down `LiveTripState` keeps working through REST polling. The in-memory simple broker means a single backend instance (no external broker).

## 29. Flutter Screen / Route Map

> **Updated 17 Dec 2026:** `Routes.*` has **60** named routes (49 in released build 1.0.48). Added (Built · final testing): `accountSetup` (`/onboarding/account`, replaces `onboardingWelcome`), `people`, `peopleEmployees`, `peopleEmployeeDetail`, `peopleAttendance`, `serviceAdvisorHome`, `serviceAdvisorJobs`, `serviceAdvisorBookings`, `serviceAdvisorInvoiceReady`, `inventoryOverview`, `inventoryScanner`, `jobHistory`. Released since September: notifications, chat, final report, credit overview, garage logo/authorization/bank account, emergency assist/status, cashier/accountant/inventory/technician/master-data homes, My Garages, customer estimate/invoice/job-card detail. The table below is the September workflow/trip map and is still accurate for those screens.

| Screen | Route | Entered by / how | State consumed | API calls | Changes | Next |
|---|---|---|---|---|---|---|
| `EmployeeHomeScreen` | `/employee/home` | splash redirect (employee roles) | `Permissions`, dashboards | dashboard + job list services | `WorkflowState.reset()` on FAB | workflow shell |
| `WorkflowShellScreen` | `/employee/workflow` (arg: job number \| `WorkflowStartAtJobStep` \| none) | FAB, Job Card actions, Booking "Create Job Card" | `WorkflowController`, `WorkflowState` | `GET /workflow/{n}/resume` when resuming | step position | its step screens |
| `SearchScreen` | (shell step) | first step | `WorkflowState.customer/vehicle` | customer by mobile, vehicle by registration | sets customer/vehicle | Job Card step |
| `JobStepScreen` | (shell) | manager/SA | customer, vehicle, `bookingId` | `POST /workflow/job`, `/inspection/start`, media queue | creates job, uploads media (queue) | Inspection |
| `InspectionScreen` | (shell) | manager | complaints, job | inspection create | inspections | Estimate |
| `EstimateScreen` | (shell) | manager | inspections | `/inspection/complete`, `/estimate`, `POST /estimates` | estimate DRAFT | Estimate Items |
| `EstimateItemScreen` | (shell) | manager | estimate | estimate-item CRUD | items, totals | Summary |
| `EstimateSummaryScreen` | (shell) | manager | estimate, items | `PUT /estimates/{id}` | job `WAITING_FOR_APPROVAL` | Approval (via `initializeFromWorkflowStatus`) |
| **`ApprovalScreen`** | (shell) | manager | `estimate.status`, `workflowStatus.status` | pull-to-refresh: `GET /workflow/{n}/resume`; button: `POST /workflow/{n}/repair/start` | `REPAIR_IN_PROGRESS` | Repair (re-derived) |
| `RepairScreen` | (shell) | manager, technician | tasks, assignments | `/job-assignments/*`, `/repair-tasks`, `/workflow/{n}/quality-check` | assignments/tasks; job `REPAIR_COMPLETED` (auto) then QC | Quality Check |
| `QualityCheckScreen` | (shell) | manager/technician | job | QC pass/fail | `READY_FOR_INVOICE` / `REPAIR_PENDING` | Invoice |
| `InvoiceScreen` | (shell) | manager/accountant | estimate, invoice | `/workflow/{n}/invoice`, `/invoice/accept` | `INVOICE_GENERATED` | Payment |
| `PaymentScreen` | (shell) | manager/accountant/cashier | invoice | `/workflow/{n}/payment` | `READY_FOR_DELIVERY` | Delivery |
| **`DeliveryScreen`** | (shell) | manager | `workflowStatus`, `jobCardId`, invoice | `GET /navigation/requests/job-card/{id}/delivery`, `POST /deliveries` (collection), `PUT /jobcards/{n}/close` via `closeJob`, `resumeWorkflow` | request/assignment, delivered, closed | `Routes.activeTrip`, sheets |
| `JobCardDetailScreen` | `/job-card` (arg: id) | job lists | `JobCardView` | projection, `JobCardActionService`, media | transitions per action | workflow shell |
| **`BookingDetailScreen`** | `/booking/detail` (arg: id) | queue, my bookings, journey | booking + pickup trip | bookings, `getTripByRequest`, `CustomerService`, `VehicleRepository` | confirm/reject/cancel; loads customer/vehicle into `WorkflowState` | `AssignDriverSheet`, `Routes.activeTrip`, workflow shell (`WorkflowStartAtJobStep`) |
| **`DriverDashboard`** (in `DriverHomeScreen`) | `/driver/home` | splash (driver role) | trips (`nextDriverAction`) | `getMyTrips`, accept/start/arrive/**complete** | trip state | `TripEvidenceCaptureScreen`, `Routes.handoverVerify`, `Routes.activeTrip` |
| **`ActiveTripScreen`** | `/navigation/active-trip` (arg: tripId) | driver, customer, manager, booking, delivery step | `LiveTripState` (trip, location, route), garage | trip GET/poll, location, routes, STOMP, `/garages/{id}` | publishes driver GPS (driver) | `Routes.handoverCode` |
| `TripEvidenceCaptureScreen` | pushed directly (tripId, stage) | driver "Capture Evidence" | captured shot types | trip media GET/POST | trip media | back |
| `HandoverCodeScreen` | `/handover/code` (arg: tripId) | customer/`ActiveTripScreen` | trip | `GET …/handover/code` | pending handover | back |
| `HandoverVerifyScreen` | `/handover/verify` (arg: tripId) | driver "Confirm Handover" | trip | `POST …/handover/verify`, then `continue` (PICKUP outbound) or `complete` (DELIVERY) | handover `VERIFIED`, trip | back |
| `LocationPickerScreen` | pushed directly | `PickupLocationSelector`, `CreateDeliveryRequestSheet` | initial `PickupLocation` | place search, reverse geocode | none | pops `PickupLocation` |
| **`CreateDeliveryRequestSheet`** | bottom sheet | Delivery step | customer/vehicle/garage/job ids | `POST /navigation/requests` | delivery request | returns request id |
| `AssignDriverSheet` | bottom sheet | booking detail, delivery step | request id | `GET /users/drivers`, `POST /navigation/trips` | trip created | returns bool |
| `CustomerEstimateDetailScreen` | customer portal | customer estimate list | estimate | `GET` estimate, `PUT /estimates/{id}/approve|reject` | estimate `APPROVED`, job `REPAIR_PENDING` | refresh |
| `LiveVehicleJourneyScreen` | `/customer/vehicle-journey` | customer home | journey summaries | `GET /customer/vehicle-journeys/active` | none | `BookingDetailScreen`, `Routes.activeTrip` |
| `ManagerFleetMapScreen` | `/navigation/fleet-map` | manager | fleet | fleet endpoint | none | `Routes.activeTrip` |

## 30. Key Code Paths

Notation: *Flutter screen → service → endpoint → controller → service → entity/state*.

**1. Customer approval → manager confirmation.** BEFORE: `resolveCompleted` listed `APPROVAL` at `REPAIR_PENDING`, so the manager was moved to Repair. AFTER: `APPROVAL` only from `REPAIR_IN_PROGRESS`. Path: `CustomerEstimateDetailScreen` → `CustomerPortalService.approveEstimate` → `PUT /estimates/{id}/approve` → `EstimateController` → `EstimateServiceImpl.approveEstimate(Long)` → `approveEstimateCanonical` → `Estimate.APPROVED`, `createRepairTasks`, `JobCard.REPAIR_PENDING`. Manager: `ApprovalScreen._refresh` → `WorkflowService.resumeWorkflow` → `GET /workflow/{n}/resume` → `ServiceWorkflowServiceImpl.resumeWorkflow` → `WorkflowController.initializeFromWorkflowStatus` stays on Approval; `_proceedToRepair` → `WorkflowService.proceedToRepair` → `POST /workflow/{n}/repair/start` → `ServiceWorkflowServiceImpl.startRepair` → `JobCardServiceImpl.startRepair` → `JobCard.REPAIR_IN_PROGRESS` → refresh → step = Repair.

**2. Repair-start bypass prevention.** BEFORE: `JobAssignmentServiceImpl.startJob` set `REPAIR_PENDING → REPAIR_IN_PROGRESS` itself (no manager/estimate/validator). AFTER: it throws *"A manager must proceed…"* unless the job is `REPAIR_IN_PROGRESS`, and never writes the job. Path: `RepairScreen._startRepair` → `JobAssignmentService.start` → `PUT /job-assignments/{id}/start` → `JobAssignmentController` → `JobAssignmentServiceImpl.startJob` → task/assignment `IN_PROGRESS`. `RepairTaskServiceImpl.startRepair` had the same guard already.

**3. RepairTask completion.** BEFORE: precondition in `RepairTaskServiceImpl.completeRepair` was commented out. AFTER: job must be `REPAIR_IN_PROGRESS`. Path: `RepairScreen._completeRepair` → `PUT /job-assignments/{id}/complete` (or `/repair-tasks/{id}/complete`) → task `COMPLETED`; last task → `statusValidator.validate` + job `REPAIR_COMPLETED`.

**4. Booking → JobCard.** BEFORE: Flutter never sent `bookingId`. AFTER: `BookingDetailScreen._startJobCard` → `WorkflowState.bookingId` → `JobStepScreen` → `CreateJobCardRequest.bookingId` → `POST /workflow/job` → `JobCardServiceImpl.createJobCard`/`resolveBooking` → `JobCard.bookingId`, Booking `COMPLETED`, `NavigationRequest.jobCardId` (pickup).

**5. Pickup trip.** `BookingDetailScreen` → `AssignDriverSheet` → `NavigationTripService.assignDriver` → `POST /navigation/trips` → `NavigationTripController` → `NavigationTripServiceImpl.assignDriver` → `NavigationTrip(ASSIGNED)`, request `ASSIGNED`. Driver: `DriverDashboard` → `acceptTrip`/`startTrip`/`arriveAtDestination` → `/accept /start /arrive`.

**6. Pickup return completion.** BEFORE: no UI called `completeTrip` for pickup (the handover screen re-called `continue`). AFTER: `DriverDashboard._DriverAction` (return leg + arrived) → `_complete` → `NavigationTripService.completeTrip` → `POST /trips/{id}/complete` → `completeTrip` → trip + request `COMPLETED`.

**7. Pickup OTP.** `ActiveTripScreen` → `HandoverCodeScreen` → `GET …/handover/code` → `HandoverServiceImpl.getOrCreateActiveCode` → `VehicleHandover(PENDING, codeHash)`; driver `HandoverVerifyScreen` → `POST …/handover/verify` → `verify` → `VERIFIED`; `_advance` → `continue`.

**8. Trip ↔ JobCard linkage.** `navigation_request.job_card_id` set by `JobCardServiceImpl.createJobCard` (pickup) and `NavigationRequestServiceImpl.createRequest` (delivery); exposed as `NavigationRequestResponse.jobCardId` and `NavigationTripResponse.jobCardId` (`NavigationTrip.jobCardId` in Flutter).

**9. Delivery request.** `DeliveryScreen._assignDeliveryDriver` → `CreateDeliveryRequestSheet.show` → `NavigationTripService.createDeliveryRequest` → `POST /navigation/requests` → `NavigationRequestController` → `NavigationRequestServiceImpl.createRequest` → `validateDeliveryRequest` → `NavigationRequest(DELIVERY, REQUESTED, jobCardId, address, lat, lng)`.

**10. Delivery map selection.** `CreateDeliveryRequestSheet._selectOnMap` → `LocationPickerScreen(mode: delivery)` → `PickupLocation` → fields → `resolveDeliveryAddress`.

**11. Delivery driver assignment.** `DeliveryScreen` → `AssignDriverSheet` → `POST /navigation/trips` (same as pickup; request must be `REQUESTED`). The screen re-loads the request afterwards.

**12. Delivery navigation.** Driver `ActiveTripScreen` → `DriverLocationTracker` → STOMP → `LiveTripState` on customer/manager; destination = `trip.destinationLatitude/Longitude` (delivery coordinates).

**13. Delivery OTP.** As #7 with `direction = DELIVERY`; `HandoverVerifyScreen._advance` → `completeTrip`.

**14. Delivery evidence.** `DriverDashboard` → `TripEvidenceCaptureScreen(stage: 'DELIVERY')` → `TripMediaService.upload` → `POST /trips/{id}/media` → `NavigationTripMediaServiceImpl.upload` (trip `IN_PROGRESS`, arrived) → `completeTrip` → `validateRequiredMedia(DELIVERY)`.

**15. Delivery trip completion.** `HandoverVerifyScreen._advance` → `POST /trips/{id}/complete` → `NavigationTripServiceImpl.completeTrip` → `setRequestStatus(COMPLETED)`.

**16. Delivery → JobCard `DELIVERED`.** `completeTrip` → `deliveryService.completeDeliveryFromTrip(jobCardId, driverName, "Customer (OTP verified)")` → `Delivery(DELIVERED)`, `JobCard.DELIVERED`.

**17. Customer journey.** `LiveVehicleJourneyScreen` → `GET /customer/vehicle-journeys/active` → `CustomerVehicleJourneyServiceImpl.getActiveJourneys` → linked-pickup rule (§22).

**18. Workflow resume/state restoration.** Job Card "Resume Workflow" / dashboard → `Routes.employeeWorkflow(jobNumber)` → `WorkflowShellScreen._resume` → `resumeWorkflow` → `syncWorkflowState` → `initializeFromWorkflowStatus`. The Delivery step additionally restores its request from the backend.

## 31. Sequence Diagrams

### Diagram 1 — Normal job workflow
```mermaid
sequenceDiagram
  actor C as Customer
  actor M as Manager
  actor T as Technician
  participant F as Flutter
  participant B as Backend
  C->>B: Booking (POST /bookings) 
  M->>B: confirm (POST /bookings/{id}/confirm)
  M->>F: Create Job Card (bookingId)
  F->>B: POST /workflow/job (bookingId)  → JobCard OPEN, Booking COMPLETED
  F->>B: POST /workflow/{n}/inspection/start → INSPECTION_PENDING
  F->>B: POST /workflow/{n}/inspection/complete + /estimate → ESTIMATE_PENDING
  M->>B: PUT /estimates/{id} → WAITING_FOR_APPROVAL
  C->>B: PUT /estimates/{id}/approve → Estimate APPROVED, tasks PENDING, REPAIR_PENDING
  M->>B: POST /workflow/{n}/repair/start → REPAIR_IN_PROGRESS  (manager gate)
  T->>B: job-assignments accept/start/complete → tasks COMPLETED → REPAIR_COMPLETED (auto)
  M->>B: POST /workflow/{n}/quality-check, QC pass → READY_FOR_INVOICE
  M->>B: POST /workflow/{n}/invoice → INVOICE_GENERATED
  M->>B: POST /workflow/{n}/payment → READY_FOR_DELIVERY
  Note over M,B: Delivery (Diagram 3) → DELIVERED
  M->>B: PUT /jobcards/{n}/close → CLOSED
```

### Diagram 2 — Pickup
```mermaid
sequenceDiagram
  actor C as Customer
  actor D as Driver
  actor M as Manager
  participant B as Backend
  C->>B: Booking (pickupRequested)
  M->>B: confirm → NavigationRequest(PICKUP, REQUESTED)
  M->>B: POST /navigation/trips → Trip ASSIGNED, request ASSIGNED
  D->>B: accept, start → Trip IN_PROGRESS (GARAGE_TO_CUSTOMER), request IN_PROGRESS
  D->>B: arrive (arrivedAt)
  D->>B: 5 BEFORE_PICKUP photos
  C->>B: GET handover/code (OTP)
  D->>B: POST handover/verify {code} → VERIFIED
  D->>B: POST continue → CUSTOMER_TO_GARAGE (arrivedAt reset)
  D->>B: arrive at garage
  D->>B: POST complete → Trip COMPLETED, request COMPLETED
  M->>B: POST /workflow/job (bookingId) → JobCard; request.jobCardId set; Booking COMPLETED
```

### Diagram 3 — Delivery
```mermaid
sequenceDiagram
  actor M as Manager
  actor D as Driver
  actor C as Customer
  participant F as Flutter
  participant B as Backend
  Note over B: JobCard READY_FOR_DELIVERY
  F->>B: GET /navigation/requests/job-card/{id}/delivery (404 = none)
  M->>F: Select location on map (LocationPickerScreen)
  F->>B: POST /navigation/requests (DELIVERY, jobCardId, address, lat, lng)
  M->>B: POST /navigation/trips (driver) → Trip ASSIGNED
  D->>B: accept, start; GPS → STOMP
  D->>B: arrive; 5 DELIVERY photos
  C->>B: GET handover/code
  D->>B: POST handover/verify → VERIFIED
  D->>B: POST /navigation/trips/{id}/complete
  B->>B: request COMPLETED; DeliveryService.completeDeliveryFromTrip
  B->>B: Delivery(DELIVERED); JobCard READY_FOR_DELIVERY → DELIVERED (one transaction)
  M->>B: PUT /jobcards/{n}/close → CLOSED
```

### Diagram 4 — Media
```mermaid
sequenceDiagram
  participant F as Flutter queue
  participant B as Backend
  participant R as R2
  F->>B: POST upload-intent (stage, metadata)
  B-->>F: presigned PUT (+ thumbnail PUT for video), storageKey
  F->>R: PUT source (image) / evidence.mp4 + thumbnail.jpg (video)
  F->>B: POST /media/{id}/complete
  B->>R: (image) download source
  B->>R: upload _evidence.jpg + _thumbnail.jpg, delete _source
  B-->>B: status COMPLETED, storage_key = evidence
  F->>B: GET /media/{id}/access?variant=evidence|thumbnail
  B-->>F: short-lived presigned GET
  F->>R: GET (cached as media-evidence-{id} / media-video-{id})
```

### Diagram 5 — Live navigation
```mermaid
sequenceDiagram
  participant G as Geolocator (10 m filter)
  participant D as DriverLocationTracker
  participant S as STOMP /ws
  participant B as Backend
  participant V as Customer/Manager LiveTripState
  G->>D: position
  D->>S: SEND /app/location/update
  S->>B: LocationWebSocketController → DriverLocationServiceImpl
  B-->>V: /topic/trips/{id}/location
  loop every 10 s (fallback)
    V->>B: GET /navigation/trips/{id} and /location
  end
  V->>B: POST /navigation/routes (only after ≥150 m movement)
```

## 32. Error Handling

| Situation | Backend condition / message | Expected UI | Recovery |
|---|---|---|---|
| Manager confirmation rejected | non-manager: "Only a Manager can proceed a Job Card to repair." | snackbar with message | sign in as manager |
| Estimate not approved | "Estimate must be customer-approved before repair can start." | Approval button only shown when approved | wait for customer |
| JobCard in wrong state | `IllegalStateException` "Invalid Job Card status transition: A -> B" | message; screen reloads (`JobCardActionsSection` refreshes on rejection) | refresh; state is stale |
| Technician starts too early | "A manager must proceed this Job Card to repair before a Repair Task can be started." | snackbar | manager confirms first |
| Complete task in wrong state | "Job Card must be in REPAIR_IN_PROGRESS before a Repair Task can be completed." | snackbar | check job status |
| Delivery request invalid | "A delivery request must reference the Job Card…", "…requires a delivery address with coordinates.", "Delivery can only be requested once the Job Card is ready for delivery.", "…does not match the Job Card's vehicle and customer.", "…does not belong to your garage." | sheet shows message | fix input / wait for payment |
| Delivery already exists | "A delivery has already been requested for this Job Card." (or unique-index violation) | message; screen reloads request | open Track Delivery |
| Manual delivery blocked | "A delivery trip exists for this Job Card - delivery completes when the driver completes the trip." | message | complete the trip |
| Trip not arrived | "Driver must arrive at customer before capturing…" (media); `arrive` needs `IN_PROGRESS` | message | press "I Have Arrived" |
| Evidence missing | "Required {stage} photos are missing: […]" | driver capture screen lists missing shots | capture them |
| OTP not generated | "No active confirmation code. Ask the customer to generate a new one." | verify screen error | customer opens code screen |
| OTP expired / exhausted / wrong | "This confirmation code has expired…", "Too many incorrect attempts…", "Incorrect confirmation code." | error text | customer generates a new code |
| Handover not verified | "Vehicle handover has not been verified yet - ask the customer for the confirmation code." | error on advance | verify first |
| Pickup completed too early | "Pickup trip must return to garage before completion.", "Mark arrival at the garage before completing the pickup trip." | snackbar | continue leg, arrive |
| R2 not configured | `MEDIA_STORAGE_NOT_CONFIGURED` (503) | "Media upload is temporarily unavailable." (item `failed`, not retried) | set R2 variables |
| Signed URL expired | upload PUT/GET fails | queue requests a fresh intent; viewer re-requests access | retry |

Mapping of exceptions to HTTP status is in `GlobalExceptionHandler`; Flutter surfaces `ApiException.message` (`friendlyApiErrorMessage`).

## 33. Transaction Boundaries

Read from the code (`@Transactional` present unless noted):

- **Customer approval** — `EstimateServiceImpl.approveEstimate(Long)` / `(String)` are `@Transactional`; estimate save, `createRepairTasks` and the job status write commit together.
- **Inspection → estimate preparation** — `ServiceWorkflowServiceImpl.completeInspection(jobCardNumber, list)` is `@Transactional` (inspections + job transition atomic). `createJob`, `prepareEstimate`, `approveEstimate`, `readyForDelivery` in that class are *not* annotated; they delegate to services that are (`JobCardServiceImpl.createJobCard`, `prepareEstimate`, …). The Flutter chain job-create → inspection-start is **two** transactions.
- **Manager confirmation** — `JobCardServiceImpl.startRepair` `@Transactional`.
- **Repair completion** — `RepairTaskServiceImpl.completeRepair`, `JobAssignmentServiceImpl.completeJob` `@Transactional` (task, assignment sync, job aggregate).
- **Delivery trip completion** — `NavigationTripServiceImpl.completeTrip` `@Transactional`; it calls `DeliveryServiceImpl.completeDeliveryFromTrip` (`@Transactional`, joins the outer transaction): trip, request, Delivery row and job status commit or roll back together.
- **Booking → JobCard** — `JobCardServiceImpl.createJobCard` `@Transactional`: job, booking `COMPLETED` and request `jobCardId` are atomic; a validation failure throws before any write.
- **Driver assignment** — `assignDriver` `@Transactional` plus DB unique index (`V42`) for the concurrent-assign race.
- **Media processing** — `MediaProcessingScheduler` is not one transaction: R2 writes are idempotent, the row save precedes the source delete (crash-safe).

## 34. Legacy Compatibility Matrix

| Component | Current purpose | Why retained | New code should use? | Backward-compatible behaviour | Possible removal |
|---|---|---|---|---|---|
| Google Drive media (`GoogleDrive*`, `/content`, `POST /job-cards/{id}/media` multipart) | old media + retry scheduler | rows exist in production | **No** (R2 flow) | served through the proxied content path | after migration of old media |
| R2 rows with original + thumbnail/evidence | old R2 media | not migrated/deleted | No | `evidence` variant falls back to the original | after an approved migration |
| Legacy JobCard states `ESTIMATE_APPROVED`, `WORK_COMPLETED`, `INVOICED`, `PAYMENT_PENDING`, `PAYMENT_COMPLETED` | old rows | still readable/movable via validator | **Do not write** | projection/journey map them | when no rows remain |
| Delivery requests without `jobCardId` | pre-V61 | history | not created anymore | trip completes, no job effect | after backfill or cleanup |
| Duplicate endpoints `/workflow/{n}/…` vs `/jobcards/{n}/…` (repair start, inspection, QC) | two client generations | Flutter uses both | either — they delegate to the same rule | identical behaviour | consolidate later |
| `JobAssignmentType.DRIVER`, `GET /job-assignments/my/driver` | earlier driver model | no writer/caller found | **No** (use trips) | returns empty | remove |
| Unused workflow endpoints (`POST /workflow/{n}/delivery`, `/repair/complete`, employee `/estimate/approve`) | compatibility | UI disconnected on purpose | No | `/repair/complete` is check-only | after client audit |
| Declared-only statuses (`Estimate SENT_FOR_APPROVAL/EXPIRED`, `RepairStatus ON_HOLD/CANCELLED`, `JobAssignment ON_HOLD/QC_*/REWORK`, `NavigationRequest/Trip CANCELLED`, `HandoverStatus CANCELLED`, `DeliveryStatus PENDING/READY_FOR_DELIVERY`) | reserved | DB/enums | not without a feature | never written | prune or implement |
| `flutter_compress` dependency | no Dart code imports it; Media3 is declared directly | pubspec change needs approval | No | none | remove from `pubspec.yaml` |
| Old media rows without capture metadata | pre-V59 | never fabricated | — | footer/metadata sheet omit missing fields | — |
| `ServiceWorkflowServiceImpl.completeInspection(String)` (returns null) | overload | unused | No (list overload) | | remove |

## 35. Deployment Runbook

1. Backend: run `./mvnw test` (17 Dec 2026: 212 tests, 0 failures; September: `mvn test` with 3 known `InvoiceServiceImplTest` failures) and `./mvnw -DskipTests package` locally.
2. Commit backend (migrations `V60`, `V61` included). **Do not** edit any earlier migration.
3. Deploy the backend on Render (Docker build runs `./mvnw clean package -DskipTests`).
4. On startup Flyway applies pending migrations (V60/V61) before JPA `validate`. Check the Render logs for "Successfully applied" and that the app starts (a validate error means a migration/entity mismatch).
5. Verify in PostgreSQL: `select version, success from flyway_schema_history order by installed_rank desc limit 3;` and `\d navigation_request` shows `job_card_id` and the two indexes.
6. Verify R2 variables exist in Render (names in §36); an unset set yields `MEDIA_STORAGE_NOT_CONFIGURED` on upload.
7. Health: `GET /api/v1/health`.
8. API smoke: authenticated `GET /api/v1/workflow/{n}/status` on a job in `REPAIR_PENDING` returns `completedSteps` **without** `APPROVAL`.
9. Build Flutter: `flutter analyze`, `flutter test`, then the release build (`flutter build appbundle` — needs the local signing files; not part of this handbook's validation).
10. Publish the app **after** the backend (older apps keep working against the new backend; the new app needs V61 + the new delivery-request validation).
11. Manual smoke test: §38 (at least WF-004/005, PK-004/005, DL-001…006).
> **Updated 17 Dec 2026:** for the 17 Dec work, first **commit** the backend migrations V89–V95 and V97–V99 together with their entities, services and the 34 untracked test files (nothing from 17 Dec is committed in the backend). Deploy the backend **before** the app; after start-up `flyway_schema_history` must show V99 and no V96. The backend must run in **UTC**. Set `GARAGEST_SETTLEMENT_MODE=SIMULATED` only where test-mode settlement is wanted (default `DISABLED`). Smoke-test revision flows with `garagest_flutter/docs/qa/revision-loop-test-plan.md` and `e2e-scenarios.md` against a local backend only. iOS: build prepared, App Store release pending.

**Rollback:** redeploy the previous backend build — safe against the V60/V61 schema (additive, nullable/defaulted). Old *apps* cannot create delivery requests against the new backend (no `jobCardId`/coordinates → rejected). Data rollback (dropping `job_card_id`) needs a new migration and loses the delivery↔job link; delivery trips completed by the new code have already written Delivery rows and `DELIVERED` job status, which a code rollback does not undo.

## 36. Render, Cloudflare R2 and Environment

- **Render:** Docker web service from the backend `Dockerfile`, PostgreSQL database; `server.port=${PORT:8080}`; production URL `https://garagest-backend.onrender.com`.
- **R2:** private bucket; no public URLs; every access is a presigned URL from `R2MediaStorageProvider`. Object naming §23. Trip media is **not** in R2.
- **Environment variable names only:** `DB_HOST DB_PORT DB_NAME DB_USERNAME DB_PASSWORD PORT` · `R2_ACCOUNT_ID R2_ACCESS_KEY_ID R2_SECRET_ACCESS_KEY R2_BUCKET_NAME R2_UPLOAD_URL_TTL_MINUTES R2_PLAYBACK_URL_TTL_MINUTES` · `GOOGLE_MAPS_ROUTES_API_KEY GOOGLE_MAPS_PLACES_API_KEY` · `GOOGLE_DRIVE_APPLICATION_NAME GOOGLE_DRIVE_CLIENT_ID GOOGLE_DRIVE_CLIENT_SECRET GOOGLE_DRIVE_REDIRECT_URI GOOGLE_DRIVE_ROOT_FOLDER_ID` (legacy). JWT settings live under `security.jwt.*` (see §7). Flutter: `EnvConfig` via `--dart-define`; Android Maps key via local, gitignored Gradle properties.

> **Updated 17 Dec 2026:** variables added since September (names only): `SECURITY_JWT_SECRET` · `NOTIFICATIONS_ENABLED`, `FIREBASE_CREDENTIALS_BASE64` (+ `notifications.worker.*`) · `OTP_ENABLED`, `OTP_PROVIDER`, `OTP_HASH_SECRET`, `OTP_EXPIRY_MINUTES`, `OTP_MAX_ATTEMPTS`, `OTP_RESEND_COOLDOWN_SECONDS`, `OTP_MAX_SENDS_PER_HOUR`, `OTP_SMS_BASE_URL`, `OTP_SMS_CUSTOMER_ID`, `OTP_SMS_PASSWORD` · `EMAIL_ENABLED`, `EMAIL_FROM`, `FINAL_REPORT_EMAIL_*` · `GARAGE_DISCOVERY_*` · `GARAGEST_TAX_FALLBACK_RATE_PERCENT`, `GARAGEST_TAX_REQUIRE_CLASSIFICATION` · `GARAGEST_BOOTSTRAP_PLATFORM_ADMIN_ENABLED`, `…_USERNAME`, `…_CONFIRM_USERNAME`, `…_ENVIRONMENT` · `GARAGEST_CORS_ALLOWED_ORIGINS` · `SWAGGER_ENABLED` · `GOOGLE_DRIVE_OAUTH_OPERATOR_TOKEN` · `GARAGEST_RATE_LIMIT_ENABLED` · `GARAGEST_FIELD_ENCRYPTION_KEY` (`garagest.field-encryption.key`, bank-number encryption) · `handover.code-secret` · `emergency.*` · `garagest.invoice.authorization-cutover` · **Built · final testing:** `GARAGEST_SETTLEMENT_MODE` (default `DISABLED`), `GARAGEST_SETTLEMENT_FEE_RATE_BPS` (default 50). iOS Maps key via an uncommitted `Secrets.xcconfig`; iOS push via `GoogleService-Info.plist` (uncommitted).

## 37. Testing Strategy and Test Evidence

### 37.1 Current test evidence (17 December 2026)

| Date | Repo | Command | Total | Passed | Failed | Skipped |
|---|---|---|---|---|---|---|
| 2026-12-17 | backend | `./mvnw test` | 212 | 212 | 0 | 0 |
| 2026-12-17 | app | `flutter test` | 1,604 | 1,598 | 0 | 6 |

Backend figures match the Surefire reports in `target/surefire-reports` (33 report files, 17 Dec 16:04: 212 run, 0 failures, 0 errors, 0 skipped). The Flutter figures are the 17 Dec full-suite result supplied with this refresh (1,598 passed + 6 skipped; not re-run while writing this handbook). **Caveat:** 34 of the 35 backend test files are untracked (only `NavigationRouteServiceImplTest` is committed) — commit them with the 17 Dec code.

### 37.2 Test approach

| Layer | What | Where |
|---|---|---|
| Backend unit / service tests | JUnit 5 + Mockito service tests — 35 files: estimate revision / supplementary decisions, job revision + workflow events, invoice cancel/replace + items + inventory hook, QC rework, inventory job usage / items / receipts, settlement fee + service, attendance, EMP work metrics, accountant, notifications (outbox, filters, FCM settings, customer rework wording), chat read cursor, register account type, route service | `src/test/java/**` (`./mvnw test`) |
| Backend integration | PostgreSQL-backed checks (Flyway migrations, triggers, partial unique indexes) are exercised against the local Postgres.app 17 database by running the app and the journey scripts; no `*IT` class is in the default run | local only |
| Flutter unit / widget | services, state, models, screens; 201 `*_test.dart` files (new 17 Dec areas: accountant, auth account setup, chat timeline, customer rework/supplementary, employees, inventory, job-card revisions, navigation, service advisor, feed time, status labels) | `test/` (`flutter test`) |
| Flutter integration | 3 files in `integration_test/` | device/emulator |
| Local real-backend persona journeys | scripted end-to-end flows per persona against the local backend | `~/Development/garagest-local/journey*.py` |
| Inventory concurrency / idempotency | last-unit race, idempotency-key replay, consume-once / revert-once on invoice cancel | backend service tests + journeys |
| Estimate approval / revision, QC rework, invoice correction | `docs/qa/revision-loop-test-plan.md`, `docs/qa/e2e-scenarios.md` (app repo) | local backend |
| Production-host guard | test runners and journey scripts refuse any host other than localhost (they refuse `garagest-backend.onrender.com`) | scripts |
| Device checks (manual) | camera, media upload (needs R2), barcode scanning, GPS / auto-arrival, push notifications (needs FCM), label printing / share sheet | §38, `docs/PHYSICAL_DEVICE_QA_CHECKLIST.md` |

### 37.3 Historical evidence (2026-09-30 edition)

The counts below are **historical only** (September checkout on Windows; 167 backend tests with 3 known failures, 306 Flutter tests). The September key test classes named below (`ManagerConfirmationGateTest`, `NavigationTripLifecycleTest`, …) are not in this checkout. A larger backend suite (906–916 tests) quoted in an 18 Oct app checkpoint document belonged to that earlier Windows checkout and is not in this repository.

**Strategy:** backend Mockito service tests (`mvn test`); `ServiceWorkflowServiceImplCompleteInspectionRollbackIT` needs local PostgreSQL and is not in the default run. Flutter: `flutter analyze`, `flutter test` (unit + widget), `flutter build apk --debug`. GPS, maps, STOMP, native video, OTP UX, R2 need **manual** device tests (§38).

**Key tests for the 2026-09-30 change:** `ManagerConfirmationGateTest`, `NavigationTripLifecycleTest`, `NavigationRequestDeliveryTest`, `DeliveryCompletionTest`, `JobCardBookingLinkTest`, additions in `RepairTaskServiceImplJobAssignmentSyncTest` and `CustomerVehicleJourneyServiceImplTest`; Flutter `workflow_approval_gate_test.dart`, `assign_driver_test.dart`. Media: `EvidenceOnlyMediaModelTest`, `MediaKeysAndEvidenceTextTest`, `media_upload_queue_video_evidence_test.dart`, `video_viewport_test.dart`, `media_evidence_text_test.dart`.

**Evidence (from the runs recorded below; commands executed from each repo root):**

| Check | Command | Result |
|---|---|---|
| Backend tests | `mvn -o test` | **FAIL (known, unrelated)** — 167 run, 2 failures + 1 error, all in `InvoiceServiceImplTest.receivePayment_*` (pre-existing); every other test passes |
| Backend package | `mvn -o -q package -DskipTests` | PASS (jar built; run earlier in this task) |
| Flutter analyze | `flutter analyze` | **PASS** — 0 errors, 0 warnings, 96 info-level lints |
| Flutter tests | `flutter test` | **PASS** — 306 tests |
| APK | `flutter build apk --debug` | PASS (run earlier in this task) |
| AAB / release build | — | NOT RUN |
| V61 on PostgreSQL | — | ENVIRONMENT REQUIRED (not executed) |
| Device flows (§38) | — | MANUAL REQUIRED |
| `start_repair` projection filter | — | no automated test (NOT COVERED) |
| `DeliveryScreen` restoration | — | no widget test (NOT COVERED); logic exercised via service tests only |

Known unrelated failures: 3 in `InvoiceServiceImplTest` (`receivePayment_*`), present before this work.

## 38. Manual Test Matrix

All rows are **manual/device required** unless stated. Roles: M manager, T technician, D driver, C customer.

| ID | Scenario | Role | Precondition | Steps | Expected result | Backend state |
|---|---|---|---|---|---|---|
| WF-001 | Job creation | M | customer + vehicle exist | + Workflow → job step → complaints, odometer, date → save | Inspection step opens | JobCard `INSPECTION_PENDING` |
| WF-002 | Inspection | M | WF-001 | save all inspections | Estimate step | `INSPECTION_COMPLETED` → `ESTIMATE_PENDING` |
| WF-003 | Estimate | M | WF-002 | create, add items, summary → proceed | Approval step "waiting" | `WAITING_FOR_APPROVAL`, estimate `WAITING_FOR_APPROVAL` |
| WF-004 | Customer approval | C→M | WF-003 | customer approves; manager opens/refreshes | Approval shows "Customer Approved — Manager Confirmation Required"; Repair NOT started | Estimate `APPROVED`, tasks `PENDING`, job `REPAIR_PENDING`; `completedSteps` lacks `APPROVAL` |
| WF-005 | Manager confirmation | M | WF-004 | tap Proceed to Repair | Repair step | `REPAIR_IN_PROGRESS` |
| WF-006 | Technician repair | T | WF-005, task assigned | before WF-005: try start (must fail); after: accept, start, complete | start blocked then allowed; last task → QC next | tasks `IN_PROGRESS/COMPLETED`; job `REPAIR_COMPLETED` |
| WF-007 | QC | M | WF-006 | proceed to QC → pass | Invoice step | `QUALITY_CHECK` → `READY_FOR_INVOICE` |
| WF-008 | Invoice/payment | M | WF-007 | generate invoice; customer accepts; pay | Delivery step | `INVOICE_GENERATED` → `READY_FOR_DELIVERY` |
| PK-001 | Pickup creation | C,M | garage exists | book with pickup; manager confirms; assign driver | driver sees trip | request `ASSIGNED`, trip `ASSIGNED` |
| PK-002 | Pickup navigation | D | PK-001 | accept, start, open map | route to customer; customer sees driver | trip `IN_PROGRESS`, request `IN_PROGRESS` |
| PK-003 | Pickup OTP | D,C | arrived + 5 photos | customer opens code; driver enters | "Pickup confirmed" | handover `VERIFIED` |
| PK-004 | Pickup return | D | PK-003 | Start Return to Garage; navigate; arrive | route to the **garage**; no OTP/evidence asked | leg `CUSTOMER_TO_GARAGE`, `arrivedAt` set |
| PK-005 | Pickup completion | D,M | PK-004 | Complete Pickup Trip; then Create Job Card from booking | trip completed; job linked | trip/request `COMPLETED`; `JobCard.bookingId` set, Booking `COMPLETED`, request `jobCardId` set |
| DL-001 | Delivery request | M | job `READY_FOR_DELIVERY` | Delivery → Request Delivery | sheet opens; reopening step restores state | request `REQUESTED` (`jobCardId` set) |
| DL-002 | Delivery map | M | DL-001 | Select on map; confirm | address + lat/lng shown | request has address, lat, lng |
| DL-003 | Driver assignment | M,D | DL-002 | assign driver; driver accepts | driver sees delivery trip | trip `ASSIGNED` → `ACCEPTED`; request `ASSIGNED` |
| DL-004 | Delivery navigation | D,C | DL-003 | start; navigate | marker at chosen delivery point; customer tracks | trip `IN_PROGRESS` |
| DL-005 | Delivery OTP | D,C | arrived + 5 delivery photos | customer opens code; driver verifies | "Delivery confirmed" | handover `VERIFIED` (DELIVERY) |
| DL-006 | Delivery completion | D,M | DL-005 | Complete Delivery; manager reopens step; Close Job | job delivered then closed; manual delivered button absent | trip/request `COMPLETED`; Delivery `DELIVERED`; job `DELIVERED` → `CLOSED` |
| NAV-001 | STOMP | D,C | active trip | move >10 m | customer marker moves smoothly | rows in `driver_location_history` |
| NAV-002 | REST fallback | C | active trip | drop socket / airplane toggle | marker updates ≈ every 10 s | — |
| MED-001 | Image | M/T | job open | capture image with GPS | evidence footer incl. address, lat/lng, accuracy; thumbnail in grid | R2: `_evidence.jpg`, `_thumbnail.jpg` only; `evidence_only=true` |
| MED-002 | Video | M/T | job open | record portrait + landscape | evidence burned in; correct size; thumbnail | R2: `_evidence.mp4`, `_thumbnail.jpg` |
| MED-003 | Customer playback | C | MED-001/002 | open media | evidence shown, video plays; repeat open uses cache | — |
| MED-004 | Legacy media | M,C | old media exist | open old image/video | still displays | unchanged rows |

## 39. Debugging Runbook

**Approval screen skipped:** `GET /workflow/{n}/status` → is `completedSteps` containing `APPROVAL` while `status = REPAIR_PENDING`? (should not). Check `JobCard.status`, `Estimate.status`. If backend is right, inspect `WorkflowController._onWorkflowStateChanged` (debug log "WORKFLOW RESOLVE") and any screen calling `nextStep()` after a refresh.
**Technician cannot start repair:** JobCard status (must be `REPAIR_IN_PROGRESS`), RepairTask `ASSIGNED`, JobAssignment `ACCEPTED`, manager confirmation done? Error text says which.
**Pickup stuck:** `TripStatus`, `TripLeg`, `arrivedAt` (reset by `continue`), `vehicle_handover` (status/expiry/`failed_attempts`), photos per stage (`navigation_trip_media` shot types), `NavigationRequest.status`. On the return leg the driver needs "I Have Arrived" then "Complete Pickup Trip".
**Delivery doesn't appear / can't be requested:** `navigation_request` row (`request_type='DELIVERY'`, `job_card_id`, status), `GET /navigation/requests/job-card/{id}/delivery`, job status `READY_FOR_DELIVERY`, address+coordinates present, unique index violations, `DeliveryScreen` reload (`_loadDeliveryRequest`).
**Delivery completed but job not DELIVERED:** request has `job_card_id`? (NULL = legacy); invoice `GENERATED` + `PAID`?; a `delivery` row already exists?; transaction rolled back (trip stays `IN_PROGRESS`).
**Navigation not updating:** location permission + service enabled; driver has `ActiveTripScreen` open; STOMP connected and subscribed to `/topic/trips/{id}/location`; interceptor authorization; REST fallback (`GET …/location`); distance filter (10 m) — a stationary driver publishes nothing; route recalculation only after 150 m.
**Media not loading:** R2 variables; upload intent response (`storageKey`); `/complete` called; row `upload_status`/`retry_count`/`last_error`; `evidence_key` set (images render asynchronously, `available=false` until then); presigned URL age (TTL 10 min); Flutter cache key (`media-video-{id}`); for video, `thumbnailUploaded` and thumbnail object existence.
**Migration/startup failure:** `ddl-auto=validate` mismatch → check `flyway_schema_history` and entity columns.

## 40. Architectural Rules — DO NOT BREAK THESE

1. JobCard ≠ RepairTask; task work never writes job state except the all-tasks-complete aggregate.
2. Customer approval ≠ manager confirmation; only `JobCardServiceImpl.startRepair` moves `REPAIR_PENDING → REPAIR_IN_PROGRESS`.
3. Backend business state is authoritative; Flutter derives steps from `completedSteps` and never advances locally past a status-refreshing mutation.
4. Every writer of `JobCard.status` goes through `JobCardStatusValidator`.
5. A delivery completes through its delivery trip; the manual `/deliveries` record must not contradict it.
6. Trip/delivery state must not live only in Flutter screen state.
7. Direct-to-R2 media upload; no Spring media proxy; do not raise the multipart limit.
8. New media = evidence + thumbnail, no permanent original; legacy media stays compatible; no destructive migration without approval.
9. No secrets in source control; never document values.
10. Never modify an applied Flyway migration.
11. Keep `JobCardMedia` and `NavigationTripMedia` separate.
12. Do not reintroduce a garage-side OTP or a second `continueTrip` on the return leg.

*Added 17 Dec 2026:*

13. An APPROVED estimate is immutable; change it only through a REVISION (before approval) or a SUPPLEMENTARY estimate (after approval). One ORIGINAL and at most one open SUPPLEMENTARY per job.
14. Backward job-card moves only through the named actions in `ROLLBACK_TRANSITIONS`, each writing an immutable `job_card_workflow_event`.
15. Invoices are never rewritten: cancel (unpaid only) and generate a replacement version; never two live invoices per estimate.
16. All stock changes go through `InventoryStockLedger` with row locks in the fixed order, the no-negative rule and idempotency keys; movements are append-only; consumption happens once at invoice generation and is reverted once on cancellation.
17. Money is integer paise; billed and collected are never added together; tax comes from line snapshots only.
18. Settlement is simulated — never present it as a real transfer and never add a real payout path without a provider and an approved decision.
19. Timestamps are UTC instants; display in the garage zone; never use device time as an authoritative event time.
20. SUPER_ADMIN is server-only; sensitive changes need password step-up; bank numbers stay encrypted and masked.
21. Append-only tables (workflow events, QC attempts, attendance events) are never updated or deleted — the DB triggers enforce it.
22. Never create V96.

## 41. Architecture Decision Records

### ADR-001 — Direct-to-R2 media upload
**Status:** Accepted (implemented). **Context:** Drive-backed uploads buffered whole files in the JVM and had no range support. **Problem:** large photos/videos through Spring exhaust memory and hit the multipart limit. **Decision:** presigned PUT to a private R2 bucket + persistent Flutter queue; backend verifies at `/complete`. **Alternatives:** raise multipart limit (rejected); proxy streaming through Spring (rejected: cost/latency); keep Drive. **Why:** Spring never touches bytes; resumable client queue. **Consequences:** client owns retry; orphan rows on URL expiry; R2 config needed. **References:** `MediaServiceImpl.createUploadIntent/completeUpload`, `R2MediaStorageProvider`, `MediaUploadQueueService`.

### ADR-002 — Evidence is the canonical new media
**Status:** Accepted. **Context:** original + evidence + thumbnail tripled storage and exposed unstamped originals. **Problem:** need tamper-evident, single asset. **Decision:** store only evidence + thumbnail; images rendered server-side from a temporary source, videos rendered on-device (Media3). **Alternatives:** keep originals; FFmpeg (APK size, license); server video processing (no decoder on Render). **Why:** Media3 already in the APK; one file to serve. **Consequences:** two renderers kept in sync by test literals; `evidence_only` flag; legacy fallback. **References:** `MediaProcessingScheduler`, `MediaEvidenceText`, `EvidenceVideoProcessor.kt`, `media_evidence_text.dart`.

### ADR-003 — JobCard state vs RepairTask state
**Status:** Accepted. **Context:** technician actions were flipping the job. **Problem:** task state substituted for job state. **Decision:** separate machines; task start/complete require the job to be `REPAIR_IN_PROGRESS`; the only coupling is the automatic all-complete aggregate. **Alternatives:** derive job state from tasks (rejected). **Why:** manager gate must be unbypassable. **Consequences:** technicians blocked until confirmation. **References:** `JobAssignmentServiceImpl.startJob`, `RepairTaskServiceImpl.startRepair/completeRepair`.

### ADR-004 — Customer approval vs manager confirmation
**Status:** Accepted. **Context:** approval landed the job at `REPAIR_PENDING` and the projection marked `APPROVAL` complete. **Problem:** manager skipped the Approval screen. **Decision:** keep `REPAIR_PENDING` as the "approved, awaiting manager" state; complete `APPROVAL` only at `REPAIR_IN_PROGRESS`; confirmation stays `POST /workflow/{n}/repair/start`. **Alternatives:** new `MANAGER_CONFIRMATION_PENDING` status (more migration/validator/legacy churn, rejected); client-side flag (violates backend authority). **Why:** smallest consistent change. **Consequences:** `resolveCompleted` is the single place encoding the distinction; screens must not `nextStep()` after refresh. **References:** `ServiceWorkflowServiceImpl.resolveCompleted`, `JobCardServiceImpl.startRepair`, `ApprovalScreen`.

### ADR-005 — Trip ↔ JobCard linkage
**Status:** Accepted. **Context:** trips/requests referenced only vehicle/customer/garage; the journey guessed by vehicle. **Decision:** one nullable `navigation_request.job_card_id` (delivery = job delivered; pickup = job created from its booking). **Alternatives:** FKs on trips and bookings; new join table; backfill legacy rows (rejected as unnecessary). **Why:** minimal, no duplicate relationship. **Consequences:** legacy rows NULL; no FK constraint; partial unique index. **References:** V61, `NavigationRequestServiceImpl`, `JobCardServiceImpl.createJobCard`, `CustomerVehicleJourneyServiceImpl`.

### ADR-006 — Delivery trip completion is the delivery completion
**Status:** Accepted. **Context:** `POST /deliveries` and trip completion were independent. **Problem:** contradictory completion paths. **Decision:** completing a verified delivery trip creates the Delivery row and moves the job to `DELIVERED` in one transaction; manual delivery only when no delivery request exists. **Alternatives:** trip completion informational only; remove `/deliveries`. **Why:** OTP + evidence should be what proves delivery. **Consequences:** requests need `jobCardId`; legacy requests don't affect jobs. **References:** `NavigationTripServiceImpl.completeTrip`, `DeliveryServiceImpl.completeDeliveryFromTrip/createDelivery`.

### ADR-007 — Map-based delivery location
**Status:** Accepted. **Context:** delivery address was free text with optional coordinates. **Decision:** reuse `LocationPickerScreen`; require address + latitude + longitude (address falls back to the coordinates). **Alternatives:** second picker; keep text-only. **Why:** navigation needs coordinates; one picker to maintain. **Consequences:** old apps can no longer create delivery requests. **References:** `CreateDeliveryRequestSheet`, `NavigationRequestServiceImpl.validateDeliveryRequest`.

### ADR-008 — Transactional outbox for notifications (Oct 2026)
**Status:** Accepted (Released). **Decision:** business transactions write `notification_outbox` rows (unique `event_key`); a single-thread worker fans out to per-recipient history and per-device FCM deliveries with `FOR UPDATE SKIP LOCKED`, retries and back-off. **Why:** a push failure must never roll back business state, and a retried event must not notify twice. **References:** V62, `NotificationOutboxWorker`, `NotificationOutboxProcessor`.

### ADR-009 — Supplementary estimates instead of reopening approvals (17 Dec 2026)
**Status:** Accepted (owner approval 17 Dec; Built · final testing). **Decision:** an approved estimate is never edited; additional work is a SUPPLEMENTARY estimate with separate, line-by-line customer consent; changes before approval create a REVISION and supersede the old version. **Alternatives:** reopen/edit after approval (rejected — destroys the consent record). **References:** V97, `EstimateServiceImpl`, §53.

### ADR-010 — Invoice cancel + replacement versions (17 Dec 2026)
**Status:** Accepted (Built · final testing). **Decision:** an unpaid invoice is cancelled with a reason and kept unchanged; a replacement row carries `version_number + 1` and `replaces_invoice_id`; a partial unique index allows only one live invoice per estimate. Paid invoices cannot be corrected (no credit note yet). **References:** V99, `InvoiceServiceImpl.cancelInvoice`, §53.5.

### ADR-011 — Three stock levels, consumption at invoicing (17 Dec 2026)
**Status:** Accepted (Built · final testing). **Decision:** parts move Available → In progress (recorded on a job card) → Consumed (when the invoice is generated), reverted exactly once on invoice cancel; returns are UNUSED (to shelf) or DAMAGED (wastage). **Why:** stock reflects what is billed, and a cancelled invoice must not lose parts. **References:** V90–V93, `InventoryStockLedger`, `InventoryJobUsageServiceImpl`, §49.

### ADR-012 — Test-mode settlement separate from payments (17 Dec 2026)
**Status:** Accepted (Built · final testing). **Decision:** settlement rows are derived from the payment ledger, the fee is basis points (default 50), payouts are SIMULATED with a masked bank snapshot and admin step-up; the module is off unless `GARAGEST_SETTLEMENT_MODE=SIMULATED`. **Why:** demonstrate the payout model without moving money or adding a gateway. **References:** V89, `PlatformSettlementService`, §48.3.

## 42. Change Log

**2026-12-17 — December refresh (Built · final testing unless noted)**

- Test-mode platform settlement (V89); inventory phases 1–3: three stock levels, job usage, Code 128 barcodes, label PDFs, scanner, photos, suppliers, receipts with weighted-average cost, reports (V90–V93); People/attendance (V94–V95); accountant portal; Service Advisor persona; estimate revisions + supplementary estimates and immutable workflow events (V97); QC attempts (V98); invoice cancel/replace versions + `GET /invoices/{id}/items` (V99); customer progress note; chat / notification / history / estimate-builder redesign; typed sign-up + account setup; `AppTime` UTC handling; fixes (inspection start without a matching master; CANCELLED repair tasks no longer block completion).
- App commits on 17 Dec: `a1797ea` iOS release setup, config validation, booking/map fixes; `af89eb2` Super Admin 8-section console and adaptive shells.
- Handbook: this edition (front matter, §27N, Part II, Appendices A–B; September text corrected in place).

**2026-11-06/07 (uncommitted)** — iOS/APNs push delivery settings (`FcmPlatformSettings`), `GoogleService-Info.plist`, App Store assets.

**2026-10 — October releases (app 1.0.41–1.0.48, Released)**

- 1 Oct: notification system — outbox, history, FCM push, device tokens (V62).
- 3 Oct: garage logo (V63); invoice PDF printing.
- 5 Oct: OTP challenges (V64), final service report (V65), My Garages / default garage (V66), payment ledger (V67), inventory v1 (V68). 6 Oct (app): Cashier, Accountant and Inventory Manager shells.
- 11 Oct: catalogue + GST tax snapshots (V69–V70), trip-media idempotency (V71), chat (V72).
- 13 Oct: stable handover codes (V73), trip-media capture metadata (V74), return-to-me preference (V75), garage time zone (V76), mobile verification (V77).
- 16 Oct: release hardening — final-report privacy (V78), trip-media customer visibility (V79), media key integrity (V80), Owner credit (V81), quality inspector + attribution (V82), invoice signature/stamp (V83); Owner gets the Manager's workflow authority (D06).
- 18 Oct: Super Admin Overview/Garages, single progress calculator, delivery scheduling, customer vehicle detail.
- 24 Oct: login by username/e-mail/mobile, rate limiting (V84), Emergency Assist (V85), brand colours (V86), bank account (V87), e-mail verification (V88); platform-admin unmasked view + audited bank decrypt (decision 27 Oct).
- 28–30 Oct: builds 1.0.47 / 1.0.48; Emergency Assist and bank-account screens in the app.

**2026-09-30 — Workflow + trip/navigation architecture**

- Approval: `APPROVAL` completes only at `REPAIR_IN_PROGRESS`; approval screen shows manager-confirmation state; `resolveStep` aligned to the shell numbering.
- Repair: technician start no longer moves the job; task completion requires `REPAIR_IN_PROGRESS`; `start_repair` action manager-only.
- Pickup: return-leg completion (arrive + complete), OTP refused on the return leg, request `IN_PROGRESS/COMPLETED` written.
- Booking ↔ JobCard: `bookingId` sent from the workflow (Booking screen → Create Job Card); pickup request linked to the job.
- Delivery: request tied to a job (V61) with address + coordinates, rediscovery endpoint, trip completion creates the Delivery and marks the job `DELIVERED`, manual delivery guarded; Delivery screen restores from the backend.
- Map: delivery location selected with `LocationPickerScreen`.
- Journey: linked pickup trips no longer hide the job-card stage.
- Validation: see §37.

**2026-09-30 (earlier) — Media:** evidence + thumbnail only, on-device video burn-in, orientation-correct output (`V60`).

## 43. How to Maintain This Handbook

1. Read the relevant section before changing architecture.
2. Inspect the actual code before changing documented behaviour — if they disagree, the code wins and the handbook must be fixed.
3. Update this handbook in the same task as any architectural change.
4. Add or amend an ADR for every significant decision (status, alternatives, consequences, references).
5. Update the state-machine tables (§9) whenever a transition, writer or guard changes.
6. Update the API reference (§27) when a business endpoint, role or validation changes.
7. Add recurring problems to the debugging runbook (§39) and error table (§32).
8. Never document secrets — names of variables only, no values (including defaults found in property files).
9. Never document unimplemented behaviour as current; mark *Declared-only* / *Not implemented* explicitly.
10. Keep legacy behaviour labelled in §34 and record removal criteria.
11. *Added 17 Dec 2026:* label every new feature, endpoint and migration **Released / Built · final testing / Planned**; move items to Released only when they ship in a build.
12. Regenerate Appendix B from the controllers (method, path, `@PreAuthorize` roles resolved through constants; status = present in the last released commit) and Appendix A from the migration directory whenever they change — do not hand-edit them from memory.
13. Before overwriting this file or its PDF, copy the current version to `docs/history/GARAGEST_DEVELOPER_HANDBOOK_<version-date>.<ext>` (append `_b` if that name exists with different content).

---

# Part II — October–December 2026 additions

Every chapter states its status with the labels from *Status convention* (**Released** / **Built · final testing** / **Planned**). Endpoint paths are relative to `/api/v1`; the complete list with roles is Appendix B, migrations are Appendix A.

## 44. Identity, Accounts and Persona Switching

**Status:** sign-in, verification, multi-role accounts **Released**; typed sign-up, account setup screen and persona switcher for the new personas **Built · final testing**.

**Identity model.** One `users` row per person. A user may hold **several roles** (`RoleCode`) and several **garage memberships** (`garage_membership`, ACTIVE/PENDING); a multi-garage Owner sees every garage with an ACTIVE membership. `GarageScope` (`core/security/GarageScope.java`) is the single answer to "which garages may this caller see?": SUPER_ADMIN unrestricted; OWNER the principal's garage plus every ACTIVE membership; every other employee role only the principal's garage; a pure CUSTOMER has no staff scope. It trusts only the authenticated principal and the membership table, never the request. People/attendance use `StaffGarageScopeResolver` (validates `garageId` / `allGarages`; the platform-admin bypass is never used there).

**Sign-in and verification (Released).** `POST /auth/login` accepts username, e-mail or mobile as typed (`LoginIdentifierResolver`); JWT access ~1 h, refresh ~7 d. Mobile verification (`/auth/mobile/verify`, V77) and e-mail verification (`/account/email-verification/send|verify`, V88) record *which* value was proven, so changing it means "not verified". OTP challenges are server-controlled (V64): HMAC only, one live challenge per destination + purpose, `otp.expiry-minutes`, `otp.max-attempts`, resend cooldown and hourly cap. Login, OTP and registration are rate-limited (§58).

**Typed sign-up (Built · final testing).** `RegisterRequest.accountType` = `CUSTOMER` / `BUSINESS` / `STAFF` (`AuthServiceImpl`). CUSTOMER receives the CUSTOMER role atomically at registration; BUSINESS continues to garage registration; STAFF to "join garage" and then *pending approval* (`GET /garage-memberships/my?includePending=true`). In the app, `auth/domain/role_less_account_router.dart` routes a role-less account to `Routes.accountSetup` (`/onboarding/account`, `account_setup_screen.dart`), which replaced the deleted welcome screen.

**Personas (app).** `lib/app/persona/`: `Persona.fromRoleStrings` resolves the most-privileged persona first — SUPER_ADMIN → OWNER → CUSTOMER → MANAGER → SERVICE_ADVISOR → ACCOUNTANT → CASHIER → INVENTORY_MANAGER → TECHNICIAN → DRIVER; home routes come from `lib/app/routes/role_home_resolver.dart`. `PersonaRegistry` derives the persona and `Capability` set from the existing `Permissions` facade (composition, not replacement); `PersonaShell` hosts the role's home.

| Persona | Home route | Status |
|---|---|---|
| Customer | `/customer/home` (wrapped in `DefaultGarageBrandScope`) | Released (+ redesigned dashboard Built · final testing) |
| Owner | `/owner/home` — Pulse · Garages · Revenue · Pipeline · Settings | Released |
| Manager | `/employee/home` — Dashboard · Jobs · Customers · Vehicles + "+ Workflow" | Released |
| Service Advisor | `/advisor/home` — Today · Bookings · Job cards · Estimates · Customers (§52) | Built · final testing |
| Technician | `/technician/home` — My Work · Job Cards · Profile | Released (redesign Built · final testing) |
| Driver | `/driver/home` — Trips · History · Profile | Released |
| Accountant | `/accountant/home` — Today · Transactions · Invoices · Receivables · Reports (§51) | basic shell Released; portal Built · final testing |
| Cashier | `/cashier/home` — Dashboard · Pending · History · Settings | Released |
| Inventory Manager | `/inventory/home` — Overview · Items · Stock in · Reports · Settings | Released (v1); phases 1–3 Built · final testing |
| Super Admin | `/admin/master-data` — 8-section console (§56) | Overview/Garages Released; console Built · final testing |

Shells use `AdaptiveNavigationScaffold` (bottom bar on phones, navigation rail from 600 px when it fits; Owner/Manager/Customer moved to it in `af89eb2`).

**Persona switching.** `PersonaSwitcher` ("Working as … ▾") appears only for an employee who holds more than one persona and lists only assigned personas; it is not shown for OWNER or CUSTOMER accounts. Choosing a persona swaps the shell to that persona's existing home. It **does not call the backend, does not create a new session and grants nothing**: `Permissions` still reads the full assigned role set and the backend still authorises every call. A MANAGER + SERVICE_ADVISOR account lands on the Manager home and can switch.

**Rules.** Backend authorisation is authoritative (`@PreAuthorize` + service checks + `GarageScope`); persona and `Permissions` are presentation only. The app's `UserRole` enum still omits `SUPER_ADMIN`/`USER`; persona detection uses raw role strings. The employee bottom-nav tabs are still not role-filtered.

## 45. Garage Configuration: Time Zone, Logo, Brand Colours, Bank Account

**Status:** all **Released** (Oct 2026). Bank account is used as the masked payout target of test-mode settlement (§48, Built · final testing).

| Setting | Storage | API | Rules |
|---|---|---|---|
| **Time zone** | `garage.time_zone` (IANA id, nullable) — V76 | read through `GET /garages/{id}/branding` (`timeZone`) and platform garage detail | Used for garage-local dates (attendance work date, reports) and for displaying event times. When unset, the documented fallback **Asia/Kolkata** applies. There is **no API that sets it yet** (see §60). Stored timestamps are never rewritten. |
| **Logo** | `garage.logo_storage_key`, content type, `logo_updated_at` — V63 | `GET /garages/{id}/logo`, `POST /garages/{id}/logo` (OWNER) | Belongs to the garage, never to a user. Stored through the media storage abstraction (R2 or local disk), never a public URL; bytes served only through the authorised GET. Missing logo → GarageST default branding. |
| **Brand colours** | `brand_primary_color`, `brand_secondary_color` (`#RRGGBB`, upper-case, nullable), `branding_updated_at/_by` — V86 | `GET /garages/{id}/branding`, `PUT /garages/{id}/branding` (OWNER) | Validated in DB and service. App: `AppBrand` + `AppTheme.branded` + `GarageBrandScope`; anything invalid or missing falls back to the default theme. Customer-facing UI reads colours through `AppPalette.of(context)`, never `AppColors.primary` directly. Super Admin: view-only. |
| **Location** | garage address/coordinates | `PUT /garages/{id}/location` (OWNER) | Used by nearby-garage search, Emergency Assist coverage and the driver's return leg. |
| **Bank account** | `garage_bank_account` — V87 | `GET/PUT /garages/{garageId}/bank-account`, `POST …/retire` (class-level `hasRole('OWNER')`); Super Admin decrypt `GET /platform/garages/{id}/bank-account` | Registration only — it does not verify ownership and does not move money. Account number stored **encrypted (AES-GCM, key from `garagest.field-encryption.key`)**, only the last four digits in clear for masked display. At most one current account per garage (partial unique index); replacing retires the old row (history kept). `verification_status` starts `PENDING_VERIFICATION`; nothing marks it VERIFIED by default. Owner's **own password on every change** (step-up, rate-limited `bank-stepup-user`). Masked after saving; wording never implies verification or payouts. |

## 46. Notifications: Outbox, In-App History and FCM Push

**Status:** outbox, history, device tokens, push **Released** (V62, 1 Oct); inbox filters/grouping and customer rework wording **Built · final testing**; iOS/APNs delivery settings uncommitted (6–7 Nov).

**Pipeline.**

```
business transaction ─► NotificationEventPublisher ─► notification_outbox (event_key unique, same transaction)
NotificationOutboxWorker (own single-thread executor, idle when notifications.enabled=false)
  └─► NotificationOutboxProcessor: lockDueBatch … FOR UPDATE SKIP LOCKED
        ├─► NotificationRecipientResolver → one notification row per recipient (unique event_key + user_id)
        └─► notification_delivery per (notification, device_token) → FcmSender (FirebaseFcmSender | NoopFcmSender)
retry: attempt_count, next_attempt_at with back-off; stale locks released after notifications.worker.stale-lock-minutes
```

- **Tables (V62):** `device_token` (one row per FCM registration token = an install, unique token), `notification` (in-app history per recipient — the source of truth), `notification_outbox` (transactional outbox), `notification_delivery` (per-device push state).
- **Events:** 34 `NotificationEventType`s (booking, emergency, trip/handover, job card, inspection, estimate, repair task, job repair, QC, invoice, payment, delivery, close, chat), grouped into 13 `NotificationCategory`s: BOOKING, TRIP, JOB_CARD, INSPECTION, ESTIMATE, ASSIGNMENT, REPAIR, QUALITY_CHECK, INVOICE, PAYMENT, DELIVERY, CHAT, SYSTEM.
- **API:** `POST /notifications/devices`, `POST /notifications/devices/unregister`, `DELETE /notifications/devices/{id}`, `GET /notifications?page&size&category&unreadOnly`, `GET /notifications/unread-count`, `PATCH /notifications/{id}/read`, `PATCH /notifications/read-all`. `category` and `unreadOnly` are additive parameters (Built · final testing), applied server-side.
- **Configuration:** `notifications.enabled=${NOTIFICATIONS_ENABLED:false}`, `FIREBASE_CREDENTIALS_BASE64`, `notifications.worker.*` (delay, batch size, max attempts, back-off, stale lock). Off → no worker, `NoopFcmSender`; in-app history still works.
- **App:** `core/push/push_notification_service.dart` (FCM token registration), `local_notifier.dart`, `notification_destination_resolver.dart` (tap → screen), `Routes.notifications`, bell with unread badge. **Built · final testing:** category chips + unread-only filter (`notification/models/notification_filter.dart`), bursts grouped as `N updates on <job>` (`notification/state/notification_feed.dart`).
- **Customer wording (Built · final testing):** `CustomerNotificationContext` + `NotificationTemplateFactory` use customer-safe texts for rework: "Additional work identified", "Additional quality work in progress", "Final quality check", "Updated invoice available". Customers never receive QC remarks or staff names.

## 47. Chat: Idempotency and Read Cursor

**Status:** chat **Released** (V72, 11 Oct); read-cursor UI and thread redesign **Built · final testing**.

- **Scope:** one conversation per (scope type, scope id) — a booking or a job card (`POST /chat/conversations`, `/for-trip/{tripId}`, `/for-job-card-number/{n}`). **Participants are not stored:** they are resolved from the live booking / job card / trip / assignment relationships on every request, so a reassigned driver or technician loses access immediately and a newly assigned one gains it. Roles: CUSTOMER, OWNER, MANAGER, SERVICE_ADVISOR, DRIVER, TECHNICIAN (not Accountant/Cashier).
- **Idempotency:** `SendMessageRequest.clientMessageId` (≤ 64 chars, generated by the client) — resending after a dropped response returns the stored row (unique index on conversation + sender + client id). Messages are never edited or deleted.
- **Read cursor:** `chat_read_state` per user and conversation; `POST /chat/conversations/{id}/read {lastReadMessageId}` moves it; `ChatConversationResponse.lastReadMessageId` (additive field, Built · final testing) lets the app draw the **"N new messages"** divider.
- **App (Built · final testing):** `chat/state/chat_timeline.dart` builds day separators, sender runs, role tags and the unread divider; `chat/widgets/chat_thread_widgets.dart`; participant side panel on tablets. A new message raises `CHAT_MESSAGE_RECEIVED`.

## 48. Payments, Credit and Test-Mode Settlement

### 48.1 Payment ledger — Released (V67)

`invoice.payment_status` stays the canonical status; the `payment` table is the ledger of individual payments that produces it. Staff record full or partial payments (`POST /payments` — CASHIER, MANAGER, SERVICE_ADVISOR, OWNER, ACCOUNTANT) with `amount`, `method` (CASH, UPI, CARD, BANK_TRANSFER, UNSPECIFIED), `reference` and a client **`idempotencyKey`** (unique): a retried submission returns the existing payment. Reads: `GET /payments`, `/payments/summary`, `/payments/invoices`, `/payments/invoice/{invoiceId}`, `/payments/{id}`. Money is integer **paise** everywhere (`*_minor`); billed and collected amounts are never added together. **Built · final testing:** Owner *collections* (money received, kept separate from billed revenue) in the Pulse and Revenue tabs, using the same endpoints with `garageId` / `allGarages`.

> **Open issue (17 Dec 2026):** the older workflow endpoint `POST /workflow/{n}/payment` still allows the **CUSTOMER** role (`ServiceWorkflowController`, `@PreAuthorize("hasAnyRole('MANAGER', 'SERVICE_ADVISOR', 'OWNER', 'CUSTOMER')")`). After accepting the invoice, a customer can mark the whole balance PAID with no payment taken and move the job to READY_FOR_DELIVERY. Listed in §60 and `garagest_flutter/docs/qa/e2e-scenarios.md`.

### 48.2 Owner credit (pay-later) — Released (V81)

See §27N. Authorise/revoke: OWNER only (`Permissions.canAuthorizeCredit`; a Manager must never gain it). Read: OWNER, ACCOUNTANT, CASHIER. Credit unlocks READY_FOR_DELIVERY; it is *not* a credit note.

### 48.3 Test-mode platform settlement — Built · final testing (V89)

**Simulated settlement — no real money is transferred.** There is no payment gateway and no bank transfer.

- Off unless the server sets `GARAGEST_SETTLEMENT_MODE=SIMULATED` (default `DISABLED`); fee rate `GARAGEST_SETTLEMENT_FEE_RATE_BPS` (default **50 bps = 0.5 %**).
- One `platform_settlement` row per completed payment-ledger row: gross, platform fee and the garage's net payable, in paise. Fee = `gross × bps / 10000`, rounded half-up to a paisa (`SettlementFeeCalculator`). Example: **₹10,000 → ₹50 fee → ₹9,950 simulated payout.** Rows are created lazily when a settlement view is read (`syncFromPayments`).
- Statuses: `SETTLEMENT_READY` → `SIMULATED_TRANSFERRED`. `POST /platform/settlements/{id}/simulate-transfer` (SUPER_ADMIN) requires the administrator's **own password** (step-up), refuses an already-transferred settlement and a garage without a registered bank account, writes a `platform_payout` with a **masked** bank snapshot, and is audited without the account number.
- Views: Super Admin Finance (`GET /platform/settlements[/status|/summary]`), Owner "Payouts from GarageST" (`GET /owner/settlements[/summary]`; hidden when the module is off), Accountant (`GET /accountant/settlements[/status|/summary]`, read-only).

## 49. Inventory

**Status:** v1 (items, stock movements, summary, low stock — V68) **Released**; phases 1–3 (V90–V93) **Built · final testing**.

### 49.1 Data model

| Table | Purpose | Migration |
|---|---|---|
| `inventory_item` | Part per garage: part number (unique per garage), unit, reorder level, `quantity` (= **Available**), `in_progress_quantity`, `average_unit_cost_minor`, `barcode_value` / `barcode_enabled`, `photo_object_key` / `thumbnail_object_key` | V68, V90 |
| `inventory_stock_movement` | **Append-only ledger**: `STOCK_IN` / `STOCK_OUT` / `ADJUSTMENT` with signed delta; why (`reference_type` RECEIPT, JOB_USE, JOB_RETURN, WASTAGE, COUNT, MANUAL + `reference_id`) and `unit_cost_snapshot_minor` | V68, V91 |
| `inventory_idempotency_key` | One row per (garage, client key) so a retried stock write replays its first result | V91 |
| `inventory_supplier` | Suppliers (deactivated, never deleted) | V90 |
| `inventory_receipt`, `inventory_receipt_line` | Stock-in receipts: drafted, then posted exactly once | V92 |
| `inventory_job_usage` | Parts recorded on a job card, with status and the consuming invoice id | V93 |

### 49.2 Three stock levels (state machine)

```
Available (inventory_item.quantity, on the shelf)
   │  POST /inventory/job-usage            (record usage on a job card)
   ▼
In progress (in_progress_quantity, recorded on a job card, not yet invoiced)
   │  invoice generated → consumeForInvoice(jobCardId, invoiceId)   (exactly once per invoice)
   ▼
Consumed (tied to that invoice id)
   ▲  invoice cancelled → revertForInvoice → back to In progress   (exactly once)

Return before invoicing: POST /inventory/job-usage/{id}/return
   UNUSED  → back to Available
   DAMAGED → wastage (never back to Available; audited INVENTORY_PARTS_WASTED)
```

Roles: record/return/list — TECHNICIAN, MANAGER, SERVICE_ADVISOR, INVENTORY_MANAGER, OWNER (`InventoryRoles.USAGE`); `GET /inventory/job-usage/in-progress` — oversight roles; `GET /inventory/job-usage/outstanding` — usage roles. Usage cannot be recorded on a CANCELLED/CLOSED/DELIVERED job or once a live invoice exists.

### 49.3 Ledger invariants

1. **Single writer.** `InventoryStockLedger` is the only place shelf stock changes; it writes the ledger row, enforces the rule set below and keeps the average cost.
2. **Row locks, fixed order (deadlock-free):** job card row → usage rows → item rows in ascending id. Recording usage and invoice consumption both take the job-card lock first, so a part can never slip onto a job while its invoice is being generated.
3. **No negative stock:** with the item row locked, two requests for the last unit — one wins, one is refused.
4. **Idempotency:** stock writes (`POST /inventory/items/{id}/movements`, job usage, returns, receipt posting) accept an `Idempotency-Key` header; keys are unique per garage and replay the stored result.
5. **Append-only:** movements are never updated or deleted; corrections are new ADJUSTMENT rows.
6. **Consumption exactly once** per invoice, reversed exactly once on cancellation (§53.5).
7. **No stock mutation from a client-side action alone** — every change is a server call with garage scope.

### 49.4 Receipts and weighted-average cost

`POST /inventory/receipts` drafts; `POST /inventory/receipts/{id}/post` posts once: one `STOCK_IN` (reference RECEIPT) per line and the item's weighted-average cost is updated *before* the quantity increases: `newAvg = (available × oldAvg + qty × unitCost) / (available + qty)`, rounded half-up to the paisa; with no previous cost the received unit cost becomes the average (existing uncosted stock cannot be valued). Reports: `GET /inventory/reports/consumption?from&to` (by part and job, wastage) and `/inventory/reports/valuation` (stock value; items without cost counted separately; in-progress value); `GET /inventory/summary`. Owner/Manager **Inventory overview** (`Routes.inventoryOverview`) from the Owner Garages tab and the Manager dashboard.

### 49.5 Code 128 barcodes and label PDFs

- Optional per item: an item may be "No barcode · common use". Values are GarageST-generated, opaque, **`GST` + 7 random characters** from an unambiguous alphabet (e.g. `GST7K2M9PQ`), unique per garage, never a price, quantity or id. Generate/reissue/disable — INVENTORY_MANAGER (`POST|DELETE /inventory/items/{id}/barcode`, audited `INVENTORY_BARCODE_CHANGED`).
- `GET /inventory/items/{id}/barcode.png`; `GET /inventory/barcodes/{value}` resolves a scanned value **within the caller's garage only** (another garage's label → "not found").
- **Labels:** `GET /inventory/labels.pdf?itemIds=…&copies=…` (INVENTORY_MANAGER, OWNER, MANAGER) renders a single label or an A4 batch grid (barcode, value, name, part number, unit, garage code) with OpenPDF (`inventory/pdf/InventoryLabelRenderer.java`); the app shares it through the system share sheet (`label_print_sheet.dart`).
- **Scanner:** `Routes.inventoryScanner` (`/inventory/scan`) and an app-bar `ScanButton` on the Owner, Manager, Service Advisor, Technician, Inventory Manager, Accountant and Cashier homes; camera via `mobile_scanner ^7.5.1` (new direct dependency) or a typed code; actions offered by role; Accountant/Cashier read-only (`InventoryRoles.SCAN`).

### 49.6 Item photos (R2 photo store)

`POST|GET /inventory/items/{id}/photo` (upload: INVENTORY_MANAGER; view: lookup + scan roles). Multipart, validated, ~320 px thumbnail; `InventoryPhotoStore` writes to R2 when configured, otherwise local disk; only object keys are stored (`photo_object_key`, `thumbnail_object_key`).

**Role sets (`InventoryRoles`):** WRITE = INVENTORY_MANAGER · OVERSIGHT = + OWNER, MANAGER · LOOKUP = oversight + SERVICE_ADVISOR, TECHNICIAN · SCAN = lookup + ACCOUNTANT, CASHIER · USAGE = TECHNICIAN, MANAGER, SERVICE_ADVISOR, INVENTORY_MANAGER, OWNER · LABELS = INVENTORY_MANAGER, OWNER, MANAGER.

**Not mounted yet:** `inventory/widgets/job_parts_used_section.dart` ("Parts used" on a job card) and `outstanding_parts_dialog.dart` (warning before closing a job with in-progress parts) exist but no screen imports them. Estimate lines are not linked to inventory items; the estimate builder only *searches* inventory to prefill a line.

## 50. People (EMP): Attendance and Work Metrics

**Status:** **Built · final testing** (V94–V95). Owner staff management (approve/reject/remove) remains **Released**.

- **People overview** (`Routes.people`, `peopleEmployees`, `peopleEmployeeDetail`; from the Owner Garages tab and the Manager dashboard): headcount by role, working now, completed today, estimated vs elapsed hours per assignment. Unknown values show **"Not recorded"**, never 0; no rankings. Endpoints `GET /employees/summary`, `GET /employees`, `GET /employees/{userId}/work-summary?from&to`, `GET /employees/{userId}/active-work` — OWNER, MANAGER (class-level). Metrics are read from `job_assignment` and navigation trips; no new table.
- **Attendance** = presence, not productivity. `employee_attendance` (V94): one row per garage, employee and **work date in the garage's own time zone** (`GarageDays`, fallback Asia/Kolkata). Self check-in/out by any active member (`POST /attendance/check-in|check-out`, `GET /attendance/me/today`; source SELF) through the check-in card on the Manager, Service Advisor, Technician, Driver, Accountant, Cashier and Inventory Manager homes. OWNER/MANAGER: day view `GET /attendance` (range ≤ 92 days), correction `POST /attendance/{id}/correction` and "record missing day" `POST /attendance/record` — always with a reason (source MANAGER).
- **Audit:** `employee_attendance_event` (V95) is **append-only** (trigger refuses UPDATE/DELETE): CHECK_IN, CHECK_OUT, CORRECTION with actor, reason, before/after values.
- **Validation:** no double check-in/out ("You are already checked in."), no future dates or times, check-out not before check-in, shift ≤ 24 h, an absent day has no times.

## 51. Accountant Read-Only Portal (and Cashier)

**Status:** accountant shell **Released** (6 Oct); `/accountant/**` portal **Built · final testing** (no migration — V96 was reserved for it and never used).

- Tabs: **Today · Transactions · Invoices · Receivables · Reports** (`accountant/screens/accountant_{today,transactions,invoices,receivables,reports}_screen.dart`; the old `accountant_dashboard_screen.dart` was deleted).
- Endpoints (ACCOUNTANT, OWNER — `AccountantController.READ_ROLES`, all GET): `/accountant/today`, `/transactions`, `/invoices`, `/receivables`, `/receivables/invoices`, `/tax-summary`, `/collections/daily`, `/settlements`, `/settlements/status`, `/settlements/summary`.
- Rules: billed vs collected kept separate; **receivables ageing by days since issue** (invoices have no due date); **GST tax summary from invoice line snapshots only — never recalculated**; "today" uses the server's local date (same as `/payments/summary`); settlements are test mode (§48.3).
- The portal is read-only, but the Accountant role can still record payments (`POST /payments`, Released) and cancel an unpaid invoice with a reason (`POST /invoices/{id}/cancel`, Built · final testing — §53.5), and can read workflow events and invoice version history.
- **Cashier (Released):** pending invoices, record payment, payment history, credit overview (read). Built · final testing: check-in card and read-only scanner.

## 52. Service Advisor Persona

**Status:** persona/portal **Built · final testing**; the Service Advisor's workflow powers are **Released** (unchanged backend permissions).

- `Routes.serviceAdvisorHome` (`/advisor/home`, `service_advisor/screens/service_advisor_home_screen.dart`) — previously the advisor shared the Manager shell. Tabs: **Today · Bookings · Job cards · Estimates · Customers** (+ Workflow button); `/advisor/jobs`, `/advisor/bookings`, `/advisor/invoice-ready` (from Today).
- Queues are computed in the app (`service_advisor/models/advisor_queue.dart`) from existing `GET /jobcards?status=|stage=` and `GET /bookings/garage` — **no new endpoints**. Shared dashboard building blocks in `lib/personas/manager/` (`dashboard_sections.dart`, `advisor_dashboard.dart`).
- **Customer dossier** (Manager, SA): `customer/screens/customer_dossier_screen.dart` from the Customers list, all `CustomerResponse` fields via `GET /customers/{id}`.
- Revision actions (§53) are available to the advisor (MANAGER, SERVICE_ADVISOR, OWNER).

## 53. Job-Card Revisions

**Status:** **Built · final testing** (approved by the owner on 17 Dec 2026; migrations V97–V99). Before this, an approved estimate and a generated invoice could not be changed at all.

### 53.1 Estimate versions

`estimate.estimate_type` = **ORIGINAL** (every existing row) · **REVISION** (new version of a not-yet-approved estimate) · **SUPPLEMENTARY** (additional work after approval); `parent_estimate_id`, `revision_number`, `revision_reason`; new status **`SUPERSEDED`** (V97).

- One ORIGINAL per job (a second is refused).
- **Revision before approval:** `POST /workflow/{n}/request-estimate-revision` then `PUT /estimates/{id}` — the new REVISION copies every line; the previous version becomes `SUPERSEDED`.
- **Supplementary after approval:** `POST /estimates/{id}/supplementary` (MANAGER, SA, OWNER). The approved original is **never rewritten** (*"This estimate has already been approved and can no longer be changed."*). At most **one open supplementary per job** (`uk_estimate_one_open_supplementary`). While it is pending, QC pass and invoicing are blocked. The customer decides **line by line** on the same `/estimates/{id}/approve|reject` and selection endpoints — **separate consent**; approved lines become new repair tasks and send the job back to repair.
- Reads: `GET /estimates/job-card/{jobCardId}`, `GET /estimates/{id}/history`; `WorkflowResumeResponse.estimates` and `EstimateResponse.estimateType/parentEstimateId/revisionNumber/revisionReason/createdAt` are additive.

### 53.2 Named go-back actions

Backward job-card moves happen only through named actions (MANAGER, SA, OWNER — `JobRevisionController`); forward operations still refuse backward moves.

| Action | Endpoint | Allowed moves (`JobCardStatusValidator.ROLLBACK_TRANSITIONS`) |
|---|---|---|
| Request re-inspection | `POST /workflow/{n}/request-reinspection` | INSPECTION_COMPLETED, ESTIMATE_PENDING, WAITING_FOR_APPROVAL → INSPECTION_PENDING |
| Request estimate revision | `POST /workflow/{n}/request-estimate-revision` | WAITING_FOR_APPROVAL → ESTIMATE_PENDING |
| Return to repair | `POST /workflow/{n}/return-to-repair` | REPAIR_COMPLETED, QUALITY_CHECK, READY_FOR_INVOICE → REPAIR_PENDING |
| (invoice cancellation, §53.5) | `POST /invoices/{id}/cancel` | INVOICE_GENERATED → READY_FOR_INVOICE |
| Additional finding | `POST /jobcards/{jobCardId}/findings` | records a finding after inspection (no status move) |

### 53.3 Immutable workflow events

`job_card_workflow_event` (V97): actor, reason, from/to status, time; a DB trigger refuses UPDATE and DELETE. Actions (`WorkflowEventAction`): REINSPECTION_REQUESTED, RETURNED_TO_REPAIR, ESTIMATE_REVISION_REQUESTED, ADDITIONAL_FINDING_RECORDED, SUPPLEMENTARY_ESTIMATE_CREATED / _SENT / _APPROVED / _DECLINED, QC_PASSED, QC_FAILED, REWORK_ASSIGNED, INVOICE_CANCELLED. Read: `GET /workflow/{n}/events` (MANAGER, SA, OWNER, TECHNICIAN, ACCOUNTANT). Supplementary decisions are timestamped only here (the original approval time is not stored — §60).

### 53.4 QC attempts and rework

`quality_check` keeps the one *current* row per job (all existing callers unchanged); every pass/fail also appends an immutable **`quality_check_attempt`** (V98, append-only trigger); existing decided checks were back-filled as attempt 1. Read `GET /jobcards/{n}/quality-check/attempts`. After a QC fail the rework keeps the **original technician** by default (`RepairTaskReworkServiceImpl`, event REWORK_ASSIGNED). Fix: CANCELLED repair tasks no longer block "repair complete".

### 53.5 Invoice cancel / replace versions

- `POST /invoices/{id}/cancel` with `CancelInvoiceRequest.reason` — roles **MANAGER, SERVICE_ADVISOR, OWNER, ACCOUNTANT** (controller and service; the app's `Permissions.canCancelInvoice` uses the same list). The legacy `DELETE /invoices/{id}` (MANAGER, OWNER) follows the same rules.
- Only an **unpaid** invoice: refused if any payment exists, an active Owner credit exists, or the vehicle has been released. The cancelled invoice is kept unchanged (`cancel_reason`, `cancelled_at`, `cancelled_by_user_id`); the job returns to READY_FOR_INVOICE; inventory consumption is reverted (§49.2).
- The **replacement** invoice gets `version_number + 1` and `replaces_invoice_id`. Never two live invoices per estimate: the old UNIQUE(estimate_id) became the partial index `uk_invoice_one_live_per_estimate` over non-cancelled invoices (V99). This also fixes the old "a cancelled invoice cannot be regenerated" bug. Payment history stays with the invoice actually paid.
- `GET /invoices/job-card/{jobCardId}/history` (version chain) and **`GET /invoices/{id}/items`** — the invoice line snapshot (original kept lines + approved supplementary lines), used by `invoice/models/invoice_item.dart`.
- **Not supported:** correcting a paid invoice (no refund, no credit note).

### 53.6 App surface

`workflow/widgets/job_revision_actions.dart` (action sheet), `jobcard/widgets/job_card_revision_section.dart` (job card detail), `Routes.jobHistory` (`/job-card/history`, `job_history_screen.dart` + `job_history_timeline.dart`) merging workflow events, estimate history, QC attempts and invoice history. `JobRevisionService` is constructed by `WorkflowService` (not registered as a Provider — a small, recorded DI deviation).

## 54. Customer-Safe Progress Note

**Status:** **Built · final testing.**

`GET /customer/repair-tracking/{n}` gains an additive `progressNote` (`CustomerProgressNotes`), shown as **"Current update"** (`customer_portal/widgets/customer_progress_note_card.dart`). Codes and customer wording:

| Code | Title shown to the customer |
|---|---|
| `SUPPLEMENTARY_APPROVAL_REQUIRED` | "Additional work identified" (next step: "Additional approval required"; no additional work begins until approved) |
| `QUALITY_REWORK_IN_PROGRESS` | "Additional quality work in progress" |
| `FINAL_QUALITY_CHECK` | "Final quality check" |
| `QUALITY_CHECK_COMPLETED` | quality check completed |
| `INVOICE_UPDATED` | "Updated invoice available" (the earlier invoice is cancelled and replaced) |

Customers **never** see QC remarks or staff names. The customer estimate screen shows supplementary work as "Additional work" (`supplementary_estimate_context.dart`); the invoices screen shows the replacement as "Updated invoice available".

## 55. UI Redesign: Chat, Notifications, History, Estimate Builder

**Status:** **Built · final testing.** Specification: `garagest_flutter/docs/plans/ui-chat-notifications-history-estimate.md`.

| Area | What changed | Code |
|---|---|---|
| Chat | Day separators, "N new messages" divider from the read cursor, sender runs, role tags, iPad participant panel | `chat/state/chat_timeline.dart`, `chat/widgets/chat_thread_widgets.dart` |
| Notifications | Category chips and unread-only (server-side), bursts grouped `N updates on <job>` | `notification/models/notification_filter.dart`, `notification/state/notification_feed.dart`, `notification/widgets/notification_inbox_widgets.dart` |
| Job history | One timeline of workflow events, estimate versions, QC attempts, invoice versions | `workflow/screens/job_history_screen.dart`, `workflow/state/job_history_timeline.dart` |
| Estimate builder | Redesigned item entry; search garage inventory to prefill a part line (reference only) | `workflow/screens/estimate_item_screen.dart`, `workflow/widgets/estimate_builder_widgets.dart` |
| Shared | Relative feed times and document status labels | `feed_time.dart`, `document_status_labels.dart` |
| Other personas | Technician My Work queue + optional "Hours spent" (0–24, `CompleteJobRequest.actualHours`); driver trip board, GPS auto-arrival, trip panel; customer dashboard redesign; three-step handover UI | `technician/models/technician_work_queue.dart`, `repair/widgets/complete_repair_dialog.dart`, `navigation/state/*`, `handover/widgets/*` |

## 56. Super Admin Console

**Status:** Overview, Garages, garage detail, audited status change, unmasked view and bank decrypt **Released** (18–24 Oct, decision 27 Oct); 8-section console **Built · final testing** (app commit `af89eb2`); test-mode settlements in Finance **Built · final testing**.

- **Who:** the single SUPER_ADMIN, provisioned server-side by `PlatformAdminBootstrapRunner` (`GARAGEST_BOOTSTRAP_PLATFORM_ADMIN_*`, off by default). The role is **never taken from the client**; every `/platform/**` route is `hasRole('SUPER_ADMIN')`.
- **Sections** (`Routes.masterDataHome`, 1100 px frame, rail from 600 px): Overview (`GET /platform/overview`) · Garages (`GET /platform/garages[/{id}]`, `PUT /platform/garages/{id}/status` with reason + **admin's own password**) · Users (read-only, masked; `GET /users`) · Finance (invoice counts, payout readiness, test-mode settlements) · Review (catalogue/GST review queue) · Master data (parts, services, vehicle brands/models/variants, inspection templates) · Tax rules · Audit (`GET /platform/audit`, event-type filter).
- **Data exposure:** garage and owner data are shown **unmasked** to the platform admin (owner phone/e-mail, GSTIN, PAN). The full bank account number is decrypted **only on demand** (`GET /platform/garages/{id}/bank-account`) and every read is audited **without** the number. Owners and all other roles keep the masked view. Branding is view-only for the admin.

## 57. Time Handling (Timezone policy)

**Status:** backend policy **Released**; app `AppTime` UTC handling **Built · final testing**.

- **Backend:** event timestamps are offset-less `LocalDateTime` columns written in the server zone — the server (and the local JVM) runs in **UTC**, so they are UTC instants. Garage-local dates (attendance work date, "today" for garage reports) use the garage's IANA time zone (V76) with fallback `DisplayTime.DEFAULT_ZONE` = Asia/Kolkata (`employee/service/GarageDays.java`, `DisplayTime.resolveZone`). Final-report PDFs render in the garage zone.
- **App:** `lib/core/utils/app_time.dart` is the one place event timestamps become text. Offset-less server strings are parsed as **UTC** (`serverStorageZoneId`); strings with an offset or `Z` are honoured exactly; display uses the event/garage zone, default `Asia/Kolkata`, **never the device zone**. `timezone ^0.11.1` is a direct dependency.
- **Wall-clock values are not converted:** booking `scheduledAt`/`requestedAt`, receipt `receivedAt`, job-card media `capturedAt` (burned into the evidence footer).
- **Rules:** persist instants in UTC; render in the garage zone (or an explicitly chosen display zone); business-day reports use garage-local dates; never use device-local time as an authoritative workflow event time. The accountant's "today" currently uses the server's local date (UTC) — see §60.

## 58. Security Rules (December 2026)

These extend §7; they are rules, not suggestions.

1. **Backend is the authority.** `@PreAuthorize` + service-level checks + `GarageScope`. Persona, `Permissions` and hidden buttons are cosmetic. Several older endpoints have no annotation and rely on service checks (Appendix B marks them *auth (svc)*).
2. **SUPER_ADMIN is server-only:** provisioned by the bootstrap runner, never assigned from the client; `/platform/**` is `hasRole('SUPER_ADMIN')`; also allowed on the `/users` directory and catalogue/master-data writes.
3. **Password step-up** for sensitive changes: garage status change and simulated transfer (admin's own password), bank-account create/replace/retire (owner's own password). Step-up attempts are rate-limited (`admin-stepup-user`, `bank-stepup-user`: 5 per 15 min).
4. **Masking:** bank account number encrypted at rest (AES-GCM, `garagest.field-encryption.key`), last four digits only in every normal view; decrypt only for SUPER_ADMIN on demand, audited without the number; payouts store a masked snapshot.
5. **Rate limiting** (`core/ratelimit`, DB-backed shared buckets `rate_limit_bucket` V84, subject stored as SHA-256 only, self-pruning; `GARAGEST_RATE_LIMIT_ENABLED`, default on). Policies (limit / window): login-ip 30/5 min · login-identifier 10/15 min · otp-send-ip 20/h · otp-verify-ip 60/h · register-ip 10/h · places-user 120/min · nearby-user 120/min · booking-create-user 30/h · media-upload-user 600/h · admin-stepup-user 5/15 min · bank-stepup-user 5/15 min · emergency-ip 10/h · emergency-phone 5/h · emergency-create-phone 5/h · emergency-status-ip 60/10 min.
6. **Verification is server-side:** OTP challenges, mobile/e-mail verification, Emergency Assist eligibility and handover codes are decided by the server. Handover codes are re-derived (HMAC of a per-row nonce under `handover.code-secret`), never stored or logged in plaintext, bound to the trip and its leg.
7. **Garage scope on every resource:** `GarageScope` / `StaffGarageScopeResolver`; `garageId`/`allGarages` parameters are validated server-side; another garage's record is "not found".
8. **Role sets introduced 17 Dec:** inventory `InventoryRoles` (§49); revision actions MANAGER/SA/OWNER; invoice cancel MANAGER/SA/OWNER/ACCOUNTANT; accountant portal ACCOUNTANT/OWNER; employees and attendance administration OWNER/MANAGER; settlements SUPER_ADMIN (+ OWNER own; status readable by OWNER).
9. **Credit:** authorise/revoke OWNER only; a Manager must never gain it.
10. **Append-only records:** workflow events, QC attempts, attendance events (DB triggers), stock movements, payments, issued final reports, cancelled invoices.
11. **Never log** tokens, passwords, OTPs, handover codes or full bank numbers; no secrets in source (JWT, OTP hash and handover secrets have empty defaults in `application.properties`).
12. **Swagger/OpenAPI** is off unless `SWAGGER_ENABLED=true`.

## 59. Emergency Assist

**Status:** **Released** (backend 24 Oct, app 30 Oct; V85).

A roadside-assistance request raised **before login** by a customer whose mobile number is proven with an OTP. Dedicated table `emergency_assist_request` (not a booking): idempotent by client key + number, at most one live request per verified number (unique partial index), TTL `emergency.request-ttl-minutes`, coverage radius `emergency.coverage-radius-km`. Public routes (no Bearer token; `ApiClient` treats them as public): `POST /emergency/verify/send|confirm`, `POST /emergency/garages/search`, `POST /emergency/requests`, `GET /emergency/requests/{code}`, `POST /emergency/requests/{code}/cancel`; each is protected inside the service (OTP-verified contact, status token, rate limits, server-side eligibility). **The app never chooses a garage for a customer with a default garage.** App: `Routes.emergencyAssist`, `Routes.emergencyStatus`, reachable from the login screen.

Garage-side handling `GET /emergency/garage/requests`, `POST /emergency/garage/requests/{id}/accept|reject|complete` (OWNER, MANAGER, SA) exists in the backend but **no app screen calls it** (§60).

## 60. Known Issues and Open Risks (17 Dec 2026)

**Security / correctness**

| # | Issue | Where | Status |
|---|---|---|---|
| K1 | **Customer can mark their own invoice paid**: `POST /workflow/{n}/payment` allows CUSTOMER; after accepting the invoice it sets the whole balance PAID with no payment taken and moves the job to READY_FOR_DELIVERY. | `ServiceWorkflowController` (line ~194), `InvoiceServiceImpl.receivePayment` | open — fix belongs in the backend |
| K2 | `DELETE /jobcards/{id}` hard-deletes in any status; job status CANCELLED is never set. | `JobCardController` | open |
| K3 | Client-side role gating is not security; employee bottom-nav tabs are not role-filtered. | app | known |
| K4 | No automatic token refresh (`refreshAccessToken()` unused). | app `AuthService` | known, needs approval |

**Functional gaps**

| # | Gap |
|---|---|
| K5 | Garage time zone has no write API (column only); unset → Asia/Kolkata. |
| K6 | Accountant "today" uses the server's local date (UTC), not the garage zone. |
| K7 | No staff-side estimate or invoice detail route (only the customer detail screens). |
| K8 | Original estimate approval time is not stored (`EstimateResponse.createdAt` is not an approval time); supplementary decisions are timestamped only as workflow events. |
| K9 | No refund / credit note / paid-invoice correction; no payment gateway. `/invoices/{id}/credit` is pay-later, not a credit note. |
| K10 | Booking cancel does not cancel the pickup navigation request. |
| K11 | Inspection-template item create fails (`service_name` NOT NULL). |
| K12 | No driver decline/swap, no no-show/failed-handover status, no booking edit or booking idempotency, no technician hold (ON_HOLD unused), no reopen of CLOSED jobs, no warranty/comeback flow. |
| K13 | Garage-side Emergency Assist endpoints have no app UI. |
| K14 | Inventory "Parts used" job-card section and the outstanding-parts close warning are built but not mounted; no stock reservation at estimate approval; estimate lines not linked to inventory items. |
| K15 | GST: HSN/SAC and rates NOT_VERIFIED; 703-row catalogue import not run; consumables GST-inclusive is an unconfirmed decision. |
| K16 | Super Admin backlog: real fees/settlements/payouts beyond test mode, report export, SLA/turnaround telemetry, task timers, driver shift, slot availability (**Planned**). |

**Configuration / environment**

| # | Risk |
|---|---|
| K17 | Push is off unless `NOTIFICATIONS_ENABLED=true` + `FIREBASE_CREDENTIALS_BASE64`; locally only in-app history. iOS/APNs settings are uncommitted (6–7 Nov). |
| K18 | R2 not configured locally → job-card media upload refused (503 `MEDIA_STORAGE_NOT_CONFIGURED`); the web build cannot upload staff media. |
| K19 | Settlement is test mode only (no real money, no gateway, off by default). |
| K20 | iOS: release setup committed 17 Dec; physical-device validation not evidenced; App Store release pending. |

**Process**

| # | Risk |
|---|---|
| K21 | Nothing from 17 Dec is committed in the backend; 34 of 35 backend test files are untracked — until committed the repository's own test suite is one file. The app has two 17 Dec commits plus large uncommitted work. None of it is in a released build. |
| K22 | Migrations V89–V95 and V97–V99 are untracked files. Commit them together with their entities; never renumber, never create V96 out of order. |

---

# Appendices

## Appendix A. Migration Register V62–V99

Built on 17 Dec 2026 from the actual files in `src/main/resources/db/migration/` (each file read). **37 migrations exist in the range (V62–V95, V97–V99); V96 does not exist.** "Date" is the commit date for tracked files; V89–V99 are untracked files dated 17 Dec. Local verification: the Postgres.app (PostgreSQL 17.12) database's `flyway_schema_history` shows V62–V95 and V97–V99 applied successfully and no V96 row. Production history was not checked from this machine.

All migrations are additive and forward-only unless noted; new columns on existing tables are nullable or defaulted. Rollback = a new migration; never edit an applied one (§26).

### A.1 Notifications, chat and messaging

| Version | File | Date | Purpose | Status |
|---|---|---|---|---|
| V62 | `V62__create_notification_system.sql` | 2026-10-01 | `device_token`, `notification` (history, unique event_key + user), `notification_outbox` (unique event_key), `notification_delivery` (per device) | Released |
| V72 | `V72__create_chat.sql` | 2026-10-11 | `chat_conversation` (one per scope), `chat_message` (partial-unique client message id), `chat_read_state`; participants not stored | Released |

### A.2 Garage branding, identity assets and configuration

| Version | File | Date | Purpose | Status |
|---|---|---|---|---|
| V63 | `V63__add_garage_logo.sql` | 2026-10-03 | Garage logo storage key, content type, update time (nullable) | Released |
| V76 | `V76__garage_time_zone.sql` | 2026-10-13 | Optional IANA `garage.time_zone`; stored timestamps unchanged | Released |
| V83 | `V83__garage_authorization_assets.sql` | 2026-10-16 | Garage signature + stamp keys for the final invoice PDF | Released |
| V86 | `V86__garage_brand_colors.sql` | 2026-10-24 | `brand_primary_color`, `brand_secondary_color` (#RRGGBB) + audit columns | Released |
| V87 | `V87__garage_bank_account.sql` | 2026-10-24 | `garage_bank_account`: encrypted number, last four in clear, one current per garage, PENDING_VERIFICATION | Released |

### A.3 OTP, verification, handover security and rate limiting

| Version | File | Date | Purpose | Status |
|---|---|---|---|---|
| V64 | `V64__create_otp_challenge.sql` | 2026-10-05 | `otp_challenge` (HMAC only; one live per destination + purpose) | Released |
| V73 | `V73__handover_code_nonce.sql` | 2026-10-13 | Per-row nonce for stable re-derivable handover codes; retires duplicate PENDING rows; one pending per trip | Released |
| V77 | `V77__user_mobile_verification.sql` | 2026-10-13 | Verified mobile number + time on `users`; back-fill only where OTP history proves it | Released |
| V84 | `V84__rate_limit_bucket.sql` | 2026-10-24 | `rate_limit_bucket` shared fixed-window counters (hashed subject) | Released |
| V85 | `V85__emergency_assist.sql` | 2026-10-24 | `emergency_assist_request`; idempotent; one live per verified mobile | Released |
| V88 | `V88__user_email_verification.sql` | 2026-10-24 | Verified e-mail address + time on `users` | Released |

### A.4 Customers, trips, media and reports

| Version | File | Date | Purpose | Status |
|---|---|---|---|---|
| V65 | `V65__create_job_card_final_report.sql` | 2026-10-05 | `job_card_final_report` (owner/customer audiences, immutable versions, e-mail retry) | Released |
| V66 | `V66__create_customer_garage.sql` | 2026-10-05 | `customer_garage` relationship + default garage (My Garages) | Released |
| V71 | `V71__trip_media_idempotency.sql` | 2026-10-11 | Client upload id on `navigation_trip_media` (partial unique) | Released |
| V74 | `V74__trip_media_capture_metadata.sql` | 2026-10-13 | Capture-by name, capture-time source, GPS accuracy, address on trip media | Released |
| V75 | `V75__job_card_return_preference.sql` | 2026-10-13 | `job_card_return_preference` (collect vs driver delivery) | Released |
| V78 | `V78__final_report_privacy_withhold.sql` | 2026-10-16 | Withhold flag on final reports; existing OWNER reports withheld | Released |
| V79 | `V79__trip_media_customer_visibility.sql` | 2026-10-16 | Explicit `customer_visible` on trip media (back-filled for pickup/delivery) | Released |
| V80 | `V80__media_sequence_and_key_integrity.sql` | 2026-10-16 | Media sequence column, staging source key, `job_card_media_counter`, unique keys (D04) | Released |

### A.5 Payments, credit, tax and platform settlement

| Version | File | Date | Purpose | Status |
|---|---|---|---|---|
| V67 | `V67__create_payment.sql` | 2026-10-05 | `payment` ledger with unique idempotency key | Released |
| V69 | `V69__create_catalog_and_tax_snapshots.sql` | 2026-10-11 | Catalogue, effective-dated GST rules (no rates seeded), estimate-line provenance, invoice tax snapshots | Released |
| V70 | `V70__catalog_management_and_starter_items.sql` | 2026-10-11 | Catalogue management columns + unclassified starter item names (idempotent inserts) | Released |
| V81 | `V81__invoice_credit_authorization.sql` | 2026-10-16 | `invoice_credit_authorization`; one active per invoice | Released |
| V89 | `V89__platform_settlement_simulated.sql` | 2026-12-17 | `platform_settlement`, `platform_payout` (test mode, paise, masked bank snapshot) | Built · final testing |

### A.6 Quality and attribution

| Version | File | Date | Purpose | Status |
|---|---|---|---|---|
| V82 | `V82__quality_inspector_and_job_attribution.sql` | 2026-10-16 | QC inspector user id; job-card creator id/roles/name; estimate/invoice generated-by | Released |

### A.7 Inventory

| Version | File | Date | Purpose | Status |
|---|---|---|---|---|
| V68 | `V68__create_inventory.sql` | 2026-10-05 | `inventory_item` (unique part number per garage), `inventory_stock_movement` | Released |
| V90 | `V90__inventory_item_extensions_and_suppliers.sql` | 2026-12-17 | `inventory_supplier`; item barcode (unique per garage), photo keys, supplier, rack, category, average cost, selling price, `in_progress_quantity` | Built · final testing |
| V91 | `V91__inventory_movement_references_and_idempotency.sql` | 2026-12-17 | Movement `reference_type/id`, unit-cost snapshot; `inventory_idempotency_key` | Built · final testing |
| V92 | `V92__inventory_receipts.sql` | 2026-12-17 | `inventory_receipt`, `inventory_receipt_line` (draft → post once) | Built · final testing |
| V93 | `V93__inventory_job_usage.sql` | 2026-12-17 | `inventory_job_usage` (In progress → Consumed per invoice; returns; idempotency index) | Built · final testing |

### A.8 People (EMP)

| Version | File | Date | Purpose | Status |
|---|---|---|---|---|
| V94 | `V94__employee_attendance.sql` | 2026-12-17 | `employee_attendance` (one row per garage, employee, garage-local work date) | Built · final testing |
| V95 | `V95__employee_attendance_event.sql` | 2026-12-17 | `employee_attendance_event` append-only (trigger) | Built · final testing |
| **V96** | — | — | **Reserved, never created.** It was reserved for the accountant module "if essential" (app `docs/plans/inventory-emp-advisor-accountant.md`) and not needed. Flyway accepts the gap. Do **not** create a V96 later — it would be out of order on every database that already has V97–V99. | unused |

### A.9 Job-card revisions

| Version | File | Date | Purpose | Status |
|---|---|---|---|---|
| V97 | `V97__estimate_revisions_and_workflow_events.sql` | 2026-12-17 | Estimate type / parent / revision number / reason, one open supplementary per job; `job_card_workflow_event` immutable (trigger) | Built · final testing |
| V98 | `V98__quality_check_attempt.sql` | 2026-12-17 | `quality_check_attempt` append-only; existing decided checks back-filled as attempt 1 | Built · final testing |
| V99 | `V99__invoice_versions.sql` | 2026-12-17 | Drops UNIQUE(estimate_id) → partial `uk_invoice_one_live_per_estimate`; `version_number`, `replaces_invoice_id`, cancel reason/time/user | Built · final testing |

**Compatibility notes.** V77, V79, V80, V98 contain data back-fills (only where existing data proves the value); V73 retires duplicate PENDING handover rows; V99 replaces a unique constraint with a partial unique index — an older backend build still runs against the new schema but would not create replacement invoices. Everything else is purely additive.

## Appendix B. Endpoint Index

Generated on 17 Dec 2026 from the 66 `@RestController` classes in `src/main/java` (class-level `@RequestMapping` + method mappings; `@PreAuthorize` expressions resolved through their String constants, method-level first, else class-level). **399 handlers: 339 Released, 60 Built · final testing.** "Released" = the method + path exists in the last released backend commit `203684b` (28 Oct 2026); otherwise Built · final testing (17 Dec working tree). Paths are relative to `/api/v1` (except the public pages). Role abbreviations: SA = SERVICE_ADVISOR, IM = INVENTORY_MANAGER. *auth (svc)* = authenticated by `SecurityConfig`, with no `@PreAuthorize` — role, ownership and garage scope are checked in the service (read the service before assuming a role check). *public* = `permitAll` in `SecurityConfig` (each public route is still protected inside its service). No released endpoint changed its role set on 17 Dec except where Part II says so; additive query parameters and fields are listed in Part II.

### B.1 Authentication and identity

Status: **Released** · controllers: `AuthController`, `AccountEmailController`, `OtpController`, `UserController`, `MasterController`

| Method | Path | Roles | Status |
|---|---|---|---|
| POST | `/account/email-verification/send` | *auth (svc)* | Released |
| POST | `/account/email-verification/verify` | *auth (svc)* | Released |
| POST | `/auth/login` | *public* | Released |
| GET | `/auth/me` | *public* | Released |
| PUT | `/auth/me` | *public* | Released |
| POST | `/auth/logout` | *public* | Released |
| POST | `/auth/change-password` | *public* | Released |
| POST | `/auth/register` | *public* | Released |
| POST | `/auth/forgot-password` | *public* | Released |
| POST | `/auth/forgot-password/verify-otp` | *public* | Released |
| POST | `/auth/mobile/verify` | *public* | Released |
| POST | `/auth/reset-password` | *public* | Released |
| DELETE | `/auth/account` | *public* | Released |
| POST | `/auth/account-deletion-request` | *public* | Released |
| POST | `/auth/refresh` | *public* | Released |
| POST | `/users` | OWNER, SUPER_ADMIN | Released |
| GET | `/users/{id}` | OWNER, MANAGER, SUPER_ADMIN | Released |
| PUT | `/users/{id}` | *auth (svc)* | Released |
| DELETE | `/users/{id}` | OWNER, SUPER_ADMIN | Released |
| GET | `/users` | OWNER, MANAGER, SUPER_ADMIN | Released |
| GET | `/users/technicians` | *auth (svc)* | Released |
| GET | `/users/repair-employees` | *auth (svc)* | Released |
| GET | `/users/drivers` | *auth (svc)* | Released |
| GET | `/master/employee-roles` | *auth (svc)* | Released |
| POST | `/otp/send` | *public* | Released |

### B.2 Garage, membership, branding and bank account

Status: **Released** · controllers: `GarageController`, `GarageMembershipController`, `GarageAuthorizationAssetController`, `BankAccountController`

| Method | Path | Roles | Status |
|---|---|---|---|
| GET | `/garages/{garageId}/bank-account` | OWNER | Released |
| PUT | `/garages/{garageId}/bank-account` | OWNER | Released |
| POST | `/garages/{garageId}/bank-account/retire` | OWNER | Released |
| GET | `/garages/{garageId}/authorization` | OWNER | Released |
| POST | `/garages/{garageId}/authorization/combined` | OWNER | Released |
| POST | `/garages/{garageId}/authorization/signature` | OWNER | Released |
| POST | `/garages/{garageId}/authorization/stamp` | OWNER | Released |
| POST | `/garages` | *auth (svc)* | Released |
| GET | `/garages/{id}` | *auth (svc)* | Released |
| PUT | `/garages/{id}` | OWNER | Released |
| PUT | `/garages/{id}/location` | OWNER | Released |
| GET | `/garages/{id}/branding` | *auth (svc)* | Released |
| PUT | `/garages/{id}/branding` | OWNER | Released |
| GET | `/garages/{id}/logo` | *auth (svc)* | Released |
| POST | `/garages/{id}/logo` | OWNER | Released |
| DELETE | `/garages/{id}` | OWNER | Released |
| GET | `/garages` | *auth (svc)* | Released |
| GET | `/garages/nearby` | *auth (svc)* | Released |
| GET | `/garage-memberships/my` | *auth (svc)* | Released |
| POST | `/garage-memberships/join` | *auth (svc)* | Released |
| GET | `/garage-memberships/pending` | OWNER | Released |
| GET | `/garage-memberships/employees` | *auth (svc)* | Released |
| PUT | `/garage-memberships/{membershipId}/approve` | OWNER | Released |
| PUT | `/garage-memberships/{membershipId}/reject` | OWNER | Released |
| DELETE | `/garage-memberships/{membershipId}` | OWNER | Released |

### B.3 Customers, vehicles and bookings

Status: **Released** · controllers: `CustomerController`, `CustomerPortalController`, `VehicleController`, `BookingController`, `PlacesController`

| Method | Path | Roles | Status |
|---|---|---|---|
| POST | `/bookings` | *auth (svc)* | Released |
| POST | `/bookings/phone` | MANAGER, SA, OWNER | Released |
| GET | `/bookings/my` | *auth (svc)* | Released |
| GET | `/bookings/garage` | *auth (svc)* | Released |
| GET | `/bookings/{id}` | *auth (svc)* | Released |
| POST | `/bookings/{id}/confirm` | *auth (svc)* | Released |
| POST | `/bookings/{id}/reject` | *auth (svc)* | Released |
| POST | `/bookings/{id}/cancel` | *auth (svc)* | Released |
| POST | `/customers` | OWNER, MANAGER, SA | Released |
| GET | `/customers/{id}` | *auth (svc)* | Released |
| DELETE | `/customers/{id}` | OWNER, MANAGER | Released |
| PUT | `/customers/{id}` | OWNER, MANAGER, SA | Released |
| GET | `/customers/search` | *auth (svc)* | Released |
| GET | `/customers` | *auth (svc)* | Released |
| POST | `/customers/activate` | *auth (svc)* | Released |
| GET | `/customer/vehicle-journeys/active` | *auth (svc)* | Released |
| GET | `/customer/garages` | *auth (svc)* | Released |
| PUT | `/customer/garages/{garageId}/default` | *auth (svc)* | Released |
| GET | `/customer/profile` | *auth (svc)* | Released |
| PUT | `/customer/profile` | *auth (svc)* | Released |
| GET | `/customer/dashboard` | *auth (svc)* | Released |
| GET | `/customer/vehicles` | *auth (svc)* | Released |
| GET | `/customer/jobcards` | *auth (svc)* | Released |
| GET | `/customer/estimates` | *auth (svc)* | Released |
| GET | `/customer/invoices` | *auth (svc)* | Released |
| GET | `/customer/invoices/{invoiceId}` | *auth (svc)* | Released |
| GET | `/customer/repair-tracking/{jobCardNumber}` | *auth (svc)* | Released |
| GET | `/customer/estimates/{estimateId}` | *auth (svc)* | Released |
| GET | `/customer/jobcards/{jobCardNumber}/media` | *auth (svc)* | Released |
| GET | `/customer/jobcards/{jobCardNumber}/media/{mediaId}/content` | *auth (svc)* | Released |
| GET | `/customer/jobcards/{jobCardNumber}/media/{mediaId}/access` | *auth (svc)* | Released |
| GET | `/places/search` | *auth (svc)* | Released |
| GET | `/places/details` | *auth (svc)* | Released |
| PUT | `/vehicles/{id}/rc-verification` | MANAGER, SA, OWNER | Released |
| POST | `/vehicles` | *auth (svc)* | Released |
| GET | `/vehicles/{id}` | *auth (svc)* | Released |
| PUT | `/vehicles/{id}` | *auth (svc)* | Released |
| DELETE | `/vehicles/{id}` | *auth (svc)* | Released |
| GET | `/vehicles/search` | *auth (svc)* | Released |
| GET | `/vehicles` | *auth (svc)* | Released |

### B.4 Job cards and workflow

Status: **Released; 6 endpoints Built · final testing** · controllers: `ServiceWorkflowController`, `JobRevisionController`, `JobCardController`, `ComplaintController`, `DashboardController`

| Method | Path | Roles | Status |
|---|---|---|---|
| POST | `/jobcards/{jobCardId}/complaints` | *auth (svc)* | Released |
| GET | `/jobcards/{jobCardId}/complaints` | *auth (svc)* | Released |
| GET | `/complaints/{id}` | *auth (svc)* | Released |
| PUT | `/complaints/{id}` | *auth (svc)* | Released |
| DELETE | `/complaints/{id}` | *auth (svc)* | Released |
| GET | `/dashboard/summary` | *auth (svc)* | Released |
| GET | `/dashboard/recent-jobs` | *auth (svc)* | Released |
| GET | `/jobcards/{id}/view` | *auth (svc)* | Released |
| POST | `/jobcards` | *auth (svc)* | Released |
| GET | `/jobcards/{id}` | *auth (svc)* | Released |
| PUT | `/jobcards/{id}` | *auth (svc)* | Released |
| DELETE | `/jobcards/{id}` | *auth (svc)* | Released |
| GET | `/jobcards/search` | *auth (svc)* | Released |
| GET | `/jobcards` | *auth (svc)* | Released |
| PUT | `/jobcards/{jobCardNumber}/ready-for-delivery` | *auth (svc)* | Released |
| PUT | `/jobcards/{jobCardNumber}/close` | MANAGER, SA, OWNER | Released |
| POST | `/jobcards/{jobCardNumber}/inspection/start` | *auth (svc)* | Released |
| POST | `/jobcards/{jobCardNumber}/inspection/complete` | *auth (svc)* | Released |
| POST | `/jobcards/{jobCardNumber}/estimate/prepare` | *auth (svc)* | Released |
| POST | `/jobcards/{jobCardNumber}/estimate/approve` | *auth (svc)* | Released |
| POST | `/jobcards/{jobCardNumber}/repair/start` | *auth (svc)* | Released |
| POST | `/jobcards/{jobCardNumber}/quality-check` | MANAGER, SA, OWNER | Released |
| POST | `/jobcards/{jobCardNumber}/quality-check/pass` | MANAGER, SA, OWNER | Released |
| POST | `/jobcards/{jobCardNumber}/quality-check/fail` | MANAGER, SA, OWNER | Released |
| GET | `/jobcards/{jobCardNumber}/quality-check/attempts` | *auth (svc)* | **Built · final testing** |
| GET | `/jobcards/{jobCardNumber}/quality-check` | *auth (svc)* | Released |
| POST | `/jobcards/{jobCardId}/findings` | MANAGER, SA, OWNER | **Built · final testing** |
| POST | `/workflow/{jobCardNumber}/request-reinspection` | MANAGER, SA, OWNER | **Built · final testing** |
| POST | `/workflow/{jobCardNumber}/return-to-repair` | MANAGER, SA, OWNER | **Built · final testing** |
| POST | `/workflow/{jobCardNumber}/request-estimate-revision` | MANAGER, SA, OWNER | **Built · final testing** |
| GET | `/workflow/{jobCardNumber}/events` | MANAGER, SA, OWNER, TECHNICIAN, ACCOUNTANT | **Built · final testing** |
| POST | `/workflow/job` | *auth (svc)* | Released |
| POST | `/workflow/{jobCardNumber}/inspection/start` | *auth (svc)* | Released |
| POST | `/workflow/{jobCardNumber}/inspection/complete` | *auth (svc)* | Released |
| POST | `/workflow/{jobCardNumber}/estimate` | *auth (svc)* | Released |
| POST | `/workflow/{jobCardNumber}/estimate/approve` | *auth (svc)* | Released |
| POST | `/workflow/{jobCardNumber}/repair/start` | *auth (svc)* | Released |
| POST | `/workflow/{jobCardNumber}/repair/complete` | *auth (svc)* | Released |
| POST | `/workflow/{jobCardNumber}/quality-check` | MANAGER, SA, OWNER | Released |
| POST | `/workflow/{jobCardNumber}/delivery` | *auth (svc)* | Released |
| POST | `/workflow/{jobCardNumber}/close` | MANAGER, SA, OWNER | Released |
| POST | `/workflow/{jobCardNumber}/invoice` | MANAGER, SA, OWNER | Released |
| POST | `/workflow/{jobCardNumber}/invoice/accept` | CUSTOMER | Released |
| POST | `/workflow/{jobCardNumber}/payment` | MANAGER, SA, OWNER, CUSTOMER | Released |
| GET | `/workflow/{jobCardNumber}/repair-tasks` | *auth (svc)* | Released |
| GET | `/workflow/{jobCardNumber}/status` | *auth (svc)* | Released |
| GET | `/workflow/{jobCardNumber}/resume` | *auth (svc)* | Released |

### B.5 Inspection, repair and quality

Status: **Released** · controllers: `InspectionController`, `InspectionFindingController`, `RepairTaskController`, `JobAssignmentController`, `QualityInspectorController`

| Method | Path | Roles | Status |
|---|---|---|---|
| POST | `/complaints/{complaintId}/inspections` | *auth (svc)* | Released |
| GET | `/complaints/{complaintId}/inspections` | *auth (svc)* | Released |
| GET | `/inspections/{id}` | *auth (svc)* | Released |
| PUT | `/inspections/{id}` | *auth (svc)* | Released |
| DELETE | `/inspections/{id}` | *auth (svc)* | Released |
| POST | `/inspection-findings/jobcards/{jobCardId}` | *auth (svc)* | Released |
| POST | `/inspection-findings/jobcards/{jobCardId}/load` | *auth (svc)* | Released |
| GET | `/inspection-findings/jobcards/{jobCardId}` | *auth (svc)* | Released |
| GET | `/inspection-findings/{id}` | *auth (svc)* | Released |
| PUT | `/inspection-findings/{id}` | *auth (svc)* | Released |
| DELETE | `/inspection-findings/{id}` | *auth (svc)* | Released |
| POST | `/inspection-findings/recommendations` | *auth (svc)* | Released |
| POST | `/job-assignments` | MANAGER, SA, OWNER | Released |
| PUT | `/job-assignments/{id}/accept` | *auth (svc)* | Released |
| PUT | `/job-assignments/{id}/start` | *auth (svc)* | Released |
| PUT | `/job-assignments/{id}/complete` | *auth (svc)* | Released |
| PUT | `/job-assignments/{id}/reassign` | MANAGER, SA, OWNER | Released |
| GET | `/job-assignments/{id}` | *auth (svc)* | Released |
| GET | `/job-assignments/job-card/{jobCardId}` | *auth (svc)* | Released |
| GET | `/job-assignments/my` | *auth (svc)* | Released |
| GET | `/job-assignments/my/driver` | *auth (svc)* | Released |
| GET | `/quality-inspectors` | OWNER, MANAGER, SA, TECHNICIAN | Released |
| GET | `/repair-tasks/jobcards/{jobCardId}` | *auth (svc)* | Released |
| GET | `/repair-tasks/{id}` | *auth (svc)* | Released |
| PUT | `/repair-tasks/{id}/assign` | MANAGER, SA, OWNER | Released |
| PUT | `/repair-tasks/{id}/start` | *auth (svc)* | Released |
| PUT | `/repair-tasks/{id}/complete` | *auth (svc)* | Released |
| PUT | `/repair-tasks/{id}/priority` | MANAGER, SA, OWNER | Released |

### B.6 Estimates and approval

Status: **Released; 3 endpoints Built · final testing** · controllers: `EstimateController`, `EstimateItemController`

| Method | Path | Roles | Status |
|---|---|---|---|
| POST | `/estimates` | MANAGER, SA, OWNER | Released |
| GET | `/estimates/{id}` | *auth (svc)* | Released |
| GET | `/estimates` | *auth (svc)* | Released |
| PUT | `/estimates/{id}` | MANAGER, SA, OWNER | Released |
| DELETE | `/estimates/{id}` | MANAGER, SA, OWNER | Released |
| PUT | `/estimates/{id}/approve` | *auth (svc)* | Released |
| PUT | `/estimates/{id}/reject` | *auth (svc)* | Released |
| POST | `/estimates/{id}/supplementary` | MANAGER, SA, OWNER | **Built · final testing** |
| GET | `/estimates/{id}/history` | *auth (svc)* | **Built · final testing** |
| GET | `/estimates/job-card/{jobCardId}` | *auth (svc)* | **Built · final testing** |
| POST | `/estimates/{estimateId}/items` | MANAGER, SA, OWNER | Released |
| GET | `/estimates/{estimateId}/items` | *auth (svc)* | Released |
| GET | `/estimate-items/{id}` | *auth (svc)* | Released |
| GET | `/estimate-items` | *auth (svc)* | Released |
| PUT | `/estimate-items/{id}` | MANAGER, SA, OWNER | Released |
| PUT | `/estimate-items/{id}/selection` | *auth (svc)* | Released |
| PUT | `/complaints/{complaintId}/estimate-items/selection` | *auth (svc)* | Released |
| DELETE | `/estimate-items/{id}` | MANAGER, SA, OWNER | Released |

### B.7 Invoices, payments, credit and settlement

Status: **Released; 9 endpoints Built · final testing** · controllers: `InvoiceController`, `PaymentController`, `InvoiceCreditController`, `PlatformSettlementController`

| Method | Path | Roles | Status |
|---|---|---|---|
| POST | `/invoices/{invoiceId}/credit` | OWNER | Released |
| POST | `/invoices/{invoiceId}/credit/revoke` | OWNER | Released |
| GET | `/invoices/{invoiceId}/credit` | OWNER, ACCOUNTANT, CASHIER | Released |
| GET | `/credits/active` | OWNER, ACCOUNTANT, CASHIER | Released |
| POST | `/invoices` | MANAGER, SA, OWNER | Released |
| GET | `/invoices/{id}` | *auth (svc)* | Released |
| GET | `/invoices/{id}/items` | *auth (svc)* | **Built · final testing** |
| GET | `/invoices/{id}/pdf` | *auth (svc)* | Released |
| GET | `/invoices/search` | *auth (svc)* | Released |
| GET | `/invoices` | *auth (svc)* | Released |
| DELETE | `/invoices/{id}` | MANAGER, OWNER | Released |
| POST | `/invoices/{id}/cancel` | MANAGER, SA, OWNER, ACCOUNTANT | **Built · final testing** |
| GET | `/invoices/job-card/{jobCardId}/history` | *auth (svc)* | **Built · final testing** |
| POST | `/payments` | CASHIER, MANAGER, SA, OWNER, ACCOUNTANT | Released |
| GET | `/payments` | CASHIER, ACCOUNTANT, MANAGER, SA, OWNER | Released |
| GET | `/payments/summary` | CASHIER, ACCOUNTANT, MANAGER, SA, OWNER | Released |
| GET | `/payments/invoices` | CASHIER, ACCOUNTANT, MANAGER, SA, OWNER | Released |
| GET | `/payments/invoice/{invoiceId}` | *auth (svc)* | Released |
| GET | `/payments/{id}` | CASHIER, ACCOUNTANT, MANAGER, SA, OWNER | Released |
| GET | `/platform/settlements/status` | SUPER_ADMIN, OWNER | **Built · final testing** |
| GET | `/platform/settlements` | SUPER_ADMIN | **Built · final testing** |
| GET | `/platform/settlements/summary` | SUPER_ADMIN | **Built · final testing** |
| POST | `/platform/settlements/{id}/simulate-transfer` | SUPER_ADMIN | **Built · final testing** |
| GET | `/owner/settlements` | OWNER | **Built · final testing** |
| GET | `/owner/settlements/summary` | OWNER | **Built · final testing** |

### B.8 Inventory

Status: **Released; 22 endpoints Built · final testing** · controllers: `InventoryController`, `InventoryJobUsageController`, `InventoryReceiptController`, `InventorySupplierController`, `InventoryReportController`

| Method | Path | Roles | Status |
|---|---|---|---|
| POST | `/inventory/items` | IM | Released |
| PUT | `/inventory/items/{id}` | IM | Released |
| GET | `/inventory/items` | IM, OWNER, MANAGER, SA, TECHNICIAN | Released |
| GET | `/inventory/items/{id}` | IM, OWNER, MANAGER, SA, TECHNICIAN | Released |
| POST | `/inventory/items/{id}/movements` | IM | Released |
| GET | `/inventory/movements` | IM, OWNER, MANAGER | Released |
| GET | `/inventory/summary` | IM, OWNER, MANAGER | Released |
| POST | `/inventory/items/{id}/photo` | IM | **Built · final testing** |
| GET | `/inventory/items/{id}/photo` | IM, OWNER, MANAGER, SA, TECHNICIAN, ACCOUNTANT, CASHIER | **Built · final testing** |
| POST | `/inventory/items/{id}/barcode` | IM | **Built · final testing** |
| DELETE | `/inventory/items/{id}/barcode` | IM | **Built · final testing** |
| GET | `/inventory/items/{id}/barcode.png` | IM, OWNER, MANAGER, SA, TECHNICIAN, ACCOUNTANT, CASHIER | **Built · final testing** |
| GET | `/inventory/barcodes/{value}` | IM, OWNER, MANAGER, SA, TECHNICIAN, ACCOUNTANT, CASHIER | **Built · final testing** |
| GET | `/inventory/labels.pdf` | IM, OWNER, MANAGER | **Built · final testing** |
| POST | `/inventory/job-usage` | TECHNICIAN, MANAGER, SA, IM, OWNER | **Built · final testing** |
| POST | `/inventory/job-usage/{id}/return` | TECHNICIAN, MANAGER, SA, IM, OWNER | **Built · final testing** |
| GET | `/inventory/job-usage` | TECHNICIAN, MANAGER, SA, IM, OWNER | **Built · final testing** |
| GET | `/inventory/job-usage/in-progress` | IM, OWNER, MANAGER | **Built · final testing** |
| GET | `/inventory/job-usage/outstanding` | TECHNICIAN, MANAGER, SA, IM, OWNER | **Built · final testing** |
| POST | `/inventory/receipts` | IM | **Built · final testing** |
| POST | `/inventory/receipts/{id}/post` | IM | **Built · final testing** |
| GET | `/inventory/receipts` | IM, OWNER, MANAGER | **Built · final testing** |
| GET | `/inventory/receipts/{id}` | IM, OWNER, MANAGER | **Built · final testing** |
| GET | `/inventory/reports/consumption` | IM, OWNER, MANAGER | **Built · final testing** |
| GET | `/inventory/reports/valuation` | IM, OWNER, MANAGER | **Built · final testing** |
| GET | `/inventory/suppliers` | IM, OWNER, MANAGER | **Built · final testing** |
| GET | `/inventory/suppliers/{id}` | IM, OWNER, MANAGER | **Built · final testing** |
| POST | `/inventory/suppliers` | IM | **Built · final testing** |
| PUT | `/inventory/suppliers/{id}` | IM | **Built · final testing** |

### B.9 Notifications

Status: **Released** · controllers: `NotificationController`, `DeviceTokenController`

| Method | Path | Roles | Status |
|---|---|---|---|
| POST | `/notifications/devices` | *auth (svc)* | Released |
| POST | `/notifications/devices/unregister` | *auth (svc)* | Released |
| DELETE | `/notifications/devices/{id}` | *auth (svc)* | Released |
| GET | `/notifications` | *auth (svc)* | Released |
| GET | `/notifications/unread-count` | *auth (svc)* | Released |
| PATCH | `/notifications/{id}/read` | *auth (svc)* | Released |
| PATCH | `/notifications/read-all` | *auth (svc)* | Released |

### B.10 Chat

Status: **Released** · controllers: `ChatController`

| Method | Path | Roles | Status |
|---|---|---|---|
| POST | `/chat/conversations` | CUSTOMER, OWNER, MANAGER, SA, DRIVER, TECHNICIAN | Released |
| POST | `/chat/conversations/for-trip/{tripId}` | CUSTOMER, OWNER, MANAGER, SA, DRIVER, TECHNICIAN | Released |
| POST | `/chat/conversations/for-job-card-number/{jobCardNumber}` | CUSTOMER, OWNER, MANAGER, SA, DRIVER, TECHNICIAN | Released |
| GET | `/chat/conversations/{id}` | CUSTOMER, OWNER, MANAGER, SA, DRIVER, TECHNICIAN | Released |
| GET | `/chat/conversations/{id}/messages` | CUSTOMER, OWNER, MANAGER, SA, DRIVER, TECHNICIAN | Released |
| POST | `/chat/conversations/{id}/messages` | CUSTOMER, OWNER, MANAGER, SA, DRIVER, TECHNICIAN | Released |
| POST | `/chat/conversations/{id}/read` | CUSTOMER, OWNER, MANAGER, SA, DRIVER, TECHNICIAN | Released |

### B.11 Media and final reports

Status: **Released** · controllers: `MediaController`, `MediaAccessController`, `FinalReportController`, `GoogleDriveOAuthController`

| Method | Path | Roles | Status |
|---|---|---|---|
| GET | `/job-cards/{jobCardId}/final-report` | *auth (svc)* | Released |
| GET | `/job-cards/{jobCardId}/final-report/customer` | *auth (svc)* | Released |
| GET | `/job-cards/{jobCardId}/final-report/owner` | *auth (svc)* | Released |
| POST | `/job-cards/{jobCardId}/final-report/regenerate` | *auth (svc)* | Released |
| GET | `/media/google/authorize` | *public* | Released |
| GET | `/media/google/callback` | *public* | Released |
| GET | `/media/google/test` | *auth (svc)* | Released |
| GET | `/media/google/test/create-folder` | *auth (svc)* | Released |
| GET | `/media/google/test/create-job-card-structure` | *auth (svc)* | Released |
| POST | `/media/{mediaId}/complete` | MANAGER, SA, TECHNICIAN, OWNER | Released |
| GET | `/media/{mediaId}/access` | MANAGER, SA, TECHNICIAN, OWNER | Released |
| DELETE | `/media/{mediaId}` | MANAGER, SA, OWNER | Released |
| POST | `/job-cards/{jobCardId}/media` | MANAGER, SA, TECHNICIAN, OWNER | Released |
| POST | `/job-cards/{jobCardId}/media/upload-intent` | MANAGER, SA, TECHNICIAN, OWNER | Released |
| GET | `/job-cards/{jobCardId}/media` | MANAGER, SA, TECHNICIAN, OWNER | Released |
| GET | `/job-cards/{jobCardId}/media/{mediaId}/content` | MANAGER, SA, TECHNICIAN, OWNER | Released |
| PUT | `/job-cards/{jobCardId}/media/{mediaId}/visibility` | MANAGER, SA, OWNER | Released |

### B.12 Navigation, trips, handover and delivery

Status: **Released** · controllers: `NavigationRequestController`, `NavigationTripController`, `NavigationTripMediaController`, `NavigationRouteController`, `JobCardTripEvidenceController`, `HandoverController`, `DeliveryController`, `ReturnPreferenceController`

| Method | Path | Roles | Status |
|---|---|---|---|
| POST | `/deliveries` | MANAGER, SA, OWNER | Released |
| GET | `/deliveries/{id}` | *auth (svc)* | Released |
| GET | `/deliveries` | *auth (svc)* | Released |
| PUT | `/deliveries/{id}` | *auth (svc)* | Released |
| DELETE | `/deliveries/{id}` | *auth (svc)* | Released |
| GET | `/job-cards/{jobCardId}/return-preference` | *auth (svc)* | Released |
| PUT | `/job-cards/{jobCardId}/return-preference` | *auth (svc)* | Released |
| GET | `/customer/jobcards/{jobCardNumber}/return-preference` | *auth (svc)* | Released |
| PUT | `/customer/jobcards/{jobCardNumber}/return-preference` | *auth (svc)* | Released |
| GET | `/navigation/trips/{tripId}/handover/code` | *auth (svc)* | Released |
| POST | `/navigation/trips/{tripId}/handover/code/renew` | *auth (svc)* | Released |
| POST | `/navigation/trips/{tripId}/handover/verify` | *auth (svc)* | Released |
| GET | `/navigation/trips/{tripId}/handover/status` | *auth (svc)* | Released |
| POST | `/navigation/trips/{tripId}/handover/evidence-viewed` | *auth (svc)* | Released |
| GET | `/navigation/job-cards/{jobCardId}/evidence` | *auth (svc)* | Released |
| POST | `/navigation/requests` | *auth (svc)* | Released |
| PUT | `/navigation/requests/{requestId}/schedule` | *auth (svc)* | Released |
| GET | `/navigation/requests/{requestId}` | *auth (svc)* | Released |
| GET | `/navigation/requests/customer/{customerId}` | *auth (svc)* | Released |
| GET | `/navigation/requests/garage/{garageId}` | *auth (svc)* | Released |
| GET | `/navigation/requests/job-card/{jobCardId}/delivery` | *auth (svc)* | Released |
| GET | `/navigation/requests/{requestId}/trip` | *auth (svc)* | Released |
| POST | `/navigation/routes` | *auth (svc)* | Released |
| POST | `/navigation/trips` | *auth (svc)* | Released |
| GET | `/navigation/trips/{tripId}` | *auth (svc)* | Released |
| GET | `/navigation/trips/{tripId}/location` | *auth (svc)* | Released |
| GET | `/navigation/trips/garage/{garageId}/fleet` | *auth (svc)* | Released |
| GET | `/navigation/trips/garage/{garageId}/drivers` | *auth (svc)* | Released |
| GET | `/navigation/trips/driver/{driverId}` | *auth (svc)* | Released |
| GET | `/navigation/trips/driver/{driverId}/history` | *auth (svc)* | Released |
| POST | `/navigation/trips/{tripId}/accept` | *auth (svc)* | Released |
| POST | `/navigation/trips/{tripId}/start` | *auth (svc)* | Released |
| POST | `/navigation/trips/{tripId}/arrive` | *auth (svc)* | Released |
| POST | `/navigation/trips/{tripId}/continue` | *auth (svc)* | Released |
| POST | `/navigation/trips/{tripId}/complete` | *auth (svc)* | Released |
| POST | `/navigation/trips/{tripId}/media` | *auth (svc)* | Released |
| GET | `/navigation/trips/{tripId}/media` | *auth (svc)* | Released |
| GET | `/navigation/trips/{tripId}/media/{stage}` | *auth (svc)* | Released |
| GET | `/navigation/trips/{tripId}/media/{mediaId}/content` | *auth (svc)* | Released |

### B.13 People (EMP): employees and attendance

Status: **Built · final testing** · controllers: `EmployeeController`, `AttendanceController`

| Method | Path | Roles | Status |
|---|---|---|---|
| POST | `/attendance/check-in` | any authenticated | **Built · final testing** |
| POST | `/attendance/check-out` | any authenticated | **Built · final testing** |
| GET | `/attendance/me/today` | any authenticated | **Built · final testing** |
| GET | `/attendance` | OWNER, MANAGER | **Built · final testing** |
| POST | `/attendance/{id}/correction` | OWNER, MANAGER | **Built · final testing** |
| POST | `/attendance/record` | OWNER, MANAGER | **Built · final testing** |
| GET | `/employees/summary` | OWNER, MANAGER | **Built · final testing** |
| GET | `/employees` | OWNER, MANAGER | **Built · final testing** |
| GET | `/employees/{userId}/work-summary` | OWNER, MANAGER | **Built · final testing** |
| GET | `/employees/{userId}/active-work` | OWNER, MANAGER | **Built · final testing** |

### B.14 Accountant

Status: **Built · final testing** · controllers: `AccountantController`

| Method | Path | Roles | Status |
|---|---|---|---|
| GET | `/accountant/today` | ACCOUNTANT, OWNER | **Built · final testing** |
| GET | `/accountant/receivables` | ACCOUNTANT, OWNER | **Built · final testing** |
| GET | `/accountant/receivables/invoices` | ACCOUNTANT, OWNER | **Built · final testing** |
| GET | `/accountant/tax-summary` | ACCOUNTANT, OWNER | **Built · final testing** |
| GET | `/accountant/collections/daily` | ACCOUNTANT, OWNER | **Built · final testing** |
| GET | `/accountant/transactions` | ACCOUNTANT, OWNER | **Built · final testing** |
| GET | `/accountant/invoices` | ACCOUNTANT, OWNER | **Built · final testing** |
| GET | `/accountant/settlements/status` | ACCOUNTANT, OWNER | **Built · final testing** |
| GET | `/accountant/settlements` | ACCOUNTANT, OWNER | **Built · final testing** |
| GET | `/accountant/settlements/summary` | ACCOUNTANT, OWNER | **Built · final testing** |

### B.15 Owner

Status: **Released** · controllers: `OwnerDashboardController`

| Method | Path | Roles | Status |
|---|---|---|---|
| GET | `/owner/dashboard/summary` | *auth (svc)* | Released |

### B.16 Super Admin (platform) and audit

Status: **Released** · controllers: `PlatformAdminController`, `AuditController`

| Method | Path | Roles | Status |
|---|---|---|---|
| GET | `/audit/events` | *auth (svc)* | Released |
| GET | `/platform/overview` | SUPER_ADMIN | Released |
| GET | `/platform/garages/{id}` | SUPER_ADMIN | Released |
| PUT | `/platform/garages/{id}/status` | SUPER_ADMIN | Released |
| GET | `/platform/garages` | SUPER_ADMIN | Released |
| GET | `/platform/audit` | SUPER_ADMIN | Released |
| GET | `/platform/garages/{id}/bank-account` | SUPER_ADMIN | Released |

### B.17 Master data and tax

Status: **Released** · controllers: `CatalogController`, `TaxPolicyStatusController`, `BrandController`, `ModelController`, `VariantController`, `InspectionMasterController`, `InspectionMasterItemController`

| Method | Path | Roles | Status |
|---|---|---|---|
| GET | `/catalog/items` | SUPER_ADMIN, OWNER, MANAGER, SA, TECHNICIAN, IM | Released |
| POST | `/catalog/items` | SUPER_ADMIN | Released |
| PUT | `/catalog/items/{id}` | SUPER_ADMIN | Released |
| GET | `/catalog/items/{id}` | SUPER_ADMIN, OWNER, MANAGER, SA, TECHNICIAN, IM | Released |
| GET | `/catalog/admin/items` | SUPER_ADMIN | Released |
| PATCH | `/catalog/items/{id}/active` | SUPER_ADMIN | Released |
| POST | `/catalog/items/{id}/classification` | SUPER_ADMIN | Released |
| PATCH | `/catalog/tax-rules/{id}` | SUPER_ADMIN | Released |
| POST | `/catalog/import` | SUPER_ADMIN | Released |
| GET | `/catalog/tax-rules` | SUPER_ADMIN | Released |
| POST | `/catalog/tax-rules` | SUPER_ADMIN | Released |
| GET | `/catalog/review/estimate-items` | SUPER_ADMIN | Released |
| POST | `/catalog/review/estimate-items/{id}/link` | SUPER_ADMIN | Released |
| POST | `/catalog/review/estimate-items/{id}/promote` | SUPER_ADMIN | Released |
| POST | `/catalog/review/estimates/{estimateId}/items/{estimateItemId}/classification-correction` | SUPER_ADMIN | Released |
| GET | `/catalog/tax-policy` | SUPER_ADMIN, OWNER | Released |
| POST | `/inspection-master` | SUPER_ADMIN | Released |
| GET | `/inspection-master/{id}` | *auth (svc)* | Released |
| GET | `/inspection-master` | *auth (svc)* | Released |
| PUT | `/inspection-master/{id}` | SUPER_ADMIN | Released |
| DELETE | `/inspection-master/{id}` | SUPER_ADMIN | Released |
| GET | `/inspection-master/search` | *auth (svc)* | Released |
| POST | `/inspection-master/{masterId}/items` | SUPER_ADMIN | Released |
| GET | `/inspection-master/{masterId}/items` | *auth (svc)* | Released |
| GET | `/inspection-master/items/{id}` | *auth (svc)* | Released |
| PUT | `/inspection-master/items/{id}` | SUPER_ADMIN | Released |
| DELETE | `/inspection-master/items/{id}` | SUPER_ADMIN | Released |
| POST | `/vehicle-master/brands` | SUPER_ADMIN | Released |
| GET | `/vehicle-master/brands` | *auth (svc)* | Released |
| GET | `/vehicle-master/brands/{id}` | *auth (svc)* | Released |
| PUT | `/vehicle-master/brands/{id}` | SUPER_ADMIN | Released |
| DELETE | `/vehicle-master/brands/{id}` | SUPER_ADMIN | Released |
| GET | `/vehicle-master/brands/dropdown` | *auth (svc)* | Released |
| POST | `/vehicle-master/models` | SUPER_ADMIN | Released |
| GET | `/vehicle-master/models/brand/{brandId}` | *auth (svc)* | Released |
| GET | `/vehicle-master/models/{id}` | *auth (svc)* | Released |
| PUT | `/vehicle-master/models/{id}` | SUPER_ADMIN | Released |
| DELETE | `/vehicle-master/models/{id}` | SUPER_ADMIN | Released |
| GET | `/vehicle-master/models/dropdown/brand/{brandId}` | *auth (svc)* | Released |
| POST | `/vehicle-master/variants` | SUPER_ADMIN | Released |
| GET | `/vehicle-master/variants/model/{modelId}` | *auth (svc)* | Released |
| GET | `/vehicle-master/variants/{id}` | *auth (svc)* | Released |
| PUT | `/vehicle-master/variants/{id}` | SUPER_ADMIN | Released |
| DELETE | `/vehicle-master/variants/{id}` | SUPER_ADMIN | Released |
| GET | `/vehicle-master/variants/dropdown/model/{modelId}` | *auth (svc)* | Released |
| GET | `/vehicle-master/variants/{modelId}/variants/{variantId}/fuel-types/{fuelType}/transmissions` | *auth (svc)* | Released |
| GET | `/vehicle-master/variants/metadata` | *auth (svc)* | Released |
| GET | `/vehicle-master/variants/{modelId}/variants/{variantId}/fuel-types` | *auth (svc)* | Released |
| GET | `/vehicle-master/variants/fuel-types/all` | *auth (svc)* | Released |
| GET | `/vehicle-master/variants/transmissions/all` | *auth (svc)* | Released |

### B.18 Emergency Assist

Status: **Released** · controllers: `EmergencyAssistController`

| Method | Path | Roles | Status |
|---|---|---|---|
| POST | `/emergency/verify/send` | *public* | Released |
| POST | `/emergency/verify/confirm` | *public* | Released |
| POST | `/emergency/garages/search` | *public* | Released |
| POST | `/emergency/requests` | *public* | Released |
| GET | `/emergency/requests/{requestCode}` | *public* | Released |
| POST | `/emergency/requests/{requestCode}/cancel` | *public* | Released |
| GET | `/emergency/garage/requests` | OWNER, MANAGER, SA | Released |
| POST | `/emergency/garage/requests/{id}/accept` | OWNER, MANAGER, SA | Released |
| POST | `/emergency/garage/requests/{id}/reject` | OWNER, MANAGER, SA | Released |
| POST | `/emergency/garage/requests/{id}/complete` | OWNER, MANAGER, SA | Released |

### B.19 Health and public pages

Status: **Released** · controllers: `HealthController`, `PublicPageController`

| Method | Path | Roles | Status |
|---|---|---|---|
| GET | `/` | *public* | Released |
| GET | `/delete-account` | *public* | Released |
| GET | `/privacy-policy` | *public* | Released |
| GET | `/health` | *public* | Released |

