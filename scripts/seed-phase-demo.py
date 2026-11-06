"""Repair an unused demo round and retain two valid schedules. Requires psycopg2.

Read only by default. Example:
  python -X utf8 scripts/seed-phase-demo.py --apply --repair-round <existing-id>
Credentials are read from application.yaml/environment and never logged.
"""
import argparse
import datetime as dt
import json
import os
from pathlib import Path
import re
import tempfile
import uuid

import psycopg2
from psycopg2.extras import RealDictCursor


def connection():
    config = (Path(__file__).resolve().parents[1] / "src/main/resources/application.yaml").read_text(encoding="utf-8")

    def prop(key):
        value = re.search(r"^    " + key + r":\s*(.+)$", config, re.M).group(1).strip().strip("\"'")
        if value.startswith("${"):
            name, _, default = value[2:-1].partition(":")
            value = os.environ.get(name, default)
        return value

    return psycopg2.connect(prop("url").removeprefix("jdbc:"), user=prop("username"), password=prop("password"))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apply", action="store_true")
    parser.add_argument("--repair-round")
    args = parser.parse_args()
    today = dt.datetime.now(dt.timezone(dt.timedelta(hours=7), "Asia/Ho_Chi_Minh")).date()
    second_id = str(uuid.uuid5(uuid.NAMESPACE_URL, "kltn/phase-demo/submission-round"))
    with connection() as db, db.cursor(cursor_factory=RealDictCursor) as cur:
        cur.execute("SELECT * FROM innovation_rounds ORDER BY created_at")
        original_rounds = list(cur.fetchall())
        cur.execute('SELECT * FROM "innovation-phase" ORDER BY innovation_round_id, start_date')
        original_phases = list(cur.fetchall())
        print(json.dumps({"date": str(today), "rounds": original_rounds, "phases": original_phases}, default=str, ensure_ascii=False))
        if not args.apply:
            return
        if not args.repair_round or args.repair_round == second_id:
            raise ValueError("Supply the existing unused round ID with --repair-round")
        allowed = {args.repair_round, second_id}
        if not original_rounds or any(r["id"] not in allowed for r in original_rounds):
            raise ValueError("Unexpected rounds found; no data was modified")
        source_decision = next(r["innovation_decision_id"] for r in original_rounds if r["id"] == args.repair_round)
        cur.execute("SELECT sum(max_score) AS total FROM scoring_criteria WHERE innovation_decision_id=%s", (source_decision,))
        if cur.fetchone()["total"] != 100:
            raise ValueError("The source round must have a decision with a valid 100-point rubric")
        # Refuse to rewrite a schedule that already has documents, councils or submissions.
        for table, field in [("innovations", "innovation_round_id"), ("councils", "round_id"), ("form_template", "innovation_round_id")]:
            cur.execute(f"SELECT count(*) AS count FROM {table} WHERE {field} = ANY(%s)", (list(allowed),))
            if cur.fetchone()["count"]:
                raise ValueError(f"Existing linked {table}; no data was modified")

        backup = Path(tempfile.gettempdir()) / ("kltn-phase-data-backup-" + dt.datetime.now().strftime("%Y%m%d-%H%M%S") + ".json")
        backup.write_text(json.dumps({"rounds": original_rounds, "phases": original_phases}, default=str, ensure_ascii=False, indent=2), encoding="utf-8")

        def stamp(offset):
            # Hibernate runs in Vietnam time: 07:00 local represents the API's UTC midnight.
            return dt.datetime.combine(today + dt.timedelta(days=offset), dt.time(7))

        academic_year = f"{today.year}-{today.year + 1}"
        schedules = [
            (args.repair_round, f"Đợt 1 - Năm học {academic_year}", -21, 21,
             [("SUBMISSION", -21, -8, None), ("SCORING", -7, 6, "KHOA"), ("SCORING", 7, 13, "TRUONG"), ("ANNOUNCEMENT", 14, 21, None)]),
            (second_id, f"Đợt 2 - Năm học {academic_year}", -1, 50,
             [("SUBMISSION", -1, 13, None), ("SCORING", 14, 27, "KHOA"), ("SCORING", 28, 41, "TRUONG"), ("ANNOUNCEMENT", 42, 50, None)]),
        ]
        labels = {"SUBMISSION": "Tiếp nhận hồ sơ sáng kiến", "SCORING": "Chấm điểm sáng kiến", "ANNOUNCEMENT": "Công bố kết quả"}
        for round_id, name, start, end, phases in schedules:
            cur.execute("""INSERT INTO innovation_rounds(id,name,start_date,end_date,acedamic_year,innovation_round_status,description,innovation_decision_id,created_at,updated_at)
                VALUES (%s,%s,%s,%s,%s,'OPEN',%s,%s,now(),now()) ON CONFLICT(id) DO UPDATE
                SET name=EXCLUDED.name,start_date=EXCLUDED.start_date,end_date=EXCLUDED.end_date,
                    acedamic_year=EXCLUDED.acedamic_year,innovation_round_status='OPEN',description=EXCLUDED.description,
                    innovation_decision_id=EXCLUDED.innovation_decision_id,updated_at=now()""",
                (round_id, name, stamp(start), stamp(end), academic_year, "Dữ liệu kiểm thử nghiệp vụ các giai đoạn sáng kiến; lịch không chồng ngày.", source_decision))
            cur.execute('SELECT innovation_phase_id FROM "innovation-phase" WHERE innovation_round_id=%s ORDER BY start_date, innovation_phase_id', (round_id,))
            old_ids = [r["innovation_phase_id"] for r in cur.fetchall()]
            if len(old_ids) > len(phases):
                raise ValueError("Unexpected extra phases; transaction rolled back")
            for index, (phase_type, pstart, pend, level) in enumerate(phases):
                phase_id = old_ids[index] if index < len(old_ids) else str(uuid.uuid4())
                label = labels[phase_type] + (" cấp Khoa" if level == "KHOA" else " cấp Trường" if level == "TRUONG" else "")
                cur.execute('''INSERT INTO "innovation-phase"(innovation_phase_id,innovation_round_id,name,phase_type,phase_order,start_date,end_date,
                    review_council_level,is_deadline,allow_late_submission,description,created_at,updated_at)
                    VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s,false,%s,now(),now()) ON CONFLICT(innovation_phase_id) DO UPDATE
                    SET name=EXCLUDED.name,phase_type=EXCLUDED.phase_type,phase_order=EXCLUDED.phase_order,start_date=EXCLUDED.start_date,
                    end_date=EXCLUDED.end_date,review_council_level=EXCLUDED.review_council_level,is_deadline=EXCLUDED.is_deadline,
                    allow_late_submission=false,description=EXCLUDED.description,updated_at=now()''',
                    (phase_id, round_id, label, phase_type, index + 1, stamp(pstart), stamp(pend), level, phase_type == "SUBMISSION", label))
        cur.execute("SELECT count(*) AS count FROM innovation_rounds")
        assert cur.fetchone()["count"] == 2
        print("Saved exactly two rounds. Backup:", backup)


if __name__ == "__main__":
    main()
