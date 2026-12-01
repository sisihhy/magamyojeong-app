#!/usr/bin/env python3
"""Local Firebase client checks: lifecycle permissions and immutable review history."""
import importlib.util
import datetime as dt
import secrets
spec = importlib.util.spec_from_file_location('review', 'scripts/check-review-emulators.py')
m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
c = m.c

def run():
    leader, lt = c.user('팀장'); member, mt = c.user('담당자'); outsider, ot = c.user('외부인')
    pid = 'lifecycle-' + secrets.token_hex(5)
    code = ''.join(secrets.choice('ABCDEFGHJKLMNPQRSTUVWXYZ23456789') for _ in range(8))
    c.commit(lt, [c.write('projects/'+pid, {'projectName':'기존 프로젝트','description':'','inviteCode':code,'createdBy':leader}, ['createdAt','updatedAt']), c.write('project_members/'+pid+':'+leader, {'projectId':pid,'userId':leader,'displayName':'팀장','role':'LEADER'}, ['joinedAt']), c.write('project_invites/'+code, {'projectId':pid,'createdBy':leader})])
    def join(uid, token, expected=200):
        c.commit(token,[c.write('project_members/'+pid+':'+uid, {'projectId':pid,'userId':uid,'displayName':'팀원','role':'MEMBER','joinCode':code}, ['joinedAt'])],expected)
    join(member,mt)
    def patch(token, fields, times=('updatedAt',), expected=200):
        c.commit(token,[c.write('projects/'+pid,fields,times,list(fields))],expected)
    patch(mt,{'projectName':'권한 없음'},expected=403)
    patch(lt,{'projectName':'수정 프로젝트','description':'수정됨','deadline':dt.datetime.now(dt.timezone.utc)})
    patch(lt,{'projectName':' '},expected=403)
    tid = 'task-' + secrets.token_hex(5)
    task = {'projectId':pid,'title':'검토 기록','description':'','assigneeId':member,'assigneeName':'담당자','assigneeIds':[member],'priority':'NORMAL','reviewerId':leader,'completionCriteria':'','dueDate':dt.datetime.now(dt.timezone.utc),'status':'NOT_STARTED','requireAttachment':False,'createdBy':leader}
    c.commit(lt,[c.write('tasks/'+tid,task,['createdAt','updatedAt'])])
    c.commit(mt,[c.write('tasks/'+tid,{'status':'IN_PROGRESS'},['updatedAt'],['status'])])
    def transition(token, fields, times, event, expected=200):
        c.commit(token,[c.write('tasks/'+tid,fields,times,list(fields)),c.write('tasks/'+tid+'/events/'+secrets.token_hex(8),{'type':event,'actorId':member if token==mt else leader},['createdAt'])],expected)
    def submit():
        transition(mt,{'status':'IN_REVIEW','completionNote':'완료','completedBy':member,'reviewNote':''},['submittedAt','updatedAt'],'SUBMITTED')
    submit()
    transition(lt,{'status':'IN_PROGRESS','reviewNote':'보완 필요','reviewedBy':leader},['reviewedAt','updatedAt'],'CHANGES_REQUESTED')
    submit()
    transition(lt,{'status':'DONE','reviewNote':'승인','reviewedBy':leader},['reviewedAt','completedAt','updatedAt'],'APPROVED')
    history = c.request(c.BASE+'/tasks/'+tid+'/events',mt)['documents']
    assert len(history)==4, history
    assert all('timestampValue' in d['fields']['createdAt'] for d in history)
    event_path = history[0]['name'].split('/documents/')[1]
    c.commit(lt,[c.write(event_path,{'type':'APPROVED'},mask=['type'])],403)
    c.commit(lt,[c.write('tasks/'+tid+'/events/forged',{'type':'APPROVED','actorId':leader},['createdAt'])],403)
    c.request(c.BASE+'/tasks/'+tid+'/events',ot,expected=403)
    patch(mt,{'status':'COMPLETED'},['updatedAt','completedAt'],403)
    patch(lt,{'status':'COMPLETED'},['updatedAt','completedAt'])
    join(outsider,ot,403)
    c.request(c.BASE+'/tasks/'+tid,mt)
    # Removing completedAt requires an explicit update mask with no value.
    c.commit(lt,[c.write('projects/'+pid,{'status':'ACTIVE'},['updatedAt'],['status','completedAt'])])
    join(outsider,ot)
    patch(lt,{'createdBy':member},expected=403)
    c.commit(lt,[c.write('projects/'+pid,{'status':'DELETED'},['updatedAt'],['status','completedAt'])])
    newuser, nt = c.user('신규 팀원'); join(newuser,nt,403)
    patch(lt,{'status':'ACTIVE'},expected=403)
    c.request(c.BASE+'/tasks/'+tid,mt)
    print(f'PASS: {c.checks} requests; project edit/archive/reopen/delete, member restrictions, repeat review history and timestamp persistence')

if __name__ == '__main__': run()
