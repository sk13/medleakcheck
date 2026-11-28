# MedLeakCheck frontend (Angular 22)

One Angular workspace, three projects:

| project | what | dev port |
|---|---|---|
| `projects/web` | **MedLeakCheck**: people look up leaks of their medical data | 4200 |
| `projects/dashboard` | **MedLeakCheck Console**: staff mark data as leaked | 4201 |
| `projects/shared` | source-only library (`@ms/shared`): API client, models, design tokens (`styles/theme.css`), gauge / chips / timeline components | – |

No Node is needed on the host; run everything through Docker from the repository root:

```bash
scripts/node.sh npx ng serve web --host 0.0.0.0 --port 4200          # needs the API on :8000 (proxy.conf.json)
scripts/node.sh npx ng build web --configuration production
```
Production images (nginx + built app + `/api` reverse proxy) are built by `frontend/Dockerfile` (`--build-arg PROJECT=web|dashboard`) and wired up in `docker-compose.yml`.

Conventions: standalone components, signals, zoneless change detection, new control flow (`@if`/`@for`), strict templates. API types in `projects/shared/src/models.ts` mirror `backend/app/schemas.py`.
