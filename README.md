# deed-poll-performance

Gatling (Scala) load tests for [deed-poll-admin](https://github.com/hmcts/deed-poll-admin), the staff back office
for deed polls. The journeys are modelled on deed-poll-admin's Playwright specs in `e2e-tests/tests/`, but written as
HTTP: a Playwright spec drives a browser and checks wording, while a simulation repeats a few realistic page
sequences many times.

## What it runs

`DeedPollAdminSimulation` runs three personas at once. Each virtual user signs in through IDAM, repeats its journey
for `DURATION_SECONDS`, then signs out.

| Persona | Journey | Writes |
|---|---|---|
| Caseworker | Case list → a filter tab → search → page 2 → a case | One unchanged save of an edit tab, only with `INCLUDE_WRITES=true` |
| Team leader | Referral queue → one queued referral → management information | None |
| Master | My referrals → one referral | None |

Case, referral and tab links are read from the pages each virtual user is shown, so the same journeys run on any
environment's data.

Left out on purpose, because they cannot be repeated under load: sending referrals (the window's cap), Masters'
directions, emails, uploads, deletions and Gazette sends.

## Running locally

Prerequisites: JDK 21, and deed-poll-admin running locally with its seeded data. In deed-poll-admin run `yarn dev`,
`yarn idam:users` and `yarn mock:seed`; see its README.

```bash
./gradlew gatlingRun                                     # 2 users per persona, 60 s, reads only
INCLUDE_WRITES=true USERS=5 DURATION_SECONDS=120 ./gradlew gatlingRun
```

The HTML report path is printed at the end, under `build/reports/gatling/`. The build fails if an assertion fails.

Against the local stack the numbers measure deed-poll-admin over api's **in-memory mock**, not api, Postgres or CCD.
Use a local run to check the scripts work, not to judge capacity.

## Settings

| Variable | Default | Meaning |
|---|---|---|
| `BASE_URL` | `http://localhost:3000` | deed-poll-admin's address |
| `USERS` | `2` | Virtual users per persona |
| `RAMP_SECONDS` | `10` | Time to start them all |
| `DURATION_SECONDS` | `60` | How long each virtual user keeps repeating its journey |
| `THINK_MIN_SECONDS` / `THINK_MAX_SECONDS` | `2` / `5` | Pause between pages |
| `INCLUDE_WRITES` | `false` | Adds the caseworker's edit-tab save |
| `EDIT_FILTER` | `received` | Case list tab the save takes its case from |
| `EDIT_TABS` | `enrolment,refund,signature` | Edit tabs the save may use |
| `USERS_SUFFIX` | none | Reads `data/<persona>.<suffix>.csv` instead of `data/<persona>.csv` |
| `IDAM_LOGIN_FORM` | `form` | CSS selector of IDAM's sign-in form |
| `P95_MS` | `3000` | Assertion: 95th percentile response time |
| `MAX_FAILED_PERCENT` | `1` | Assertion: failed requests |
| `GATLING_HTTP_LOG` | `WARN` | `DEBUG` logs each failed request and response. Bodies contain case data |

## How the scripts deal with deed-poll-admin

- **Sign-in is the real OIDC flow**: `/login`, IDAM's page, post the credentials, callback, landing page. The IDAM
  form's hidden fields are posted back as rendered.
- **Every request sends `Sec-Fetch-Site: same-origin`**, because the app refuses a signed-in write without fetch
  metadata (`src/auth/same-origin.ts`).
- **The edit save re-posts the rendered form unchanged**, minus disabled controls, as a browser would. api still
  checks the case's state rules on every save, and a case past enrolment with fewer than two witnesses refuses even
  an unchanged save. That's why writes take their case from `EDIT_FILTER`, and why `application`, which re-sends the
  state, is not in `EDIT_TABS` by default.

## Before running against a deployed environment

None of this is set up yet. All of it is needed before a run against perftest or AAT means anything:

1. **IDAM.** deed-poll-admin has no registered client or test accounts in CFT IDAM yet; see its
   `.business_context/IDAM_REGISTRATION_REQUEST.md`. CFT IDAM's sign-in page may also need `IDAM_LOGIN_FORM` set.
2. **Many test users.** Put them in `src/gatling/resources/data/<persona>.<env>.csv` (gitignored) and set
   `USERS_SUFFIX=<env>`. Search, email and upload are rate-limited per IDAM user, so a few shared accounts measure
   the rate limiter, not capacity. Use at least one account per virtual user, or run with `RATE_LIMIT_MODE=observe`
   in that environment.
3. **Agree writes with the environment's owners.** `INCLUDE_WRITES=true` saves real cases (unchanged, but each save
   is an api write with its audit entry). Leave it off on AAT, which preview environments also write to.
4. **Mind the gateways.** Both Application Gateways time requests out at 30 s, so a slow page shows as a gateway
   error rather than a slow response.
