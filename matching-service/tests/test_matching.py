import os
from uuid import uuid4
from datetime import datetime, timezone, timedelta
import jwt
from fastapi.testclient import TestClient
from app.main import app

client = TestClient(app)
path = '/api/v1/matches'


def test_health_and_auth():
    assert client.get('/health').status_code == 200
    assert client.get(path).status_code == 401


def test_ranking(monkeypatch):
    key = os.urandom(40).hex()
    monkeypatch.setenv("JWT_SECRET",key)
    token = jwt.encode(dict(iss='loopin',scope='USER',sub=str(uuid4()),exp=datetime.now(timezone.utc)+timedelta(minutes=1)),key)
    headers = {"Authorization":"Bearer "+token}
    best = dict(id=str(uuid4()),name='Coffee',distance_km=0,timing_minutes=0,destination_similarity=1,
                reliability=1,community_relevance=1,category='Food')
    def call(*items):
        return client.post(path,headers=headers,json=dict(category='Food',max_distance_km=10,candidates=list(items)))
    second = dict(best,id=str(uuid4()),distance_km=5)
    response = call(second,best,dict(best,distance_km=11),dict(best,category='Borrow'),dict(best,timing_minutes=181))
    assert [x["score"] for x in response.json()["matches"]] == [100,85]
    assert call().json()["matches"] == []
    assert call(dict(best,distance_km=-1)).status_code == 422