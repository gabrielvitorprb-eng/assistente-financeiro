"""WebKit emulado. Não comprova instalação física no iOS."""
from playwright.sync_api import sync_playwright
import os, secrets

with sync_playwright() as pw:
    browser=pw.webkit.launch(executable_path=os.environ.get('WEBKIT_PATH'))
    print('WebKit',browser.version)
    ctx=browser.new_context(viewport={'width':390,'height':844},is_mobile=True,has_touch=True,locale="pt-BR")
    p=ctx.new_page()
    p.set_default_timeout(18000)
    errors=[]
    p.on('pageerror',lambda error:errors.append(type(error).__name__))
    p.goto('http://localhost:4173/')
    def tap(name):
        p.get_by_role('button',name=name,exact=True).first.tap()
    tap('Criar nova conta')
    pwd=secrets.token_hex(14)
    for i,value in enumerate(['Pessoa Teste',secrets.token_hex(12)+'@example.invalid',pwd,
                               '119%08d'%secrets.randbelow(100000000),pwd]):
        p.locator('.auth-form input').nth(i).fill(value)
    p.locator('.auth-form .password button').first.tap()
    assert p.locator('.auth-form .password input').first.get_attribute('type')=='text'
    p.locator('.auth-form .password button').first.tap()
    tap('Cadastrar')
    p.locator('.hero').wait_for()
    assert p.evaluate("navigator.serviceWorker.ready.then(r=>!!r.active)")
    manifest=p.request.get("http://localhost:4173/manifest.webmanifest").json()
    assert manifest['display']=='standalone'
    for entry in manifest['icons']:
        assert p.request.get("http://localhost:4173"+entry['src']).ok
    tap('Perfil')
    tap('Escuro')
    tap('Muse')
    p.locator('.autonomy').wait_for()
    assert p.evaluate("document.documentElement.scrollWidth<=innerWidth")
    tap('Perfil')
    tap('Claro')
    with p.expect_response('**/auth/logout') as logout:
        tap('Sair')
    assert logout.value.status==204
    p.get_by_role('heading',name='Entrar').wait_for()
    assert not p.evaluate('sessionStorage.length')
    assert not errors,errors
    print('OK toque, senha, sessão, manifesto, ícones, worker, temas, Muse e saída')
    browser.close()
