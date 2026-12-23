"""Primary stack checks. Only disposable accounts created by this run are managed."""
import subprocess,secrets,uuid
from smoke import account,call,httpx,base

admin=account()
target=account()
me=call(admin,'GET','auth/me')
aid=uuid.UUID(me['id'])
person=call(target,'GET','auth/me')
uid=uuid.UUID(person['id'])
def grant(role):
    assert role in ('ADMIN','USER')
    result=subprocess.run(['docker','compose','exec','-T','postgres','sh','-c',
        'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"'],
        input=f"UPDATE core.users SET roles=ARRAY['{role}'] WHERE id='{aid}' AND email LIKE 'qa-%@example.invalid'",
        text=True,check=True,capture_output=True)
    assert 'UPDATE 1' in result.stdout
def code(purpose):
    return subprocess.check_output(['docker','compose','exec','-T','auth-service','cat',f'/tmp/loopin-mail-{uid}-{purpose}'],text=True).strip()
def refresh(c):
    c.headers.pop('Authorization',None)
    c.headers['Authorization']='Bearer '+call(c,'POST','auth/refresh')['accessToken']
def action(op):
    call(admin,'POST',f'auth/admin/{uid}/'+op,204)
try:
    grant('ADMIN')
    refresh(admin)
    call(target,'POST','auth/profile',204,json={'name':'QA account'})
    assert call(target,'GET','auth/me')['name']=='QA account'
    call(target,'POST','auth/verify',202)
    token=code('verify')
    call(target,'POST','auth/redeem',204,json={'code':token})
    call(target,'POST','auth/redeem',400,json={'code':token})
    assert call(target,'GET','auth/me')['verified']
    print('Profile edit and single-use simulated verification passed')
    path='auth/files/'+call(target,'POST','auth/files',201,files={'file':('note.txt',b'my own note','text/plain')})['id']
    assert target.get(path).content==b'my own note'
    call(admin,'GET',path,404)
    call(target,'POST','auth/files',400,files={'file':('data.bin',b'invalid')})
    call(target,'DELETE',path,204)
    print('Private note upload, download, ownership, rejection and removal passed')
    call(target,'POST','auth/business',204,json=dict(name='Test bakery',area='Mumbai',lat=19.08,lon=72.88,radius=4))
    assert call(target,'GET','auth/business')['status']=='PENDING'
    action('approve');refresh(target)
    assert 'VENDOR' in call(target,'GET','auth/me')['roles']
    call(target,'GET','requests/vendor/analytics')
    action('reject');refresh(target)
    call(target,'GET','requests/vendor/analytics',403)
    action('promote');refresh(target)
    call(target,'GET','auth/admin/overview')
    action('demote');refresh(target)
    call(target,'GET','auth/admin/overview',403)
    print('Vendor registration/approval/rejection and admin promotion/demotion passed')
    report=call(target,'POST','auth/reports',201,json={'target':str(aid),'reason':'QA resolution'})['id']
    call(admin,'POST','auth/admin/'+report+'/resolve',204)
    call(target,'POST','auth/plan/demo')
    assert target.post('auth/plan/order').status_code==503
    action('expire')
    assert not call(target,'GET','auth/plan')['active']
    assert call(admin,'GET','auth/admin/audit',params={'q':str(uid)})
    print('Reports, test checkout disabled, plan expiration and audit search passed')
    new=secrets.token_urlsafe(24)
    guest=httpx.Client(base_url=base,trust_env=False,timeout=30)
    call(guest,'POST','auth/recovery',202,json={'emailAddress':person['email']})
    call(guest,'POST','auth/redeem',204,json={'code':code('reset'),'password':new})
    call(target,'GET','auth/me',401)
    credentials={'email':person['email'],'password':new}
    guest.headers['Authorization']='Bearer '+call(guest,'POST','auth/login',json=credentials)['accessToken']
    action('suspend')
    call(guest,'GET','trips',401)
    guest.headers.pop('Authorization')
    call(guest,'POST','auth/login',403,json=credentials)
    action('restore')
    call(guest,'POST','auth/login',json=credentials)
    call(guest,'POST','auth/logout',204)
    print('Simulated recovery, token invalidation, suspension and restoration passed')
finally:
    grant('USER')
    admin.headers.pop('Authorization',None)
    call(admin,'POST','auth/logout',204)