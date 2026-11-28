"""Explainable (illustrative, NOT validated) risk model.

Two questions are answered:

1. ``evaluate_release``  - "What is the risk of sharing this data with a study, given what has
   already leaked about me?"  (used by the Android app during consent)
2. ``build_exposure``    - "What is already known about me through leaks, and what does it
   mean?"  (used by the web app and the dashboard)

Core idea (re-identification): every piece of information narrows down the crowd you hide in.
About 26.3 bits are needed to single out one person among 83 million.  Released attributes only
help an attacker to *attach your identity* to a pseudonymised record if the attacker can match
them against something already in hand - i.e. data that has leaked.  So

    bits_linked = sum over released categories of  bits(level) * match_quality
    crowd       = population / 2**bits_linked

and the risk is the probability 1/crowd that the record can be attributed to you.  The harm
score is sensitivity-weighted plus "combination rules" that fire when leaked and newly released
data amplify each other.
"""
from __future__ import annotations

import math
from dataclasses import dataclass, field
from datetime import date, datetime
from typing import Iterable, Optional

from . import schemas as S
from .catalog import (CATEGORIES, DIRECT_IDENTIFIERS, GROUPS, POPULATION, QUASI_IDENTIFIERS, SOURCES, INCIDENT_TYPES, Category)
from .models import Incident, Patient, Record, Study

BITS_NEEDED = math.log2(POPULATION)
IDENTIFIED_WEIGHT = 1.0
PSEUDONYMISED_WEIGHT = 0.5
EXPOSURE_LIKELIHOOD_FLOOR = {"low": 5, "medium": 12, "high": 20}

THRESHOLDS = [
    ("low", "Low", 0, 24, "Hard to link to you; limited harm if it ever leaked."),
    ("moderate", "Moderate", 25, 49, "Worth a second look: could be linked to you or reveal sensitive facts."),
    ("high", "High", 50, 74, "Likely to be attributable to you, or very sensitive. Think carefully."),
    ("critical", "Very high", 75, 100, "Would very probably be linked to you and cause serious harm. Avoid unless essential."),
]
LEVEL_LABEL = {t[0]: t[1] for t in THRESHOLDS}


def level_for(score: float) -> str:
    for lvl, _label, lo, hi, _d in THRESHOLDS:
        if score <= hi:
            return lvl
    return "critical"


def thresholds() -> list[S.RiskThreshold]:
    return [S.RiskThreshold(level=l, label=lab, min_score=lo, max_score=hi, description=d) for l, lab, lo, hi, d in THRESHOLDS]


# ------------------------------------------------------------------ knowledge of the adversary
def is_identified(inc: Incident) -> bool:
    return any(i.category in DIRECT_IDENTIFIERS for i in inc.identifiers)


@dataclass
class KnownCat:
    category: str
    weight: float  # 1.0 if the leak names you, 0.5 if it is pseudonymised
    coverage: float  # share of your records of this category that leaked
    bits_known: float  # most detailed level the adversary holds (bits)
    incidents: list[str] = field(default_factory=list)
    identified: bool = False
    records_leaked: int = 0
    records_total: int = 0


@dataclass
class Knowledge:
    cats: dict[str, KnownCat]
    incidents: list[Incident]
    has_anchor: bool  # attacker holds your name (direct identifier)


def cat_bits(cat: Category, level_id: str, patient: Patient) -> float:
    bits = cat.level(level_id).bits
    if cat.id == "diagnoses" and patient.rare_bits:
        bits += patient.rare_bits if level_id == "icd_full" else patient.rare_bits * 0.3
    return bits


def affecting(patient_id: str, incidents: Iterable[Incident], as_of: Optional[date] = None) -> list[Incident]:
    out = [i for i in incidents if patient_id in i.affected and (as_of is None or i.discovered_date <= as_of)]
    return sorted(out, key=lambda i: (i.discovered_date, i.id))


def build_knowledge(patient: Patient, records: list[Record], incs: list[Incident]) -> Knowledge:
    """``incs`` must already be restricted to incidents that affect ``patient``."""
    rec_index = {r.id: r for r in records}
    totals: dict[str, int] = {}
    for r in records:
        totals[r.category] = totals.get(r.category, 0) + 1
    cats: dict[str, KnownCat] = {}
    leaked_ids: dict[str, set[str]] = {}

    def merge(cat_id: str, weight: float, coverage: float, bits: float, inc_id: str, identified: bool):
        kc = cats.get(cat_id)
        if kc is None:
            cats[cat_id] = KnownCat(cat_id, weight, coverage, bits, [inc_id], identified)
            return
        kc.weight, kc.coverage, kc.bits_known = max(kc.weight, weight), max(kc.coverage, coverage), max(kc.bits_known, bits)
        kc.identified = kc.identified or identified
        if inc_id not in kc.incidents:
            kc.incidents.append(inc_id)

    for inc in incs:
        ident = is_identified(inc)
        w = IDENTIFIED_WEIGHT if ident else PSEUDONYMISED_WEIGHT
        for idf in inc.identifiers:
            cat = CATEGORIES.get(idf.category)
            if cat is None:
                continue
            lvl = cat.level(idf.level) if cat.has_level(idf.level) else cat.levels[0]
            merge(cat.id, w, 1.0, lvl.bits, inc.id, ident)
            if cat.id == "contact":  # an address contains the postcode
                merge("region", w, 1.0, CATEGORIES["region"].levels[0].bits, inc.id, ident)
        for rid in inc.affected[patient.id].record_ids:
            rec = rec_index.get(rid)
            if rec is None:
                continue
            leaked_ids.setdefault(rec.category, set()).add(rid)
            cat = CATEGORIES[rec.category]
            merge(rec.category, w, 0.0, cat_bits(cat, cat.record_level or cat.levels[0].id, patient), inc.id, ident)
    for cat_id, ids in leaked_ids.items():
        kc = cats[cat_id]
        kc.records_leaked, kc.records_total = len(ids), totals.get(cat_id, len(ids))
        kc.coverage = len(ids) / max(1, kc.records_total)
    return Knowledge(cats, incs, any(is_identified(i) for i in incs))


# ------------------------------------------------------------------------------ bits & scores
def crowd_size(bits: float) -> int:
    return max(1, int(round(POPULATION / (2.0 ** min(bits, 200)))))


def reid_probability(bits: float) -> float:
    return min(1.0, 2.0 ** (min(bits, 200) - BITS_NEEDED))


def reid_score_from_p(p: float) -> int:
    """1e-4 -> 0, 1e-3 -> 25, 1e-2 -> 50, 1e-1 -> 75, 1 -> 100 (crowd of 10 000 / 1 000 / 100 / 10 / 1)."""
    return int(round(100 * max(0.0, min(1.0, (math.log10(max(p, 1e-12)) + 4) / 4))))


def linked_bits(kc: Optional[KnownCat], cat: Category, bits: float) -> float:
    if kc is None:
        return 0.0
    return min(bits, kc.bits_known) * kc.weight * (0.5 + 0.5 * kc.coverage) * cat.link_factor


@dataclass
class Scored:
    bits: float
    reid_p: float
    reid: int
    harm: int
    overall: int
    level: str
    drivers: list[S.Driver]
    per_item: dict[str, dict]


def _score(patient: Patient, sel: dict[str, str], know: Optional[Knowledge], floor: int, inc_by_id: dict[str, Incident]) -> Scored:
    total, per = 0.0, {}
    for cid, lv in sel.items():
        cat = CATEGORIES[cid]
        bits = cat_bits(cat, lv, patient)
        kc = know.cats.get(cid) if know else None
        lb = linked_bits(kc, cat, bits)
        base = bits * cat.baseline_factor
        total += max(base, lb)
        per[cid] = {"bits": bits, "linked": lb, "kc": kc}
    p = reid_probability(total)
    reid_raw = reid_score_from_p(p)
    reid = max(floor, reid_raw)
    s_raw = sum(CATEGORIES[c].sensitivity * CATEGORIES[c].level(l).sens_factor for c, l in sel.items())
    harm_base = 100 * (1 - math.exp(-s_raw / 25))
    drivers = _release_drivers(patient, sel, know, reid_raw, inc_by_id)
    harm = int(round(min(100, harm_base + sum(d.points for d in drivers))))
    overall = int(round(math.sqrt(reid * max(harm, 0))))
    return Scored(total, p, reid, harm, overall, level_for(overall), drivers, per)


def _scores_out(sc: Scored) -> S.RiskScores:
    return S.RiskScores(bits=round(sc.bits, 1), crowd_size=crowd_size(sc.bits), reid_probability=sc.reid_p, reid_score=sc.reid,
                        harm_score=sc.harm, overall=sc.overall, level=sc.level)  # type: ignore[arg-type]


def _ref(inc: Incident) -> S.IncidentRef:
    return S.IncidentRef(id=inc.id, title=inc.title, date=inc.discovered_date)


def _severity(points: int) -> str:
    return "high" if points >= 15 else "medium" if points >= 8 else "low"


def _lc(label: str) -> str:
    """Lower-case the first letter of a label unless it starts with an acronym ('ECG ...')."""
    return label if len(label) > 1 and label[1].isupper() else label[0].lower() + label[1:]


def _labels(cats: Iterable[str]) -> str:
    names = [_lc(CATEGORIES[c].label) for c in cats]
    return ", ".join(names[:-1]) + (" and " if len(names) > 1 else "") + names[-1] if names else ""


def _release_drivers(patient: Patient, sel: dict[str, str], know: Optional[Knowledge], reid_raw: int,
                     inc_by_id: dict[str, Incident]) -> list[S.Driver]:
    out: list[S.Driver] = []

    def known(c: str) -> bool:
        return know is not None and c in know.cats

    def refs(cats: Iterable[str]) -> list[S.IncidentRef]:
        ids: list[str] = []
        for c in cats:
            if know and c in know.cats:
                ids += [i for i in know.cats[c].incidents if i not in ids]
        return [_ref(inc_by_id[i]) for i in ids if i in inc_by_id]

    def add(id_: str, title: str, text: str, pts: int, cats: list[str], with_refs: bool = True):
        out.append(S.Driver(id=id_, title=title, text=text, severity=_severity(pts), points=pts, categories=cats,  # type: ignore[arg-type]
                            incidents=refs(cats) if with_refs else []))

    anchor = bool(know and know.has_anchor)
    overlap = [c for c in sel if known(c)]
    # --- leak-dependent ---------------------------------------------------------------------------
    if anchor and overlap and reid_raw >= 25:
        add("identity_link", "Your name can be attached to this data",
            f"Your name and contact details are already circulating from earlier leaks. The data you would share overlaps with that "
            f"leaked data ({_labels(overlap)}), so someone holding the leaked file could find your record in the study data and put your "
            f"name on it.", 10 + min(12, 3 * len(overlap)), overlap)
    qis = [c for c in sel if c in QUASI_IDENTIFIERS and known(c) and know.cats[c].weight >= 1.0]  # type: ignore[union-attr]
    if len(qis) >= 2:
        add("qi_triangulation", "Birth date, postcode and sex are already known",
            f"{_labels(qis).capitalize()} are the classic combination that identifies most people. They are already known together with "
            f"your name, so sharing them again (even in generalised form) gives an attacker an easy match.", 8, qis)
    if known("diagnoses") and any(c in sel for c in ("medications", "lab_results", "vitals")):
        extra = [c for c in ("medications", "lab_results", "vitals") if c in sel]
        add("diagnosis_course", "Leaked diagnosis + treatment details",
            f"Your diagnoses have already leaked. Adding {_labels(extra)} reveals how severe your condition is and how well it is controlled, "
            f"which insurers or employers could misuse.", 8, ["diagnoses"] + extra)
    if known("insurance_id") and any(c in sel for c in ("claims", "diagnoses", "procedures")):
        add("insurance_misuse", "Insurance number already leaked",
            "With your leaked insurance number, new billing or diagnosis data makes medical identity theft and fraudulent claims easier.",
            8, ["insurance_id"] + [c for c in ("claims", "diagnoses", "procedures") if c in sel])
    series = [c for c in sel if CATEGORIES[c].time_series and known(c)]
    if series:
        add("series_continuity", "Old measurements already leaked",
            f"Your earlier {_labels(series)} are in circulation. New values continue the same time series, which makes matching easy.", 6, series)
    if (sel.get("location") == "full" or sel.get("wearable_activity") == "full") and (known("location") or known("contact")):
        cats = [c for c in ("location", "wearable_activity") if sel.get(c) == "full"]
        add("location_routine", "Daily routine + known home address",
            "Fine-grained movement and activity data reveals when you are away from home. Combined with your known address that is a "
            "stalking and burglary risk.", 8, cats + [c for c in ("location", "contact") if known(c)])
    pseudo = [c for c in sel if known(c) and not know.cats[c].identified]  # type: ignore[union-attr]
    if pseudo:
        add("pseudonym_profile", "A pseudonymised copy of your data is circulating",
            f"A leaked research file already holds {_labels(pseudo)} under a pseudonym. New data can be linked to that profile and "
            f"make it richer and easier to attribute.", 6, pseudo)
    if know and len(know.incidents) >= 3 and anchor and overlap:
        add("accumulation", "Several leaks can be merged",
            f"Your data appears in {len(know.incidents)} separate leaks. Attackers routinely merge such files into one profile; every new "
            f"data release adds to it.", 6, overlap[:3])
    if sel.get("wearable_heart") == "ecg":
        add("biometric_ecg", "ECG waveforms are biometric",
            "An ECG trace is as individual as a fingerprint and can be matched across data sets. It cannot be changed if it leaks."
            + (" Your heart data has already leaked once." if known("wearable_heart") else ""), 8 + (4 if known("wearable_heart") else 0),
            ["wearable_heart"])
    # --- independent of leaks ---------------------------------------------------------------------
    if "genetic" in sel:
        pts = 15 + (10 if anchor else 0) + (6 if known("genetic") else 0)
        txt = ("Genetic data never changes and also reveals information about your relatives, who cannot consent. "
               "It is inherently identifying: it can be matched with genealogy databases.")
        if known("genetic"):
            txt += " Your genetic data has already leaked; you cannot 'rotate' a genome like a password."
        add("genetic_permanent", "Genetic data is permanent and shared with your family", txt, pts, ["genetic"])
    if "mental_health" in sel and anchor:
        add("mental_stigma", "Mental-health data + known identity",
            "Mental-health information tied to your name carries a high risk of stigma, discrimination and blackmail.", 12, ["mental_health"],
            with_refs=False)
    if patient.rare_bits >= 4 and "diagnoses" in sel:
        add("rare_condition", "A rare diagnosis is unique in itself",
            "Your diagnosis affects very few people. Even without other details it can single you out.", 10, ["diagnoses"], with_refs=False)
    out.sort(key=lambda d: -d.points)
    return out


# ------------------------------------------------------------------------------- previews
def preview(patient: Patient, cat: Category, level_id: str, recs: list[Record]) -> str:
    c = cat.id
    if c == "birth_date":
        d = patient.birth_date
        return {"exact": d.strftime("%d %b %Y"), "month": d.strftime("%b %Y")}.get(level_id, str(d.year))
    if c == "sex":
        return patient.sex
    if c == "region":
        return {"postal5": f"{patient.postal_code} {patient.city}", "postal3": f"{patient.postal_code[:3]}xx"}.get(level_id, patient.state)
    if c == "diagnoses":
        if level_id == "icd_chapter":
            return "Chapters " + ", ".join(sorted({r.meta.get("chapter", "?") for r in recs})) if recs else "none recorded"
        codes = sorted({r.meta.get("icd", r.value or "?") for r in recs})
        return (", ".join(codes[:4]) + (f" +{len(codes) - 4} more" if len(codes) > 4 else "")) if codes else "none recorded"
    if c == "medications":
        if level_id == "class":
            return ", ".join(sorted({r.meta.get("class", "?") for r in recs})) or "none recorded"
        names = sorted({r.title.split(" ")[0] for r in recs if r.source_id != "SRC-PHARM"})
        return (", ".join(names[:3]) + (f" +{len(names) - 3} more" if len(names) > 3 else "")) if names else "none recorded"
    n = len(recs)
    if n == 0:
        return "nothing recorded"
    return f"{n} entries" if level_id == cat.levels[0].id else f"summary of {n} entries"


# -------------------------------------------------------------------------- release evaluation
def validate_selections(study: Study, selections: list[S.SelectionIn]) -> dict[str, str]:
    by_item = {i.category: i for i in study.requested}
    sel: dict[str, str] = {}
    for s in selections:
        item = by_item.get(s.category)
        if item is None:
            raise ValueError(f"Study {study.id} does not request {s.category!r}")
        if s.level not in item.allowed_levels:
            raise ValueError(f"Level {s.level!r} is not allowed for {s.category!r} (allowed: {', '.join(item.allowed_levels)})")
        sel[s.category] = s.level
    missing = [i.category for i in study.requested if i.required and i.category not in sel]
    if missing:
        raise ValueError("Required data missing: " + ", ".join(missing))
    return sel


def default_selections(study: Study) -> list[S.SelectionIn]:
    """The minimum request: required items only, at the study's default granularity (optional items are opt-in)."""
    return [S.SelectionIn(category=i.category, level=i.default_level) for i in study.requested if i.required]


def _summary(base: Scored, cur: Scored, n_leaks: int) -> str:
    cl, bl = LEVEL_LABEL[cur.level].lower(), LEVEL_LABEL[base.level].lower()
    crowd = crowd_size(cur.bits)
    who = "person" if crowd == 1 else "people"
    if n_leaks == 0:
        return (f"None of your data is known to be leaked, so this study carries a {cl} risk ({cur.overall}/100). "
                f"About {crowd:,} {who} would fit the profile you release.")
    s = f"leak{'s' if n_leaks != 1 else ''}"
    if cur.level != base.level:
        return (f"Because of {n_leaks} earlier {s}, sharing this data carries a {cl} risk ({cur.overall}/100) instead of {bl} ({base.overall}/100). "
                f"With what an attacker already has, only about {crowd:,} {who} would fit the released profile (without the leaks: {crowd_size(base.bits):,}).")
    if cur.overall > base.overall + 2:
        return (f"Your earlier {s} raise the risk from {base.overall} to {cur.overall} out of 100; it stays {cl}. "
                f"About {crowd:,} {who} would fit the released profile.")
    return f"Your earlier {s} do not change the picture for this study: the risk stays {cl} ({cur.overall}/100)."


def evaluate_release(patient: Patient, records: list[Record], incidents: list[Incident], study: Study,
                     selections: Optional[list[S.SelectionIn]] = None, as_of: Optional[date] = None) -> S.RiskEvaluation:
    selections = selections if selections is not None else default_selections(study)
    sel = validate_selections(study, selections)
    incs = affecting(patient.id, incidents, as_of)
    inc_by_id = {i.id: i for i in incs}
    know = build_knowledge(patient, records, incs)
    floor = EXPOSURE_LIKELIHOOD_FLOOR[study.exposure_likelihood]
    rec_by_cat: dict[str, list[Record]] = {}
    for r in records:
        rec_by_cat.setdefault(r.category, []).append(r)
    # categories the person has no data in contribute nothing to what would be released
    active = {c: l for c, l in sel.items() if CATEGORIES[c].group in ("identity", "demographic") or c in rec_by_cat}
    base = _score(patient, active, None, floor, inc_by_id)
    cur = _score(patient, active, know, floor, inc_by_id)
    required = {i.category: i.required for i in study.requested}
    items = []
    for cid, lv in sel.items():
        cat = CATEGORIES[cid]
        if cid not in active:
            items.append(S.RiskItem(category=cid, label=cat.label, group=cat.group, level=lv, level_label=cat.level(lv).label,
                                    required=required[cid], bits=0.0, sensitivity=cat.sensitivity, has_data=False, leaked=False, leak_coverage=0.0,
                                    leaked_in=[], linked_bits=0.0, record_count=0, preview="You have no data in this category"))
            continue
        kc = cur.per_item[cid]["kc"]
        recs = rec_by_cat.get(cid, [])
        items.append(S.RiskItem(
            category=cid, label=cat.label, group=cat.group, level=lv, level_label=cat.level(lv).label, required=required[cid],
            bits=round(cur.per_item[cid]["bits"], 1), sensitivity=cat.sensitivity, has_data=True, leaked=kc is not None,
            leak_coverage=round(kc.coverage, 2) if kc else 0.0, leaked_in=[_ref(inc_by_id[i]) for i in kc.incidents] if kc else [],
            linked_bits=round(cur.per_item[cid]["linked"], 1), record_count=len(recs) if recs else (1 if cat.group in ("identity", "demographic") else 0),
            preview=preview(patient, cat, lv, recs)))
    # --- mitigation suggestions: what if the person shared less / coarser data? ------------------------
    sugg: list[S.Suggestion] = []
    for it in study.requested:
        if it.category not in active:
            continue
        cat = CATEGORIES[it.category]
        if not it.required:
            alt = {k: v for k, v in active.items() if k != it.category}
            sc = _score(patient, alt, know, floor, inc_by_id)
            sugg.append(S.Suggestion(kind="drop", category=it.category, label=f"Do not share {cat.label.lower()}", from_level=sel[it.category],
                                     to_level=None, new_overall=sc.overall, new_level=sc.level, reduction=cur.overall - sc.overall))  # type: ignore[arg-type]
        order = [lv.id for lv in cat.levels]
        coarser = [l for l in it.allowed_levels if order.index(l) > order.index(sel[it.category])]
        if coarser:
            target = max(coarser, key=order.index)
            alt = dict(active)
            alt[it.category] = target
            sc = _score(patient, alt, know, floor, inc_by_id)
            sugg.append(S.Suggestion(kind="coarsen", category=it.category,
                                     label=f"Share {cat.label.lower()} as '{cat.level(target).label}' instead of '{cat.level(sel[it.category]).label}'",
                                     from_level=sel[it.category], to_level=target, new_overall=sc.overall, new_level=sc.level,  # type: ignore[arg-type]
                                     reduction=cur.overall - sc.overall))
    sugg = sorted((s for s in sugg if s.reduction >= 2), key=lambda s: -s.reduction)[:6]
    return S.RiskEvaluation(
        study_id=study.id, patient_id=patient.id, selections=[S.SelectionIn(category=c, level=l) for c, l in sel.items()],
        population=POPULATION, bits_needed=round(BITS_NEEDED, 1), baseline=_scores_out(base), current=_scores_out(cur),
        delta=cur.overall - base.overall, summary=_summary(base, cur, len(incs)), items=items,
        drivers=cur.drivers, suggestions=sugg, exposure_likelihood=study.exposure_likelihood, leak_incident_count=len(incs))


# ------------------------------------------------------------------------------- exposure report
def public_incident(inc: Incident, demo_affected: Optional[int] = None) -> S.IncidentPublic:
    src = SOURCES[inc.source_id]
    cats_seen: dict[str, None] = {}
    return S.IncidentPublic(
        id=inc.id, title=inc.title, source=S.SourceOut(**src.__dict__), type=inc.type, type_label=INCIDENT_TYPES.get(inc.type, inc.type),
        status=inc.status, breach_date=inc.breach_date, discovered_date=inc.discovered_date, published_on=inc.published_on,
        description=inc.description, identifiability="identified" if is_identified(inc) else "pseudonymised",
        identifiers=[S.IdentifierOut(category=i.category, label=CATEGORIES[i.category].label, level=i.level,
                                     level_label=CATEGORIES[i.category].level(i.level).label if CATEGORIES[i.category].has_level(i.level) else i.level)
                     for i in inc.identifiers if i.category in CATEGORIES],
        categories_exposed=[], reported_total=inc.reported_total,
        demo_affected=len(inc.affected) if demo_affected is None else demo_affected)


def public_incident_with_categories(inc: Incident, records_by_id: dict[str, Record]) -> S.IncidentPublic:
    pub = public_incident(inc)
    seen: dict[str, None] = {}
    for aff in inc.affected.values():
        for rid in aff.record_ids:
            r = records_by_id.get(rid)
            if r:
                seen[r.category] = None
    pub.categories_exposed = [S.CategoryRef(id=c, label=CATEGORIES[c].label, group=CATEGORIES[c].group, sensitivity=CATEGORIES[c].sensitivity)
                              for c in sorted(seen, key=lambda c: -CATEGORIES[c].sensitivity)]
    return pub


def _incident_raw(inc: Incident, patient: Patient, rec_index: dict[str, Record], totals: dict[str, int]) -> tuple[float, dict[str, int]]:
    raw, counts = 0.0, {}
    for idf in inc.identifiers:
        cat = CATEGORIES.get(idf.category)
        if cat:
            lvl = cat.level(idf.level) if cat.has_level(idf.level) else cat.levels[0]
            raw += cat.sensitivity * lvl.sens_factor
    for rid in inc.affected[patient.id].record_ids:
        r = rec_index.get(rid)
        if r:
            counts[r.category] = counts.get(r.category, 0) + 1
    for c, n in counts.items():
        raw += CATEGORIES[c].sensitivity * (0.5 + 0.5 * n / max(1, totals.get(c, n)))
    return raw, counts


def _linkage_for(inc: Incident, patient: Patient, records: list[Record], subset: list[Incident]) -> S.Linkage:
    """Can the pseudonymised leak ``inc`` be attributed to the person using the identified leaks in ``subset``?"""
    identified = [i for i in subset if is_identified(i)]
    own = build_knowledge(patient, records, [inc])
    if not identified:
        return S.Linkage(incident_id=inc.id, title=inc.title, status="unlikely", crowd_size=POPULATION, bits=0.0, shared_categories=[],
                         linked_with=[], text="No leak that contains your name is known, so the pseudonymised copy cannot be attributed to you from leaks alone.")
    ident = build_knowledge(patient, records, identified)
    shared, bits, linked_inc = [], 0.0, []
    for cid, kc in own.cats.items():
        other = ident.cats.get(cid)
        if other is None:
            continue
        cat = CATEGORIES[cid]
        b = min(kc.bits_known, other.bits_known) * cat.link_factor * (0.5 + 0.5 * min(kc.coverage, other.coverage) if cat.group not in ("identity", "demographic") else 1.0)
        bits += b
        shared.append(cid)
        for i in other.incidents:
            if i not in linked_inc:
                linked_inc.append(i)
    k = crowd_size(bits)
    status = "linkable" if k <= 10 else "possible" if k <= 1000 else "unlikely"
    by_id = {i.id: i for i in identified}
    refs = [_ref(by_id[i]) for i in linked_inc if i in by_id]
    if status == "linkable":
        text = (f"The pseudonymised file shares {_labels(shared)} with leaks that contain your name. Only about {k:,} "
                f"{'person fits' if k == 1 else 'people fit'} that combination, so the pseudonym can very probably be attributed to you.")
    elif status == "possible":
        text = f"The pseudonymised file shares {_labels(shared)} with named leaks. About {k:,} people fit, so attribution is possible with extra effort."
    else:
        text = "The pseudonymised file has little in common with leaks containing your name; attribution is unlikely for now."
    return S.Linkage(incident_id=inc.id, title=inc.title, status=status, crowd_size=k, bits=round(bits, 1), shared_categories=shared,  # type: ignore[arg-type]
                     linked_with=refs, text=text)


def _index(patient: Patient, records: list[Record], subset: list[Incident], rec_index, totals) -> int:
    if not subset:
        return 0
    prod = 1.0
    for inc in subset:
        raw, _ = _incident_raw(inc, patient, rec_index, totals)
        impact = 1 - math.exp(-raw / 30)
        f = 1.0
        if not is_identified(inc):
            f = 1.0 if _linkage_for(inc, patient, records, subset).status == "linkable" else 0.6
        prod *= 1 - impact * f
    return int(round(100 * (1 - prod)))


def _with_bonus(base_idx: int, bonus: int) -> int:
    """Insight points close part of the remaining gap to 100 (diminishing returns, no hard saturation)."""
    return int(round(base_idx + (100 - base_idx) * min(0.6, bonus / 40)))


def _meaning(inc: Incident, role: str, counts: dict[str, int]) -> str:
    cats = sorted(counts, key=lambda c: -CATEGORIES[c].sensitivity)
    what = _labels(cats[:4]) if cats else "identity data only"
    if role == "identified":
        names = [i.category for i in inc.identifiers if i.category in DIRECT_IDENTIFIERS]
        return (f"The leaked file contains your {_labels(names)} together with {what}. Anyone who holds it can see which medical data belongs "
                f"to you.")
    return (f"The file does not contain your name (it is pseudonymised), but it holds {what} together with generalised personal details. "
            f"It can become attributable to you if it is combined with another leak.")


def _insights(patient: Patient, know: Knowledge, incs: list[Incident], linkage: list[S.Linkage]) -> tuple[list[S.Insight], int]:
    out: list[S.Insight] = []
    pts = 0
    by_id = {i.id: i for i in incs}

    def refs(ids: Iterable[str]) -> list[S.IncidentRef]:
        return [_ref(by_id[i]) for i in dict.fromkeys(ids) if i in by_id]

    def add(id_, title, text, sev, ids, cats, p=0):
        nonlocal pts
        out.append(S.Insight(id=id_, title=title, text=text, severity=sev, incidents=refs(ids), categories=list(cats)))
        pts += p

    ident_clin = [(i, c) for i in incs if is_identified(i) for c in know.cats if i.id in know.cats[c].incidents and CATEGORIES[c].group in ("clinical", "sensitive")]
    if ident_clin:
        cats = list(dict.fromkeys(c for _, c in ident_clin))
        add("identity_plus_clinical", "Your identity is tied to your medical data",
            f"Leaks that contain your name also hold your {_labels(cats[:5])}. Anyone with these files can read your medical history with your name on it.",
            "high", [i.id for i, _ in ident_clin], cats)
    if any(lk.status == "linkable" for lk in linkage):
        pts += 10  # shown as a 'linkage' finding, not repeated as an insight
    if "genetic" in know.cats:
        add("genetic_permanent", "Your genetic data is exposed - permanently",
            "A genome cannot be changed. It also reveals information about your parents, siblings and children.", "high",
            know.cats["genetic"].incidents, ["genetic"], 15)
    if "mental_health" in know.cats and know.cats["mental_health"].identified:
        add("mental_stigma", "Mental-health information is exposed", "Exposure of psychiatric information can lead to stigma and blackmail.",
            "high", know.cats["mental_health"].incidents, ["mental_health"], 8)
    if "location" in know.cats:
        add("location_stalking", "Your movement history is exposed",
            "GPS tracks reveal your home, workplace and routines. Combined with your address this is a stalking and burglary risk.", "medium",
            know.cats["location"].incidents, ["location"], 6)
    if "insurance_id" in know.cats:
        add("insurance_identity_theft", "Your insurance number is exposed",
            "Criminals can use it to bill treatments in your name (medical identity theft) or to impersonate you towards the insurer.", "medium",
            know.cats["insurance_id"].incidents, ["insurance_id"], 4)
    phish = [c for c in ("medications", "diagnoses", "claims") if c in know.cats and know.cats[c].identified]
    if phish and "contact" in know.cats:
        add("targeted_phishing", "Expect convincing phishing",
            f"Attackers know your address and details such as your {_labels(phish)}. Messages that mention your pharmacy, doctor or insurer may be scams.",
            "medium", know.cats["contact"].incidents, ["contact"] + phish)
    if patient.rare_bits >= 4 and "diagnoses" in know.cats and know.cats["diagnoses"].identified:
        add("rare_condition", "A rare diagnosis makes you easy to recognise",
            "Few people share your diagnosis, so even partial data about it points to you.", "medium", know.cats["diagnoses"].incidents, ["diagnoses"])
    if len(incs) >= 3:
        add("accumulation", "Leaks accumulate",
            f"Your data appears in {len(incs)} separate leaks. Combining them gives an attacker a far fuller picture than any single leak.",
            "medium", [i.id for i in incs], list(know.cats)[:4], 5)
    repeat = [c for c, kc in know.cats.items() if len(kc.incidents) >= 2 and CATEGORIES[c].group in ("clinical", "sensitive", "wearable", "administrative")]
    if repeat:
        add("repeat_exposure", "Same data leaked more than once", f"Your {_labels(repeat)} appear in more than one leak, so deleting one copy would not help.",
            "low", [i for c in repeat for i in know.cats[c].incidents], repeat)
    order = {"high": 0, "medium": 1, "low": 2, "info": 3}
    out.sort(key=lambda x: order[x.severity])
    return out, min(20, pts)


def _actions(patient: Patient, know: Knowledge, incs: list[Incident], insights: list[S.Insight]) -> list[S.ActionItem]:
    acts: list[S.ActionItem] = []
    ids = {i.id for i in insights}
    if not incs:
        return [S.ActionItem(id="stay_alert", title="Keep leak alerts switched on", priority=3,
                             text="We will notify you if your data shows up in a future leak."),
                S.ActionItem(id="review_consents", title="Check research consents regularly", priority=3,
                             text="Before sharing data with a study, look at its risk evaluation in the MedLeakCheck Record app.")]
    ins_inc = next((i for i in incs if "insurance_id" in [x.category for x in i.identifiers]), None)
    if ins_inc:
        src = SOURCES[ins_inc.source_id].name
        acts.append(S.ActionItem(id="new_insurance_number", priority=1, title=f"Ask {src} for a new insurance number",
                                 text="Your insurance number was leaked. Request a replacement card and ask whether they can monitor for misuse."))
    if "targeted_phishing" in ids:
        acts.append(S.ActionItem(id="phishing", priority=1, title="Be suspicious of messages about your health",
                                 text="Do not click links in mails or SMS that mention your pharmacy, doctor or insurer. Call them using a number you already trust."))
    wear = next((i for i in incs if i.source_id == "SRC-WEAR"), None)
    if wear:
        acts.append(S.ActionItem(id="wearable_password", priority=1, title="Change your wearable-account password and enable 2-factor login",
                                 text="Credential-stuffing attacks reuse passwords. Use a unique password and delete location history you do not need."))
    if "genetic_permanent" in ids:
        acts.append(S.ActionItem(id="genetic_counselling", priority=2, title="Talk to a genetic counsellor",
                                 text="Your genetic data is exposed. A counsellor can explain what it reveals about you and your family."))
    if "location_stalking" in ids:
        acts.append(S.ActionItem(id="location_safety", priority=2, title="Review your personal-safety exposure",
                                 text="Check who might know your home address and routines, and tell people close to you."))
    ident = [i for i in incs if is_identified(i)]
    if ident:
        names = ", ".join(sorted({SOURCES[i.source_id].name for i in ident}))
        acts.append(S.ActionItem(id="gdpr_rights", priority=2, title="Exercise your data-protection rights",
                                 text=f"Ask {names} for a copy of your data and for details of the incident (GDPR Art. 15). You may also be entitled to compensation (Art. 82)."))
    acts.append(S.ActionItem(id="research_check", priority=2, title="Check the risk before joining research",
                             text="Because of these leaks, sharing even pseudonymised data can be riskier for you than for others. The MedLeakCheck Record app evaluates this for every study."))
    acts.append(S.ActionItem(id="monitor", priority=3, title="Keep leak alerts switched on", text="We will tell you when new leaks affect you."))
    return sorted(acts, key=lambda a: a.priority)


def patient_out(p: Patient, today: Optional[date] = None) -> S.PatientOut:
    today = today or date.today()
    age = today.year - p.birth_date.year - ((today.month, today.day) < (p.birth_date.month, p.birth_date.day))
    return S.PatientOut(id=p.id, insurance_id=p.insurance_id, first_name=p.first_name, last_name=p.last_name, name=p.name, sex=p.sex,
                        birth_date=p.birth_date, age=age, street=p.street, postal_code=p.postal_code, city=p.city, state=p.state,
                        email=p.email, phone=p.phone, insurer=p.insurer)


def _cat_out(cid: str) -> tuple[str, str, int]:
    c = CATEGORIES[cid]
    return c.label, c.group, c.sensitivity


def build_exposure(patient: Patient, records: list[Record], incidents: list[Incident], now: Optional[datetime] = None,
                   as_of: Optional[date] = None) -> S.ExposureReport:
    now = now or datetime.now()
    incs = affecting(patient.id, incidents, as_of)
    rec_index = {r.id: r for r in records}
    totals: dict[str, int] = {}
    for r in records:
        totals[r.category] = totals.get(r.category, 0) + 1
    know = build_knowledge(patient, records, incs)
    linkage = [_linkage_for(i, patient, records, incs) for i in incs if not is_identified(i)]
    link_by_inc = {l.incident_id: l for l in linkage}

    exp_incidents: list[S.ExposureIncident] = []
    for inc in incs:
        raw, counts = _incident_raw(inc, patient, rec_index, totals)
        role = "identified" if is_identified(inc) else "pseudonymised"
        pub = public_incident(inc)
        exp_cats = []
        for c in sorted(counts, key=lambda c: -CATEGORIES[c].sensitivity):
            lab, grp, sens = _cat_out(c)
            exp_cats.append(S.ExposureCategory(category=c, label=lab, group=grp, sensitivity=sens, records_leaked=counts[c],
                                               records_total=totals.get(c, counts[c]), incident_ids=[inc.id], identified=role == "identified"))
        pub.categories_exposed = [S.CategoryRef(id=e.category, label=e.label, group=e.group, sensitivity=e.sensitivity) for e in exp_cats]
        f = 1.0 if role == "identified" or link_by_inc[inc.id].status == "linkable" else 0.6
        exp_incidents.append(S.ExposureIncident(
            incident=pub, role=role, impact=int(round(100 * (1 - math.exp(-raw / 30)) * f)), records_leaked=sum(counts.values()),  # type: ignore[arg-type]
            categories=exp_cats, identifiers=pub.identifiers, added_at=inc.affected[patient.id].added_at, meaning=_meaning(inc, role, counts)))

    data_map = []
    for cid, kc in sorted(know.cats.items(), key=lambda kv: (-CATEGORIES[kv[0]].sensitivity, kv[0])):
        lab, grp, sens = _cat_out(cid)
        data_map.append(S.ExposureCategory(category=cid, label=lab, group=grp, sensitivity=sens, records_leaked=kc.records_leaked,
                                           records_total=kc.records_total, incident_ids=kc.incidents, identified=kc.identified))

    insights, bonus = _insights(patient, know, incs, linkage)
    base_idx = _index(patient, records, incs, rec_index, totals)
    index = _with_bonus(base_idx, bonus if incs else 0)

    timeline, seen_cats = [], set()
    for n, inc in enumerate(incs, start=1):
        sub = incs[:n]
        k_sub = build_knowledge(patient, records, sub)
        lk_sub = [_linkage_for(i, patient, records, sub) for i in sub if not is_identified(i)]
        _, b = _insights(patient, k_sub, sub, lk_sub)
        idx = _with_bonus(_index(patient, records, sub, rec_index, totals), b)
        new = [c for c in k_sub.cats if c not in seen_cats]
        seen_cats.update(new)
        timeline.append(S.TimelinePoint(date=inc.discovered_date, incident_id=inc.id, title=inc.title, exposure_after=idx,
                                        level_after=level_for(idx), new_categories=new))  # type: ignore[arg-type]

    n_ident = sum(1 for i in incs if is_identified(i))
    level = level_for(index)
    if not incs:
        headline = "Good news: we found no leaks of your medical data."
    else:
        headline = (f"Your medical data appears in {len(incs)} known leak{'s' if len(incs) != 1 else ''}. "
                    f"Exposure level: {LEVEL_LABEL[level].lower()}.")
    totals_out = S.ExposureTotals(
        incidents=len(incs), identified_incidents=n_ident, pseudonymised_incidents=len(incs) - n_ident, categories=len(know.cats),
        records_leaked=sum(kc.records_leaked for kc in know.cats.values()), records_total=len(records),
        first_leak=incs[0].discovered_date if incs else None, latest_leak=incs[-1].discovered_date if incs else None)
    return S.ExposureReport(
        patient=patient_out(patient), generated_at=now, exposure_index=index, level=level, headline=headline,  # type: ignore[arg-type]
        totals=totals_out, incidents=list(reversed(exp_incidents)), categories=data_map, timeline=timeline, linkage=linkage,
        insights=insights, actions=_actions(patient, know, incs, insights))
