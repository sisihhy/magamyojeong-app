#!/usr/bin/env python3
"""Integration checks against localhost emulators only. No production credentials or admin bypass."""
import datetime as dt
import json
import os
import secrets
import urllib.request
import urllib.error
import urllib.parse

PROJECT='demo-magamyojung'
BASE=f'http://127.0.0.1:{os.environ.get("MAGAM_FIRESTORE_PORT","8080")}/v1/projects/{PROJECT}/databases/(default)/documents'
PREFIX=f'projects/{PROJECT}/databases/(default)/documents/'
checks=0

def request(url, token=None, body=None, method='GET', raw=False, content_type='application/json', expected=200, storage=False):
    global checks
    headers={'Content-Type': content_type}
    if token: headers['Authorization']=('Firebase ' if storage else 'Bearer ')+token
    data=body if isinstance(body,bytes) else (json.dumps(body).encode() if body is not None else None)
    try:
        with urllib.request.urlopen(urllib.request.Request(url,data=data,method=method,headers=headers),timeout=35) as response:
            status=response.status; result=response.read()
    except urllib.error.HTTPError as error:
        status=error.code;result=error.read()
    assert status==expected, f'{method} {urllib.parse.urlsplit(url).path}: expected {expected}, got {status}: {result.decode(errors="replace")[:800]}'
    checks+=1
    return result if raw else (json.loads(result) if result else {})

def encode(value):
    if isinstance(value,bool):return {'booleanValue':value}
    if isinstance(value,int):return {'integerValue':str(value)}
    if isinstance(value,dt.datetime):return {'timestampValue':value.isoformat().replace('+00:00','Z')}
    return {'stringValue':value}

def write(path,values,times=(),mask=None):
    w={'update':{'name':PREFIX+path,'fields':{k:encode(v) for k,v in values.items()}}}
    if mask is not None:w['updateMask']={'fieldPaths':mask}
    if times:w['updateTransforms']=[{'fieldPath':key,'setToServerValue':'REQUEST_TIME'} for key in times]
    return w

def commit(token,writes,expected=200):return request(BASE+':commit',token,{'writes':writes},'POST',expected=expected)
def user(name):
    auth=request(f'http://127.0.0.1:{os.environ.get("MAGAM_AUTH_PORT","9099")}/identitytoolkit.googleapis.com/v1/accounts:signUp?key=demo-api-key',body={'returnSecureToken':True},method='POST')
    uid=auth['localId'];token=auth['idToken']
    commit(token,[write('users/'+uid,{'name':name},['createdAt'])])
    return uid,token

def run():
    # Keep the documented entry point while exercising the current collaboration workflow.
    import runpy
    runpy.run_path('scripts/check-review-emulators.py', run_name='__main__')

if __name__ == '__main__': run()
