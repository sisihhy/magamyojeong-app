#!/usr/bin/env python3
"""Real security checks against local services; no production or admin credentials."""
import os
import time
import importlib.util,datetime as dt,secrets,urllib.parse
spec=importlib.util.spec_from_file_location('checks','scripts/check-midterm-emulators.py');c=importlib.util.module_from_spec(spec);spec.loader.exec_module(c)
scalar=c.encode
c.encode=lambda v: {'arrayValue':{'values':[c.encode(x) for x in v]}} if isinstance(v,list) else scalar(v)

def run():
    leader,lt=c.user('기능검증 팀장');a,at=c.user('기능검증 팀원');b,bt=c.user('다른 팀원');out,ot=c.user('외부인')
    pid='features-'+secrets.token_hex(5);code=''.join(secrets.choice('ABCDEFGHJKLMNPQRSTUVWXYZ23456789') for _ in range(8))
    c.commit(lt,[c.write('projects/'+pid,{'projectName':'전체 기능 검증','description':'','inviteCode':code,'createdBy':leader},['createdAt','updatedAt']),c.write('project_members/'+pid+':'+leader,{'projectId':pid,'userId':leader,'displayName':'기능검증 팀장','role':'LEADER'},['joinedAt']),c.write('project_invites/'+code,{'projectId':pid,'createdBy':leader})])
    for uid,token,name in [(a,at,'기능검증 팀원'),(b,bt,'다른 팀원')]:c.commit(token,[c.write('project_members/'+pid+':'+uid,{'projectId':pid,'userId':uid,'displayName':name,'role':'MEMBER','joinCode':code},['joinedAt'])])
    # Files use actual bytes and original download, followed by staged deletion.
    mid='shared-'+secrets.token_hex(5);path=f'projects/{pid}/shared/{a}/{mid}'
    storage=f'http://127.0.0.1:{os.environ.get("MAGAM_STORAGE_PORT","9199")}/v0/b/demo-magamyojung.appspot.com/o'
    payload='공유 자료 원본 확인'.encode();upload=storage+'?name='+urllib.parse.quote(path,safe='');fileurl=storage+'/'+urllib.parse.quote(path,safe='')
    c.request(upload,bt,payload,'POST',content_type='text/plain',expected=403,storage=True)
    c.request(upload,at,payload,'POST',content_type='text/plain',storage=True)
    material={'projectId':pid,'title':'공유 파일','description':'일반 파일 설명','sourceType':'FILE','materialType':'SHARED','uploadedBy':a,'deletionPending':False,'fileName':'shared.txt','storagePath':path,'mimeType':'text/plain','sizeBytes':len(payload)}
    c.commit(at,[c.write('materials/'+mid,material,['createdAt','updatedAt'])])
    assert c.request(fileurl+'?alt=media',bt,raw=True,storage=True)==payload
    c.request(fileurl+'?alt=media',ot,expected=403,storage=True)
    c.commit(bt,[c.write('materials/'+mid,{'title':'타인 변경'},['updatedAt'],['title'])],403)
    c.commit(at,[c.write('materials/'+mid,{'title':'공유 파일 수정','description':'수정 설명'},['updatedAt'],['title','description'])])
    c.commit(at,[c.write('materials/'+mid,{'storagePath':'other'},['updatedAt'],['storagePath'])],403)
    c.request(fileurl,at,method='DELETE',expected=403,storage=True)
    c.commit(at,[{'delete':c.PREFIX+'materials/'+mid}],403)
    c.commit(bt,[c.write('materials/'+mid,{'deletionPending':True},['updatedAt'],['deletionPending'])],403)
    c.commit(lt,[c.write('materials/'+mid,{'deletionPending':True},['updatedAt'],['deletionPending'])])
    c.commit(at,[c.write('materials/'+mid,{'deletionPending':False},['updatedAt'],['deletionPending'])],403)
    c.request(fileurl,lt,method='DELETE',expected=204,storage=True)
    c.commit(lt,[{'delete':c.PREFIX+'materials/'+mid}])
    linkid='link-'+secrets.token_hex(5)
    link={'projectId':pid,'title':'참고 링크','description':'공식 문서','sourceType':'LINK','materialType':'SHARED','uploadedBy':a,'deletionPending':False,'linkUrl':'https://example.com/docs?q=1'}
    c.commit(at,[c.write('materials/'+linkid,link,['createdAt','updatedAt'])])
    c.commit(at,[c.write('materials/'+linkid,{'linkUrl':'javascript:alert(1)'},['updatedAt'],['linkUrl'])],403)
    c.commit(at,[c.write('materials/'+linkid,{'linkUrl':'https://example.com/updated'},['updatedAt'],['linkUrl'])])
    c.request(c.BASE+'/materials/'+linkid,ot,expected=403)
    # General events can be registered by members, managed by author or leader.
    now=dt.datetime.now(dt.timezone.utc);start=now+dt.timedelta(days=1);end=start+dt.timedelta(hours=1)
    eid='event-'+secrets.token_hex(5)
    event={'projectId':pid,'title':'일반 일정','eventType':'GENERAL','startAt':start,'endAt':end,'createdBy':a}
    c.commit(at,[c.write('calendar_events/'+eid,event,['createdAt','updatedAt'])])
    c.commit(at,[c.write('calendar_events/bad-'+secrets.token_hex(5),dict(event,endAt=start),['createdAt','updatedAt'])],403)
    c.commit(bt,[c.write('calendar_events/'+eid,{'title':'타인 일정 변경'},['updatedAt'],['title'])],403)
    c.commit(at,[c.write('calendar_events/'+eid,{'title':'작성자 일정 변경'},['updatedAt'],['title'])])
    c.commit(lt,[c.write('calendar_events/'+eid,{'startAt':start+dt.timedelta(minutes=10)},['updatedAt'],['startAt'])])
    c.request(c.BASE+'/calendar_events/'+eid,ot,expected=403)
    # Meeting metadata is validated independently of legacy event support.
    details={'meetingMode':'ONLINE','location':'https://example.com/meeting','memo':'회의 안건','attendeeIds':[leader,a],'reminderMinutes':10}
    c.commit(at,[c.write('calendar_events/'+eid,details,['updatedAt'],list(details))])
    for field,value in [('meetingMode','INVALID'),('reminderMinutes',7),('attendeeIds',[a,a]),('attendeeIds',[1])]:
        c.commit(at,[c.write('calendar_events/'+eid,{field:value},['updatedAt'],[field])],403)
    # Poll + immutable options is atomic. Vote updates never duplicate a respondent.
    poll='poll-'+secrets.token_hex(5);optionids=[poll+'-0',poll+'-1',poll+'-2',poll+'-3',poll+'-4']
    def create_poll(token,pollid,ids,closes=None,expected=200,attendees=None):
        data={'projectId':pid,'title':'회의 시간 투표','description':'후보 선택','status':'OPEN','createdBy':leader if token==lt else a,'optionIds':ids}
        if attendees is not None:data['attendeeIds']=attendees
        if closes:data['closesAt']=closes
        writes=[c.write('meeting_polls/'+pollid,data,['createdAt','updatedAt'])]
        for i,id in enumerate(ids):writes.append(c.write('meeting_poll_options/'+id,{'projectId':pid,'pollId':pollid,'startAt':start+dt.timedelta(days=i),'endAt':end+dt.timedelta(days=i)}))
        c.commit(token,writes,expected)
    create_poll(at,'unauthorized-'+secrets.token_hex(4),['x1','x2'],expected=403)
    create_poll(lt,poll,optionids)
    c.commit(lt,[c.write('meeting_poll_options/'+optionids[0],{'endAt':end+dt.timedelta(hours=1)},mask=['endAt'])],403)
    c.commit(lt,[c.write('meeting_poll_options/extra-'+secrets.token_hex(5),{'projectId':pid,'pollId':poll,'startAt':start,'endAt':end})],403)
    def response(uid,token,ids,expected=200):
        c.commit(token,[c.write('meeting_poll_responses/'+poll+':'+uid,{'projectId':pid,'pollId':poll,'userId':uid,'availableOptionIds':ids},['respondedAt'])],expected)
    response(a,at,optionids[:2]);response(a,at,[optionids[1]]);response(b,bt,[])
    response(a,at,['foreign-option'],403);response(a,at,[optionids[1],optionids[1]],403);response(b,at,[],403)
    rows=c.request(c.BASE+':runQuery',lt,{'structuredQuery':{'from':[{'collectionId':'meeting_poll_responses'}],'where':{'fieldFilter':{'field':{'fieldPath':'projectId'},'op':'EQUAL','value':c.encode(pid)}}}},'POST')
    assert len([r for r in rows if 'document' in r])==2
    confirm={'status':'CONFIRMED','selectedOptionId':optionids[1]}
    confirmed=dict(event,title='회의 시간 투표',createdBy=leader,eventType='MEETING',sourcePollId=poll,startAt=start+dt.timedelta(days=1),endAt=end+dt.timedelta(days=1))
    writes=[c.write('meeting_polls/'+poll,confirm,['updatedAt'],list(confirm)),c.write('calendar_events/'+poll,confirmed,['createdAt','updatedAt'])]
    c.commit(at,writes,403);c.commit(lt,[writes[0]],403);c.commit(lt,writes)
    response(a,at,[],403)
    c.commit(lt,writes,403)
    c.commit(lt,[{'delete':c.PREFIX+'calendar_events/'+poll}],403)
    c.commit(lt,[c.write('calendar_events/'+poll,{'startAt':start+dt.timedelta(days=2),'endAt':end+dt.timedelta(days=2)},['updatedAt'],['startAt','endAt'])])
    c.commit(lt,[c.write('meeting_polls/'+poll,{'status':'CLOSED'},['updatedAt'],['status']),{'delete':c.PREFIX+'calendar_events/'+poll}])
    closed='closed-'+secrets.token_hex(5);create_poll(lt,closed,[closed+'0',closed+'1'])
    c.commit(lt,[c.write('meeting_polls/'+closed,{'status':'CLOSED'},['updatedAt'],['status'])])
    c.commit(at,[c.write('meeting_poll_responses/'+closed+':'+a,{'projectId':pid,'pollId':closed,'userId':a,'availableOptionIds':[]},['respondedAt'])],403)
    deadline='deadline-'+secrets.token_hex(5)
    create_poll(lt,deadline,[deadline+'0',deadline+'1'],closes=dt.datetime.now(dt.timezone.utc)+dt.timedelta(seconds=2))
    time.sleep(2.2)
    c.commit(at,[c.write('meeting_poll_responses/'+deadline+':'+a,{'projectId':pid,'pollId':deadline,'userId':a,'availableOptionIds':[]},['respondedAt'])],403)
    targeted='targeted-'+secrets.token_hex(5)
    create_poll(lt,targeted,[targeted+'0',targeted+'1'],attendees=[leader,a])
    for uid,token,status in [(a,at,200),(b,bt,403)]:
        c.commit(token,[c.write('meeting_poll_responses/'+targeted+':'+uid,{'projectId':pid,'pollId':targeted,'userId':uid,'availableOptionIds':[targeted+'0']},['respondedAt'])],status)
    # Personal read receipts cannot be written or read on another user's behalf.
    key='ANNOUNCEMENT:fixture';rid=a+':'+key
    c.commit(at,[c.write('notification_reads/'+rid,{'userId':a,'referenceKey':key},['readAt'])])
    c.request(c.BASE+'/notification_reads/'+rid,bt,expected=403)
    c.commit(bt,[c.write('notification_reads/'+rid,{'userId':a,'referenceKey':key},['readAt'])],403)
    c.request(c.BASE+':runQuery',at,{'structuredQuery':{'from':[{'collectionId':'notification_reads'}],'where':{'fieldFilter':{'field':{'fieldPath':'userId'},'op':'EQUAL','value':c.encode(a)}}}},'POST')
    # Check all actual project-scoped listeners against the same rules.
    for collection in ['materials','calendar_events','meeting_polls','meeting_poll_options','meeting_poll_responses']:
        query={'structuredQuery':{'from':[{'collectionId':collection}],'where':{'fieldFilter':{'field':{'fieldPath':'projectId'},'op':'EQUAL','value':c.encode(pid)}}}}
        c.request(c.BASE+':runQuery',at,query,'POST');c.request(c.BASE+':runQuery',ot,query,'POST',expected=403)
    c.commit(lt,[{'delete':c.PREFIX+'calendar_events/'+eid}])
    print(f'PASS: {c.checks} feature requests; original shared-file upload/download/deletion, links, event permissions, five-option poll, vote replacement, confirm/edit/delete, personal read receipts')

if __name__=='__main__':run()
