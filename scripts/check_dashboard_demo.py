"""Acceptance checks against the isolated demo API; restores ballots changed by this check."""
import concurrent.futures
import io
import json
import urllib.error
import urllib.parse
import urllib.request
import zipfile
from seed_dashboard_demo import target, ident, OUT, API_PORT, verify

BASE=f"http://localhost:{API_PORT}"

def request(path, token=None, body=None, method=None, binary=False):
    headers={"Content-Type":"application/json"}
    if token: headers["Authorization"]="Bearer "+token
    req=urllib.request.Request(BASE+path, headers=headers, data=None if body is None else json.dumps(body).encode(), method=method)
    try:
        with urllib.request.urlopen(req,timeout=20) as response:
            data=response.read()
            return response.status, data if binary else json.loads(data)
    except urllib.error.HTTPError as error:
        return error.code,json.load(error)

def login(name):
    status,data=request('/auth/token',body={"personalId":name,"password":"Demo@2026"})
    assert status==200,(name,status,data)
    return data['result']['token']

def result(path,token):
    status,data=request(path,token)
    assert status==200,(path,status,data)
    return data['result']

def run():
    verify()
    admin=login('demo.admin'); author=login('demo.author-0-0'); faculty=login('demo.reviewer-0-0')
    statistics=result('/api/innovations/statistics?scope=GLOBAL',admin)
    assert [statistics[k] for k in ['totalInnovations','submitted','waitingKhoa','waitingTruong','approved','trackingOnly']]==[30,29,7,3,6,6]
    for r in [None,0,1,2]:
        query={} if r is None else {'roundId':ident(f'round-{r}')}
        stats=result('/api/innovations/statistics?'+urllib.parse.urlencode(query),admin)
        assert stats['totalInnovations']==(30 if r is None else 10)
        for stage in stats['stages']:
            records=result('/api/innovations/statistics/records?'+urllib.parse.urlencode({**query,'stage':stage['key'],'size':1}),admin)
            assert records['totalElements']==stage['count'],(r,stage,records)
        for department in stats['faculties']:
            records=result('/api/innovations/statistics/records?'+urllib.parse.urlencode({**query,'stage':'faculty','departmentId':department['id'],'size':1}),admin)
            assert records['totalElements']==sum(department[k] for k in ['passed','rejected','pending'])
    own=result('/api/innovations/statistics?scope=FACULTY',faculty)
    assert own['totalInnovations']==10 and len(own['faculties'])==1
    assert request('/api/innovations/statistics?scope=GLOBAL',faculty)[0]==403
    assert request('/api/innovations/statistics?scope=FACULTY&departmentId='+ident('dept-1'),faculty)[0]==403
    assert request('/api/innovations/statistics?scope=GLOBAL',author)[0]==403
    personal=result('/api/innovations/statistics?scope=PERSONAL',author)
    with target() as connection,connection.cursor() as cursor:
        cursor.execute('select count(*) from innovations where user_id=%s',(ident('author-0-0'),))
        assert personal['totalInnovations']==cursor.fetchone()[0]
        cursor.execute('select generated_document_id,input_values_json from generated_documents order by generated_document_id')
        files=cursor.fetchall()
    attachments=0
    for doc,raw in files:
        status,data=request('/api/documents/'+doc+'/download',admin,binary=True)
        assert status==200 and zipfile.is_zipfile(io.BytesIO(data)),doc
        with zipfile.ZipFile(io.BytesIO(data)) as word:
            assert b'SDT_' not in word.read('word/document.xml')
        values=json.loads(raw) if isinstance(raw,str) else raw
        for attachment in values.get('tai_lieu_kem',[]):
            status,data=request('/api/form-templates/attachments/'+attachment['fileToken'],admin,binary=True)
            assert status==200 and data.startswith(b'\x89PNG'),(status,doc)
            (OUT/'attachments').mkdir(exist_ok=True)
            (OUT/'attachments'/(doc+'.png')).write_bytes(data)
            attachments+=1
    assert len(files)==60 and attachments==30
    school=ident('school-2'); idea=ident('idea-29'); other=ident('idea-28')
    tokens=[login('demo.school-'+str(n)) for n in range(5)]
    path=f'/api/councils/{school}/innovations/{idea}'
    assigned=result(f'/api/councils/{school}/innovations?size=100',tokens[2])['content']
    assert len(assigned)==7 and all(row['schoolVote']['eligibleCount']==5 for row in assigned)
    assert sum(row['schoolVote']['yes']+row['schoolVote']['no'] for row in assigned)==16
    assert request(f'/api/councils/{school}/complete',admin,method='POST')[0]==400
    with target() as connection,connection.cursor() as cursor:
        cursor.execute('select id from reviews where innovation_id=ANY(%s)',([idea,other],))
        original=[row[0] for row in cursor.fetchall()]
    try:
        assert request(path+'/vote',tokens[0],{'approved':False,'reason':' '})[0]==400
        with concurrent.futures.ThreadPoolExecutor(max_workers=5) as pool:
            statuses=list(pool.map(lambda _:request(path+'/vote',tokens[0],{'approved':True})[0],range(5)))
        assert statuses.count(200)==1 and statuses.count(400)==4,statuses
        assert request(f'/api/councils/{school}/members/'+ident('school-4'),admin,method='DELETE')[0]==400
        assert request(path+'/vote',tokens[1],{'approved':True})[0]==200
        assert result(path+'/vote-summary',tokens[2])['status']=='PENDING_TRUONG_REVIEW'
        status,data=request(path+'/vote',tokens[2],{'approved':True})
        assert status==200 and data['result']['status']=='FINAL_APPROVED',(status,data)
        assert request(path+'/vote',tokens[3],{'approved':True})[0]==400
        other_path=f'/api/councils/{school}/innovations/{other}'
        for n in [2,3]:
            status,data=request(other_path+'/vote',tokens[n],{'approved':False,'reason':'Thiếu minh chứng thử nghiệm'})
            assert status==200,(status,data)
        assert data['result']['status']=='TRUONG_REJECTED'
        with target() as connection,connection.cursor() as cursor:
            cursor.execute("select count(*) from admin_audit_event where target=ANY(%s) and action='SCHOOL_INNOVATION_VOTE'",([idea,other],))
            assert cursor.fetchone()[0]==5
    finally:
        with target() as connection,connection.cursor() as cursor:
            cursor.execute('delete from reviews where innovation_id=ANY(%s) and not(id=ANY(%s))',([idea,other],original))
            cursor.execute("delete from admin_audit_event where target=ANY(%s) and action='SCHOOL_INNOVATION_VOTE'",([idea,other],))
            cursor.execute("update innovations set status='PENDING_TRUONG_REVIEW',update_by=null where id=ANY(%s)",([idea,other],))
        # Reading these endpoints refreshes no cached statistics; vote cache eviction ran in the API.
    report={'innovations':30,'faculties':3,'scored':24,'tracking':6,'wordDownloads':60,'attachmentDownloads':30,
            'checks':['scope enforcement','round/faculty filters','chart drill-down totals','pagination independent totals','duplicate concurrent votes','majority approval','early rejection','roster freeze','atomic vote audit']}
    (OUT/'acceptance-report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
    print(json.dumps(report,ensure_ascii=False))

if __name__=='__main__':run()
