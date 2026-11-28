"""Unit tests of the risk engine against the seeded synthetic data."""
import math
from datetime import datetime

import pytest

from app import risk
from app import schemas as S
from app.catalog import CATEGORIES, POPULATION
from app.models import Affected


def ev(store, pid, sid, selections=None):
    p = store.patient(pid)
    return risk.evaluate_release(p, store.records_of(pid), store.state.incidents, store.study(sid), selections)


def coarsest(store, sid):
    out = []
    for it in store.study(sid).requested:
        if it.required:
            order = [l.id for l in CATEGORIES[it.category].levels]
            out.append(S.SelectionIn(category=it.category, level=max(it.allowed_levels, key=order.index)))
    return out


def test_bits_and_crowd_are_consistent():
    assert risk.crowd_size(risk.BITS_NEEDED) == 1
    assert risk.crowd_size(0) == POPULATION
    assert risk.crowd_size(10) == pytest.approx(POPULATION / 1024, rel=0.01)
    assert risk.reid_probability(risk.BITS_NEEDED + 5) == 1.0
    assert risk.reid_probability(risk.BITS_NEEDED - 10) == pytest.approx(2 ** -10, rel=1e-6)


def test_reid_score_scale():
    assert risk.reid_score_from_p(1e-4) == 0
    assert risk.reid_score_from_p(1e-2) == 50
    assert risk.reid_score_from_p(1.0) == 100


def test_levels():
    assert [risk.level_for(x) for x in (0, 24, 25, 49, 50, 74, 75, 100)] == \
        ["low", "low", "moderate", "moderate", "high", "high", "critical", "critical"]


def test_person_without_leaks_current_equals_baseline(store):
    for study in store.state.studies:
        r = ev(store, "P-1004", study.id)  # Jonas: no leaks
        assert r.current == r.baseline
        assert r.drivers == [] or all(d.incidents == [] for d in r.drivers)
        assert r.leak_incident_count == 0


def test_leaks_never_lower_risk(store):
    for pid in ("P-1001", "P-1002", "P-1005", "P-1006"):
        for study in store.state.studies:
            r = ev(store, pid, study.id)
            assert r.current.overall >= r.baseline.overall
            assert r.current.bits >= r.baseline.bits


def test_leaked_overlap_raises_risk_for_diabetes_study(store):
    r = ev(store, "P-1001", "STUDY-DIAB")  # Lena: identified lab leak + registry leak
    assert r.baseline.level in ("low", "moderate")
    assert r.current.level == "critical"
    assert any(d.id == "identity_link" for d in r.drivers)
    assert r.current.crowd_size < 10 < r.baseline.crowd_size
    assert all(i.leaked for i in r.items if i.category in ("birth_date", "sex", "region", "lab_results"))


def test_coarsening_reduces_risk(store):
    full = ev(store, "P-1002", "STUDY-CARDIO")
    coarse = ev(store, "P-1002", "STUDY-CARDIO", coarsest(store, "STUDY-CARDIO"))
    assert coarse.current.overall < full.current.overall
    assert coarse.current.level != "critical"


def test_suggestions_are_valid_and_reduce_risk(store):
    r = ev(store, "P-1002", "STUDY-DIAB")
    assert r.suggestions
    assert all(s.reduction >= 2 and s.new_overall < r.current.overall for s in r.suggestions)
    top = r.suggestions[0]
    # applying the top suggestion reproduces the promised score
    sel = {s.category: s.level for s in r.selections}
    if top.kind == "drop":
        sel.pop(top.category)
    else:
        sel[top.category] = top.to_level
    again = ev(store, "P-1002", "STUDY-DIAB", [S.SelectionIn(category=c, level=l) for c, l in sel.items()])
    assert again.current.overall == top.new_overall


def test_optional_items_are_opt_in(store):
    base = ev(store, "P-1001", "STUDY-DIAB")
    with_genetic = ev(store, "P-1001", "STUDY-DIAB", base.selections + [S.SelectionIn(category="genetic", level="panel")])
    assert "genetic" not in [s.category for s in base.selections]
    assert with_genetic.current.overall >= base.current.overall
    assert any(d.id == "genetic_permanent" for d in with_genetic.drivers)


def test_category_without_data_is_ignored(store):
    r = ev(store, "P-1002", "STUDY-PSY")  # Markus has no mental-health data
    item = next(i for i in r.items if i.category == "mental_health")
    assert item.has_data is False and item.bits == 0
    assert not any(d.id == "mental_stigma" for d in r.drivers)


def test_selection_validation(store):
    study = store.study("STUDY-VAX")
    with pytest.raises(ValueError, match="does not request"):
        risk.validate_selections(study, [S.SelectionIn(category="genetic", level="panel")])
    with pytest.raises(ValueError, match="not allowed"):
        risk.validate_selections(study, [S.SelectionIn(category="birth_date", level="exact")])
    with pytest.raises(ValueError, match="Required data missing"):
        risk.validate_selections(study, [S.SelectionIn(category="sex", level="full")])


def test_as_of_ignores_later_leaks(store):
    p = store.patient("P-1001")
    from datetime import date
    early = risk.evaluate_release(p, store.records_of(p.id), store.state.incidents, store.study("STUDY-DIAB"), as_of=date(2023, 9, 5))
    late = risk.evaluate_release(p, store.records_of(p.id), store.state.incidents, store.study("STUDY-DIAB"))
    assert early.leak_incident_count == 0 and early.current == early.baseline
    assert late.leak_incident_count == 3 and late.current.overall > early.current.overall


def test_exposure_report_lena(store):
    p = store.patient("P-1001")
    e = risk.build_exposure(p, store.records_of(p.id), store.state.incidents)
    assert e.totals.incidents == 3 and e.totals.identified_incidents == 2 and e.totals.pseudonymised_incidents == 1
    assert e.level == "critical"
    assert [l.status for l in e.linkage] == ["linkable"]          # pseudonymised registry leak is traceable via the named leaks
    assert e.linkage[0].text and "fits" in e.linkage[0].text
    idx = [t.exposure_after for t in e.timeline]
    assert idx == sorted(idx) and idx[0] > 0                       # exposure accumulates over time
    assert len(e.timeline) == 3 and e.actions and e.actions[0].priority == 1


def test_exposure_report_clean_person(store):
    p = store.patient("P-1004")
    e = risk.build_exposure(p, store.records_of(p.id), store.state.incidents)
    assert e.exposure_index == 0 and e.totals.incidents == 0 and e.incidents == [] and e.timeline == []
    assert "no leaks" in e.headline


def test_pseudonymised_alone_is_not_attributable(store):
    # remove the named leaks of Lena -> the registry leak cannot be attributed any more
    p = store.patient("P-1001")
    for inc in store.state.incidents:
        if inc.id in ("INC-2024-02", "INC-2024-03"):
            inc.affected.pop("P-1001", None)
    e = risk.build_exposure(p, store.records_of(p.id), store.state.incidents)
    assert e.linkage[0].status == "unlikely"
    assert e.exposure_index < 70
