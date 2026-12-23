"""Exercise authenticated portfolio APIs against a running stack."""
import time
from smoke import account,call,uuid

a,b=account(),account()
call(a,'GET','requests/admin/stats',403)
call(a,'POST','requests/vendor/listings',403,json=dict(title='Test',pricePaise=100))
circle=call(a,'POST','auth/circles',201,json={'name':'QA '+str(uuid.uuid4())[:6]})
route='auth/circles/'+circle['id']
call(b,'POST',route+'/join',204)
assert any(c['id']==circle['id'] and c['members']==2 for c in call(a,'GET','auth/circles'))
call(b,'POST',route+'/leave',204)
print('Role denials and public circle membership passed')
item=call(a,'POST','requests',201,json=dict(title='QA rewards',category='Food',budgetPaise=250))
route='requests/'+item['id']
call(b,'POST',route+'/accept')
call(b,'POST',route+'/complete',403)
call(a,'POST',route+'/complete')
call(a,'POST',route+'/complete',409)
for _ in range(15):
    inbox=call(b,'GET','requests/inbox')
    if inbox['notifications'] and call(a,'GET','requests/inbox')['notifications']:
        break
    time.sleep(1)
assert len(inbox['notifications'])==1 and len(inbox['credits'])==1
assert inbox['credits'][0]['points']==10
print('Completion, credit uniqueness and RabbitMQ deliveries passed')
for c in (a,b):
    call(c,'POST','auth/logout',204)