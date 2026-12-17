"""Chromium local. Frontend em 4173, API de teste em 18765, PostgreSQL descartável."""
import os
import secrets
import tempfile
from pathlib import Path
from playwright.sync_api import sync_playwright

output = Path(os.environ.get('FINORA_SHOTS', tempfile.mkdtemp()))
output.mkdir(exist_ok=True, parents=True)
with sync_playwright() as pw, tempfile.TemporaryDirectory() as profile:
    context = pw.chromium.launch_persistent_context(
        profile, executable_path=os.environ.get('CHROMIUM_PATH'),
        viewport={'width': 1366, 'height': 920}, locale='pt-BR', color_scheme='light')
    page = context.pages[0]
    page.set_default_timeout(12000)
    errors = []
    page.on('pageerror', lambda error: errors.append(type(error).__name__))
    page.on('dialog', lambda dialog: dialog.accept())
    page.on('response', lambda r: errors.append(r.status) if r.status >= 400 else None)
    page.goto('http://localhost:4173')
    page.get_by_role('heading', name='Entrar').wait_for()

    def screenshot(name):
        page.evaluate("document.fonts.ready")
        page.wait_for_timeout(400)
        assert not errors, errors
        assert page.evaluate('document.documentElement.scrollWidth<=innerWidth'), name
        page.screenshot(path=str(output / (name + '.png')))
        print('OK', name)

    def click(name):
        page.get_by_role('button', name=name, exact=True).first.click()

    def field(name):
        return page.locator('dialog [name="'+name+'"]')

    def submit(**values):
        for name, value in values.items():
            field(name).fill(value)
        click('Salvar')
        page.locator('dialog').wait_for(state='detached')

    def eyes(root, count):
        fields=root.locator('.password')
        assert fields.count()==count
        for field in fields.all():
            target=field.locator('input')
            assert target.get_attribute('type')=='password'
            field.get_by_role('button',name='Mostrar senha').click()
            assert target.get_attribute('type')=='text'
            field.get_by_role('button',name='Ocultar senha').click()
            assert target.get_attribute('type')=='password'

    eyes(page.locator('.auth-form'),1)
    page.get_by_text('Esqueci minha senha').click()
    eyes(page.locator('.auth-panel details').first,2)
    page.get_by_text('Esqueci minha senha').click()
    screenshot('login')
    click('Criar nova conta')
    values = ['Ana Lima', secrets.token_hex(12)+'@example.invalid',
              secrets.token_hex(12), '119%08d'%secrets.randbelow(100000000)]
    eyes(page.locator('.auth-form'),2)
    values.append(values[2])
    for i, value in enumerate(values):
        page.locator('.auth-form input').nth(i).fill(value)
    click('Cadastrar')
    page.locator('.hero').wait_for()
    for name, desc, value in [('Receita','Salário','4200'),('Despesa','Mercado','180.20')]:
        click(name)
        submit(description=desc,amount=value)
        page.get_by_text(desc,exact=True).first.wait_for()
    page.locator('.toast').wait_for(state='hidden')
    screenshot('dashboard')
    click('Relatórios')
    page.locator('.recharts-pie-sector').first.wait_for()
    assert page.locator('.recharts-legend-item').count() >= 2
    page.locator('.recharts-bar-rectangle path').first.hover()
    page.locator('.recharts-tooltip-wrapper:visible').first.wait_for()
    assert 'R$' in page.locator('.recharts-tooltip-wrapper:visible').first.inner_text()
    page.get_by_label('Filtrar categoria').select_option(index=1)
    page.locator('summary').first.click()
    screenshot('relatorios')
    page.locator('.choice').first.click()
    page.locator('.entry').first.wait_for()
    click('Cartões')
    click('Novo cartão')
    submit(name='Cartão de teste', limit='6000', closingDay='15', dueDay='22')
    page.get_by_text('Cartão de teste',exact=True).wait_for()
    click('Registrar compra')
    field('cardId').select_option(label='Cartão de teste')
    submit(description='Oficina teste',amount='4363',date='2026-08-16',count='12')
    page.locator('.toast').wait_for(state='hidden')
    click('Faturas')
    page.locator('article').first.wait_for()
    assert page.locator('article').count()==12
    assert '22/09/2026' in page.locator('article').first.inner_text()
    assert page.locator('article').filter(has_text='363,59').count()==4
    assert page.locator('article').filter(has_text='363,58').count()==8
    page.locator('article button').first.click()
    submit()
    page.locator('article').first.locator('button').wait_for(state='detached')
    assert 'Paga' in page.locator('article').first.inner_text()
    screenshot('faturas')
    click('Perfil')
    click('Escuro')
    click('Início')
    for w in [768,390,320]:
        page.set_viewport_size(dict(width=w,height=850))
        screenshot('painel-'+str(w))
    click('Relatórios')
    screenshot('relatorios-mobile')
    click('Perfil')
    click('Automático')
    page.emulate_media(color_scheme='dark')
    assert page.evaluate("getComputedStyle(document.documentElement).colorScheme")=='dark'
    click('Claro')
    assert page.evaluate("getComputedStyle(document.documentElement).colorScheme")=='light'
    page.get_by_text("Alterar senha e revogar chaves").click()
    eyes(page.locator("details").filter(has_text="Alterar senha e revogar chaves").last,3)
    page.get_by_text("Alterar senha e revogar chaves").click()
    screenshot('perfil')
    assert page.evaluate("navigator.serviceWorker.ready.then(r=>!!r.active)")
    cdp=context.new_cdp_session(page)
    assert not cdp.send('Page.getAppManifest')['errors']
    assert not cdp.send('Page.getInstallabilityErrors')['installabilityErrors']
    assert page.evaluate("""async () => {
      const keys = await caches.keys()
      if(!keys.length) return false
      for (const key of keys) for(const request of await (await caches.open(key)).keys()){
        const url=new URL(request.url)
        if(url.origin!==location.origin || !/^\\/(assets\\/|icon-|manifest.webmanifest|finora.svg|$)/.test(url.pathname)) return false
      }
      return true
    }""")
    with page.expect_response('**/auth/logout') as logout:
        click('Sair')
    assert logout.value.status == 204
    page.get_by_role('heading',name='Entrar').wait_for()
    context.set_offline(True)
    page.get_by_text('Sem conexão').wait_for()
    page.reload()
    page.get_by_text('Sem conexão').wait_for()
    assert not page.locator('.hero').count() and not page.get_by_text('Mercado').count()
    assert not page.evaluate('sessionStorage.length')
    print('OK instalação, cache, logout e offline')
    context.close()
