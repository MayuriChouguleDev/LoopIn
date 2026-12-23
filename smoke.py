"""Live HTTP acceptance suite. Creates uniquely named local QA accounts and activities."""
import os, uuid, secrets, concurrent.futures
from datetime import datetime, timezone, timedelta
import httpx
base=os.getenv("LOOPIN_URL","http://127.0.0.1:8080")+'/api/v1'
def call(client,method,path,status=200,**kwargs):
    r=client.request(method,path,**kwargs)
    assert r.status_code==status,(method,path,r.status_code,r.text[:250])
    return r.json() if r.content and status!=204 else None

def account():
    c=httpx.Client(base_url=base,timeout=30,trust_env=False)
    body=dict(email=f'qa-{uuid.uuid4()}@example.invalid',password=secrets.token_urlsafe(24),displayName='LoopIn QA')
    user=call(c,'POST','auth/register',201,json=body)
    call(c,'POST','auth/register',409,json=body)
    call(c,'POST','auth/login',401,json=dict(body,password='not-the-password'))
    login=call(c,'POST','auth/login',json=body)
    assert login['user']['id']==user['id']
    c.headers['Authorization']='Bearer '+call(c,'POST','auth/refresh')['accessToken']
    assert call(c,'GET','auth/me')['id']==user['id']
    return c

if __name__=='__main__':
    with httpx.Client(base_url=base) as anon:
        call(anon,'GET','trips',401,headers={'X-User-Id':str(uuid.uuid4())})
    a,b,c=[account() for _ in range(3)]
    print('Registration, duplicate, login, refresh, profile and anonymous denial passed')
    a.headers['X-User-Id']=str(uuid.uuid4())
    data=dict(title='QA · Coffee pickup',category='Food',area='Baner',lat=18.56,lon=73.79)
    trip=call(a,'POST','trips',201,json=dict(data,capacity=1,departureAt=(datetime.now(timezone.utc)+timedelta(hours=2)).isoformat()))
    assert trip['ownerId']==call(a,'GET','auth/me')['id']
    req=call(a,'POST','requests',201,json=dict(data,budgetPaise=12550))
    t='trips/'+trip['id']
    r='requests/'+req['id']
    assert call(b,'GET',r)['budgetPaise']==12550
    assert call(b,'GET',t)['capacity']==1
    assert any(i['id']==trip['id'] for i in call(b,'GET','trips?q=coffee&category=Food'))
    assert not any(i['id']==req['id'] for i in call(b,'GET','requests?lat=0&lon=0'))
    found=call(b,'GET','matches?lat=18.56&lon=73.79')
    assert {trip['id'],req['id']} <= {i['id'] for i in found}
    print('Creation, identity isolation, details, search, PostGIS and live recommendations passed')
    call(a,'POST',r+'/accept',403)
    call(a,'POST',t+'/join',403)
    call(b,'POST',t+'/cancel',403)
    for url in (r+'/accept',t+'/join'):
        with concurrent.futures.ThreadPoolExecutor(2) as pool:
            codes=sorted(pool.map(lambda client:client.post(url).status_code,[b,c]))
        assert codes==[200,409],codes
        print(url,codes)
    assert call(a,'GET',t)['acceptedCount']==1
    assert call(a,'GET',r)['status']=='ACCEPTED'
    assert call(a,'POST',t+'/cancel')['status']=='CANCELLED'
    assert any(i['id']==req['id'] for i in call(a,'GET','requests?history=true'))
    for client in (a,b,c):
        call(client,'POST','auth/logout',204)
        call(client,'POST','auth/refresh',401)
    print('Ownership, cancellation, history and logout passed')