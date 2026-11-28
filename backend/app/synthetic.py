"""Deterministic generator for ALL demo data. Nothing in here refers to real people."""
from __future__ import annotations

import random
from dataclasses import dataclass, field
from datetime import date, datetime, time, timedelta
from typing import Optional

from .models import (Affected, Alert, Identifier, Incident, Patient, Record, State, Study, StudyItem)

REF_DATE = date(2026, 10, 31)  # "today" for record generation
WINDOW_START = date(2022, 6, 1)  # lab values / vitals are generated for the last ~4.5 years
SEED_NOW = datetime(2026, 11, 28, 9, 0)

# --------------------------------------------------------------------------- names
FIRST_F = ["Anna", "Clara", "Emilia", "Greta", "Ida", "Johanna", "Katharina", "Mara", "Nora", "Paula", "Rosa", "Tilda"]
FIRST_M = ["Ben", "David", "Felix", "Hannes", "Jakob", "Karl", "Leon", "Matteo", "Niklas", "Oskar", "Paul", "Viktor"]
LAST = ["Aydin", "Brandt", "Cordes", "Dietrich", "Engel", "Fischer", "Graf", "Haas", "Ivanov", "Jung", "Kaiser", "Lorenz",
        "Maier", "Neumann", "Ostermann", "Pohl", "Richter", "Sommer", "Thiel", "Ulrich", "Vogt", "Wagner", "Zimmer"]
CITIES = [
    ("Hamburg", "20359", "Hamburg"), ("Berlin", "10115", "Berlin"), ("München", "80331", "Bayern"),
    ("Köln", "50667", "Nordrhein-Westfalen"), ("Leipzig", "04109", "Sachsen"), ("Dresden", "01067", "Sachsen"),
    ("Stuttgart", "70173", "Baden-Württemberg"), ("Frankfurt", "60311", "Hessen"), ("Hannover", "30159", "Niedersachsen"),
    ("Bremen", "28195", "Bremen"), ("Nürnberg", "90402", "Bayern"), ("Düsseldorf", "40213", "Nordrhein-Westfalen"),
]
STREETS = ["Lindenallee", "Gartenstraße", "Bahnhofstraße", "Schillerweg", "Am Markt", "Birkenweg", "Hafenstraße", "Ringstraße"]
INSURERS = ["BKK Nordlicht", "TechnikPlus Krankenkasse", "Gesundheitskasse Mitte"]

CHAPTERS = {
    "E": "Endocrine, nutritional & metabolic", "I": "Circulatory system", "J": "Respiratory system",
    "F": "Mental & behavioural", "M": "Musculoskeletal", "N": "Genitourinary", "G": "Nervous system",
    "S": "Injury & poisoning", "Z": "Factors influencing health status",
}

# ------------------------------------------------------------------------ lab catalogue
LABS = {
    "hba1c": ("HbA1c", "%", (4.0, 5.6)), "glucose": ("Fasting glucose", "mg/dL", (70, 99)),
    "ldl": ("LDL cholesterol", "mg/dL", (0, 115)), "tsh": ("TSH", "mIU/L", (0.4, 4.0)),
    "crp": ("C-reactive protein", "mg/L", (0, 5)), "creatinine": ("Creatinine", "mg/dL", (0.6, 1.2)),
    "ntprobnp": ("NT-proBNP", "pg/mL", (0, 125)), "hb": ("Hemoglobin", "g/dL", (12, 16)),
    "calcium": ("Calcium", "mmol/L", (2.15, 2.55)),
}


@dataclass
class Cond:
    code: str
    label: str
    chapter: str
    category: str = "diagnoses"
    source: str = "SRC-GP"
    meds: list[tuple[str, str]] = field(default_factory=list)
    labs: dict[str, tuple[float, float]] = field(default_factory=dict)
    vitals: list[str] = field(default_factory=list)
    procedures: list[tuple[str, str]] = field(default_factory=list)
    imaging: list[str] = field(default_factory=list)
    documents: list[str] = field(default_factory=list)
    followup: Optional[str] = None
    rare: float = 0.0
    genetic: Optional[str] = None
    extra: list[tuple[str, str, str, str]] = field(default_factory=list)  # (category, source, title, detail)


CONDITIONS: dict[str, Cond] = {
    "t1dm": Cond("E10.9", "Type 1 diabetes mellitus without complications", "E",
                 meds=[("Insulin glargine 20 IU nightly", "Antidiabetics"), ("Insulin aspart with meals", "Antidiabetics")],
                 labs={"hba1c": (7.3, 0.5), "glucose": (128, 25)}, vitals=["weight"]),
    "t2dm": Cond("E11.9", "Type 2 diabetes mellitus without complications", "E",
                 meds=[("Metformin 1000 mg twice daily", "Antidiabetics"), ("Empagliflozin 10 mg daily", "Antidiabetics")],
                 labs={"hba1c": (7.0, 0.6), "glucose": (138, 24), "creatinine": (1.0, 0.1)}, vitals=["weight"]),
    "htn": Cond("I10", "Essential (primary) hypertension", "I",
                meds=[("Ramipril 5 mg daily", "Antihypertensives"), ("Amlodipine 5 mg daily", "Antihypertensives")],
                vitals=["bp"]),
    "cad": Cond("I25.1", "Atherosclerotic heart disease", "I", source="SRC-HOSP",
                meds=[("Atorvastatin 40 mg daily", "Lipid-lowering"), ("Aspirin 100 mg daily", "Antiplatelets")],
                labs={"ldl": (92, 18)}, procedures=[("Coronary angiography with stent implantation (PCI)", "8-837.m0")],
                imaging=["Coronary angiogram: 70% stenosis of the LAD, stent placed"],
                documents=["Discharge letter, cardiology: stable after PCI, dual antiplatelet therapy for 12 months"],
                followup="Cardiology outpatient follow-up"),
    "hf": Cond("I50.14", "Heart failure, NYHA class III", "I", source="SRC-HOSP",
               meds=[("Sacubitril/valsartan 49/51 mg twice daily", "Heart-failure drugs"), ("Bisoprolol 5 mg daily", "Beta blockers"),
                     ("Furosemide 40 mg daily", "Diuretics")],
               labs={"ntprobnp": (1850, 420), "creatinine": (1.3, 0.2)}, vitals=["weight", "bp"],
               imaging=["Echocardiography: LVEF 35%, dilated left ventricle"],
               documents=["Discharge letter, decompensated heart failure: diuresis, medication adjusted",
                          "Discharge letter, readmission with dyspnoea: fluid overload"],
               followup="Heart-failure clinic visit"),
    "afib": Cond("I48.0", "Paroxysmal atrial fibrillation", "I", source="SRC-HOSP",
                 meds=[("Apixaban 5 mg twice daily", "Anticoagulants")],
                 procedures=[("Electrical cardioversion", "8-640.0")], documents=["Discharge letter, cardioversion: sinus rhythm restored"]),
    "asthma": Cond("J45.0", "Predominantly allergic asthma", "J",
                   meds=[("Budesonide/formoterol inhaler 2x daily", "Respiratory drugs"), ("Salbutamol inhaler as needed", "Respiratory drugs")],
                   vitals=["weight"]),
    "depression": Cond("F32.1", "Moderate depressive episode", "F", category="mental_health",
                       meds=[("Sertraline 50 mg daily", "Antidepressants")],
                       extra=[("mental_health", "SRC-GP", "Psychotherapy report (CBT, 12 sessions)",
                               "Patient reports improved mood; continuing outpatient therapy.")]),
    "anxiety": Cond("F41.1", "Generalised anxiety disorder", "F", category="mental_health",
                    meds=[("Escitalopram 10 mg daily", "Antidepressants")],
                    extra=[("mental_health", "SRC-GP", "Therapy notes: exposure training",
                            "Gradual exposure; panic episodes reduced from weekly to monthly.")]),
    "ivf": Cond("N97.9", "Female infertility, unspecified (IVF programme)", "N", category="reproductive", source="SRC-HOSP",
                labs={},
                extra=[("reproductive", "SRC-HOSP", "Fertility treatment: IVF cycle 2", "Stimulation protocol completed; embryo transfer scheduled."),
                       ("reproductive", "SRC-HOSP", "Anti-Müllerian hormone test", "AMH 1.4 ng/mL"),
                       ("reproductive", "SRC-GP", "Early pregnancy confirmation", "Beta-hCG positive")]),
    "cf": Cond("E84.0", "Cystic fibrosis with pulmonary manifestations", "E", source="SRC-HOSP", rare=6.0,
               meds=[("Elexacaftor/tezacaftor/ivacaftor, 2 tablets daily", "CFTR modulators"),
                     ("Pancrelipase with meals", "Digestive enzymes"), ("Salbutamol inhaler as needed", "Respiratory drugs")],
               labs={"crp": (4.0, 3.0), "hb": (13.1, 0.8)}, imaging=["Chest CT: bronchiectasis in the upper lobes"],
               procedures=[("Bronchoscopy with lavage", "1-620.01")],
               documents=["Discharge letter, pulmonary exacerbation: IV antibiotics for 14 days"],
               genetic="CFTR panel: F508del / G551D (compound heterozygous)", followup="CF centre outpatient visit"),
    "hypothyroid": Cond("E03.9", "Hypothyroidism, unspecified", "E", meds=[("Levothyroxine 75 µg daily", "Thyroid drugs")],
                        labs={"tsh": (3.1, 1.2)}),
    "osteoporosis": Cond("M81.0", "Age-related osteoporosis", "M", meds=[("Alendronic acid 70 mg weekly", "Bone health"),
                                                                       ("Vitamin D3 1000 IU daily", "Bone health")],
                         labs={"calcium": (2.3, 0.1)}, imaging=["DXA scan: T-score -2.8 (lumbar spine)"]),
    "migraine": Cond("G43.0", "Migraine without aura", "G", meds=[("Sumatriptan 50 mg as needed", "Triptans")]),
    "knee": Cond("S83.2", "Meniscus tear, right knee", "S", source="SRC-HOSP",
                 procedures=[("Arthroscopic meniscus repair, right knee", "5-812.5")],
                 imaging=["MRI knee: bucket-handle tear of the medial meniscus"],
                 documents=["Operative report: uneventful arthroscopy, physiotherapy advised"]),
    "ckd": Cond("N18.3", "Chronic kidney disease, stage 3", "N", labs={"creatinine": (1.7, 0.2), "hb": (11.8, 0.7)},
                meds=[("Sodium bicarbonate 1 g daily", "Metabolic drugs")]),
}
RANDOM_POOL = ["htn", "t2dm", "asthma", "hypothyroid", "migraine", "depression", "anxiety", "osteoporosis", "ckd", "knee", "afib"]

# ------------------------------------------------------------------------------ personas
PERSONAS: list[dict] = [
    dict(id="P-1001", first="Lena", last="Hoffmann", sex="female", birth=date(1991, 4, 12), city=0,
         conditions=["t1dm:2012", "depression:2019"], wearable=True, location=True, registry=True, genetic="HLA-DQ2/DQ8 risk panel: positive",
         blurb="34, type 1 diabetes and depression. Wears a fitness band, takes part in a diabetes registry. Data from three leaks has accumulated.",
         tags=["3 leaks", "pseudonymised data", "wearable"]),
    dict(id="P-1002", first="Markus", last="Weber", sex="male", birth=date(1968, 9, 3), city=2,
         conditions=["htn:2014", "t2dm:2017", "cad:2021"],
         blurb="58, hypertension, type 2 diabetes and coronary heart disease. Hospital and insurer both leaked his data.",
         tags=["hospital leak", "insurer leak"]),
    dict(id="P-1003", first="Sofia", last="Yilmaz", sex="female", birth=date(1985, 1, 27), city=1,
         conditions=["asthma:2010", "anxiety:2020", "ivf:2024"], wearable=True, location=True,
         blurb="41, asthma, anxiety, fertility treatment. A wearable-cloud leak exposed her GPS history.",
         tags=["wearable leak", "location"]),
    dict(id="P-1004", first="Jonas", last="Krüger", sex="male", birth=date(2001, 11, 19), city=4,
         conditions=["t1dm:2019", "knee:2024"], wearable=True, location=True,
         blurb="25, type 1 diabetes and a knee injury. No known leaks: the demo baseline. Use the Console to 'leak' his lab results "
               "and watch his research risk jump in the apps.", tags=["no leaks", "demo baseline"]),
    dict(id="P-1005", first="Helga", last="Schneider", sex="female", birth=date(1949, 6, 30), city=5,
         conditions=["hf:2018", "afib:2020", "osteoporosis:2016", "htn:2009"], pharmacy=True,
         blurb="77, heart failure and atrial fibrillation. Hospital, insurer and online pharmacy leaked her data.",
         tags=["3 leaks", "hospital leak"]),
    dict(id="P-1006", first="Tobias", last="Nowak", sex="male", birth=date(1979, 2, 14), city=6,
         conditions=["cf:1985"], genetic_panel=True,
         blurb="47, cystic fibrosis (a rare disease). His genetic test result leaked from the laboratory.",
         tags=["genetic leak", "rare disease"]),
    dict(id="P-1007", sex="female", birth=date(1972, 8, 9), city=7, pharmacy=True, blurb="Online pharmacy customer.", tags=["pharmacy leak"]),
    dict(id="P-1008", sex="male", birth=date(1963, 3, 22), city=8, conditions=["t2dm:2015", "htn:2012"], registry=True,
         blurb="Type 2 diabetes, registry participant.", tags=["insurer leak", "pseudonymised data"]),
    dict(id="P-1009", sex="female", birth=date(1995, 12, 2), city=9, wearable=True, blurb="Fitness-tracker user without leaks.", tags=["no leaks"]),
    dict(id="P-1010", sex="male", birth=date(1958, 5, 17), city=10, wearable=True, blurb="Hospital and wearable leak.", tags=["2 leaks"]),
    dict(id="P-1011", sex="diverse", birth=date(1988, 10, 6), city=11, blurb="Lab results leaked.", tags=["lab leak"]),
    dict(id="P-1012", sex="female", birth=date(1980, 7, 25), city=3, blurb="No known leaks.", tags=["no leaks"]),
]

# patient id -> incidents that (in the seed) include this person
SEED_LEAKS: dict[str, list[str]] = {
    "P-1001": ["INC-2024-02", "INC-2024-03", "INC-2025-04"],
    "P-1002": ["INC-2023-01", "INC-2025-05"],
    "P-1003": ["INC-2024-03"],
    "P-1004": [],
    "P-1005": ["INC-2023-01", "INC-2025-05", "INC-2026-06"],
    "P-1006": ["INC-2024-02"],
    "P-1007": ["INC-2026-06"],
    "P-1008": ["INC-2025-05", "INC-2025-04"],
    "P-1009": [],
    "P-1010": ["INC-2023-01", "INC-2024-03"],
    "P-1011": ["INC-2024-02"],
    "P-1012": [],
}

INCIDENT_SEEDS: list[dict] = [
    dict(id="INC-2023-01", title="St. Marien Klinikum ransomware attack", source="SRC-HOSP", type="ransomware",
         breach=date(2023, 2, 27), disc=date(2023, 3, 14), published="Dark-web leak site", total=412_000,
         identifiers=[("name", "full"), ("contact", "full"), ("birth_date", "exact"), ("sex", "full"), ("insurance_id", "full")],
         cats=None,
         desc="Attackers encrypted the hospital's systems and published 1.2 TB of patient files after the ransom was refused. "
              "The files contain admission records, discharge letters, imaging reports and billing data."),
    dict(id="INC-2024-02", title="LabNord Diagnostics exposed storage bucket", source="SRC-LAB", type="misconfiguration",
         breach=date(2024, 1, 5), disc=date(2024, 1, 22), published="Publicly reachable cloud storage", total=1_900_000,
         identifiers=[("name", "full"), ("contact", "full"), ("birth_date", "exact"), ("sex", "full")],
         cats=["lab_results", "genetic"],
         desc="A cloud storage bucket holding lab reports and genetic test results was reachable without a password for 17 days. "
              "Security researchers found it and the data was already copied by third parties."),
    dict(id="INC-2024-03", title="FitBand Cloud credential-stuffing attack", source="SRC-WEAR", type="credential_stuffing",
         breach=date(2024, 7, 30), disc=date(2024, 8, 9), published="Sold on a criminal marketplace", total=640_000,
         identifiers=[("name", "full"), ("contact", "full"), ("birth_date", "exact"), ("sex", "full")],
         cats=["wearable_activity", "wearable_heart", "location"],
         desc="Attackers reused passwords from older leaks to take over user accounts and downloaded activity, heart-rate and GPS histories."),
    dict(id="INC-2025-04", title="DIAB-NET registry export leak", source="SRC-REG", type="insider",
         breach=date(2025, 2, 3), disc=date(2025, 2, 18), published="Shared on a data-trading forum", total=18_500,
         identifiers=[("birth_date", "year"), ("sex", "full"), ("region", "postal3")],
         cats=["diagnoses", "lab_results", "medications", "genetic"],
         desc="A research export for a partner institute was copied by an insider. The data is pseudonymised (no names), but contains "
              "year of birth, 3-digit postcode, sex, diagnoses, lab values, medication and genetic markers."),
    dict(id="INC-2025-05", title="BKK Nordlicht insurer data theft", source="SRC-INS", type="hacking",
         breach=date(2025, 5, 20), disc=date(2025, 6, 30), published="Offered for sale on a hacking forum", total=2_300_000,
         identifiers=[("name", "full"), ("contact", "full"), ("birth_date", "exact"), ("sex", "full"), ("insurance_id", "full")],
         cats=["claims"],
         desc="A targeted intrusion copied the member database including insurance numbers and billing claims with diagnoses."),
    dict(id="INC-2026-06", title="ApoDirekt web-shop breach", source="SRC-PHARM", type="sql_injection",
         breach=date(2026, 8, 29), disc=date(2026, 9, 12), published="Posted on a hacker forum", total=310_000,
         identifiers=[("name", "full"), ("contact", "full")],
         cats=["medications"],
         desc="A SQL-injection flaw in the online pharmacy shop exposed customer names, addresses and complete order histories including prescription drugs."),
]


# ------------------------------------------------------------------------------ studies
def _items(*rows) -> list[StudyItem]:
    return [StudyItem(category=c, required=req, default_level=d, allowed_levels=list(al), reason=why) for c, req, d, al, why in rows]


STUDIES: list[Study] = [
    Study(
        id="STUDY-DIAB", title="DIAB-NET: Long-term outcomes in diabetes", short_title="DIAB-NET",
        institution="Lindenberg University Hospital", principal_investigator="Prof. Dr. Mira Lindqvist",
        summary="Find out which therapies keep blood sugar stable for decades and prevent complications.",
        purpose="Compare treatment strategies across 20,000 people with diabetes over 10 years to personalise future therapy.",
        duration_months=120, retention_years=15, participants_target=20000,
        pseudonymisation="Trusted third party replaces your identity with a random study code; the research team never sees your name.",
        safeguards=["Data processed in a secure analysis environment (no download)", "Only EU-based researchers", "Yearly external privacy audit"],
        third_party_sharing="Aggregated, de-identified results may be shared with a pharmaceutical partner.",
        ethics_approval="Ethics committee Lindenberg, vote 2025/114", exposure_likelihood="medium", tags=["diabetes", "long-term", "registry"],
        requested=_items(
            ("birth_date", True, "year", ["month", "year"], "Age is needed to compare outcomes between age groups."),
            ("sex", True, "full", ["full"], "Treatment response differs between sexes."),
            ("region", True, "postal3", ["postal3", "state"], "Regional differences in care quality."),
            ("diagnoses", True, "icd_full", ["icd_full", "icd_chapter"], "Diabetes type and complications."),
            ("lab_results", True, "full", ["full", "summary"], "HbA1c and glucose trends are the main outcome."),
            ("medications", True, "full", ["full", "class"], "Which therapy was used."),
            ("wearable_activity", False, "daily", ["full", "daily"], "Physical activity influences blood sugar."),
            ("lifestyle", False, "full", ["full"], "Smoking, alcohol and diet questionnaire."),
            ("genetic", False, "panel", ["panel"], "Optional: markers associated with diabetes risk."),
        )),
    Study(
        id="STUDY-SLEEP", title="SleepWell: Sleep and heart health", short_title="SleepWell",
        institution="Institute for Sleep & Cardiovascular Research", principal_investigator="Dr. Jonas Albrecht",
        summary="Does poor sleep damage the heart? We analyse wearable data of volunteers.",
        purpose="Link nightly sleep patterns and heart-rate data to cardiovascular events over 5 years.",
        duration_months=60, retention_years=10, participants_target=8000,
        pseudonymisation="Study code assigned by the institute; wearable vendor IDs are removed.",
        safeguards=["Encrypted storage", "Access limited to 6 named researchers"],
        third_party_sharing=None, ethics_approval="Ethics committee Süd, vote 2026/031", exposure_likelihood="medium",
        tags=["wearables", "heart", "sleep"],
        requested=_items(
            ("birth_date", True, "year", ["month", "year"], "Age group."),
            ("sex", True, "full", ["full"], "Sex differences in sleep."),
            ("wearable_activity", True, "daily", ["full", "daily"], "Sleep duration and activity."),
            ("wearable_heart", True, "hr_daily", ["ecg", "hr_daily"], "Resting heart rate; ECG waveforms improve arrhythmia detection."),
            ("vitals", False, "summary", ["full", "summary"], "Blood pressure and weight."),
            ("diagnoses", False, "icd_chapter", ["icd_full", "icd_chapter"], "Pre-existing heart conditions."),
            ("location", False, "coarse", ["full", "coarse"], "Optional: environment (noise, air quality) at your place of residence."),
        )),
    Study(
        id="STUDY-PSY", title="PsyNet: Mental health in primary care", short_title="PsyNet",
        institution="Center for Mental Health Services Research", principal_investigator="Prof. Dr. Elif Kaya",
        summary="How can family doctors recognise depression and anxiety earlier?",
        purpose="Analyse the pathway from first symptoms to treatment to improve early detection in GP practices.",
        duration_months=36, retention_years=10, participants_target=5000,
        pseudonymisation="Pseudonymised by the study centre; free text is manually scrubbed of names.",
        safeguards=["Secure analysis environment", "Free text reviewed by a data-protection officer"],
        third_party_sharing="Pseudonymised data may be shared with partner universities in the EU.",
        ethics_approval="Ethics committee Mitte, vote 2025/207", exposure_likelihood="medium", tags=["mental health", "primary care"],
        requested=_items(
            ("birth_date", True, "year", ["month", "year"], "Age."),
            ("sex", True, "full", ["full"], "Prevalence differs by sex."),
            ("region", True, "state", ["postal3", "state"], "Urban vs. rural access to care."),
            ("mental_health", True, "full", ["full", "summary"], "Diagnoses and therapy course."),
            ("medications", True, "class", ["full", "class"], "Treatment type."),
            ("diagnoses", False, "icd_chapter", ["icd_full", "icd_chapter"], "Co-existing conditions."),
            ("lifestyle", False, "full", ["full"], "Lifestyle factors."),
            ("documents", False, "full", ["full"], "Optional: doctor's letters for text analysis."),
        )),
    Study(
        id="STUDY-GENOME", title="GenomeNorth: Population genomics", short_title="GenomeNorth",
        institution="GenomeNorth Consortium", principal_investigator="Prof. Dr. Henrik Sander",
        summary="Build a reference genome map of northern Germany to discover disease-related variants.",
        purpose="Sequence 100,000 volunteers and link variants to health records; data is reused for future studies.",
        duration_months=240, retention_years=30, participants_target=100000,
        pseudonymisation="Genomes cannot be made fully anonymous; coded with a study ID, stored separately from health data.",
        safeguards=["Controlled-access database", "Data-access committee reviews each request"],
        third_party_sharing="Approved academic and industry partners worldwide may apply for access.",
        ethics_approval="Ethics committee Nord, vote 2026/012", exposure_likelihood="high", tags=["genetics", "biobank"],
        requested=_items(
            ("birth_date", True, "month", ["month", "year"], "Age."),
            ("sex", True, "full", ["full"], "Sex chromosomes and sex-specific effects."),
            ("region", True, "postal3", ["postal3", "state"], "Ancestry and regional variation."),
            ("genetic", True, "genome", ["genome", "panel"], "Sequencing of your genome."),
            ("diagnoses", True, "icd_full", ["icd_full", "icd_chapter"], "Link variants to diseases."),
            ("lifestyle", False, "full", ["full"], "Environmental factors."),
        )),
    Study(
        id="STUDY-CARDIO", title="CardioReg: Heart-failure registry", short_title="CardioReg",
        institution="CardioReg Consortium", principal_investigator="Prof. Dr. Anja Brenner",
        summary="A national registry that tracks how people with heart disease fare under different treatments.",
        purpose="Improve guidelines for heart failure and coronary disease by following 15,000 patients for 8 years.",
        duration_months=96, retention_years=15, participants_target=15000,
        pseudonymisation="Registry code issued by a trusted third party; contact data stored separately.",
        safeguards=["Secure analysis environment", "No commercial sharing", "Annual audit by the data-protection authority"],
        third_party_sharing=None, ethics_approval="Ethics committee Ost, vote 2024/402", exposure_likelihood="low",
        tags=["heart", "registry"],
        requested=_items(
            ("birth_date", True, "year", ["month", "year"], "Age."),
            ("sex", True, "full", ["full"], "Sex differences in outcomes."),
            ("region", True, "state", ["postal3", "state"], "Regional care differences."),
            ("diagnoses", True, "icd_full", ["icd_full", "icd_chapter"], "Heart diagnoses."),
            ("procedures", True, "full", ["full", "summary"], "Stents, bypass and valve surgeries."),
            ("medications", True, "full", ["full", "class"], "Treatment regimen."),
            ("lab_results", True, "full", ["full", "summary"], "Cardiac biomarkers and kidney function."),
            ("vitals", True, "full", ["full", "summary"], "Blood pressure and weight."),
            ("imaging", False, "reports", ["reports", "summary"], "Echocardiography reports."),
            ("wearable_heart", False, "hr_daily", ["ecg", "hr_daily"], "Optional rhythm data."),
            ("documents", False, "full", ["full"], "Optional: discharge letters."),
        )),
    Study(
        id="STUDY-VAX", title="VaxWatch: Vaccine safety monitoring", short_title="VaxWatch",
        institution="National Vaccine Safety Network", principal_investigator="Dr. Petra Lenz",
        summary="Monitor side effects of vaccines in real-world use.",
        purpose="Detect rare side effects early by analysing vaccination records of 500,000 volunteers.",
        duration_months=24, retention_years=5, participants_target=500000,
        pseudonymisation="Irreversible pseudonym; only coarse demographic data is collected.",
        safeguards=["Secure analysis environment", "Federal-level security audit", "No third-party sharing"],
        third_party_sharing=None, ethics_approval="Federal ethics board, vote 2026/003", exposure_likelihood="low",
        tags=["vaccines", "safety"],
        requested=_items(
            ("birth_date", True, "year", ["month", "year"], "Age group."),
            ("sex", True, "full", ["full"], "Sex-specific reactions."),
            ("region", True, "state", ["postal3", "state"], "Batch distribution by region."),
            ("vaccinations", True, "full", ["full"], "Vaccine type, batch and date."),
        )),
]


# ------------------------------------------------------------------------------ generator
class _Builder:
    def __init__(self, pid: str, rng: random.Random):
        self.pid, self.rng, self.records, self._n = pid, rng, [], 0
        self.rare = 0.0

    def add(self, category, source, title, value=None, detail=None, d: date = REF_DATE, meta=None, copies=None):
        self._n += 1
        self.records.append(Record(
            id=f"R-{self.pid[2:]}-{self._n:03d}", patient_id=self.pid, source_id=source, category=category, title=title,
            value=value, detail=detail, date=min(d, REF_DATE), meta=meta or {}, copies_at=copies or []))

    def rand_date(self, y0: int, y1: int) -> date:
        start, end = date(y0, 1, 10), min(date(y1, 12, 20), REF_DATE)
        return start + timedelta(days=self.rng.randint(0, max(0, (end - start).days)))


def _slug(s: str) -> str:
    return s.lower().replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")


def _spread(start: date, n: int, rng: random.Random, max_end: date = REF_DATE) -> list[date]:
    """n dates roughly 5-7 months apart starting at ``start`` (clipped to max_end)."""
    out, cur = [], start
    for _ in range(n):
        cur = cur + timedelta(days=rng.randint(150, 220))
        if cur > max_end:
            break
        out.append(cur)
    return out


def _gen_conditions(b: _Builder, spec: dict):
    rng = b.rng
    registry_cut = date(2025, 2, 18)
    for token in spec["conditions"]:
        key, _, yr = token.partition(":")
        c = CONDITIONS[key]
        year = int(yr) if yr else rng.randint(2015, 2022)
        dx_date = b.rand_date(year, year)
        registry = spec.get("registry") and key in ("t1dm", "t2dm")
        copies = ["SRC-REG"] if registry and dx_date <= registry_cut else []
        chapter = CHAPTERS.get(c.chapter, c.chapter)
        b.add(c.category, c.source, c.label, value=c.code, detail=f"Chapter {c.chapter}: {chapter}", d=dx_date,
              meta={"icd": c.code, "chapter": c.chapter}, copies=copies)
        # medications: GP prescription + (optionally) pharmacy orders
        for i, (med, klass) in enumerate(c.meds):
            md = dx_date + timedelta(days=rng.randint(5, 40))
            cp = ["SRC-REG"] if registry and klass == "Antidiabetics" and md <= registry_cut else []
            b.add("medications", "SRC-GP", med, value=klass, detail="Prescription", d=md, meta={"class": klass}, copies=cp)
            if spec.get("pharmacy"):
                for od in _spread(max(md, date(2022, 3, 1)), 3, rng):
                    b.add("medications", "SRC-PHARM", f"Order: {med.split(' ')[0]} (3 packs)", value=klass,
                          detail="Online pharmacy order", d=od, meta={"class": klass})
        # lab values
        for lab, (mean, sd) in c.labs.items():
            name, unit, (lo, hi) = LABS[lab]
            for d in _spread(max(dx_date, WINDOW_START), 7, rng):
                v = max(0.1, rng.gauss(mean, sd))
                flag = "high" if v > hi else "low" if v < lo else "normal"
                b.add("lab_results", "SRC-LAB", name, value=f"{v:.1f} {unit}" if v < 100 else f"{v:.0f} {unit}",
                      detail=f"Reference {lo}–{hi} {unit}", d=d, meta={"unit": unit, "flag": flag, "test": lab, "ref": f"{lo}–{hi}"},
                      copies=["SRC-REG"] if registry and lab in ("hba1c", "glucose") and d <= registry_cut else [])
        for v in c.vitals:
            for d in _spread(max(dx_date, WINDOW_START), 4, rng):
                if v == "bp":
                    s, dia = int(rng.gauss(142, 9)), int(rng.gauss(86, 5))
                    b.add("vitals", "SRC-GP", "Blood pressure", value=f"{s}/{dia} mmHg", d=d, meta={"test": "bp"})
                else:
                    b.add("vitals", "SRC-GP", "Body weight", value=f"{rng.gauss(78, 9):.1f} kg", d=d, meta={"test": "weight"})
        for title, ops in c.procedures:
            b.add("procedures", "SRC-HOSP", title, value=ops, detail="OPS code", d=dx_date + timedelta(days=rng.randint(10, 90)),
                  meta={"ops": ops})
        for title in c.imaging:
            b.add("imaging", "SRC-HOSP", title.split(":")[0], detail=title, d=dx_date + timedelta(days=rng.randint(3, 30)))
        for title in c.documents:
            b.add("documents", "SRC-HOSP", title.split(",")[0], detail=title, d=dx_date + timedelta(days=rng.randint(30, 120)))
        if c.followup:
            for d in _spread(max(dx_date + timedelta(days=200), date(2022, 1, 1)), 5, rng):
                b.add("documents", "SRC-HOSP", f"{c.followup}", detail="Outpatient visit, therapy unchanged.", d=d)
        for cat, src, title, det in c.extra:
            b.add(cat, src, title, detail=det, d=b.rand_date(max(year, 2019), 2025))
        if c.genetic:
            b.add("genetic", "SRC-LAB", "Genetic test", value="Positive", detail=c.genetic, d=dx_date + timedelta(days=60),
                  meta={"gene": "CFTR"})
        if c.rare:
            b.rare = c.rare


def _gen_common(b: _Builder, spec: dict, birth: date):
    rng = b.rng
    # vaccinations
    for name, y in [("Tetanus/diphtheria/pertussis booster", rng.randint(2018, 2022)), ("Influenza", 2024), ("Influenza", 2025),
                    ("COVID-19 booster", 2023)] + ([("Pneumococcal", 2024)] if (REF_DATE.year - birth.year) > 60 else []):
        b.add("vaccinations", "SRC-GP", f"Vaccination: {name}", detail="Batch " + "".join(rng.choices("ABCDEFGH0123456789", k=6)),
              d=b.rand_date(y, y))
    # lifestyle
    smoking = rng.choice(["Never smoker", "Former smoker (quit 2019)", "Occasional smoker"])
    b.add("lifestyle", "SRC-GP", "Lifestyle questionnaire 2023", value=smoking, detail="Alcohol: 2 drinks/week; exercise 3x/week", d=b.rand_date(2023, 2023))
    b.add("lifestyle", "SRC-GP", "Lifestyle questionnaire 2025", value=smoking, detail=f"BMI {rng.uniform(21, 31):.1f}", d=b.rand_date(2025, 2025))
    # insurance claims, half-yearly
    for y in range(2022, 2027):
        for half, (m, d_) in enumerate([(6, 30), (12, 15)], start=1):
            dt = date(y, m, d_)
            if dt > REF_DATE:
                continue
            b.add("claims", "SRC-INS", f"Claims {y} H{half}", value=f"€ {rng.randint(120, 2400)}.{rng.randint(0, 99):02d}",
                  detail=f"{rng.randint(3, 14)} billed services", d=dt)
    # wearable
    if spec.get("wearable"):
        for y in range(2023, 2027):
            for q in range(4):
                dt = date(y, 3 * q + 3, 28)
                if dt > REF_DATE:
                    continue
                b.add("wearable_activity", "SRC-WEAR", f"Activity & sleep Q{q + 1}/{y}",
                      value=f"{rng.randint(5200, 12500):,} steps/day".replace(",", "."),
                      detail=f"Average sleep {rng.randint(5, 8)}h {rng.randint(0, 59):02d}min", d=dt)
                b.add("wearable_heart", "SRC-WEAR", f"Heart rate Q{q + 1}/{y}", value=f"resting {rng.randint(52, 74)} bpm",
                      detail=f"{rng.randint(3, 40)} ECG recordings", d=dt)
        if spec.get("location"):
            for y in range(2023, 2027):
                for half in range(2):
                    dt = date(y, 6 + 6 * half, 20)
                    if dt <= REF_DATE:
                        b.add("location", "SRC-WEAR", f"Location history H{half + 1}/{y}", value=f"{rng.randint(800, 2600)} places",
                              detail="GPS tracks incl. home and workplace", d=dt)
    # genetic panel from a lab test (only when requested for the persona)
    if spec.get("genetic") and not any(r.category == "genetic" for r in b.records):
        b.add("genetic", "SRC-LAB", "Genetic test", value="Completed", detail=spec["genetic"], d=date(2022, 9, 14),
              copies=["SRC-REG"] if spec.get("registry") else [])


def _make_patient(spec: dict, rng: random.Random) -> Patient:
    first = spec.get("first") or rng.choice(FIRST_F if spec["sex"] == "female" else FIRST_M)
    last = spec.get("last") or rng.choice(LAST)
    city, plz, state = CITIES[spec["city"]]
    num = int(spec["id"][2:])
    return Patient(
        id=spec["id"], insurance_id=f"SYN-{num}{rng.randint(1000, 9999)}", first_name=first, last_name=last, sex=spec["sex"],
        birth_date=spec["birth"], street=f"{rng.choice(STREETS)} {rng.randint(1, 98)}", postal_code=plz, city=city, state=state,
        email=f"{_slug(first)}.{_slug(last)}@example.org", phone=f"+49 {rng.randint(30, 89)} 555-{rng.randint(1000, 9999)}",
        insurer=rng.choice(INSURERS) if spec["id"] not in ("P-1002", "P-1005", "P-1008") else INSURERS[0],
        blurb=spec.get("blurb", ""), tags=spec.get("tags", []), wearable=bool(spec.get("wearable")))


def _identifiers(seed: dict) -> list[Identifier]:
    return [Identifier(category=c, level=lv) for c, lv in seed["identifiers"]]



def _ensure_leak_content(spec: dict) -> None:
    """Make sure a persona that is part of a seeded leak actually owns data of the kind that leaked."""
    keys = [t.split(":")[0] for t in spec["conditions"]]
    cs = [CONDITIONS[k] for k in keys]
    leaks = SEED_LEAKS.get(spec["id"], [])
    if "INC-2023-01" in leaks and not any(c.source == "SRC-HOSP" for c in cs):
        spec["conditions"].append("afib")
    if "INC-2024-02" in leaks and not any(c.labs or c.genetic for c in cs):
        spec["conditions"].append("hypothyroid")
    if "INC-2025-04" in leaks and not any(k in ("t1dm", "t2dm") for k in keys):
        spec["conditions"].append("t2dm")
    if "INC-2026-06" in leaks and not any(c.meds for c in cs):
        spec["conditions"].append("htn")

def build_state(seed: int = 42) -> State:
    patients, records = [], []
    specs = [dict(s) for s in PERSONAS]
    # derive flags for random personas from the leak list
    for s in specs:
        leaks = SEED_LEAKS.get(s["id"], [])
        if "INC-2024-03" in leaks:
            s["wearable"] = True
        if "INC-2026-06" in leaks:
            s["pharmacy"] = True
        if "INC-2025-04" in leaks:
            s["registry"] = True
    for spec in specs:
        rng = random.Random(f"{seed}-{spec['id']}")
        p = _make_patient(spec, rng)
        b = _Builder(p.id, rng)
        if "conditions" not in spec:
            spec["conditions"] = rng.sample(RANDOM_POOL, rng.randint(1, 2))
        _ensure_leak_content(spec)
        _gen_conditions(b, spec)
        _gen_common(b, spec, p.birth_date)
        p.rare_bits = b.rare
        patients.append(p)
        records.extend(b.records)

    incidents = []
    by_patient: dict[str, list[Record]] = {}
    for r in records:
        by_patient.setdefault(r.patient_id, []).append(r)
    for sd in INCIDENT_SEEDS:
        inc = Incident(
            id=sd["id"], title=sd["title"], source_id=sd["source"], type=sd["type"], breach_date=sd["breach"], discovered_date=sd["disc"],
            published_on=sd["published"], description=sd["desc"], identifiers=_identifiers(sd), reported_total=sd["total"],
            created_at=datetime.combine(sd["disc"], time(10, 0)))
        for pid, leaks in SEED_LEAKS.items():
            if sd["id"] not in leaks:
                continue
            ids = []
            for r in by_patient[pid]:
                held = r.source_id == sd["source"] or sd["source"] in r.copies_at
                if held and r.date <= sd["breach"] and (sd["cats"] is None or r.category in sd["cats"]):
                    ids.append(r.id)
            inc.affected[pid] = Affected(record_ids=ids, added_at=datetime.combine(sd["disc"], time(12, 0)))
        incidents.append(inc)

    alerts = []
    for pid, leaks in SEED_LEAKS.items():
        ordered = sorted((i for i in incidents if i.id in leaks), key=lambda i: i.discovered_date)
        for n, inc in enumerate(ordered):
            alerts.append(Alert(
                id=f"AL-{pid[2:]}-{n + 1}", patient_id=pid, kind="new_leak", title=f"Your data was found in a leak: {inc.title}",
                body="Open the leak report to see which of your data was exposed and what you can do.",
                created_at=datetime.combine(inc.discovered_date + timedelta(days=3), time(8, 30)), incident_id=inc.id,
                read=n < len(ordered) - 1))

    return State(seeded_at=SEED_NOW, patients=patients, records=records, incidents=incidents, studies=[s.model_copy(deep=True) for s in STUDIES],
                 alerts=alerts)
