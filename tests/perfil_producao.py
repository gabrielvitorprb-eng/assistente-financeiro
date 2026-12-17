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
token=call(18765,'/auth/register',201,user)['token']
auth={'Authorization':'Bearer '+token}
try:
    status=call(18766,'/security',200,headers=auth)
    assert status['required'] and not status['verified']
    call(18766,'/finora',403,headers=auth)
    call(18766,'/muse/keys',403,headers=auth)
    call(18766,'/auth/login',413,dict(nome='x'*34000))
    for origin,status in [('http://localhost:4173',200),('https://nao-autorizado.invalid',403)]:
        call(18766,'/auth/login',status,headers={'Origin':origin,'Access-Control-Request-Method':'POST'},method='OPTIONS')
    for n in range(11):
        call(18766,'/auth/login',401 if n<10 else 429,dict(email=user['email'],senha='outra-senha'))
    print('OK saúde, cadastro restrito, verificação obrigatória, limites, CORS e bloqueio após tentativas de login')
finally:
    call(18766,'/auth/logout',204,headers=auth,method='POST')
