import asyncio
import math
import os
from datetime import datetime, timezone
from uuid import UUID

import httpx
import jwt
from fastapi import Depends, FastAPI, HTTPException, Query
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from pydantic import BaseModel, Field

app = FastAPI(title="LoopIn Matching", version="1.0")
WEIGHTS = dict(location=.30, timing=.25, destination=.20, trust=.15, community=.10)


def authorize(credentials: HTTPAuthorizationCredentials = Depends(HTTPBearer())):
    key = os.environ["JWT_SECRET"]
    if len(key) < 48:
        raise HTTPException(503, "Invalid signing configuration")
    try:
        claims = jwt.decode(credentials.credentials, key, algorithms=["HS256"], issuer="loopin",
                            options={"require": ["exp", "sub", "iss"]})
        if not set(claims["scope"].split()).intersection({"USER", "ADMIN", "VENDOR"}):
            raise HTTPException(403)
    except (jwt.InvalidTokenError, KeyError):
        raise HTTPException(401, "Invalid token")
    return credentials.credentials


class Candidate(BaseModel):
    id: UUID
    name: str
    distance_km: float = Field(ge=0)
    timing_minutes: int = Field(ge=0)
    destination_similarity: float = Field(ge=0, le=1)
    reliability: float = Field(ge=0, le=1)
    community_relevance: float = Field(ge=0, le=1)
    category: str


class MatchRequest(BaseModel):
    category: str
    max_distance_km: float = Field(default=8, gt=0)
    max_timing_minutes: int = Field(default=180, gt=0)
    candidates: list[Candidate] = Field(max_length=500)


@app.get("/health")
@app.get("/api/v1/matches/health")
def health():
    return {"status": "UP", "service": "matching-service"}


@app.post("/api/v1/matches", dependencies=[Depends(authorize)])
def get_matches(request: MatchRequest):
    results = []
    for c in request.candidates:
        if (c.category != request.category or c.distance_km > request.max_distance_km
                or c.timing_minutes > request.max_timing_minutes):
            continue
        factors = [1-c.distance_km/request.max_distance_km, 1-c.timing_minutes/request.max_timing_minutes,
                   c.destination_similarity, c.reliability, c.community_relevance]
        points = {k: round(100*w*v, 2) for (k, w), v in zip(WEIGHTS.items(), factors)}
        results.append(dict(candidate_id=c.id, score=round(100*sum(w*v for w,v in zip(WEIGHTS.values(), factors)),2),
                            points=points, explanation=f"{c.name} is {c.distance_km:.1f} km away, {c.timing_minutes} minutes"))
    return dict(generated_at=datetime.now(timezone.utc), weights=WEIGHTS,
                matches=sorted(results, key=lambda x: (-x["score"], x["candidate_id"])))


def distance(lat, lon, item):
    a, b, x, y = map(math.radians, [lat, lon, item["lat"], item["lon"]])
    h = math.sin((x-a)/2)**2 + math.cos(a)*math.cos(x)*math.sin((y-b)/2)**2
    return 12742*math.asin(min(1,math.sqrt(h)))


@app.get("/api/v1/matches")
async def recommendations(lat: float = Query(ge=-90, le=90), lon: float = Query(ge=-180, le=180),
                          category: str = "", destination: str = "", km: int = Query(8, ge=1, le=100), token: str = Depends(authorize)):
    # Query only service-owned public projections. No fabricated trust or membership values.
    async with httpx.AsyncClient(headers={"Authorization": "Bearer "+token}, timeout=8) as client:
        async def fetch(env, default, resource):
            url = os.getenv(env, default) + "/api/v1/" + resource
            response = await client.get(url, params=dict(lat=lat,lon=lon,km=km,category=category))
            response.raise_for_status()
            return response.json()
        try:
            groups = await asyncio.gather(fetch("TRIP_SERVICE_URL","http://localhost:8083","trips"),
                                          fetch("MARKETPLACE_SERVICE_URL","http://localhost:8084","requests"))
        except httpx.HTTPError:
            raise HTTPException(502, "Cannot load available activities")
        ids = list({i.get('ownerId') or i.get('requesterId') for group in groups for i in group})
        ratings, affinity = {}, {}
        if ids:
            try:
                ratings_response, circles = await asyncio.gather(
                    client.post(os.getenv("MARKETPLACE_SERVICE_URL","http://localhost:8084")+"/api/v1/requests/reliability",json=ids),
                    client.post(os.getenv("AUTH_SERVICE_URL","http://localhost:8081")+"/api/v1/auth/circles/affinity",json=ids))
                ratings_response.raise_for_status()
                circles.raise_for_status()
                ratings = {item['id']:item['rating'] for item in ratings_response.json()}
                affinity = circles.json()
            except httpx.HTTPError:
                raise HTTPException(502, "Could not load ranking signals")
    ranked = []
    now = datetime.now(timezone.utc)
    for kind, items in zip(["trip", "request"], groups):
        for item in items:
            if item["mine"] or item["joined"] or item["lat"] is None:
                continue
            d = distance(lat,lon,item)
            at = item.get("departureAt") or item.get("deadlineAt")
            owner = item.get("ownerId") or item.get("requesterId")
            factors = [(30,max(0,1-d/km))]
            reasons = [f"{d:.1f} km away"]
            if at:
                minutes = max(0,round((datetime.fromisoformat(at)-now).total_seconds()/60))
                factors.append((25,max(0,1-minutes/180)))
                reasons.append(f"{minutes} min until " + ("departure" if kind=="trip" else "deadline"))
            if destination and item.get("area"):
                same = destination.casefold()==item["area"].casefold()
                factors.append((20,int(same)))
                reasons.append("same destination" if same else "nearby area")
            if owner in ratings:
                factors.append((15,ratings[owner]/5))
                reasons.append(f"{ratings[owner]:.1f}/5 from reviews")
            factors.append((10,int(affinity.get(owner,False))))
            if affinity.get(owner):
                reasons.append("shared circle")
            if category:
                reasons.append("matches "+category)
            score = 100*sum(w*v for w,v in factors)/sum(w for w,v in factors)
            explanation = " · ".join(reasons)
            ranked.append(dict(**item,kind=kind,score=round(score,1),explanation=explanation))
    return sorted(ranked,key=lambda i:(-i["score"],i["id"]))

@app.get("/api/v1/matches/system")
async def system_health(token: str = Depends(authorize)):
    claims = jwt.decode(token,os.environ["JWT_SECRET"],algorithms=["HS256"],issuer="loopin")
    if "ADMIN" not in claims["scope"].split():
        raise HTTPException(403)
    async with httpx.AsyncClient(timeout=4) as client:
        async def check(name, port):
            try:
                url=os.getenv(name+"_SERVICE_URL",f"http://localhost:{port}")
                res=await client.get(url+"/actuator/health")
                return name.lower(),res.json()["status"]
            except (httpx.HTTPError,KeyError,ValueError):
                return name.lower(),"UNAVAILABLE"
        return dict(await asyncio.gather(check("AUTH",8081),check("TRIP",8083),check("MARKETPLACE",8084)),matching="UP")
