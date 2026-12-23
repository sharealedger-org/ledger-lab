"""Renderers for the Encoding test arms.

Arms (same facts in every arm; only the encoding of the numbers differs):
  P  prose sentences, numbers written as decimal text
  T  labelled tuples, numbers written as decimal text
  N  the T layout, but every number is a placeholder token; the value travels as a
     separate float and is injected into the model as a learned embedding
  Q  not an arm: a test-time permutation of each numeric column across rows
     (shuffle_numbers), applied before rendering in any arm

render(row, q, arm) -> (text, numbers). `numbers` lists the numeric values in the
order they appear in the text; None means "none" (absent value). For P and T the
numbers are also readable from the text; parse_numbers() recovers them so the
round-trip control can check that nothing was dropped or altered.
"""
import random
import re

NUM_TOKEN = "<num>"

# (field, kind, tuple label, prose phrase). kind: "int" or "amt" (2 decimals).
Q1_FIELDS = [
    ("fy", "int", "fiscal_year", "In fiscal year {fy}"),
    ("total", "amt", "total_committed", "its total committed amount was {total} dollars"),
    ("events", "int", "events", "across {events} commitment events"),
    ("active_vendors", "int", "active_vendors", "involving {active_vendors} active vendors"),
    ("prior_total", "amt", "prior_year_total", "The prior year total was {prior_total} dollars"),
    ("prior_events", "int", "prior_year_events", "across {prior_events} prior-year events"),
]
Q2_FIELDS = [
    ("fy", "int", "fiscal_year", "In fiscal year {fy}"),
    ("total", "amt", "total_committed", "the vendor received {total} dollars of commitments"),
    ("po_count", "int", "orders", "across {po_count} order lines"),
    ("active_months", "int", "active_months", "in {active_months} different months"),
    ("first_month", "int", "first_month", "The first active month was fiscal month {first_month}"),
    ("last_month", "int", "last_month", "and the last was fiscal month {last_month}"),
    ("max_agency_count", "int", "agencies", "The vendor served {max_agency_count} agencies"),
    ("max_classes", "int", "classes", "across {max_classes} commodity classes"),
    ("prior_total", "amt", "prior_year_total", "The prior year total was {prior_total} dollars"),
    ("prior_po_count", "int", "prior_year_orders", "across {prior_po_count} prior-year order lines"),
]
Q3_FIELDS = [
    ("fy", "int", "fiscal_year", "In fiscal year {fy}"),
    ("nigp_class", "int", "commodity_class", "in commodity class {nigp_class}"),
    ("total", "amt", "total_committed", "its total committed amount was {total} dollars"),
    ("events", "int", "events", "across {events} commitment events"),
    ("active_vendors", "int", "active_vendors", "involving {active_vendors} active vendors"),
    ("prior_total", "amt", "prior_year_total", "The prior year total was {prior_total} dollars"),
    ("prior_events", "int", "prior_year_events", "across {prior_events} prior-year events"),
    ("prior_active_vendors", "int", "prior_year_vendors", "with {prior_active_vendors} prior-year vendors"),
]
FIELDS = {"q1": Q1_FIELDS, "q2": Q2_FIELDS, "q3": Q3_FIELDS}
HEAD = {"q1": "Agency", "q2": "Vendor", "q3": "Agency"}


def _fmt(v, kind):
    if v == "" or v is None:
        return "none"
    return ("%.2f" % float(v)) if kind == "amt" else str(int(float(v)))


def numbers_of(row, q):
    """Numeric values in field order; None when absent."""
    out = []
    for name, kind, _l, _p in FIELDS[q]:
        v = row[name]
        out.append(None if v == "" or v is None else float(v))
    return out


def render(row, q, arm):
    fields = FIELDS[q]
    nums = numbers_of(row, q)
    head = row.get("agency") if q in ("q1", "q3") else None
    if arm == "P":
        parts = []
        for (name, kind, _l, phrase), v in zip(fields, nums):
            parts.append(phrase.replace("{%s}" % name, _fmt(v, kind)))
        subject = ("Agency %s." % head) if head else "A vendor."
        text = subject + " " + ", ".join(parts[:4]) + ". " + ", ".join(parts[4:]) + "."
        return text, nums
    if arm in ("T", "N"):
        items, used = [], []
        for (name, kind, label, _p), v in zip(fields, nums):
            if arm == "T":
                items.append("%s=%s" % (label, _fmt(v, kind)))
            elif v is None:
                items.append("%s=none" % label)
            else:
                items.append("%s=%s" % (label, NUM_TOKEN))
                used.append(v)
        text = ("agency=%s; " % head if head else "") + "; ".join(items)
        return text, (used if arm == "N" else nums)
    raise ValueError("unknown arm %r" % arm)


_NUM = r"(-?\d+(?:\.\d+)?|none)"


def parse_numbers(text, q, arm):
    """Recover the numeric values from rendered P or T text (round-trip control)."""
    fields = FIELDS[q]
    out = []
    for name, kind, label, phrase in fields:
        if arm == "T":
            pat = r"(?<![A-Za-z_])" + re.escape(label + "=") + _NUM
        elif arm == "P":
            pat = re.escape(phrase).replace(re.escape("{%s}" % name), _NUM)
            pat = pat.replace(r"\{%s\}" % name, _NUM)
        else:
            raise ValueError("parse_numbers handles P and T only")
        m = re.search(pat, text)
        if not m:
            raise ValueError("field %s not found in %r" % (name, text))
        g = m.group(1)
        out.append(None if g == "none" else float(g))
    return out


def roundtrip_ok(row, q, arm):
    """True if every field survives rendering exactly (amounts to the cent)."""
    text, _ = render(row, q, arm)
    got = parse_numbers(text, q, arm)
    want = numbers_of(row, q)
    for (name, kind, _l, _p), g, w in zip(FIELDS[q], got, want):
        if (g is None) != (w is None):
            return False
        if w is not None:
            if kind == "amt":
                if round(g, 2) != round(w, 2):
                    return False
            elif int(g) != int(w):
                return False
    return True


def shuffle_numbers(rows, q, seed):
    """Q ablation: permute each numeric column across rows, independently per column."""
    rng = random.Random(seed)
    out = [dict(r) for r in rows]
    for name, _k, _l, _p in FIELDS[q]:
        col = [r[name] for r in rows]
        rng.shuffle(col)
        for r, v in zip(out, col):
            r[name] = v
    return out


def shuffle_text(rows, seed):
    """Text ablation: permute the agency name across rows while keeping all numbers fixed."""
    if not rows or "agency" not in rows[0]:
        return rows
    rng = random.Random(seed)
    out = [dict(r) for r in rows]
    col = [r["agency"] for r in rows]
    rng.shuffle(col)
    for r, v in zip(out, col):
        r["agency"] = v
    return out
