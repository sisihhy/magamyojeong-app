#!/usr/bin/env python3
"""Only localhost; exercises real client permissions, no admin bypass."""
import os
import importlib.util
import datetime as dt
import secrets
import urllib.parse
spec=importlib.util.spec_from_file_location('checks','scripts/check-midterm-emulators.py')
c=importlib.util.module_from_spec(spec);spec.loader.exec_module(c)
encode_scalar=c.encode
c.encode=lambda x: {'arrayValue':{'values':[c.encode(v) for v in x]}} if isinstance(x,list) else encode_scalar(x)

def run():
    leader,lt=c.user('팀장');a,at=c.user('담당1');b,bt=c.user('담당2');reviewer,rt=c.user('검토자');outside,ot=c.user('외부인')
    pid='review-'+secrets.token_hex(5);code=''.join(secrets.choice('ABCDEFGHJKLMNPQRSTUVWXYZ23456789') for _ in range(8))
    c.commit(lt,[c.write('projects/'+pid,{'projectName':'협업 검증','description':'','inviteCode':code,'createdBy':leader},['createdAt','updatedAt']),c.write('project_members/'+pid+':'+leader,{'projectId':pid,'userId':leader,'displayName':'팀장','role':'LEADER'},['joinedAt']),c.write('project_invites/'+code,{'projectId':pid,'createdBy':leader})])
    for uid,token,name in [(a,at,'담당1'),(b,bt,'담당2'),(reviewer,rt,'검토자')]:
        c.commit(token,[c.write('project_members/'+pid+':'+uid,{'projectId':pid,'userId':uid,'displayName':name,'role':'MEMBER','joinCode':code},['joinedAt'])])
    task={'projectId':pid,'title':'공동 업무','description':'공동 작업','assigneeId':a,'assigneeName':'담당1, 담당2','assigneeIds':[a,b],'priority':'HIGH','reviewerId':reviewer,'completionCriteria':'결과물 확인','dueDate':dt.datetime.now(dt.timezone.utc),'status':'NOT_STARTED','requireAttachment':True,'createdBy':leader}
    tid='joint-'+secrets.token_hex(5)
    c.commit(lt,[c.write('tasks/'+tid,task,['createdAt','updatedAt'])])
    for bad in [dict(task,assigneeIds=[a,outside]),dict(task,reviewerId=outside),dict(task,priority='URGENT'),dict(task,assigneeIds=[a,a]),dict(task,assigneeId=leader)]:
        c.commit(lt,[c.write('tasks/bad-'+secrets.token_hex(5),bad,['createdAt','updatedAt'])],403)
    c.commit(at,[c.write('tasks/member-bad-'+secrets.token_hex(5),dict(task,createdBy=a),['createdAt','updatedAt'])],403)
    c.commit(rt,[c.write('tasks/'+tid,{'status':'IN_PROGRESS'},['updatedAt'],['status'])],403)
    c.commit(bt,[c.write('tasks/'+tid,{'status':'IN_PROGRESS'},['updatedAt'],['status'])])
    c.commit(bt,[c.write('tasks/'+tid,{'progressNote':'API 연결 완료, 화면 검토 필요'},['updatedAt'],['progressNote'])])
    c.commit(rt,[c.write('tasks/'+tid,{'progressNote':'다른 사람 변경'},['updatedAt'],['progressNote'])],403)
    c.commit(bt,[c.write('tasks/'+tid,{'status':'DONE','completionNote':'우회','completedBy':b},['updatedAt','completedAt'],['status','completionNote','completedBy'])],403)
    def submission(material=None):
        values={'status':'IN_REVIEW','completionNote':'공동 작업 완료','completedBy':b,'reviewNote':''}
        if material:values['completionMaterialId']=material
        return c.write('tasks/'+tid,values,['updatedAt','submittedAt'],list(values))
    c.commit(bt,[submission()],403)
    mid='result-'+secrets.token_hex(5);path=f'projects/{pid}/tasks/{tid}/{mid}'
    storage=f'http://127.0.0.1:{os.environ.get("MAGAM_STORAGE_PORT","9199")}/v0/b/demo-magamyojung.appspot.com/o'
    payload='공동 담당자2 결과 파일'.encode()
    url=storage+'?name='+urllib.parse.quote(path,safe='')
    c.request(url,rt,payload,'POST',content_type='text/plain',expected=403,storage=True)
    c.request(url,bt,payload,'POST',content_type='text/plain',storage=True)
    material={'projectId':pid,'title':'결과','sourceType':'FILE','materialType':'TASK_RESULT','uploadedBy':b,'fileName':'result.txt','storagePath':path,'mimeType':'text/plain','sizeBytes':len(payload),'relatedTaskId':tid}
    c.commit(bt,[c.write('materials/'+mid,material,['createdAt','updatedAt']),submission(mid)])
    review={'status':'DONE','reviewNote':'기준 충족','reviewedBy':reviewer}
    def review_write(values,times=('updatedAt','reviewedAt','completedAt')):
        return c.write('tasks/'+tid,values,times,list(values))
    for token,uid in [(lt,leader),(at,a),(bt,b),(ot,outside)]:
        c.commit(token,[review_write(dict(review,reviewedBy=uid))],403)
    c.commit(lt,[c.write('tasks/'+tid,{'description':'검토 중 요청 바꾸기'},['updatedAt'],['description'])],403)
    c.commit(rt,[review_write({'status':'IN_PROGRESS','reviewNote':'','reviewedBy':reviewer},('updatedAt','reviewedAt'))],403)
    c.commit(rt,[review_write({'status':'IN_PROGRESS','reviewNote':'테스트 결과 보완','reviewedBy':reviewer},('updatedAt','reviewedAt'))])
    c.request(storage+'/'+urllib.parse.quote(path,safe=''),bt,method='DELETE',expected=403,storage=True)
    c.commit(bt,[submission(mid)])
    c.commit(rt,[review_write(review)])
    saved=c.request(c.BASE+'/tasks/'+tid,at)
    assert saved['fields']['status']['stringValue']=='DONE'
    c.commit(lt,[c.write('tasks/'+tid,{'title':'완료 후 바로 수정'},['updatedAt'],['title'])],403)
    reopen={'status':'IN_PROGRESS','reviewNote':'결과 수정으로 다시 열린 업무예요. 수정 후 재검토를 요청해 주세요.'}
    rw=c.write('tasks/'+tid,reopen,['updatedAt'],list(reopen)+['completedAt'])
    c.commit(at,[rw],403);c.commit(lt,[rw])
    c.commit(bt,[submission(mid)]);c.commit(rt,[review_write(review)])
    # Selected and public notices: actual document read + both app queries.
    allid='all-'+secrets.token_hex(5);selid='selected-'+secrets.token_hex(5)
    notice={'projectId':pid,'title':'공지','body':'본문','audience':'ALL','recipientIds':[],'createdBy':leader}
    c.commit(at,[c.write('announcements/'+allid,dict(notice,createdBy=a),['createdAt','updatedAt'])],403)
    c.commit(lt,[c.write('announcements/'+allid,notice,['createdAt','updatedAt'])])
    selected=dict(notice,audience='SELECTED',recipientIds=[leader,b])
    c.commit(lt,[c.write('announcements/'+selid,selected,['createdAt','updatedAt'])])
    c.request(c.BASE+'/announcements/'+allid,at)
    c.request(c.BASE+'/announcements/'+selid,bt)
    c.request(c.BASE+'/announcements/'+selid,at,expected=403)
    c.request(c.BASE+'/announcements/'+selid,rt,expected=403)
    c.request(c.BASE+'/announcements/'+allid,ot,expected=403)
    for field,op,value in [('audience','EQUAL','ALL'),('recipientIds','ARRAY_CONTAINS',b)]:
        c.request(c.BASE+':runQuery',bt,{'structuredQuery':{'from':[{'collectionId':'announcements'}],'where':{'compositeFilter':{'op':'AND','filters':[{'fieldFilter':{'field':{'fieldPath':'projectId'},'op':'EQUAL','value':c.encode(pid)}},{'fieldFilter':{'field':{'fieldPath':field},'op':op,'value':c.encode(value)}}]}}}},'POST')
    c.commit(lt,[c.write('announcements/'+selid,{'body':'수정 공지'},['updatedAt'],['body'])])
    c.commit(at,[c.write('announcements/'+selid,{'body':'타인 수정'},['updatedAt'],['body'])],403)
    c.commit(lt,[c.write('announcements/bad-'+secrets.token_hex(5),dict(selected,recipientIds=[leader,outside]),['createdAt','updatedAt'])],403)
    c.commit(lt,[{'delete':c.PREFIX+'announcements/'+selid}])
    # Self review is denied even when explicitly assigned as reviewer.
    selfid='self-'+secrets.token_hex(5)
    c.commit(lt,[c.write('tasks/'+selfid,dict(task,reviewerId=a,requireAttachment=False,status='NOT_STARTED'),['createdAt','updatedAt'])])
    c.commit(at,[c.write('tasks/'+selfid,{'status':'IN_PROGRESS'},['updatedAt'],['status'])])
    c.commit(at,[c.write('tasks/'+selfid,{'status':'IN_REVIEW','completionNote':'완료','completedBy':a,'reviewNote':''},['submittedAt','updatedAt'],['status','completionNote','completedBy','reviewNote'])],403)
    print(f'PASS: {c.checks} emulator requests, joint assignment, file upload, review/reject/resubmit/reopen, private notices and queries')

if __name__=='__main__':run()
