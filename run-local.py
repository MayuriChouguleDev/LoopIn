"""Run built application services together in the foreground."""
import os, pathlib, subprocess, time, shutil, secrets
root = pathlib.Path(__file__).resolve().parent
os.chdir(root)
for line in pathlib.Path('.env').read_text().splitlines() if pathlib.Path('.env').exists() else []:
    if '=' in line and not line.startswith('#'):
        name,value=line.split('=',1)
        if name.startswith(('POSTGRES_', 'DATABASE_', 'RABBITMQ_PASSWORD', 'RABBITMQ_HOST', 'RAZORPAY_')):
            os.environ.setdefault(name,value)
secret = root/'.jwt.secret'
if not secret.exists():
    secret.write_text(secrets.token_hex(48))
os.environ['JWT_SECRET']=secret.read_text().strip()
os.environ.setdefault('DATABASE_USER',os.environ.get('POSTGRES_USER','loopin'))
os.environ.setdefault('DATABASE_PASSWORD',os.environ.get('POSTGRES_PASSWORD','change-me'))
os.environ.setdefault('DATABASE_URL','jdbc:postgresql://127.0.0.1:'+os.environ.get('POSTGRES_PORT','55432')+'/'+os.environ.get('POSTGRES_DB','loopin'))
java_home = os.environ.get('JAVA_HOME')
java = str(pathlib.Path(java_home)/'bin/java.exe') if java_home else 'java'
children=[]
def start(name,args,cwd):
    with open(name+'.runtime.log','w') as log:
        children.append((name,subprocess.Popen(args,cwd=cwd,stdout=log,stderr=subprocess.STDOUT)))
try:
    for name in ['auth-service','trip-service','marketplace-service','api-gateway']:
        jar=next((root/'backend'/name/'target').glob('*.jar'))
        start(name,[java,'-Xmx256m','-jar',str(jar),'--server.address=127.0.0.1'],root)
    start('matching',[str(root/'matching-service/.venv/Scripts/python.exe'),'-m','uvicorn','app.main:app','--port','8090'],root/'matching-service')
    start('frontend',['node','node_modules/vite/bin/vite.js','--host','127.0.0.1','--strictPort'],root/'frontend')
    print('Starting LoopIn at http://127.0.0.1:5173 Â· Ctrl+C stops apps',flush=True)
    while True:
        for name,child in children:
            if child.poll() is not None:
                raise SystemExit('Check '+name+'.runtime.log')
        time.sleep(2)
except KeyboardInterrupt:
    pass
finally:
    for _,child in children:
        if child.poll() is None:
            child.terminate()