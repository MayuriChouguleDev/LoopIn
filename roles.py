"""Local Compose-only role test. Elevates only freshly created QA users, then reverts."""
import subprocess
from smoke import account,call,uuid

def grant(client,role):
    uid=uuid.UUID(call(client,'GET','auth/me')['id'])
    assert role in ('USER','ADMIN','VENDOR')
    sql=f"UPDATE core.users SET roles=ARRAY['{role}'] WHERE id='{uid}' AND email LIKE 'qa-%@example.invalid'"
    subprocess.run(['docker','compose','exec','-T','postgres','sh','-c',
        'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"'],input=sql,text=True,check=True)
    client.headers.pop('Authorization',None)
    client.headers['Authorization']='Bearer '+call(client,'POST','auth/refresh')['accessToken']

vendor,admin=account(),account()
try:
    grant(vendor,'VENDOR')
    grant(admin,'ADMIN')
    listing=call(vendor,'POST','requests/vendor/listings',201,json=dict(title='QA fruit',pricePaise=500))
    assert any(item['id']==listing['id'] for item in call(admin,'GET','requests/listings'))
    call(vendor,'GET','requests/admin/stats',403)
    assert 'completed' in call(admin,'GET','requests/admin/stats')
    call(admin,'POST','requests/admin/listings/'+listing['id']+'/hide',204)
    assert not any(item['id']==listing['id'] for item in call(admin,'GET','requests/listings'))
    print('Vendor publishing, admin stats, moderation and separation passed')
finally:
    for c in (vendor,admin):
        grant(c,'USER')
        call(c,'POST','auth/logout',204)