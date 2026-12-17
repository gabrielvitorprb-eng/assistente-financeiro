"""Teste de contrato com conta nova. Somente local ou laboratório Finora."""
import json
import secrets
import sys
import uuid
from contextlib import contextmanager
from pathlib import Path
from urllib.error import HTTPError
from urllib.request import Request, urlopen

if not __debug__:
    raise RuntimeError('Execute sem -O para manter as verificações.')
base = {'local': 'http://localhost:18765',
        'lab': 'https://finora-v2-lab-gv86.onrender.com'}[sys.argv[1]]
prefix = '/api/integrations/v1'
seen = set()


def request(path, code=200, headers=None, body=None, method=None):
    data = json.dumps(body).encode() if body is not None else None
    req = Request(base+path, data, {'Content-Type': 'application/json', **(headers or {})}, method=method)
    try:
        response = urlopen(req, timeout=180)
    except HTTPError as error:
        response = error
    with response:
        print(req.get_method(), '/muse/keys/{id}' if path.startswith('/muse/keys/') else path, response.status, flush=True)
        assert response.status == code, (path, code, response.status)
        if path.startswith(prefix) and 200 <= code < 300:
            route = path[len(prefix):].split('?')[0]
            if method == 'PATCH':
                route = '/transactions/{id}'
            seen.add((route, req.get_method().lower()))
        return json.loads(response.read() or b'null')


def unique(headers):
    return {**headers, 'Idempotency-Key': str(uuid.uuid4())}


@contextmanager
def credential(scopes):
    key = request('/muse/keys', 201, auth, dict(password=password, scopes=scopes))
    headers = {'X-API-Key': key['key']}
    try:
        yield headers
    finally:
        request('/muse/keys/'+key['id'], 204, auth, method='DELETE')
        request(prefix+'/balance', 401, headers)


def exercise(key, restricted):
    def get(path):
        return request(prefix+path, 200, key)

    def create(path, **data):
        return request(prefix+path, 201, unique(key), data)

    def confirm(path, **data):
        headers = unique(key)
        receipt = request(prefix+path, 202, headers, data)
        assert receipt == request(prefix+path, 202, headers, data)
        payload = dict(id=receipt['requestId'])
        request('/finora/approve', 401, unique(key), payload)
        result = request('/finora/approve', 200, unique(auth), payload)
        request('/finora/approve', 409, unique(auth), payload)
        return result

    account = get('/accounts')[0]['id']
    second = create('/accounts', name='Carteira')['id']
    cat = get('/categories')[0]['id']
    car = create('/categories', name='Teste de oficina')['id']
    create('/categories/update', id=car, name='Manutenção sintética')
    expense = dict(type='EXPENSE', amount=4.68, categoryId=cat, date='2026-12-22',
                   status='PAID', description='Despesa sintética')
    initial = create('/transactions', **expense)
    headers = unique(key)
    pending = dict(expense, amount=363.58, status='PENDING')
    tx = request(prefix+'/transactions', 201, headers, pending)
    assert request(prefix+'/transactions', 201, headers, pending) == tx
    request(prefix+'/transactions', 409, headers, expense)
    assert len(get('/transactions')) == 2
    path = prefix+'/transactions/'+str(tx['id'])
    paid = dict(status='PAID')
    request(path, 403, restricted, paid, 'PATCH')
    request(prefix+'/transactions/9223372036854775807', 404, key, paid, 'PATCH')
    for bad in [{}, {'amount': None}, {'type': 'INCOME'}, {'unknown': True}]:
        assert request(path, 400, key, bad, 'PATCH')['code'] == 'INVALID_REQUEST'
    updated = request(path, 200, key, dict(categoryId=car), 'PATCH')
    assert updated == dict(tx, categoryId=car)
    assert get('/balance')['total'] == -4.68
    for _ in range(2):
        assert request(path, 200, key, paid, 'PATCH') == dict(updated, **paid)
        assert get('/balance')['total'] == -368.26
    create('/transfers', fromAccountId=account, toAccountId=second, amount=10, date='2026-12-22')
    assert len(get('/transfers')) == 1 and get('/balance')['total'] == -368.26
    details = dict(name='Teste', limit=6000, closingDay=15, dueDay=22)
    card = create('/cards', **details)['id']
    create('/cards/update', id=card, **dict(details, name='Cartão sintético'))
    assert get('/cards')[0]['nome'] == 'Cartão sintético'
    series = confirm('/installments', description='Teste', accountId=account, categoryId=cat,
                     cardId=card, count=12, amount=4363, date='2026-08-16')
    assert series['firstDue'] == '2026-09-22'
    confirm('/installments/update', id=series['id'], categoryId=car, description='Oficina')
    rows = get('/installments')
    assert all(row['categoria_id'] == car for row in rows)
    assert [r['valor'] for r in rows] == [363.59]*4 + [363.58]*8
    assert len(get('/invoices')) == 12 and len(get('/due')) == 12
    confirm('/invoices/pay', accountId=account, cardId=card, date='2026-09-22', amount=363.59)
    assert get('/invoices')[0]['aberto'] == 0 and len(get('/due')) == 11
    confirm('/imports', items=[dict(expense, description='Outra despesa', source='MUSE', reference='test-01', accountId=account)])
    confirm('/transactions/delete-request', id=initial['id'])
    assert get('/balance')['total'] == -731.85
    assert get('/summary') and get('/goals') == [] and get('/budgets') == []


    def app(action, **data):
        return request('/finora/'+action, 200, unique(auth), data)

    goal = app('goals', name='Reserva', amount=800, date='2027-12-01')
    app('contributions', id=goal['id'], amount=250, date='2026-12-12')
    assert get('/goals')[0]['salvo'] == 250
    for limit in (300, 400):
        app('budgets', categoryId=car, amount=limit, date='2026-12-22')
    budgets = get('/budgets')
    assert len(budgets) == 1 and budgets[0]['valor'] == 400 and budgets[0]['mes'] == '2026-12-01'
    for kind in ['INCOME', 'EXPENSE']:
        recurring = app('recurrences', description='Mensal', accountId=account, categoryId=car,
                        type=kind, count=3, amount=100, date='2027-01-31')
        occurrences = [r for r in get('/due') if r['serie_id'] == recurring['id']]
        assert [r['data'] for r in occurrences] == ['2027-01-31', '2027-02-28', '2027-03-31']
        assert all(r['valor'] == 100 and r['pendente'] for r in occurrences)
        ids = [r['id'] for r in occurrences]
        app('batch', ids=ids, pending=False)
        assert get('/balance')['total'] == (-431.85 if kind == 'INCOME' else -731.85)


    extra = create('/goals', name='Viagem', amount=100, date='2027-03-01')
    create('/goals/update', id=extra['id'], name='Viagem 2', amount=200, date='2027-04-01')
    create('/contributions', id=extra['id'], amount=20, date='2027-01-02')
    create('/budgets', categoryId=car, date='2027-01-02', amount=10)
    assert len(get('/budgets')) == 2
    assert any(r['nome'] == 'Viagem 2' and r['salvo'] == 20 for r in get('/goals'))
    confirm('/recurrences', type='EXPENSE', description='Recorrente', amount=15, count=2,
            accountId=account, categoryId=cat, date='2027-02-10')
    assert get('/balance')['total'] == -731.85


def autonomy(key, restricted):
    def read(path):
        return request(prefix+path, 200, key)

    def mode(name, code=200, consent=True, pwd=None):
        return request('/security/muse', code, auth, dict(enabled=True, mode=name,
                       password=pwd or password, consent=consent))

    def send(items, headers=None, code=201):
        return request(prefix+'/imports', code, headers or unique(key), dict(items=items))

    def undo(batch, code=200):
        return request('/security/undo', code, auth, dict(batchId=batch, password=password))

    def line(n):
        return dict(source='OFX', type='EXPENSE', accountName='Principal', categoryId=cat,
                    date='2027-05-10', description='Compra '+str(n), reference='b-'+str(n), amount=1)

    cat = read('/categories')[0]['id']
    baseline = read('/balance')['total']
    mode('MANUAL')
    entry = dict(type='EXPENSE', status='PENDING', date='2027-07-31',
                 description='Revisar', categoryId=cat, amount=7)
    headers = unique(key)
    review = request(prefix+'/transactions', 202, headers, entry)
    assert not any(r['description']=='Revisar' for r in read('/transactions'))
    manual = send([line(1000)], code=202)
    mode('AUTO', 403, pwd='senha-incorreta')
    mode('AUTO', 400, consent=False)
    mode('AUTO')
    assert request(prefix+'/transactions', 202, headers, entry) == review
    assert read('/balance')['total'] == baseline
    send([line(1)], unique(restricted), 403)
    initial = request('/finora', headers=auth)
    assert len(initial['requests']) == 2
    batches = []
    for start, count in [(0,200),(200,200),(400,59)]:
        items = [line(i) for i in range(start, start+count)]
        h = unique(key)
        receipt = send(items,h)
        assert receipt['count']==count and receipt['impact']==-count and not receipt['issues']
        assert send(items,h) == receipt
        repeat = send(items)
        assert repeat['count']==0 and repeat['ignored']==count
        batches.append(receipt['batchId'])
    data = request('/finora', headers=auth)
    assert len(data['transactions']) == len(initial['transactions']) + 459
    assert len(data['requests']) == 2
    assert read('/balance')['total'] == round(baseline-459,2)
    print('OK 459 registros automáticos e 459 repetições ignoradas, sem aprovar pedidos antigos')
    undo(batches[-1])
    undo(batches[-1],409)
    assert read('/balance')['total'] == round(baseline-400,2)
    assert send([line(i) for i in range(400,459)])['count']==59
    tx = next(t for t in data['transactions'] if t['banco_ref']=='b-10')
    target = prefix+'/transactions/'+str(tx['id'])
    request(target, 200, key, dict(description='Revisado'), 'PATCH')
    undo(batches[0],409)
    assert read('/balance')['total'] == round(baseline-459,2)
    receipt = send([line(1),dict(line(1010),amount=-1),line(1011),
                    dict(line(1012),accountName='Carteira',amount=15,type='INCOME'),
                    dict(line(1013),amount=15),dict(line(1014),status='PENDING')])
    assert receipt['count']==2 and receipt['inconsistent']==3 and receipt['ignored']==1
    assert receipt['impact']==-1 and receipt['status']=='NEEDS_CLARIFICATION'
    assert [r['reason'] for r in receipt['issues']].count('CHECK_TRANSFER')==2
    assert send([{k:v for k,v in line(1011).items() if k!='reference'}])['count']==0
    assert send([dict(line(1010),amount=8)])['count']==1
    deletion=request(prefix+'/transactions/delete-request',202,unique(key),dict(id=tx['id']))
    request('/finora/reject',200,unique(auth),dict(id=deletion['requestId']))
    history=request('/finora/activity?status=Desfeita',headers=auth)
    assert len(history)==1 and history[0]['id']==batches[2]
    assert any(r['acao']=='patch' and r['anterior'] and r['posterior'] for r in request('/finora/export',headers=auth)['activities'])
    for previous in (review,manual):
        request('/finora/reject',200,unique(auth),dict(id=previous['requestId']))
    mode('SMART')
    send([line(2000)],code=202)
    assert request('/finora',headers=auth)['preferences']['autonomia']=='SMART'


spec = request('/openapi.json')
assert spec == json.loads((Path(__file__).resolve().parents[1] / 'src/main/resources/static/openapi.json').read_text())
operations = {(path, method): op['operationId'].replace('_', ':')
              for path, ops in spec['paths'].items() for method, op in ops.items()}
assert len(operations) == len(set(operations.values())) == 30
request(prefix+'/balance', 401)
password = secrets.token_hex(12)
email = str(uuid.uuid4())+'@example.invalid'
user = request('/auth/register', 201, body=dict(nome='Teste HML', senha=password,
               email=email, telefoneWhatsapp='119%08d'%secrets.randbelow(100000000)))
auth = {'Authorization': 'Bearer '+user['token']}
try:
    with credential(['balance:read']) as restricted, credential(list(operations.values())) as key:
        exercise(key, restricted)
        if sys.argv[1]=="local":
            autonomy(key, restricted)
finally:
    request('/auth/logout', 204, auth, method='POST')
request('/finora', 401, auth)
login = request('/auth/login', body=dict(email=email, senha=password))
session = {'Authorization': 'Bearer '+login['token']}
try:
    state = request('/security', 200, session)
    assert state['sessions'] == 1 and not state['verified']
    if not state['mail']:
        assert request('/security/verify', 503, session, {})['code'] == 'MAIL_UNAVAILABLE'
    request('/security/password', 200, session, dict(current=password, password=secrets.token_hex(16)))
except Exception:
    request('/auth/logout', 204, session, method='POST')
    raise
request('/finora', 401, session)
assert seen == set(operations), set(operations)-seen
print('OK', len(seen), 'operações Muse, credenciais revogadas e sessão encerrada')
