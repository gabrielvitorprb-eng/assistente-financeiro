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
    confirm('/imports', items=[dict(expense, source='MUSE', reference='test-01', accountId=account)])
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


spec = request('/openapi.json')
assert spec == json.loads((Path(__file__).resolve().parents[1] / 'src/main/resources/static/openapi.json').read_text())
operations = {(path, method): op['operationId'].replace('_', ':')
              for path, ops in spec['paths'].items() for method, op in ops.items()}
assert len(operations) == len(set(operations.values())) == 25
request(prefix+'/balance', 401)
password = secrets.token_hex(12)
email = str(uuid.uuid4())+'@example.invalid'
user = request('/auth/register', 201, body=dict(nome='Teste HML', senha=password,
               email=email, telefoneWhatsapp='119%08d'%secrets.randbelow(100000000)))
auth = {'Authorization': 'Bearer '+user['token']}
try:
    with credential(['balance:read']) as restricted, credential(list(operations.values())) as key:
        exercise(key, restricted)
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
