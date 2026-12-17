"""Falhas na instalação e privacidade no Chromium. Somente build de teste e API local."""
import os
import secrets
import threading
from functools import partial
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from pathlib import Path
from playwright.sync_api import sync_playwright


class Protected(SimpleHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def do_GET(self):
        if self.path == "/icon-192.png":
            if self.server.mode == 'redirect':
                self.send_response(302)
                self.send_header('Location', '/login')
                self.end_headers()
                return
            self.send_response(200)
            self.send_header('Content-Type', 'image/png')
            self.end_headers()
            self.wfile.write(b'conteudo diferente do build')
            return
        super().do_GET()


def installation_failure(browser, root, mode):
    with ThreadingHTTPServer(('127.0.0.1',0),partial(Protected,directory=str(root))) as http:
        http.mode=mode
        threading.Thread(target=http.serve_forever,daemon=True).start()
        page=browser.new_page()
        try:
            page.set_default_timeout(18000)
            page.goto('http://127.0.0.1:'+str(http.server_port))
            page.get_by_text('Instalar o Finora',exact=True).click()
            page.get_by_text('Instalação indisponível.',exact=False).wait_for()
            assert page.evaluate("""async () => {
              for (const k of await caches.keys())
                if ((await (await caches.open(k)).keys()).length) return false
              return !navigator.serviceWorker.controller
            }""")
            print('OK instalação recusada sem cache de conteúdo ·',mode)
        finally:
            page.close()
            http.shutdown()


def cold_start(browser):
    page=browser.new_page()
    try:
        pending=[]
        page.route("**/auth/login",lambda route: pending.append(route))
        page.goto('http://localhost:4173/')
        page.locator('.auth-form input[type=email]').fill('teste@example.invalid')
        page.locator('.auth-form input[type=password]').fill(secrets.token_hex(12))
        page.get_by_role('button',name='Entrar',exact=True).click()
        page.get_by_text("O servidor pode estar iniciando",exact=False).wait_for(timeout=16000)
        assert page.get_by_role('button',name='Enviando...',exact=True).is_disabled()
        assert len(pending)==1
        pending[0].abort()
        page.get_by_text("Não foi possível conectar ao Finora",exact=False).wait_for()
        assert not page.evaluate("sessionStorage.length")
        assert len(pending)==1
        print("OK início lento, falha de rede sem reenvio e sem sessão")
    finally:
        page.close()


def session(browser):
    ctx=browser.new_context()
    page=ctx.new_page()
    page.set_default_timeout(16000)
    email=secrets.token_hex(12)+'@example.invalid'
    data=dict(nome='Perfil sintético',email=email,senha=secrets.token_hex(13),
              telefoneWhatsapp='119%08d'%secrets.randbelow(100000000))
    api='http://localhost:18765'
    created=ctx.request.post(api+'/auth/register',data=data)
    assert created.status==201
    user=created.json()
    page.goto('http://localhost:4173/')
    page.evaluate('navigator.serviceWorker.ready.then(() => true)')
    page.evaluate("""({token,user})=>{
        sessionStorage.setItem('sessionToken',token);
        sessionStorage.setItem('assistenteFinanceiroUsuario',JSON.stringify(user));
    }""",user)
    page.reload()
    page.locator('.hero').wait_for()
    assert page.get_by_text('Olá, Perfil',exact=True).count()==1
    assert page.evaluate("""() => {
      const profile=JSON.parse(sessionStorage.getItem("assistenteFinanceiroUsuario"))
      return Object.keys(profile).join(',')==="usuarioId" && !localStorage.getItem("sessionToken")
    }""")
    assert page.evaluate("""async () => {
      const cache=await caches.open((await caches.keys())[0]);
      for (const r of await cache.keys()) {
        let url = new URL(r.url);
        if (url.origin!==location.origin || url.search || !/^\\/(assets\\/|icon-|manifest.webmanifest|finora.svg|$)/.test(url.pathname)) return false;
        const body=await (await cache.match(r)).text();
        if (body.includes(sessionStorage.getItem('sessionToken')) || body.includes('Perfil sintético')) return false;
      }
      return true;
    }""")
    ctx.set_offline(True)
    page.get_by_text("Sem conexão",exact=True).wait_for()
    assert not page.locator('.hero').count()
    assert browser.new_context().request.post(api+'/auth/logout',
          headers={'Authorization':'Bearer '+user['token']}).status==204
    ctx.set_offline(False)
    page.get_by_role('heading',name='Entrar').wait_for()
    assert not page.locator('.hero').count() and not page.evaluate('sessionStorage.length')
    print('OK migração da sessão, perfil mínimo, revogação offline e revalidação')
    ctx.close()


root=Path(__file__).resolve().parents[1]/'frontend/dist'
assert any('http://localhost:18765' in f.read_text() for f in (root/'assets').glob('index-*.js'))
with sync_playwright() as pw:
    browser=pw.chromium.launch(executable_path=os.environ.get('CHROMIUM_PATH'))
    for mode in ('redirect','integridade'):
        installation_failure(browser,root,mode)
    session(browser)
    cold_start(browser)
    browser.close()
