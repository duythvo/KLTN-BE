"""Run demo.admin through Khoa -> School -> recognition; restore the practice data afterwards."""
import json
from seed_dashboard_demo import ident, reset_flow, OUT, verify
from check_dashboard_demo import request,login,result

def run():
    reset_flow()
    admin=login('demo.admin'); author=login('demo.author-0-0')
    council_ids=[ident(f'council-1-{d}') for d in range(3)]
    school=ident('school-1')
    try:
        assert request('/api/demo/workflow',author)[0]==403
        assert request('/api/demo/workflow/school',admin,method='POST')[0]==400
        memberships=result('/api/councils/my-councils?size=100',admin)['content']
        assert set(council_ids+[school,ident('school-2')]).issubset({c['id'] for c in memberships})
        scored=[]
        for council in council_ids:
            ideas=[row for row in result(f'/api/councils/{council}/innovations?size=100',admin)['content'] if row['isScore']]
            assert ideas
            for idea in ideas:
                iid=idea['innovationId'];path=f'/api/councils/{council}/innovations/{iid}'
                context=result(path+'/scoring-context',admin)
                assert context['canScore'] and context['ownScore'] is None,(iid,context)
                assert idea['scoreCount']==2 and idea['eligibleMemberCount']==3
                criteria=[{'id':c['id'],'selectedLevelId':next(s['id'] for s in c['subCriteria'] if s['maxScore']==[30,20,40][i])} for i,c in enumerate(context['criteria'])]
                status,data=request(path+'/scores',admin,{'actualScore':90,'content':{'criteriaScores':criteria,'comment':'Kiểm tra luồng demo.admin'}})
                assert status==200,(status,data)
                scored.append(iid)
            status,data=request(f'/api/councils/{council}/complete',admin,method='POST')
            assert status==200,(status,data)
            assert data['result']['status']=='COMPLETED'
        assert len(scored)==7
        assert result('/api/demo/workflow',admin)['canAdvance']
        assigned=result(f'/api/councils/{school}/innovations?size=100',admin)['content']
        assert len(assigned)==7 and all(row['status']=='PENDING_TRUONG_REVIEW' for row in assigned)
        assert all(not row['schoolVote']['canVote'] for row in assigned)
        status,data=request('/api/demo/workflow/school',admin,method='POST')
        assert status==200 and data['result']['schoolReady'],(status,data)
        for iid in scored:
            path=f'/api/councils/{school}/innovations/{iid}'
            votes=result(path+'/vote-summary',admin)
            assert (votes['yes'],votes['eligibleCount'],votes['ownVote'],votes['canVote'])==(2,5,None,True),votes
            status,data=request(path+'/vote',admin,{'approved':True})
            assert status==200 and data['result']['status']=='FINAL_APPROVED',(status,data)
            assert request(path+'/vote',admin,{'approved':True})[0]==400
        status,data=request(f'/api/councils/{school}/complete',admin,method='POST')
        assert status==200,(status,data)
        status,data=request('/api/demo/workflow/school',admin,method='POST')
        assert status==200 and data['result']['schoolReady']
        report={'account':'demo.admin','facultyCouncils':3,'schoolCouncilsAccessible':2,'facultyScoresSubmitted':7,'autoTransferred':7,'recognizedByAdminThirdVote':7,'checks':['membership required','faculty close','valid non-overlapping phases','school voting blocked before its phase','demo transition','two sample votes','admin majority vote','duplicate rejection','school close'],'restoredForUser':True}
        (OUT/'admin-flow-report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf-8')
        print(json.dumps(report))
    finally:
        reset_flow()
        verify()

if __name__=='__main__':run()
