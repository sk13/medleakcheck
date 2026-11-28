# MedLeakCheck: understanding the risks of leaked medical data

MedLeakCheck is a **hypothetical** service that tells people

1. **which of their medical data has already leaked** (like *Have I Been Pwned*, but for hospitals, laboratories, insurers, wearables, pharmacies and research registries), and
2. **what that means when a medical study asks for their data**: the risk of sharing is computed from the data the study requests *combined with* the data that is already out there.

Many of the building blocks (breach intake from custodians, national identity checks, research brokers) do not exist yet, so this repository demonstrates the **user interface and the interaction model** on top of a small simulated backend. **All people, records and incidents are synthetic.**

| | App | Tech | For whom |
|---|---|---|---|
| 🌐 | **MedLeakCheck** (`frontend/projects/web`) | Angular 22 | people: overview of all known leaks that affect them |
| 🛠 | **MedLeakCheck Console** (`frontend/projects/dashboard`) | Angular 22 | staff: mark a person's data as leaked, simulate breaches |
| 📱 | **MedLeakCheck Record** (`android/`) | Kotlin, Jetpack Compose | people: health-record app (like the German ePA apps) with research consent *and risk evaluation* |
| ⚙️ | **MedLeakCheck API** (`backend/`) | Python 3.13, FastAPI | synthetic data, leak registry, explainable risk engine |

<p>
<img src="docs/screenshots/check-results.jpg" alt="MedLeakCheck: results for a person with three leaks" width="49%">
<img src="docs/screenshots/console-person.jpg" alt="MedLeakCheck Console: person detail with live exposure and research-risk preview" width="49%">
</p>

<p>
<img src="android/docs/screenshots/home.png" alt="MedLeakCheck Record: home with leak status" width="24%">
<img src="android/docs/screenshots/consent_step1_choose.png" alt="MedLeakCheck Record: consent step 1, choose what to share" width="24%">
<img src="android/docs/screenshots/consent_step2_risk.png" alt="MedLeakCheck Record: consent step 2, risk with and without leaks" width="24%">
<img src="android/docs/screenshots/my_consents.png" alt="MedLeakCheck Record: consent whose risk went up after new leaks" width="24%">
</p>
<sub>Android screenshots are rendered on the JVM (Paparazzi) from real API responses. The app has not been run on a device or emulator (no KVM on the dev machine); it is built and unit-tested in Docker.</sub>

## Quick start

Everything runs in Docker (nothing to install on the host except Docker).

```bash
docker compose up --build
```

| URL | What |
|---|---|
| http://localhost:8080 | **MedLeakCheck**: pick a demo person (identity check code is shown on screen: `123456`) |
| http://localhost:8081 | **MedLeakCheck Console**: mark data as leaked |
| http://localhost:8000/docs | API (Swagger UI) |

The Android app is built in Docker as well (no Android Studio needed), see [`android/README.md`](android/README.md):

```bash
./android/build-apk.sh          # -> android/dist/medleakcheck-record-debug.apk
adb install -r android/dist/medleakcheck-record-debug.apk
```
A fresh install talks to `https://medleakcheck.trustworthy6g.net` by default. To use a local backend, change the server address on the sign-in screen (or under Settings): emulator `http://10.0.2.2:8000`, physical phone `http://<your-computer-ip>:8000`.

Verify the whole stack end-to-end (resets the demo data):
```bash
python3 scripts/smoke_test.py
```
What has been verified: 40 backend tests, a production build of both Angular apps, the end-to-end smoke test above, and for Android a Docker build with 76 unit tests (sample decoding, consent logic, `ApiClient` against a mock server, view models), lint without errors, and a live check that drives the app's network layer through 216 evaluations against the running API (`android/live-check.sh`).

## The 5-minute demo

1. **Check (web), Lena Hoffmann:** three leaks, exposure *very high*. A "pseudonymised" research file is flagged as **traceable to her** because its birth year, postcode, sex, lab values and genetic marker also appear in two leaks that carry her name. The timeline shows how exposure accumulated.
2. **Record (Android), Lena → Research → DIAB-NET:** the risk is **very high (100)**; without her leaks it would be *moderate (26)*. The risk screen explains why (drivers) and offers mitigations ("share only the federal state": 100 → 85 …). Toggle optional items, change granularity, watch the live gauge.
3. **Console, Jonas Krüger** (type 1 diabetes, *no* leaks): choose incident *LabNord Diagnostics exposed storage bucket*, tick his lab results, **Mark as leaked**. The side panels update instantly: his exposure goes 0 → 38 and his DIAB-NET risk jumps 26 → 83.
4. **Record as Jonas:** a new alert appears; the DIAB-NET evaluation (and a consent he gave earlier) shows the higher risk. **Check** shows the new leak.
5. Console: **Retract** the exposure (or *Settings → Reset demo data*): everything returns.

`scripts/smoke_test.py` automates exactly this loop against the running stack.

### Demo people
| Person | Story |
|---|---|
| **Lena Hoffmann** (P-1001) | type 1 diabetes, depression, fitness band, DIAB-NET registry; 3 leaks incl. a traceable pseudonymised one |
| **Markus Weber** (P-1002) | heart disease; hospital + insurer leak (phishing, insurance-number misuse) |
| **Sofia Yilmaz** (P-1003) | asthma, anxiety, fertility treatment; GPS history leaked by the wearable cloud |
| **Jonas Krüger** (P-1004) | **no leaks**, type 1 diabetes: the baseline for the live demo |
| **Helga Schneider** (P-1005) | heart failure; hospital, insurer and online-pharmacy leaks |
| **Tobias Nowak** (P-1006) | cystic fibrosis (rare); his genetic test leaked via the lab |
| P-1007 … P-1012 | randomly generated people with 0-2 leaks |

Their insurance numbers (`SYN-…`) are listed on the Check landing page and in the Console.

## How the risk is computed (short)

* A **named leak** contains the person's name/address; a **pseudonymised leak** only generalised details. Pseudonymised leaks that share enough details with a named leak of the same person are treated as **traceable**.
* **Re-identification:** every attribute carries *bits* of identifying information that depend on granularity (birth date: exact 14.8 bits, year 6.5; postcode 5-digit 13.0, 3-digit 9.6, state 4.0; …). About 26.3 bits single out a person among 83 M. A study's pseudonymised record can only be attributed to you if an attacker can **match** it against *leaked* data, so only overlapping leaked attributes count. The result is a **crowd size** ("about 1 person would fit this profile").
* **Harm:** sensitivity-weighted content plus **combination rules** (e.g. leaked diagnosis + requested medication; genetic data; location + known address).
* **Overall participation risk** = geometric mean of re-identification and harm score (low / moderate / high / very high), always shown *with* and *without* the person's leaks, plus quantified mitigations.

Details, formulas and limitations: [`docs/DESIGN.md`](docs/DESIGN.md). The model is an **illustrative, explainable heuristic, not a validated assessment.**

## Repository layout

```
backend/    FastAPI app (app/risk.py = risk engine, app/synthetic.py = data generator), pytest suite
frontend/   Angular workspace: projects/web (Check), projects/dashboard (Console), projects/shared (API client, design system, charts)
android/    Kotlin / Compose app, Docker-based build
docs/       DESIGN.md (concept, model, UX), openapi.json, samples/ (real API responses), screenshots/
scripts/    node.sh (run Node tooling in Docker), smoke_test.py (end-to-end check), run-without-nginx.sh (single container)
deploy/     single-container Dockerfile + compose file, Apache virtual-host templates
```

## One container, no nginx (e.g. behind Apache)

The Python backend can serve the Angular apps itself, and the image also builds the Android app, so a single container is enough: web app at `/`, Console at `/console/`, API at `/api`, Android app at `/downloads/medleakcheck-record.apk`. The web app gets a **📱 Get the app** button and a download page (version, size, SHA-256, install steps).

```bash
scripts/run-without-nginx.sh                    # build + start on 127.0.0.1:8000 and render an Apache vhost
scripts/run-without-nginx.sh --bind 0.0.0.0     # or: open http://<host>:8000 directly (trusted network only)
scripts/run-without-nginx.sh --no-admin --host medleakcheck.example.org   # public instance without Console and staff API
scripts/run-without-nginx.sh --no-android       # leave out the Android build (the first build downloads the Android SDK: several minutes)
```

<img src="docs/screenshots/check-app-download.jpg" alt="MedLeakCheck: Get the Android app page with download button, version, checksum and install steps" width="60%">

The generated Apache vhost has one `ProxyPass /` upstream and protects `/console` and `/api/admin` with Basic auth. Step-by-step instructions: [`deploy/README.md`](deploy/README.md).

## Development

```bash
# backend tests (41)
docker build -q -t medleakcheck-backend-dev -f - backend <<< $'FROM python:3.13-slim\nWORKDIR /srv\nCOPY requirements-dev.txt requirements.txt ./\nRUN pip install -r requirements-dev.txt'
docker run --rm -e PYTHONPATH=/srv -v "$PWD/backend":/srv medleakcheck-backend-dev python -m pytest -q

# Angular dev servers with live reload (API proxied to :8000, so keep `docker compose up backend` running)
scripts/node.sh npx ng serve web --host 0.0.0.0 --port 4200
scripts/node.sh npx ng serve dashboard --host 0.0.0.0 --port 4201
```
State is kept in a Docker volume (`medleakcheck-data`). *Console → Settings → Reset demo data* (or `docker compose down -v`) restores the initial synthetic data, which is needed after changing the generator.

## What a real system would still need
Strong identity verification (eID / insurance card + device binding), real breach intake with provenance and quality flags, a privacy-preserving lookup (the lookup service must not become a leak itself), per-category consent management and audit trails, authenticated staff access for the Console (it is deliberately open here), validated risk models and legal review. See [`docs/DESIGN.md` §6](docs/DESIGN.md).
