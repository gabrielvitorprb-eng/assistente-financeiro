"""Atualização do service worker entre duas cópias do build, sem acessar APIs externas."""
import os
import shutil
import tempfile
import threading
from functools import partial
from http.server import ThreadingHTTPServer, SimpleHTTPRequestHandler
from pathlib import Path
from playwright.sync_api import sync_playwright


class Static(SimpleHTTPRequestHandler):
    def log_message(self, *args):
        pass


with tempfile.TemporaryDirectory() as tmp, sync_playwright() as pw:
    root=Path(tmp)/'app'
    shutil.copytree(Path(__file__).resolve().parents[1]/'frontend/dist',root)
    http=ThreadingHTTPServer(('127.0.0.1',0),partial(Static,directory=str(root)))
    threading.Thread(target=http.serve_forever,daemon=True).start()
    browser=pw.chromium.launch(executable_path=os.environ.get('CHROMIUM_PATH'))
    page=browser.new_page()
    page.set_default_timeout(15000)
    page.goto('http://127.0.0.1:'+str(http.server_port))
    page.evaluate('navigator.serviceWorker.ready')
    page.wait_for_function('!!navigator.serviceWorker.controller')
    first=page.evaluate('caches.keys()')
    assert len(first)==1
    worker=root/'sw.js'
    worker.write_text(worker.read_text().replace('finora-', 'finora-release-',1))
    page.evaluate('navigator.serviceWorker.ready.then(r=>r.update()).then(()=>true)')
    with page.expect_navigation():
        page.get_by_text('Nova versão disponível',exact=False).click()
    page.get_by_role('heading',name='Entrar').wait_for()
    current=page.evaluate('caches.keys()')
    assert len(current)==1 and current[0].startswith('finora-release-') and current!=first
    print('OK atualização com aceite, recarga e substituição do cache anterior.')
    browser.close()
    http.shutdown()
    http.server_close()
