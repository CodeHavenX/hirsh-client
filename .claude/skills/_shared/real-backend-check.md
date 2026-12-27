# Real-Backend Integration Tests (when applicable)

`ktor-client-mock`-based tests in `commonTest`/`desktopTest` only verify against
*assumptions* — the mock's fixtures, or the in-memory fakes wired in
`di/AppModule.kt`. They can't catch a gap between what we assumed the real HISS
backend does and what it actually does. This fragment covers persisted tests
that talk to a real, separately-running instance of that backend (a separate
repo — see `network/ApiConfig.kt`'s doc comment) — both the network-layer tests
below and the full UI e2e suite
(`composeApp/src/desktopIntegrationTest/kotlin/com/cramsan/hirsh/e2e/`), which
already logs in against that real backend (HISS-611) rather than a fixture.

**Why this exists**: HISS-604's `installApiErrorValidator` had full
`ktor-client-mock` coverage, including a 401 case — every fixture just happened
to send *some* JSON body (`{}` at minimum). The real backend's default Spring
Security 401 response sends `Content-Length: 0`, no body at all, which silently
mis-mapped to `ApiError.Unknown` instead of `ApiError.Unauthorized`. Every
mock-based test passed the whole time. Only pointing the actual production
`HttpClient` config at the actual running backend surfaced it.

These live under `composeApp/src/desktopIntegrationTest/kotlin/` (its own
compilation, separate from `desktopTest` — see the comment above
`desktopTarget.compilations.create("integrationTest")` in
`composeApp/build.gradle.kts`) and run via:

```bash
scripts/live-tests.sh                              # all of them
scripts/live-tests.sh --tests "*<ClassName>"       # only some
```

The script starts a clean backend and database for the run and removes them after it. Don't point
these tests at a backend someone is using: they create patients, stays and accounts in it. If the
script can't run here (no Docker, or no backend repository), the Gradle task it calls,
`:composeApp:desktopIntegrationTest`, runs against `E2E_SERVER_URL`.

Deliberately **not** part of `verifyLocal`/`verifyCi` — depends on a separately
running backend that isn't guaranteed to exist on every machine (a real
display too, for the e2e half), so it stays out of the fast local/CI gate.
CI runs it as its own dedicated step instead (see `.github/workflows/ci.yml`).
Only Tier 1 tests (`network/*RealBackendTest.kt`) skip gracefully via a
reachability guard when the backend isn't up (Step 2 below) — the e2e suite
does not, and fails loudly instead; keep that in mind when running this task
without a backend/display handy.

---

## Step 0 — Which tier applies to this feature?

This isn't limited to diffs that literally touch `network/`. For whatever
feature/repository the ticket actually changes, check that repository's
binding in `di/AppModule.kt`:

```bash
grep -n "bind <Feature>Repository::class" composeApp/src/commonMain/kotlin/com/cramsan/hirsh/di/AppModule.kt
```

- **Bound to a `Fake*`/`InMemory*` implementation** (none as of HCEM-79,
  which moved `ClinicalNoteRepository` onto `KtorClinicalNoteRepository`): **Tier 1
  only, and only if the diff itself touches `network/`** (HttpClient config,
  plugins, error/response mapping). A UI E2E test against this feature would
  drive the UI against the fake and never touch the real backend at all —
  don't write one and call it a real-backend check. If the diff doesn't touch
  `network/` either, this fragment doesn't apply — note in the report that the
  feature's repository is still Fake/InMemory, so real-backend coverage isn't
  possible yet (name which ticket, if any, is tracked to migrate it — e.g.
  HISS-622 for `PatientRepository`).
- **Bound to a real, HTTP-backed implementation** (today: every repository —
  the last one, `ClinicalNoteRepository`, since HCEM-79): **Tier 2 applies** — add or extend
  a scenario in the existing e2e suite, not just a network-layer test, since
  the whole point of that repository existing is that the UI now genuinely
  depends on the backend.

---

## Tier 1 — Network-layer tests

### Step 1 — Get a real backend

`scripts/live-tests.sh` provides one. If it can't run in this environment, mark this **NEEDS MANUAL
VERIFICATION** in the report rather than claiming it ran: without a backend these tests skip.

### Step 2 — Add or extend a persisted test

Follow `network/ApiErrorValidatorRealBackendTest.kt` as the reference shape:

- A JUnit4 `@Before` that checks `TEST_SERVER` is reachable (any HTTP response counts) and calls
  `org.junit.Assume.assumeTrue(...)` when it fails, so the class **skips**
  rather than fails with no backend up — safe to leave in the suite
  permanently.
- Construct the `HttpClient` using the **exact same** engine and plugin stack
  as `di/AppModule.kt`'s real one (copy the `install(...)` calls verbatim, not
  a subset).
- Issue a real request that exercises the specific behavior in scope, and
  assert the actual result.

### Step 3 — Compare against what the mock-based tests assume

- **Matches** — confirmed; the persisted test is the permanent record of that.
- **Doesn't match** — a genuine finding:
  1. Fix the production code to handle the real shape.
  2. Add/adjust a `ktor-client-mock`-based regression test (in `commonTest`)
     reproducing the mishandled shape, so CI catches this without a live
     backend. Confirm it fails without the fix and passes with it.
  3. Re-run `desktopIntegrationTest` to confirm the fix resolves it end-to-end.

---

## Tier 2 — Full UI E2E tests against the real backend

Applies once the feature's repository is a real, HTTP-backed implementation
(Step 0) — today, that's `AuthRepository` (`KtorAuthRepository`, HISS-611).
The suite already exists at
`composeApp/src/desktopIntegrationTest/kotlin/com/cramsan/hirsh/e2e/`
(`HissE2EScenarios.kt`, `RoleScenarios.kt`; `ServerFixtures.kt` prepares accounts, patients and
stays on the server; `docs/user-journeys.md` lists what is covered),
driving the real app via `cmp-bridge-driver`
(`DesktopAppProcess`/`DesktopBridgeDriver`, `testTag`-only interaction) and
logging in with real seeded backend accounts (`HIRSH_ADMIN_USERNAME`/
`HIRSH_ADMIN_PASSWORD`), not a fake's fixture credentials. When a ticket moves
another repository off Fake/InMemory onto a real HTTP-backed implementation,
extend this same suite with new scenarios covering that feature rather than
starting a separate one.

Unlike Tier 1, this suite does **not** currently skip gracefully when the
backend (or a display) isn't reachable — it fails outright. Match that when
extending it (no `assumeTrue` guard exists here yet); note the gap rather than
assuming reachability was checked first.

---

## Reporting

```
## Real-Backend Verification
Tier: 1 (network-layer) | 2 (full UI E2E) | Not applicable
  <If Not applicable: name the Fake/InMemory repository and, if tracked, the
  ticket that will migrate it.>
Ran: `scripts/live-tests.sh --tests "*<ClassName>"`
Result: PASS | FAIL | SKIPPED (no backend reachable)
<If a mismatch was found and fixed: the finding, the fix, and the new/extended
test(s) that now cover it.>
<If skipped: "NEEDS MANUAL VERIFICATION -- no backend instance reachable in
this environment; run desktopIntegrationTest against a real endpoint before
merging.">
```
