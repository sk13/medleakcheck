"""Static catalogue: data categories, granularity levels, custodians (sources).

The numbers here drive the (illustrative!) risk model in ``risk.py``:

* ``bits``          - how many bits of identifying information a category carries at a
                      given granularity ("level"). ~26.3 bits single out one person among
                      83 million people.
* ``sensitivity``   - 1..10, how damaging it is if this kind of data becomes public.
* ``sens_factor``   - sensitivity multiplier of a coarser level (a birth *year* is less
                      sensitive than an exact birth date).
* ``baseline_factor`` - share of the bits an adversary can obtain *without* any leak
                      (public records, social media, neighbours ...).
* ``link_factor``   - how reliably leaked data of this category can be matched against a
                      newly released record (static data matches perfectly, time series
                      drift and match less reliably).
"""
from __future__ import annotations

from dataclasses import dataclass

POPULATION = 83_000_000  # reference population (Germany, rounded)


@dataclass(frozen=True)
class Level:
    id: str
    label: str
    bits: float
    sens_factor: float = 1.0


@dataclass(frozen=True)
class Category:
    id: str
    label: str
    group: str
    description: str
    sensitivity: int
    baseline_factor: float
    link_factor: float
    levels: tuple[Level, ...]  # most detailed first
    time_series: bool = False
    permanent: bool = False  # cannot be changed once leaked (genome, biometrics)
    record_level: str | None = None  # level at which *record* leaks expose this category (default: most detailed)

    def level(self, level_id: str | None) -> Level:
        if level_id is None:
            return self.levels[0]
        for lv in self.levels:
            if lv.id == level_id:
                return lv
        raise KeyError(f"unknown level {level_id!r} for category {self.id!r}")

    def has_level(self, level_id: str) -> bool:
        return any(lv.id == level_id for lv in self.levels)


GROUPS: dict[str, str] = {
    "identity": "Identity & contact",
    "demographic": "Demographics",
    "clinical": "Clinical record",
    "sensitive": "Especially sensitive",
    "wearable": "Wearables & sensors",
    "administrative": "Insurance & lifestyle",
}

_C = Category
_L = Level

CATEGORIES: dict[str, Category] = {
    c.id: c
    for c in [
        # ---- identity -----------------------------------------------------------
        _C("name", "Full name", "identity", "First and last name.", 4, 1.0, 1.0,
           (_L("full", "Full name", 26.3),)),
        _C("contact", "Address & contact details", "identity",
           "Street address, e-mail address, phone number.", 4, 0.5, 1.0,
           (_L("full", "Full address & contact", 24.0),)),
        _C("insurance_id", "Insurance number", "identity",
           "Health insurance number printed on the insurance card.", 6, 0.0, 1.0,
           (_L("full", "Insurance number", 26.3),)),
        # ---- demographic quasi-identifiers ---------------------------------------
        _C("birth_date", "Date of birth", "demographic", "Day, month and year of birth.", 2, 0.25, 1.0,
           (_L("exact", "Exact date", 14.8), _L("month", "Month and year", 10.1, 0.8),
            _L("year", "Year only", 6.5, 0.5))),
        _C("sex", "Sex", "demographic", "Sex as recorded in the health record.", 1, 0.25, 1.0,
           (_L("full", "Sex", 1.0),)),
        _C("region", "Place of residence", "demographic", "Where you live.", 3, 0.25, 1.0,
           (_L("postal5", "5-digit postcode", 13.0), _L("postal3", "First 3 digits of postcode", 9.6, 0.7),
            _L("state", "Federal state only", 4.0, 0.3))),
        # ---- clinical -----------------------------------------------------------
        _C("diagnoses", "Diagnoses", "clinical", "Diagnoses coded with ICD-10.", 6, 0.10, 0.8,
           (_L("icd_full", "Full ICD-10 codes", 10.0), _L("icd_chapter", "ICD-10 chapter only", 3.5, 0.5))),
        _C("procedures", "Procedures & surgeries", "clinical", "Operations and interventions (OPS codes).", 5, 0.08, 0.7,
           (_L("full", "All procedures", 9.0), _L("summary", "Summary counts", 3.0, 0.5))),
        _C("medications", "Medications", "clinical", "Prescribed and dispensed drugs with dosage.", 5, 0.10, 0.6,
           (_L("full", "Drug names & dosage", 8.0), _L("class", "Drug classes only", 3.5, 0.5))),
        _C("lab_results", "Laboratory results", "clinical", "Blood, urine and other lab values.", 5, 0.05, 0.5,
           (_L("full", "All values over time", 12.0), _L("summary", "Averages per test", 5.0, 0.5)),
           time_series=True),
        _C("vitals", "Vital signs", "clinical", "Blood pressure, weight, temperature.", 3, 0.05, 0.5,
           (_L("full", "All measurements", 6.0), _L("summary", "Averages", 3.0, 0.5)), time_series=True),
        _C("imaging", "Imaging reports", "clinical", "X-ray, MRI and CT reports.", 6, 0.03, 0.7,
           (_L("reports", "Full reports", 10.0), _L("summary", "Key findings only", 4.0, 0.5))),
        _C("vaccinations", "Vaccinations", "clinical", "Vaccination records.", 2, 0.10, 0.6,
           (_L("full", "All vaccinations", 5.0),)),
        _C("documents", "Doctor's letters & notes", "clinical", "Free-text letters, discharge summaries, notes.", 8, 0.05, 0.8,
           (_L("full", "Full text", 16.0),)),
        _C("claims", "Billing & claims", "administrative", "Insurance claims and billing data.", 5, 0.08, 0.7,
           (_L("full", "All claims", 14.0), _L("summary", "Yearly totals", 5.0, 0.5))),
        _C("lifestyle", "Lifestyle questionnaires", "administrative", "Smoking, alcohol, diet, exercise.", 4, 0.10, 0.6,
           (_L("full", "Questionnaire answers", 4.0),)),
        # ---- especially sensitive -----------------------------------------------
        _C("mental_health", "Mental health", "sensitive", "Psychiatric diagnoses, therapy notes.", 9, 0.05, 0.8,
           (_L("full", "Diagnoses & notes", 9.0), _L("summary", "Category only", 3.5, 0.5))),
        _C("reproductive", "Sexual & reproductive health", "sensitive", "Fertility, pregnancy, STI tests.", 9, 0.05, 0.8,
           (_L("full", "Full details", 8.0),)),
        _C("genetic", "Genetic data", "sensitive", "Genetic tests and sequencing data.", 10, 0.3, 1.0,
           (_L("genome", "Whole genome", 60.0), _L("panel", "Selected markers", 30.0, 0.7)), permanent=True, record_level="panel"),
        # ---- wearables ----------------------------------------------------------
        _C("wearable_activity", "Activity & sleep", "wearable", "Steps, workouts and sleep from wearables.", 3, 0.15, 0.4,
           (_L("full", "Minute-level data", 12.0), _L("daily", "Daily totals", 6.0, 0.6)), time_series=True),
        _C("wearable_heart", "Heart rate & ECG", "wearable", "Heart-rate time series and ECG recordings.", 5, 0.10, 0.5,
           (_L("ecg", "Heart rate + ECG waveforms", 20.0), _L("hr_daily", "Daily resting heart rate", 6.0, 0.4)),
           time_series=True, permanent=True),
        _C("location", "Location history", "wearable", "GPS tracks and places visited.", 7, 0.40, 0.5,
           (_L("full", "Precise GPS tracks", 24.0), _L("coarse", "Region level", 6.0, 0.4)), time_series=True),
    ]
}

IDENTITY_CATEGORIES = ("name", "contact", "insurance_id", "birth_date", "sex", "region")
DIRECT_IDENTIFIERS = ("name", "contact", "insurance_id")  # make a leak "identified"
QUASI_IDENTIFIERS = ("birth_date", "sex", "region")


@dataclass(frozen=True)
class Source:
    id: str
    name: str
    kind: str
    kind_label: str
    city: str
    description: str


SOURCES: dict[str, Source] = {
    s.id: s
    for s in [
        Source("SRC-HOSP", "St. Marien Klinikum", "hospital", "Hospital", "Köln",
               "University teaching hospital: inpatient stays, surgeries, discharge letters."),
        Source("SRC-LAB", "LabNord Diagnostics", "laboratory", "Medical laboratory", "Hamburg",
               "Large diagnostic laboratory chain: blood tests and genetic tests."),
        Source("SRC-GP", "Praxis Dr. Vogel", "practice", "GP practice", "Hannover",
               "General practitioner: diagnoses, prescriptions, vaccinations."),
        Source("SRC-WEAR", "FitBand Cloud", "wearable_cloud", "Wearable cloud", "Dublin",
               "Cloud service of a fitness-tracker vendor: activity, heart rate, GPS."),
        Source("SRC-INS", "BKK Nordlicht", "insurer", "Health insurer", "Bremen",
               "Statutory health insurer: membership data and billing claims."),
        Source("SRC-PHARM", "ApoDirekt", "pharmacy", "Online pharmacy", "Frankfurt",
               "Mail-order pharmacy: prescriptions and orders."),
        Source("SRC-REG", "DIAB-NET Research Registry", "research", "Research registry", "Heidelberg",
               "Pseudonymised research registry of diabetes patients."),
    ]
}

INCIDENT_TYPES: dict[str, str] = {
    "ransomware": "Ransomware attack",
    "misconfiguration": "Misconfigured cloud storage",
    "credential_stuffing": "Credential stuffing / account takeover",
    "insider": "Insider or export error",
    "hacking": "Targeted hacking",
    "sql_injection": "Web application vulnerability",
    "lost_device": "Lost or stolen device",
    "vendor": "Third-party vendor breach",
}
