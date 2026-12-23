"""Live API tests against the isolated demo project, plus read-only rejection checks on the primary."""
from smoke import call, httpx, uuid
from datetime import datetime, timezone, timedelta
from concurrent.futures import ThreadPoolExecutor

demo='http://127.0.0.1:5174/api/v1/'
def visitor(role):
    c=httpx.Client(base_url=demo,timeout=30,trust_env=False)
    login=call(c,'POST','auth/demo/'+role)
    c.headers['Authorization']='Bearer '+login['accessToken']
    return c,login['user']['id']

a,aid=visitor('admin')
u,uid=visitor('user')
v,vid=visitor('vendor')
normal=httpx.Client(base_url='http://127.0.0.1:8080/api/v1/',timeout=30,trust_env=False)
call(normal,'POST','auth/demo/admin',404)
assert normal.get('auth/admin/users',headers=a.headers).status_code==401
call(u,'GET','auth/admin/users',403)
call(v,'GET','requests/admin/stats',403)
print('Demo isolation and role boundaries passed')
places=[('Baner',18.56,73.79),('Kolhapur',16.7,74.24),('Mumbai',19.08,72.88),('Bengaluru',12.97,77.59)]
for area,lat,lon in places:
    params=dict(lat=lat,lon=lon,km=5)
    for resource in ('trips','requests','auth/circles','matches'):
        found=call(u,'GET',resource,params=params)
        assert found and all(i['area']==area for i in found),(resource,area,found[:1])
        if resource!='matches':
            assert [r['distance'] for r in found]==sorted(r['distance'] for r in found)
    print('Nearest and matched',area)
geo=dict(area='Baner',lat=18.56,lon=73.79)
def circle(owner):
    return 'auth/circles/'+call(owner,'POST','auth/circles',201,json=dict(geo,name='QA office '+str(uuid.uuid4())[:6],kind='Corporate',restricted=True))['id']
group=circle(u)
other=circle(a)
call(v,'POST',group+'/join',204)
call(v,'GET',group+'/posts',403)
call(u,'POST',group+'/members/'+vid+'/approve',204)
call(u,'POST',group+'/members/'+vid+'/promote',204)
call(v,'GET',group+'/members')
call(v,'GET',other+'/members',403)
post=call(v,'POST',group+'/posts',201,json=dict(body='Team lunch',announcement=True))
assert any(p['id']==post['id'] for p in call(u,'GET',group+'/posts'))
call(u,'POST',group+'/posts/'+post['id']+'/hide',204)
call(v,'GET','requests/board/'+group.split('/')[-1])
call(u,'POST',group+'/members/'+vid+'/demote',204)
call(v,'POST',group+'/leave',204)
print('Approval, scoped moderator, announcement, hide and leave passed')
trip=call(v,'POST','trips',201,json=dict(geo,title='Grocery run',category='Grocery',departureAt=(datetime.now(timezone.utc)+timedelta(hours=3)).isoformat(),capacity=1))
def item(client):
    return 'requests/'+call(client,'POST','requests',201,json=dict(geo,tripId=trip['id'],title='Fruit',category='Grocery',budgetPaise=7000))['id']
one,two=item(u),item(a)
call(a,'GET',one,403)
call(u,'POST',one+'/accept',403)
with ThreadPoolExecutor(2) as pool:
    codes=list(pool.map(lambda path:v.post(path+'/accept').status_code,[one,two]))
assert sorted(codes)==[200,409],codes
winner,who,path=(u,uid,one) if codes[0]==200 else (a,aid,two)
assert call(v,'GET','trips/'+trip['id'])['acceptedCount']==1
call(winner,'POST',path+'/complete')
call(winner,'POST',path+'/complete',409)
call(winner,'POST',path+'/review',204,json=dict(stars=5,body='Great help'))
call(winner,'POST',path+'/review',409,json=dict(stars=5,body='Duplicate'))
call(winner,'POST',path+'/block',204)
call(winner,'POST',path+'/unblock',204)
assert len([c for c in call(v,'GET','requests/inbox')['credits'] if c['id']==path.split('/')[1]])==1
print('Trip owner reservation race, completion, one reward, block and review passed')
for kind in ('Sale','Group buy','Borrow','Deal'):
    l=call(v,'POST','requests/vendor/listings',201,json=dict(geo,title='QA '+kind,kind=kind,stock=2,discount=20,pricePaise=10000))['id']
    path='requests/listings/'+l
    call(u,'POST',path+'/stock',409,json=dict(stock=100,active=True))
    call(v,'POST',path+'/stock',204,json=dict(stock=2,active=True))
    assert any(x['id']==l for x in call(u,'GET','requests/listings',params=dict(lat=18.56,lon=73.79,km=5)))
    assert not any(x['id']==l for x in call(u,'GET','requests/listings',params=dict(lat=19.08,lon=72.88,km=5)))
    order='requests/orders/'+call(u,'POST',path+'/order',201)['id']
    call(u,'POST',path+'/order',409)
    call(u,'POST',order+'/ready',403)
    call(v,'POST',order+'/ready',204)
    call(u,'POST',order+'/collect',204)
    if kind=='Borrow':call(v,'POST',order+'/return',204)
    assert any(o['id']==order.split('/')[-1] and o['price']==8000 for o in call(u,'GET','requests/orders'))
    call(a,'POST','requests/admin/'+l+'/hide',204)
    print(kind,'order, stock, pricing, ownership and moderation passed')
for module in ['auth/admin/'+s for s in ['users','vendors','overview','circles','reports','subscriptions','audit']]+['requests/admin/'+s for s in ['stats','activity','credits','products','orders','audit']]+['trips/admin/activity','trips/admin/audit']:
    call(a,'GET',module)
print('All admin read modules passed')
for client in (u,v,a):call(client,'POST','auth/logout',204)