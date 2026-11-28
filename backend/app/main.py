"""MedLeakCheck API - FastAPI application.

Run:  uvicorn app.main:app --reload     (docs at /docs)
Env:  MEDLEAKCHECK_DATA_DIR  directory for the JSON snapshot (omit for a purely in-memory demo)
"""
from __future__ import annotations

from contextlib import asynccontextmanager

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from .routers import admin, patient, public
from .state import get_store

DESCRIPTION = """
Backend of the **MedLeakCheck** demo: a hypothetical service that tells people which of their medical data has leaked and what
that means for taking part in medical research.

* **Everything is synthetic.** No real person or incident is modelled.
* `/api/me/*` is used by the web app *MedLeakCheck* and the Android app *MedLeakCheck Record* (Bearer token).
* `/api/admin/*` is used by the *MedLeakCheck Console* dashboard to mark data as leaked.
* The risk model (`app/risk.py`) is an illustrative, explainable heuristic - not a validated assessment.
"""


@asynccontextmanager
async def lifespan(app: FastAPI):
    get_store()  # load or seed
    yield


app = FastAPI(title="MedLeakCheck API", version="1.0.0", description=DESCRIPTION, lifespan=lifespan)
app.add_middleware(CORSMiddleware, allow_origins=["*"], allow_methods=["*"], allow_headers=["*"])
app.include_router(public.router)
app.include_router(patient.router)
app.include_router(admin.router)
