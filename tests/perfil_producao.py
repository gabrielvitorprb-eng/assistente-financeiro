"""Dois processos LOCAIS sobre o mesmo PostgreSQL sintético, um em perfil production."""
import json
import secrets
import urllib.request as http
from urllib.error import HTTPError

def call(port, path, code, data=None, headers=None, method=None):
    req=http.Request('http://127.0.0.1:'+str(port)+path,
                     json.dumps(data).encode() if data is not None else None,
                     {'Content-Type':'application/json',**(headers or {})},method=method)
    try:
        response=http.urlopen(req,timeout=30)
    except HTTPError as error:
        response=error
    with response:
        assert response.status==code,(path,response.status)
        if code==204 and path=='/healthz':
            assert response.headers.get('X-Request-Id')
        if code==429:
            assert response.headers.get('Retry-After')=='60'
        return json.loads(response.read() or b'null') if code in (200,201) and method!='OPTIONS' else None

call(18766,'/healthz',204)
user=dict(email=secrets.token_hex(12)+'@example.invalid',senha=secrets.token_hex(12),
          nome='Usuário fictício',telefoneWhatsapp='119%08d'%secrets.randbelow(100000000))
call(18766,'/auth/register',403,user)
original=call(18765,'/auth/register',201,user)
old_auth={'Authorization':'Bearer '+original['token']}
before=call(18765,'/finora',200,headers=old_auth)
session=call(18766,'/auth/login',200,dict(email=user['email'],senha=user['senha']))
assert session['user']==original['user']
token=session['token']
auth={'Authorization':'Bearer '+token}
try:
    status=call(18766,'/security',200,headers=auth)
    assert not status['required'] and not status['verified'] and not status['mail']
    assert call(18766,'/finora',200,headers=auth)==before
    call(18766,'/muse/keys',200,headers=auth)
    call(18766,'/security/verify',503,{},auth)
    call(18766,'/security/forgot',503,dict(email=user['email']))
    call(18766,'/finora',401)
    call(18765,'/auth/logout',204,headers=old_auth,method='POST')
    call(18766,'/auth/login',413,dict(nome='x'*34000))
    for origin,status in [('http://localhost:4173',200),('https://nao-autorizado.invalid',403)]:
        call(18766,'/auth/login',status,headers={'Origin':origin,'Access-Control-Request-Method':'POST'},method='OPTIONS')
    bad=secrets.token_hex(12)+'@example.invalid'
    for n in range(11):
        call(18766,'/auth/login',401 if n<10 else 429,dict(email=bad,senha='outra-senha'))
    print('OK saúde, cadastro restrito, mesma conta sem verificação obrigatória, limites, CORS e bloqueio após tentativas de login')
finally:
    call(18766,'/auth/logout',204,headers=auth,method='POST')
