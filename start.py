"""Local Docker Compose launcher. Never resets volumes."""
import os
import secrets
import subprocess
import sys
from pathlib import Path

os.chdir(Path(__file__).resolve().parent)
command = ['docker', 'compose', '--profile', 'app']
env = Path('.env')
if not env.exists():
    env.write_text('POSTGRES_DB=loopin\nPOSTGRES_USER=loopin\nPOSTGRES_PASSWORD='+
                   secrets.token_hex(24)+'\nRABBITMQ_PASSWORD='+secrets.token_hex(24)+'\n')
key = Path('.jwt.secret')
if not key.exists():
    key.write_text(secrets.token_hex(48))
os.environ['JWT_SECRET'] = key.read_text().strip()
if len(os.environ['JWT_SECRET']) < 48:
    raise SystemExit('Invalid local JWT key length')
demo = ['docker','compose','-p','loopin-demo','-f','docker-compose.yml','-f','demo.yml','--profile','app']
demo_key=Path('.demo.secret')
if not demo_key.exists():
    demo_key.write_text(secrets.token_hex(48))
demo_env=dict(os.environ,JWT_SECRET=demo_key.read_text().strip(),POSTGRES_DB='loopin_demo')
import hashlib
for settings in (os.environ,demo_env):
    settings['INTERNAL_KEY']=hashlib.sha256(('service:'+settings['JWT_SECRET']).encode()).hexdigest()
if demo_env['JWT_SECRET']==os.environ['JWT_SECRET']:
    raise SystemExit("Demo requires its own key")
if 'stop' in sys.argv:
    subprocess.run(demo+['stop'],env=demo_env,check=True)
    subprocess.run(command+['stop'],check=True)
else:
    subprocess.run(command+['up','-d','--wait','--wait-timeout','240']+
                   ([] if '--no-build' in sys.argv else ['--build']),check=True)
    subprocess.run(demo+['up','-d','--wait','--wait-timeout','240','--no-build'],env=demo_env,check=True)
    print('Demo sandbox at http://127.0.0.1:5174')
    print('LoopIn is ready at http://127.0.0.1:5173')