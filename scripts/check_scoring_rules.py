"""Library, snapshot, membership and review access checks on the isolated demo only."""
from datetime import date, timedelta
import json
from check_dashboard_demo import login, request, result
from seed_dashboard_demo import target, ident, OUT, RULE_ID

def run():
    admin=login('demo.admin'); faculty=login('demo.reviewer-0-0'); outsider=login('demo.author-1-0'); unrelated_member=login('demo.reviewer-1-1')
    base='/api/scoring-rule-sets'; created=[]; round_id=None
    original=result(base+'/default',admin)
    assert original['id']==RULE_ID and original['passingScore']==80
    assert [c['maxScore'] for c in original['scoringCriteria']]==[30,30,40]
    assert all(c['scoringMode']=='LEVEL' for c in original['scoringCriteria'])
    assert request(base,outsider)[0]==403
    body={k:original[k] for k in ['title','decisionNumber','issuedDate','contentGuide','passingScore']}
    body['title']='Acceptance rule (temporary)'
    body['scoringCriteriaRequests']=[{'name':c['name'],'maxScore':c['maxScore'],'scoringMode':c['scoringMode'],
        'subCriteriaRequests':[{'name':s['name'],'maxScore':s['maxScore']} for s in c['subCriteria']]} for c in original['scoringCriteria']]
    try:
        status,data=request(base,admin,body); assert status==200,data
        rule_id=data['result']['id'];created.append(rule_id)
        body['passingScore']=90
        status,data=request(base+'/'+rule_id,admin,body,method='PUT');assert status==200,data
        assert data['result']['passingScore']==90 and len(data['result']['scoringCriteria'])==3
        assert request(base+'/'+rule_id+'/default',admin,method='PATCH')[0]==200
        assert result(base+'/default',admin)['id']==rule_id
        assert request(base+'/'+rule_id+'/archive',admin,method='PATCH')[0]==400
        start=date.today()+timedelta(days=100)
        day=lambda n:(start+timedelta(days=n)).isoformat()
        phases=[{'name':kind+' '+str(level or ''),'phaseTypeEnum':kind,'reviewCouncilLevel':level,'startDate':day(a),'endDate':day(b),'phaseOrer':i+1,'isDeadline':False,'allowLateSubmission':False}
            for i,(kind,level,a,b) in enumerate([('SUBMISSION',None,0,9),('SCORING','KHOA',10,19),('SCORING','TRUONG',20,29),('ANNOUNCEMENT',None,30,39)])]
        status,data=request('/api/innovation-rounds',admin,{'name':'Acceptance round (temporary)','startDate':day(0),'endDate':day(39),'academicYear':'2026-2027','innovationPhaseRequests':phases})
        assert status==200,data
        round_id=data['result']['innovationRound']['id']
        snapshot=data['result']['innovationDecisionResponse']
        assert snapshot['sourceDecisionId']==rule_id and snapshot['passingScore']==90
        assert len(snapshot['scoringCriteria'])==3
        assert request(base+'/'+rule_id,admin,body,method='PUT')[0]==400
        status,edited=request('/api/innovation-rounds/'+round_id,admin,{'innovationDecisionRequest':{'passingScore':85}},method='PUT')
        assert status==200,edited
        assert edited['result']['innovationDecisionResponse']['passingScore']==85
        assert len(edited['result']['innovationDecisionResponse']['scoringCriteria'])==3
        assert result(base+'/'+rule_id,admin)['passingScore']==90
        assert request(base+'/'+RULE_ID+'/default',admin,method='PATCH')[0]==200
        assert result('/api/innovation-rounds/'+round_id,admin)['innovationDecisionResponse']['passingScore']==85
        assert request(base+'/'+rule_id+'/archive',admin,method='PATCH')[0]==200
        assert result('/api/innovation-rounds/'+round_id,admin)['innovationDecisionResponse']['sourceDecisionId']==rule_id

        idea=ident('idea-11'); council=ident('council-1-0')
        groups=result('/api/innovations/'+idea+'/reviews',admin)
        assert len(groups)==1 and groups[0]['submittedCount']==2 and groups[0]['eligibleCount']==3
        assert groups[0]['canScore'] and len(groups[0]['criteria'])==3
        assert sum(m['score'] or 0 for m in groups[0]['members'])==180
        assert result('/api/innovations/'+idea+'/reviews',faculty)[0]['canScore']==False
        assert request('/api/innovations/'+idea+'/reviews',outsider)[0]==403
        assert request('/api/innovations/'+idea,outsider)[0]==403
        assert request('/api/documents/innovation/'+idea,outsider)[0]==403
        assert request('/api/councils/'+council,outsider)[0]==403
        assert request('/api/councils/'+council,unrelated_member)[0]==403
        assert result('/api/councils?size=100',faculty)['totalElements']==3
        for name in ['demo.author-0-0','demo.author-0-1']:
            token=login(name)
            assert result('/api/innovations/'+ident('idea-0'),token)['id']==ident('idea-0')
            assert len(result('/api/documents/innovation/'+ident('idea-0'),token))==2
        filtered=result('/api/councils/my-councils?roundId='+ident('round-1')+'&level=KHOA&size=1',admin)
        assert filtered['totalElements']==3 and len(filtered['content'])==1
        assert all(c['roundId']==ident('round-1') and c['reviewCouncilLevel']=='KHOA' for c in filtered['content'])
        progress=result('/api/innovations/review-progress?ids='+idea,faculty)
        assert progress[0]['submittedCount']==2 and progress[0]['eligibleCount']==3
        (OUT/'scoring-rules-report.json').write_text(json.dumps({'library':True,'snapshot':True,'freeze':True,'membershipFilters':True,'scopedReviews':True,'facultyProgress':True},indent=2))
        print('PASS: rule 142, library CRUD/default/freeze/archive, round snapshots, scoped reviews and membership pagination.')
    finally:
        request(base+'/'+original['id']+'/default',admin,method='PATCH')
        # Remove only the exact acceptance IDs from this guarded local database.
        with target() as connection,connection.cursor() as cursor:
            if round_id:
                cursor.execute('SELECT innovation_decision_id FROM innovation_rounds WHERE id=%s',(round_id,))
                row=cursor.fetchone()
                cursor.execute('DELETE FROM "innovation-phase" WHERE innovation_round_id=%s',(round_id,))
                cursor.execute('DELETE FROM innovation_rounds WHERE id=%s',(round_id,))
                if row: created.insert(0,row[0])
            for decision in created:
                cursor.execute('DELETE FROM sub_criteria WHERE scoring_criteria_id IN (SELECT scoring_criteria_id FROM scoring_criteria WHERE innovation_decision_id=%s)',(decision,))
                cursor.execute('DELETE FROM scoring_criteria WHERE innovation_decision_id=%s',(decision,))
                cursor.execute('DELETE FROM innovation_decision WHERE innovation_decision_id=%s',(decision,))

if __name__=='__main__': run()
