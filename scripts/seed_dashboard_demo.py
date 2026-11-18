"""Prepare/import the isolated dashboard demo. Never writes to the source database.

Run from KLTN-BE: python scripts/seed_dashboard_demo.py prepare|up|import|verify
Python dependencies used by this workspace: psycopg2, minio.
"""
import argparse
import datetime as dt
import hashlib
import io
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import time
import uuid

import psycopg2
from psycopg2.extras import RealDictCursor
from minio import Minio
import urllib3

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "demo-output"
SQL = ROOT / "src/main/resources/sql/seed_dashboard_demo.sql"
DB = "kltn_dashboard_demo"
PORT = 55433
BUCKET = "kltn-dashboard-demo"
API_PORT = 8098
SOURCE_TEMPLATES = ["54a088e1-b483-4fa6-8526-cdd7d0d45f6b", "e6d4ceed-0931-427d-9455-4b5b03bad552"]
NS = uuid.UUID("26acff5c-c1ba-4338-b5e9-81f389383a0d")


def ident(name):
    return str(uuid.uuid5(NS, "dashboard-demo:" + name))


def settings():
    source = (ROOT / "src/main/resources/application-dev.yaml").read_text(encoding="utf-8")
    def read(section, key, env):
        if os.environ.get(env):
            return os.environ[env]
        if section:
            text = re.search(r"(?ms)^" + section + r":\s*\n(.*?)(?=^\S|\Z)", source).group(1)
        else:
            text = source
        raw = re.search(r"(?m)^\s+" + key + r":\s*(.+)$", text).group(1).strip().strip("\"'")
        match = re.fullmatch(r"\$\{([^:}]+)(?::(.*))?\}", raw)
        return os.environ.get(match[1], match[2]) if match else raw
    return {
        "dsn": read(None, "url", "SOURCE_DB_URL").removeprefix("jdbc:"),
        "user": read(None, "username", "SOURCE_DB_USER"),
        "password": read(None, "password", "SOURCE_DB_PASSWORD"),
        "endpoint": read("minio", "endpoint", "SOURCE_MINIO_ENDPOINT"),
        "access": read("minio", "access-key", "SOURCE_MINIO_ACCESS_KEY"),
        "secret": read("minio", "secret-key", "SOURCE_MINIO_SECRET_KEY"),
        "bucket": read("minio", "bucket-name", "SOURCE_MINIO_BUCKET"),
    }


def storage(cfg):
    return Minio(cfg["endpoint"].split("://", 1)[-1], access_key=cfg["access"], secret_key=cfg["secret"],
                 secure=cfg["endpoint"].startswith("https:"),
                 http_client=urllib3.PoolManager(timeout=urllib3.Timeout(connect=3, read=15), retries=False))


def literal(value):
    if value is None:
        return "NULL"
    if isinstance(value, bool):
        return "TRUE" if value else "FALSE"
    if isinstance(value, (int, float)):
        return str(value)
    if isinstance(value, (dict, list)):
        return literal(json.dumps(value, ensure_ascii=False)) + "::jsonb"
    return "'" + str(value).replace("'", "''") + "'"


def insert(table, **row):
    return f'INSERT INTO "{table}" ({",".join(row)}) VALUES ({",".join(literal(v) for v in row.values())});'


def prepare():
    OUT.mkdir(exist_ok=True)
    cfg = settings()
    source = psycopg2.connect(cfg["dsn"], user=cfg["user"], password=cfg["password"], connect_timeout=10)
    source.set_session(readonly=True, autocommit=True)
    with source.cursor(cursor_factory=RealDictCursor) as cur:
        cur.execute("""SELECT f.*, v.template_version_id, v.version_number, v.file_key, v.engine_version,
                    v.schema_version,v.original_file_path,v.compiled_file_path,v.original_sha256,v.compiled_sha256,v.fields_v2_json
                FROM form_template f JOIN LATERAL
                    (SELECT * FROM template_version WHERE form_template_id=f.formt_template_id
                     AND COALESCE(archived,false)=false ORDER BY version_number DESC LIMIT 1) v ON true
                WHERE f.formt_template_id=ANY(%s) ORDER BY f.template_type""", (SOURCE_TEMPLATES,))
        templates = [dict(row) for row in cur.fetchall()]
    source.close()
    if len(templates) != 2 or {t["template_type"] for t in templates} != {"MAU_1", "MAU_2"}:
        raise RuntimeError("Cannot identify the configured MAU_1 and MAU_2 library pair")
    client = storage(cfg)
    objects = {}
    for template in templates:
        if template["engine_version"] != "v3" or not template["fields_v2_json"]:
            raise RuntimeError("Template is not configured for v3")
        for field, digest in [("original_file_path", "original_sha256"), ("compiled_file_path", "compiled_sha256"), ("file_key", None)]:
            key = template[field]
            if not key:
                raise RuntimeError(f'Missing {field} for {template["template_type"]}')
            if key not in objects:
                response = client.get_object(cfg["bucket"], key)
                try:
                    content = response.read()
                finally:
                    response.close()
                    response.release_conn()
                if digest and template[digest] and hashlib.sha256(content).hexdigest() != template[digest]:
                    raise RuntimeError("Template SHA-256 mismatch")
                file = OUT / (hashlib.sha256(key.encode()).hexdigest() + ".docx")
                file.write_bytes(content)
                objects[key] = file.name
    build_sql(templates)
    (OUT / "templates.json").write_text(json.dumps({"templates": templates, "objects": objects}, ensure_ascii=False, default=str, indent=2), encoding="utf-8")
    print("Prepared SQL and verified Word template snapshots:", [(t["template_type"], t["version_number"]) for t in templates])


RULE_ID="14200000-0000-4000-8000-000000000001"
def scoring_rows(r):
    """Copy the verified historical rule into each isolated demo round."""
    definition=json.loads((ROOT/'src/main/resources/scoring/default-142.json').read_text(encoding='utf-8'))
    decision=ident(f'decision-{r}')
    rows=[f"INSERT INTO innovation_decision(innovation_decision_id,title,decision_number,issued_date,content_guide,passing_score,source_decision_id) VALUES ({literal(decision)},{literal(definition['title'])},{literal(definition['decisionNumber'])},{literal(definition['issuedDate'])},{literal(definition.get('contentGuide'))},80,{literal(RULE_ID)}) ON CONFLICT(innovation_decision_id) DO UPDATE SET title=EXCLUDED.title,decision_number=EXCLUDED.decision_number,issued_date=EXCLUDED.issued_date,content_guide=EXCLUDED.content_guide,passing_score=80,source_decision_id=EXCLUDED.source_decision_id;",
          f"DELETE FROM sub_criteria WHERE scoring_criteria_id IN (SELECT scoring_criteria_id FROM scoring_criteria WHERE innovation_decision_id={literal(decision)});",
          f"DELETE FROM scoring_criteria WHERE innovation_decision_id={literal(decision)};"]
    for i,c in enumerate(definition['scoringCriteriaRequests']):
        cid=ident(f'criterion-{r}-{i}')
        rows.append(insert('scoring_criteria',scoring_criteria_id=cid,innovation_decision_id=decision,name=c['name'],max_score=c['maxScore'],scoring_mode='LEVEL',sort_order=i))
        for j,child in enumerate(c['subCriteriaRequests']):
            rows.append(insert('sub_criteria',sub_criteria_id=ident(f'level-{r}-{i}-{j}'),scoring_criteria_id=cid,name=child['name'],max_score=child['maxScore'],sort_order=j))
    return rows

def score_content(r,points,comment):
    definition=json.loads((ROOT/'src/main/resources/scoring/default-142.json').read_text(encoding='utf-8'))
    values={100:[30,30,40],90:[30,20,40],80:[20,20,40],70:[20,20,30]}[points]
    return {'criteriaScores':[{'id':ident(f'criterion-{r}-{i}'),'selectedLevelId':ident(f'level-{r}-{i}-{next(j for j,s in enumerate(c["subCriteriaRequests"]) if s["maxScore"]==values[i])}')} for i,c in enumerate(definition['scoringCriteriaRequests'])],'comment':comment}

def upgrade_rules():
    # This command only touches deterministic demo rule/score IDs; Word files remain intact.
    with target() as connection,connection.cursor() as cursor:
        cursor.execute("SELECT EXISTS(SELECT 1 FROM pg_constraint WHERE conname='ck_scoring_passing_score')")
        if not cursor.fetchone()[0]: cursor.execute((ROOT/'src/main/resources/db/migration/V2_12__reusable_scoring_rules.sql').read_text(encoding='utf-8'))
        for r in range(3):
            for statement in scoring_rows(r): cursor.execute(statement)
        cursor.execute("SELECT s.review_score_id,s.actual_score,c.round_id FROM review_score s JOIN council_member m ON m.council_member_id=s.council_member_id JOIN councils c ON c.council_id=m.council_id WHERE c.round_id=ANY(%s)",([ident(f'round-{r}') for r in range(3)],))
        for sid,points,rid in cursor.fetchall():
            r=next(r for r in range(3) if ident(f'round-{r}')==rid)
            points=90 if points==85 else 70 if points==65 else points
            cursor.execute('UPDATE review_score SET actual_score=%s,cotent=%s::jsonb WHERE review_score_id=%s',(points,json.dumps(score_content(r,points,'Phiếu demo theo bộ 142/QĐ-ĐHCN.'),ensure_ascii=False),sid))
    reset_flow()
    build_sql(json.loads((OUT/'templates.json').read_text(encoding='utf-8'))['templates'])
    print('Demo rounds now use independent snapshots of rule 142.')


def build_sql(templates):
    lines = ["-- Generated by scripts/seed_dashboard_demo.py; isolated demo only.", "BEGIN;", "SET LOCAL TIME ZONE 'UTC';",
             "DO $$ BEGIN IF current_database() <> 'kltn_dashboard_demo' THEN RAISE EXCEPTION 'Demo database required'; END IF; END $$;",
             "CREATE EXTENSION IF NOT EXISTS pgcrypto;"]
    # Re-import removes only the deterministic IDs owned by this demo.
    ids = [ident(f"idea-{n}") for n in range(30)]
    idea_set = ",".join(map(literal, ids))
    council_ids = [ident(f"council-{r}-{d}") for r in range(3) for d in range(3)] + [ident(f"school-{r}") for r in range(3)]
    council_set = ",".join(map(literal, council_ids))
    for table in ["generated_documents", "reviews", "review_score", "co_innovation"]:
        # The coauthor table name is supplied by the current schema (see migration verification).
        lines.append(f'DELETE FROM "{table}" WHERE innovation_id IN ({idea_set});')
    lines += [f"DELETE FROM council_innovations WHERE innovation_id IN ({idea_set});",
              f"DELETE FROM council_member WHERE council_id IN ({council_set});",
              f"DELETE FROM councils WHERE council_id IN ({council_set});",
              f"DELETE FROM innovations WHERE id IN ({idea_set});"]
    for role in ["GIANG_VIEN", "QUAN_TRI_VIEN_HE_THONG", "QUAN_TRI_VIEN_QLKH_HTQT", "QUAN_TRI_VIEN_KHOA", "TRUONG_KHOA", "TV_HOI_DONG", "TV_HOI_DONG_TRUONG", "CHU_TICH_HD_TRUONG"]:
        lines.append(f"INSERT INTO roles(name,description) VALUES ({literal(role)},'Dashboard demo role') ON CONFLICT(name) DO NOTHING;")
    departments = ["Công nghệ thông tin", "Cơ khí", "Điện - Điện tử"]
    users = []
    def user(key, name, role, department=None):
        uid = ident(key)
        login = "demo." + key
        lines.append(f"INSERT INTO users(user_id,personal_id,full_name,email,password,disabled,token_version,department_id,created_at) VALUES ({literal(uid)},{literal(login)},{literal(name)},{literal(login+'@example.invalid')},crypt('Demo@2026',gen_salt('bf',10)),false,0,{literal(department)},CURRENT_TIMESTAMP) ON CONFLICT(user_id) DO UPDATE SET full_name=EXCLUDED.full_name,password=EXCLUDED.password,disabled=false,department_id=EXCLUDED.department_id;")
        lines.append(f"INSERT INTO user_roles(user_id,role_name) VALUES ({literal(uid)},{literal(role)}) ON CONFLICT DO NOTHING;")
        users.append({"login": login, "role": role, "departmentId": department})
        return uid
    user("admin", "Quản trị demo", "QUAN_TRI_VIEN_HE_THONG")
    user("qlkh", "Quản lý khoa học demo", "QUAN_TRI_VIEN_QLKH_HTQT")
    for d, name in enumerate(departments):
        did = ident(f"dept-{d}")
        lines.append(f"INSERT INTO departments(department_id,department_code,department_name) VALUES ({literal(did)},'DEMO-DASH-{d+1}',{literal(name)}) ON CONFLICT(department_id) DO UPDATE SET department_name=EXCLUDED.department_name;")
        for n in range(3):
            user(f"reviewer-{d}-{n}", f"Thành viên {n+1} - {name}", "QUAN_TRI_VIEN_KHOA" if n == 0 else "TV_HOI_DONG", did)
        for n in range(2):
            user(f"author-{d}-{n}", f"Tác giả {n+1} - {name}", "GIANG_VIEN", did)
    for n in range(5):
        user(f"school-{n}", f"Thành viên Trường {n+1}", "CHU_TICH_HD_TRUONG" if n == 0 else "TV_HOI_DONG_TRUONG")
    rounds = ["DEMO - Đợt đã kết thúc", "DEMO - Đợt đang chấm Khoa", "DEMO - Đợt đang biểu quyết Trường"]
    offsets = [-90, -12, -27]
    positions = [[0,0,0,0,1,1,1,2,2,2], [0,0,0,1,1,1,1,2,2,2], [0,0,0,1,1,1,2,2,2,2]]
    tracking_positions = [{0,4}, {3,7}, {0,6}]
    titles = ["Số hóa quy trình tiếp nhận hồ sơ", "Tự động tổng hợp báo cáo học vụ", "Theo dõi thiết bị bằng mã QR", "Tối ưu lịch sử dụng phòng thực hành", "Tiết kiệm năng lượng tại xưởng", "Chuẩn hóa dữ liệu kiểm định", "Cảnh báo bảo trì thiết bị", "Cải tiến quy trình lưu trữ minh chứng", "Tra cứu tài liệu đào tạo", "Giám sát chất lượng thực hành"]
    fixtures = []
    for r in range(3):
        rid=ident(f"round-{r}"); decision=ident(f"decision-{r}"); criterion=ident(f"criterion-{r}")
        lines += scoring_rows(r)
        start=f"CURRENT_DATE + {offsets[r]}"
        state="COMPLETE" if r==0 else "ACTIVE"
        lines.append(f"INSERT INTO innovation_rounds(id,name,start_date,end_date,acedamic_year,innovation_round_status,innovation_decision_id,created_by) VALUES ({literal(rid)},{literal(rounds[r])},{start},{start}+44,EXTRACT(YEAR FROM CURRENT_DATE)||'-'||(EXTRACT(YEAR FROM CURRENT_DATE)+1),'{state}',{literal(decision)},'demo.admin') ON CONFLICT(id) DO UPDATE SET start_date=EXCLUDED.start_date,end_date=EXCLUDED.end_date,innovation_round_status=EXCLUDED.innovation_round_status;")
        for j,(kind,level,begin,end) in enumerate([("SUBMISSION",None,0,9),("SCORING","KHOA",10,24),("SCORING","TRUONG",25,39),("ANNOUNCEMENT",None,40,44)]):
            pid=ident(f"phase-{r}-{j}")
            lines.append(f'DELETE FROM "innovation-phase" WHERE innovation_phase_id={literal(pid)};')
            lines.append(f'INSERT INTO "innovation-phase"(innovation_phase_id,name,phase_type,review_council_level,start_date,end_date,phase_order,is_deadline,allow_late_submission,innovation_round_id) VALUES ({literal(pid)},{literal(kind+" "+str(level or ""))},{literal(kind)},{literal(level)},{start}+{begin},{start}+{end},{j+1},false,false,{literal(rid)});')
        for t,template in enumerate(templates):
            tid=ident(f"template-{r}-{t}"); vid=ident(f"version-{r}-{t}")
            fields=template["fields_v2_json"]
            fields_sql=literal(fields) if not isinstance(fields,str) else literal(json.dumps(fields,ensure_ascii=False))+"::jsonb"
            lines.append(f"INSERT INTO form_template(formt_template_id,name,template_type,target_audience,status,is_library_template,original_file_name,template_file_path,innovation_round_id,created_by) VALUES ({literal(tid)},{literal(template['name'])},{literal(template['template_type'])},{literal(template.get('target_audience'))},'ACTIVE',false,{literal(template['original_file_name'])},{literal(template['template_file_path'])},{literal(rid)},'demo.admin') ON CONFLICT(formt_template_id) DO NOTHING;")
            lines.append(f"INSERT INTO template_version(template_version_id,form_template_id,version_number,file_key,engine_version,schema_version,original_file_path,compiled_file_path,original_sha256,compiled_sha256,fields_v2_json,archived) VALUES ({literal(vid)},{literal(tid)},{template['version_number']},{literal(template['file_key'])},'v3',{literal(template['schema_version'])},{literal(template['original_file_path'])},{literal(template['compiled_file_path'])},{literal(template['original_sha256'])},{literal(template['compiled_sha256'])},{fields_sql},false) ON CONFLICT(template_version_id) DO UPDATE SET fields_v2_json=EXCLUDED.fields_v2_json,compiled_file_path=EXCLUDED.compiled_file_path,compiled_sha256=EXCLUDED.compiled_sha256;")
        for d in range(3):
            cid=ident(f"council-{r}-{d}")
            lines.append(f"INSERT INTO councils(council_id,code,name,review_council_level,status,department_id,round_id,start_date,end_date,finish_at,version,created_by) VALUES ({literal(cid)},'DEMO-DASH-K-{r}-{d}',{literal('Hội đồng '+departments[d]+' - '+rounds[r])},'KHOA',{'\'IN_PROGRESS\'' if r==1 else '\'COMPLETED\''},{literal(ident(f'dept-{d}'))},{literal(rid)},{start}+10,{start}+24,{start}+25-INTERVAL '1 millisecond',0,'demo.admin');")
            for n in range(3):
                lines.append(insert("council_member",council_member_id=ident(f"member-{r}-{d}-{n}"),council_id=cid,user_id=ident(f"reviewer-{d}-{n}"),role=["CHU_TICH","THU_KY","UY_VIEN"][n]))
        if r!=1:
            cid=ident(f"school-{r}")
            lines.append(f"INSERT INTO councils(council_id,code,name,review_council_level,status,round_id,start_date,end_date,finish_at,version,created_by) VALUES ({literal(cid)},'DEMO-DASH-T-{r}',{literal('Hội đồng Trường - '+rounds[r])},'TRUONG','{'COMPLETED' if r==0 else 'IN_PROGRESS'}',{literal(rid)},{start}+25,{start}+39,{start}+40-INTERVAL '1 millisecond',0,'demo.admin');")
            for n in range(5):
                lines.append(insert("council_member",council_member_id=ident(f"school-member-{r}-{n}"),council_id=cid,user_id=ident(f"school-{n}"),role="CHU_TICH" if n==0 else "THU_KY" if n==1 else "UY_VIEN"))
        scored_index=0
        for j,d in enumerate(positions[r]):
            n=r*10+j; iid=ids[n]; scored=j not in tracking_positions[r]
            status="SUBMITTED"; faculty_score=90; ballot=[]
            if scored:
                if r==0:
                    status=["FINAL_APPROVED"]*4+["KHOA_REJECTED"]*2+["TRUONG_REJECTED"]*2
                    status=status[scored_index]
                elif r==1:
                    status="DRAFT" if scored_index==0 else "PENDING_KHOA_REVIEW"
                else:
                    status=["KHOA_REJECTED","FINAL_APPROVED","FINAL_APPROVED","TRUONG_REJECTED","TRUONG_REJECTED","PENDING_TRUONG_REVIEW","PENDING_TRUONG_REVIEW","PENDING_TRUONG_REVIEW"][scored_index]
                faculty_score=70 if status=="KHOA_REJECTED" else 90
                if status=="FINAL_APPROVED": ballot=[True,True,True]
                elif status=="TRUONG_REJECTED": ballot=[False,False,False]
                elif status=="PENDING_TRUONG_REVIEW": ballot=[[True,True],[False,True],[]][scored_index-5]
                scored_index+=1
            author_key=f"author-{d}-{j%2}"
            row=insert("innovations",id=iid,innovation_name=titles[j]+" - "+departments[d]+f" (đợt {r+1})",basic_text="Cải tiến quy trình công tác; giảm thời gian xử lý, chuẩn hóa dữ liệu và tăng khả năng tra cứu.",status=status,is_score=scored,innovation_round_id=rid,user_id=ident(author_key),created_by="demo."+author_key,update_by="demo."+author_key)
            lines.append(row[:-1]+";")
            lines.append(f"UPDATE innovations SET created_at={start}+5+INTERVAL '{j} hours',updated_at=CURRENT_TIMESTAMP WHERE id={literal(iid)};")
            if status!="DRAFT":
                cid=ident(f"council-{r}-{d}")
                lines.append(insert("council_innovations",id=ident(f"assignment-k-{n}"),council_id=cid,innovation_id=iid,assigned_by="demo.admin",assigned_at=dt.datetime.now(dt.timezone.utc).isoformat()))
                if scored:
                    count=3 if r!=1 else 3 if j in [1,2] else 1 if j%2 else 0
                    for m in range(count):
                        points=faculty_score if r!=1 else 90 if j==1 else 70 if j==2 else 80
                        lines.append(insert("review_score",review_score_id=ident(f"score-{n}-{m}"),innovation_id=iid,council_member_id=ident(f"member-{r}-{d}-{m}"),actual_score=points,score_level="DAT" if points>=80 else "KHONG_DAT",cotent=score_content(r,points,"Phiếu đánh giá demo theo tiêu chí của đợt."),created_by=f"demo.reviewer-{d}-{m}"))
            if ballot or status=="PENDING_TRUONG_REVIEW":
                lines.append(insert("council_innovations",id=ident(f"assignment-t-{n}"),council_id=ident(f"school-{r}"),innovation_id=iid,assigned_by="demo.qlkh"))
                for m,approved in enumerate(ballot):
                    lines.append(insert("reviews",id=ident(f"vote-{n}-{m}"),innovation_id=iid,council_member_id=ident(f"school-member-{r}-{m}"),score_level="SCHOOL_APPROVE" if approved else "SCHOOL_REJECT",comment="Đồng ý công nhận." if approved else "Minh chứng chưa đủ để công nhận.",created_by=f"demo.school-{m}"))
            fixtures.append({"id":iid,"roundId":rid,"departmentId":ident(f"dept-{d}"),"scored":scored,"status":status})
    # Include linked/internal and external coauthors without making them reviewers of their own idea.
    for n in [0,10,20]:
        lines.append(insert("co_innovation",id=ident(f"coauthor-{n}"),innovation_id=ids[n],user_id=ident("author-0-1"),co_innovator_full_name="Tác giả 2 - Công nghệ thông tin",co_innovator_department_name=departments[0]))
    lines.append(insert("co_innovation",id=ident("external-author"),innovation_id=ids[1],co_innovator_full_name="Nguyễn Minh An (cộng tác ngoài trường)",co_innovator_department_name="Đơn vị phối hợp",contact_info="demo.external@example.invalid"))
    lines += flow_statements()
    practice_ids={ident(f"idea-{n}") for n in [11,12,14,15,16,18,19]}
    for fixture in fixtures:
        if fixture["id"] in practice_ids: fixture["status"]="PENDING_KHOA_REVIEW"
    lines += [
        f"UPDATE councils SET created_at=start_date,finish_at=CASE WHEN status='COMPLETED' THEN end_date + INTERVAL '1 day' - INTERVAL '1 millisecond' ELSE NULL END WHERE council_id IN ({council_set});",
        f"UPDATE council_innovations ci SET assigned_at=c.start_date FROM councils c WHERE ci.council_id=c.council_id AND c.council_id IN ({council_set});",
        f"UPDATE review_score s SET created_at=c.start_date + INTERVAL '1 day',update_at=c.start_date + INTERVAL '1 day' FROM council_member m JOIN councils c ON c.council_id=m.council_id WHERE s.council_member_id=m.council_member_id AND s.innovation_id IN ({idea_set});",
        f"UPDATE reviews s SET created_at=c.start_date + INTERVAL '1 day',update_at=c.start_date + INTERVAL '1 day' FROM council_member m JOIN councils c ON c.council_id=m.council_id WHERE s.council_member_id=m.council_member_id AND s.innovation_id IN ({idea_set});",
        (ROOT/"src/main/resources/db/migration/V2_11__school_innovation_votes.sql").read_text(encoding="utf-8"),"COMMIT;"]
    SQL.write_text("\n".join(lines)+"\n",encoding="utf-8")
    (OUT/"manifest.json").write_text(json.dumps({"database":DB,"api":f"http://localhost:{API_PORT}","password":"Demo@2026","users":users,"innovations":fixtures},ensure_ascii=False,indent=2),encoding="utf-8")


def target():
    connection=psycopg2.connect(host="127.0.0.1",port=PORT,dbname=DB,user="kltn",password="kltn",connect_timeout=5)
    with connection.cursor() as cur:
        cur.execute("SELECT current_database()")
        if cur.fetchone()[0]!=DB:
            raise RuntimeError("Wrong target database")
    return connection


def flow_statements():
    """Reset only the practice round; keep all 60 generated Word files."""
    rid=literal(ident('round-1')); school=literal(ident('school-1')); admin=literal(ident('admin'))
    ids=','.join(literal(ident(f'idea-{n}')) for n in [11,12,14,15,16,18,19])
    rows=[f"INSERT INTO user_roles(user_id,role_name) VALUES ({admin},'TV_HOI_DONG'),({admin},'TV_HOI_DONG_TRUONG') ON CONFLICT DO NOTHING;",
          f"DELETE FROM reviews WHERE innovation_id IN ({ids});",
          f"DELETE FROM review_score WHERE innovation_id IN ({ids});",
          f"DELETE FROM council_innovations WHERE council_id={school};",
          f"DELETE FROM admin_audit_event WHERE target IN ({ids}) AND action='SCHOOL_INNOVATION_VOTE';",
          f"UPDATE innovations SET status='PENDING_KHOA_REVIEW',update_by='demo.admin' WHERE id IN ({ids});",
          f"UPDATE innovation_rounds SET start_date=CURRENT_DATE-12,end_date=CURRENT_DATE+32,innovation_round_status='ACTIVE' WHERE id={rid};"]
    for j,(begin,end) in enumerate([(-12,-3),(-2,12),(13,27),(28,32)]):
        rows.append(f'UPDATE "innovation-phase" SET start_date=CURRENT_DATE+({begin}),end_date=CURRENT_DATE+({end}) WHERE innovation_phase_id={literal(ident(f"phase-1-{j}"))};')
    for d in range(3):
        cid=literal(ident(f'council-1-{d}'))
        rows += [f"UPDATE councils SET status='IN_PROGRESS',start_date=CURRENT_DATE-2,end_date=CURRENT_DATE+12,finish_at=NULL,version=version+1 WHERE council_id={cid};",
                 f"UPDATE council_member SET user_id={admin} WHERE council_member_id={literal(ident(f'member-1-{d}-0'))};"]
    for n,d in [(11,0),(12,0),(14,1),(15,1),(16,1),(18,2),(19,2)]:
        for m in [1,2]:
            rows.append(insert('review_score',review_score_id=ident(f'score-{n}-{m}'),innovation_id=ident(f'idea-{n}'),council_member_id=ident(f'member-1-{d}-{m}'),actual_score=90,score_level='DAT',cotent=score_content(1,90,'Phiếu mẫu của thành viên khác; chờ demo.admin chấm.'),created_by=f'demo.reviewer-{d}-{m}'))
    rows.append(f"INSERT INTO councils(council_id,code,name,review_council_level,status,round_id,start_date,end_date,version,created_by) VALUES ({school},'DEMO-DASH-T-1','Hội đồng Trường - Đợt thực hành Khoa đến Trường','TRUONG','NEW',{rid},CURRENT_DATE+13,CURRENT_DATE+27,0,'demo.admin') ON CONFLICT(council_id) DO UPDATE SET status='NEW',start_date=CURRENT_DATE+13,end_date=CURRENT_DATE+27,finish_at=NULL,version=councils.version+1;")
    for n in range(5):
        uid=ident('admin') if n==4 else ident(f'school-{n}')
        rows.append(f"INSERT INTO council_member(council_member_id,council_id,user_id,role) VALUES ({literal(ident(f'school-member-1-{n}'))},{school},{literal(uid)},{literal('CHU_TICH' if n==0 else 'THU_KY' if n==1 else 'UY_VIEN')}) ON CONFLICT(council_member_id) DO UPDATE SET user_id=EXCLUDED.user_id;")
    rows.append(f"UPDATE council_member SET user_id={admin} WHERE council_member_id={literal(ident('school-member-2-4'))};")
    rows.append(f"UPDATE review_score SET created_at=CURRENT_TIMESTAMP-INTERVAL '1 day',update_at=CURRENT_TIMESTAMP-INTERVAL '1 day' WHERE innovation_id IN ({ids});")
    return rows


def reset_flow():
    sql="BEGIN; DO $$ BEGIN IF current_database()<>'kltn_dashboard_demo' THEN RAISE EXCEPTION 'Demo database required'; END IF; END $$;\n"+'\n'.join(flow_statements())+'\nCOMMIT;\n'
    (ROOT/'src/main/resources/sql/seed_dashboard_flow.sql').write_text(sql,encoding='utf-8')
    with target() as connection,connection.cursor() as cursor: cursor.execute(sql)
    for prefix in ['councils::','innovations::','innovation::']:
        keys=subprocess.run(['docker','exec','redis','redis-cli','-n','6','--scan','--pattern',prefix+'*'],capture_output=True,text=True,check=True).stdout.splitlines()
        if keys: subprocess.run(['docker','exec','redis','redis-cli','-n','6','UNLINK',*keys],stdout=subprocess.DEVNULL,check=True)
    print('Practice ready for demo.admin: 3 faculty councils, 7 unscored-by-admin ideas, 2 school councils. Word files preserved.')


def java_command(*arguments):
    cfg=settings()
    env=os.environ.copy()
    env.update(DEMO_MINIO_ACCESS_KEY=cfg["access"],DEMO_MINIO_SECRET_KEY=cfg["secret"],DEMO_MINIO_ENDPOINT=cfg["endpoint"])
    cp_file=ROOT/"target/cp.txt"
    if not cp_file.exists():
        subprocess.run(["cmd","/c","mvnw.cmd","-q","dependency:build-classpath","-Dmdep.outputFile=target/cp.txt"],cwd=ROOT,check=True)
    classpath=str(ROOT/"target/classes")+os.pathsep+cp_file.read_text(encoding="utf-8").strip()
    return ["java","-Dspring.devtools.restart.enabled=false","-cp",classpath,"fit.iuh.KltnBeApplication","--spring.profiles.active=demo",*arguments],env


def generate():
    command,env=java_command("--demo.generate-documents=true","--server.port=0")
    with open(OUT/"documents.log","wb") as log:
        subprocess.run(command,cwd=ROOT,env=env,stdout=log,stderr=log,check=True,creationflags=getattr(subprocess,"CREATE_NO_WINDOW",0))
    print("Generated Word files in demo-output/documents")


def stop():
    pid_file=OUT/"backend.pid"
    if not pid_file.exists(): return
    pid=int(pid_file.read_text())
    command=f"Get-CimInstance Win32_Process | Where-Object {{ ($_.ProcessId -eq {pid} -or $_.ParentProcessId -eq {pid}) -and $_.CommandLine -like '*--spring.profiles.active=demo*' }} | ForEach-Object {{ Stop-Process -Id $_.ProcessId -ErrorAction SilentlyContinue }}"
    subprocess.run(["powershell","-NoProfile","-Command",command],check=True)
    import socket
    for _ in range(20):
        with socket.socket() as probe:
            if probe.connect_ex(("127.0.0.1",API_PORT))!=0: break
        time.sleep(.25)
    print("Stopped this demo backend; database and files preserved")


def up():
    name="kltn-dashboard-demo-db"
    exists=subprocess.run(["docker","inspect",name],stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL).returncode==0
    if exists:
        subprocess.run(["docker","start",name],check=True,stdout=subprocess.DEVNULL)
    else:
        subprocess.run(["docker","run","-d","--name",name,"-e","POSTGRES_DB="+DB,"-e","POSTGRES_USER=kltn","-e","POSTGRES_PASSWORD=kltn","-p",f"127.0.0.1:{PORT}:5432","postgres:17-alpine"],check=True,stdout=subprocess.DEVNULL)
    for _ in range(30):
        try:
            connection=target();connection.close();break
        except psycopg2.Error:
            time.sleep(1)
    import socket
    with socket.socket() as probe:
        if probe.connect_ex(("127.0.0.1",API_PORT))==0:
            print("Demo API port already in use; not starting a second process")
            return
    command,env=java_command()
    log=open(OUT/"backend.log","ab")
    process=subprocess.Popen(command,cwd=ROOT,env=env,stdout=log,stderr=log,creationflags=getattr(subprocess,"CREATE_NO_WINDOW",0))
    (OUT/"backend.pid").write_text(str(process.pid))
    print(f"Demo backend starting: http://localhost:{API_PORT}; log: demo-output/backend.log")


def import_data():
    manifest=json.loads((OUT/"templates.json").read_text(encoding="utf-8"))
    cfg=settings();client=storage(cfg)
    if cfg["bucket"]==BUCKET:
        raise RuntimeError("Source and demo bucket must differ")
    if not client.bucket_exists(BUCKET): client.make_bucket(BUCKET)
    for key,file in manifest["objects"].items():
        data=(OUT/file).read_bytes()
        client.put_object(BUCKET,key,io.BytesIO(data),len(data),content_type="application/vnd.openxmlformats-officedocument.wordprocessingml.document")
    connection=target()
    obsolete=set()
    try:
        with connection.cursor() as cur:
            cur.execute("SELECT docx_file_path,pdf_file_path,input_values_json FROM generated_documents WHERE innovation_id=ANY(%s)",([ident(f"idea-{n}") for n in range(30)],))
            for docx,pdf,values in cur.fetchall():
                obsolete.update(key for key in [docx,pdf] if key)
                values=json.loads(values) if isinstance(values,str) else values or {}
                for attachment in values.get("tai_lieu_kem",[]): obsolete.add(attachment["fileKey"])
            cur.execute(SQL.read_text(encoding="utf-8"))
        connection.commit()
    except Exception:
        connection.rollback();raise
    finally: connection.close()
    for key in obsolete:
        if key.startswith(("generated/marker/","attachments/")): client.remove_object(BUCKET,key)
    print("Imported 30 innovations into isolated demo database. Generate Word files with the demo document command.")


def verify():
    c=target()
    with c.cursor() as q:
        q.execute("SELECT COUNT(*),COUNT(*) FILTER(WHERE is_score) FROM innovations WHERE id=ANY(%s)",([ident(f"idea-{n}") for n in range(30)],))
        assert q.fetchone()==(30,24)
        q.execute("SELECT u.department_id,COUNT(*),COUNT(*) FILTER(WHERE i.is_score) FROM innovations i JOIN users u ON u.user_id=i.user_id WHERE i.id=ANY(%s) GROUP BY u.department_id",([ident(f"idea-{n}") for n in range(30)],))
        assert [(n,scored) for _,n,scored in q.fetchall()]==[(10,8)]*3
        q.execute("SELECT COUNT(*) FROM innovations GROUP BY innovation_round_id")
        assert sorted(n for n, in q.fetchall())==[10,10,10]
        q.execute("SELECT review_council_level,COUNT(*) FROM councils GROUP BY review_council_level")
        assert dict(q.fetchall())=={"KHOA":9,"TRUONG":3}
        q.execute("SELECT COUNT(*) FROM generated_documents WHERE innovation_id=ANY(%s)",([ident(f"idea-{n}") for n in range(30)],))
        documents=q.fetchone()[0]
        assert documents==60, f"Expected 60 Word files, found {documents}"
    c.close()
    print("Verified: 30 innovations; 10 per faculty; 24 scored + 6 tracking; 60 Word files.")


def bootstrap():
    """One command on a fresh clone: infra -> backend -> import -> Word files -> verify."""
    import shutil, socket
    OUT.mkdir(exist_ok=True)
    if not (OUT/"templates.json").exists():
        for f in (ROOT/"scripts/demo-seed").iterdir(): shutil.copy2(f,OUT/f.name)
    os.environ.setdefault("SOURCE_MINIO_ENDPOINT","http://localhost:9000")
    os.environ.setdefault("SOURCE_MINIO_ACCESS_KEY",os.environ.get("MINIO_ACCESS_KEY","minioadmin"))
    os.environ.setdefault("SOURCE_MINIO_SECRET_KEY",os.environ.get("MINIO_SECRET_KEY","minioadmin123"))
    os.environ.setdefault("SOURCE_MINIO_BUCKET","kltn-docs")
    subprocess.run(["docker","compose","up","-d","redis","minio"],cwd=ROOT,check=True)
    mvnw=str(ROOT/("mvnw.cmd" if os.name=="nt" else "mvnw"))
    subprocess.run([mvnw,"-q","-DskipTests","compile"],cwd=ROOT,check=True)
    up()
    for _ in range(120):
        with socket.socket() as probe:
            if probe.connect_ex(("127.0.0.1",API_PORT))==0: break
        time.sleep(2)
    else:
        raise RuntimeError("Backend did not start; see demo-output/backend.log")
    time.sleep(5)
    import_data(); generate(); verify()
    print("Done. API http://localhost:%d. Start the frontend:" % API_PORT)
    print("  cd ../KLTN-FE; $env:VITE_API_BASE_URL='http://localhost:%d'; $env:VITE_DEMO_MODE='true'; npm run dev -- --host 127.0.0.1 --port 5198 --strictPort" % API_PORT)
    print("Login: demo.admin / Demo@2026")


if __name__=="__main__":
    if hasattr(sys.stdout,"reconfigure"): sys.stdout.reconfigure(encoding="utf-8")
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command",choices=["bootstrap","prepare","up","stop","import","generate","verify","reset-flow","upgrade-rules"])
    args=parser.parse_args()
    {"bootstrap":bootstrap,"prepare":prepare,"up":up,"stop":stop,"import":import_data,"generate":generate,"verify":verify,"reset-flow":reset_flow,"upgrade-rules":upgrade_rules}[args.command]()
