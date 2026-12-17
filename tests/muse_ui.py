"""Aprovação seletiva e modo autônomo em Chromium com dados sintéticos locais."""
from pathlib import Path
import os, secrets, uuid, tempfile
from playwright.sync_api import sync_playwright

output=Path(os.environ.get("FINORA_SHOTS",tempfile.mkdtemp()))
output.mkdir(parents=True,exist_ok=True)
base='http://localhost:18765'
with sync_playwright() as pw:
    browser=pw.chromium.launch(executable_path=os.environ.get('CHROMIUM_PATH'))
    page=browser.new_page(viewport={'width':1366,'height':920},locale='pt-BR')
    page.on('dialog',lambda d:d.accept())
    errors=[]
    page.on('pageerror',lambda e:errors.append(type(e).__name__))
    page.set_default_timeout(15000)
    pwd=secrets.token_hex(13)
    email=secrets.token_hex(10)+'@example.invalid'
    def post(path,body,h=None,status=200):
        r=page.request.post(base+path,headers=h,data=body)
        assert r.status==status,(path,r.status)
        return r.json() if status!=204 else None
    user=post('/auth/register',dict(nome='Teste Finora',email=email,senha=pwd,
        telefoneWhatsapp='119%08d'%secrets.randbelow(100000000)),status=201)
    auth={'Authorization':'Bearer '+user['token']}
    key=post('/muse/keys',dict(password=pwd,scopes=['imports:create']),auth,201)
    def data():
        return page.request.get(base+'/finora',headers=auth).json()
    def submit(n,status):
        source=data()
        items=[dict(type='EXPENSE',amount=12.5,date='2026-12-12',accountId=source['accounts'][0]['id'],
                 categoryId=source['categories'][0]['id'],description='Teste '+str(i),source='MUSE',
                 reference=str(uuid.uuid4())) for i in range(n)]
        return post('/api/integrations/v1/imports',dict(items=items),{'X-API-Key':key['key'],
                 'Idempotency-Key':str(uuid.uuid4())},status)
    def click(title):
        page.get_by_role('button',name=title,exact=True).first.click()
    def shot(name):
        page.wait_for_timeout(500)
        assert not errors and page.evaluate('document.documentElement.scrollWidth<=innerWidth'),errors
        page.screenshot(path=str(output/(name+'.png')))
        print('OK',name)
    try:
        order=submit(12,202)
        page.goto('http://localhost:4173')
        page.locator('.auth-form input').first.fill(email)
        page.locator('.auth-form input').last.fill(pwd)
        click('Entrar')
        page.locator('.notice-muse').click()
        page.get_by_text('#'+str(order['requestId'])+' · Importação de extrato').wait_for()
        assert not page.locator('pre').count()
        assert page.locator('.review-row').count()==8
        shot('muse-revisao')
        click('Próxima')
        assert page.locator('.review-row').count()==4
        click('Anterior')
        page.get_by_label('Incluir linha 1',exact=True).uncheck()
        page.get_by_text('Corrigir linha 2',exact=True).click()
        page.locator('.review-row').nth(1).get_by_label('Descrição').fill('Correção sintética')
        click('Aprovar 11')
        page.locator('.movement .pill').filter(has_text='Concluída').first.wait_for()
        assert len(data()['transactions'])==11 and any(t['descricao']=='Correção sintética' for t in data()['transactions'])
        page.locator('.activity input[type=search]').fill('Correção sintética')
        page.locator('.movement .pill').filter(has_text='Concluída').first.wait_for()
        page.locator('.activity input[type=search]').clear()
        page.get_by_text('Autônomo',exact=True).click()
        page.locator('.autonomy input[type=checkbox]').check()
        page.locator('.autonomy input[name=password]').fill(pwd)
        click('Salvar autonomia')
        page.locator('.autonomy .pill').filter(has_text='Autônomo').wait_for()
        assert submit(3,201)['count']==3
        assert len(data()['transactions'])==14 and not data()['requests']
        click('Mostrar senha')
        assert page.locator('.form-panel input[name=password]').first.get_attribute('type')=='text'
        click('Ocultar senha')
        page.locator('button[title=Atualizar]').click()
        page.locator('.movement').nth(1).wait_for()
        page.locator('.movement summary').first.click()
        page.locator('.activity').scroll_into_view_if_needed()
        shot('muse-automatico')
        click('Perfil')
        click('Escuro')
        click('Muse')
        page.locator('.movement').first.wait_for()
        for w in [768,390,320]:
            page.set_viewport_size({'width':w,'height':850})
            shot('muse-'+str(w))
        click('Perfil')
        click('Sair')
        page.get_by_role('heading',name='Entrar').wait_for()
    finally:
        assert page.request.delete(base+'/muse/keys/'+key['id'],headers=auth).status==204
        post('/auth/logout',{},auth,204)
        browser.close()
