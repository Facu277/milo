#!/usr/bin/env node
/**
 * Auditoría de contraste (axe-core `color-contrast`) en un Chrome/Edge headless REAL.
 *
 * jsdom no calcula estilos ni layout, así que en `npm run test` la regla de contraste está
 * desactivada (ver docs/07_accesibilidad_frontend.md). Este script la corre en el navegador
 * contra la app construida, sin dependencias nuevas: habla el Chrome DevTools Protocol con el
 * WebSocket nativo de Node (>= 22) e inyecta el axe-core que ya es devDependency.
 *
 * Requisitos: backend en perfil dev (seed con cuentas demo de docs/05) y la app servida, p. ej.:
 *   cd backend && SERVER_PORT=8081 mvn spring-boot:run
 *   cd frontend && VITE_API_URL=http://localhost:8081 npm run build && npx vite preview --port 5173 --strictPort
 *   npm run a11y:contraste -- --app http://localhost:5173 --salida resultado.json
 *
 * Opciones: --app <url> (default http://localhost:5173), --chrome <ruta al ejecutable>,
 *           --puerto <puerto de depuración> (default 9333), --salida <archivo JSON>.
 *
 * Inicia un checkout con la cuenta demo de cliente (queda un turno PENDIENTE_PAGO que el
 * scheduler libera a los 15 minutos). Sale con código 1 si hay violaciones de contraste.
 */
import { spawn } from 'node:child_process';
import { existsSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const require = createRequire(import.meta.url);
const AXE_FUENTE = readFileSync(require.resolve('axe-core/axe.min.js'), 'utf8');

function opcion(nombre, porDefecto) {
  const i = process.argv.indexOf(`--${nombre}`);
  return i >= 0 && process.argv[i + 1] ? process.argv[i + 1] : porDefecto;
}

const APP = opcion('app', 'http://localhost:5173').replace(/\/+$/, '');
const PUERTO = Number(opcion('puerto', '9333'));
const SALIDA = opcion('salida', null);
const CANDIDATOS_CHROME = [
  opcion('chrome', null),
  process.env.CHROME_PATH,
  'C:/Program Files/Google/Chrome/Application/chrome.exe',
  'C:/Program Files (x86)/Google/Chrome/Application/chrome.exe',
  'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  'C:/Program Files/Microsoft/Edge/Application/msedge.exe',
  '/usr/bin/google-chrome',
  '/usr/bin/chromium',
  '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
].filter(Boolean);

const esperar = (ms) => new Promise((r) => setTimeout(r, ms));

// ------------------------------------------------------------------ CDP mínimo

class Cdp {
  constructor(url) {
    this.ws = new WebSocket(url);
    this.id = 0;
    this.pendientes = new Map();
    this.ws.addEventListener('message', (ev) => {
      const msg = JSON.parse(typeof ev.data === 'string' ? ev.data : ev.data.toString());
      const p = msg.id !== undefined ? this.pendientes.get(msg.id) : undefined;
      if (!p) return;
      this.pendientes.delete(msg.id);
      if (msg.error) p.reject(new Error(`${p.metodo}: ${msg.error.message}`));
      else p.resolve(msg.result);
    });
  }
  abierto() {
    return new Promise((ok, mal) => {
      this.ws.addEventListener('open', ok, { once: true });
      this.ws.addEventListener('error', mal, { once: true });
    });
  }
  enviar(metodo, params = {}) {
    const id = ++this.id;
    this.ws.send(JSON.stringify({ id, method: metodo, params }));
    return new Promise((resolve, reject) => this.pendientes.set(id, { resolve, reject, metodo }));
  }
  async evaluar(expresion) {
    const r = await this.enviar('Runtime.evaluate', { expression: expresion, awaitPromise: true, returnByValue: true });
    if (r.exceptionDetails) throw new Error(`JS: ${r.exceptionDetails.exception?.description ?? r.exceptionDetails.text}`);
    return r.result.value;
  }
  cerrar() {
    this.ws.close();
  }
}

// ------------------------------------------------------------------ helpers de página

let cdp;

async function hasta(expresion, descripcion, timeoutMs = 15_000) {
  const limite = Date.now() + timeoutMs;
  while (Date.now() < limite) {
    if (await cdp.evaluar(`Boolean(${expresion})`).catch(() => false)) return;
    await esperar(150);
  }
  throw new Error(`Timeout esperando: ${descripcion}`);
}

/** Sin spinners de carga y con un momento para que terminen las transiciones de color. */
async function quieta() {
  await hasta(`document.querySelector('main') && !document.querySelector('.animate-spin')`, 'fin de la carga');
  await esperar(400);
}

/** Navegación del lado del cliente (la sesión vive en memoria: recargar la perdería). */
async function ir(ruta) {
  await cdp.evaluar(`history.pushState({}, '', ${JSON.stringify(ruta)}); dispatchEvent(new PopStateEvent('popstate')); true`);
  await hasta(`location.pathname + location.search === ${JSON.stringify(ruta)}`, `ruta ${ruta}`);
  await quieta();
}

/** Click en el primer botón/link/tab/radio visible cuyo nombre (texto o aria-label) matchea. */
async function click(patron, selector = 'button, a, [role="tab"], [role="radio"]') {
  const ok = await cdp.evaluar(`(() => {
    const re = new RegExp(${JSON.stringify(patron)}, 'i');
    const el = [...document.querySelectorAll(${JSON.stringify(selector)})].find((e) => {
      const nombre = (e.getAttribute('aria-label') || e.textContent || '').trim();
      return re.test(nombre) && !e.disabled && e.offsetParent !== null;
    });
    if (!el) return false;
    el.click();
    return true;
  })()`);
  if (!ok) throw new Error(`No encontré un control "${patron}"`);
  await esperar(300);
  await quieta();
}

async function hayControl(patron, selector = 'button, a, [role="tab"], [role="radio"]') {
  return cdp.evaluar(`(() => {
    const re = new RegExp(${JSON.stringify(patron)}, 'i');
    return [...document.querySelectorAll(${JSON.stringify(selector)})].some((e) => re.test((e.getAttribute('aria-label') || e.textContent || '').trim()) && !e.disabled && e.offsetParent !== null);
  })()`);
}

const resultados = [];

async function auditar(pantalla) {
  await quieta();
  const r = await cdp.evaluar(`(async () => {
    if (!window.axe) { ${AXE_FUENTE}; }
    const res = await axe.run(document, { runOnly: { type: 'rule', values: ['color-contrast'] }, resultTypes: ['violations', 'incomplete', 'passes'] });
    const nodo = (n) => ({ target: n.target.join(' '), html: n.html.slice(0, 160), datos: n.any[0]?.data ?? null });
    return {
      url: location.pathname + location.search,
      violaciones: res.violations.flatMap((v) => v.nodes.map(nodo)),
      incompletos: res.incomplete.flatMap((v) => v.nodes.map(nodo)),
      nodosOk: res.passes.reduce((t, p) => t + p.nodes.length, 0),
    };
  })()`);
  resultados.push({ pantalla, ...r });
  const estado = r.violaciones.length ? `FALLA (${r.violaciones.length})` : 'OK';
  console.log(`${estado.padEnd(10)} ${pantalla}  [${r.nodosOk} nodos OK, ${r.incompletos.length} a revisar]  ${r.url}`);
  for (const v of r.violaciones) {
    const d = v.datos ?? {};
    console.log(`           · ${v.target}  ${d.fgColor} sobre ${d.bgColor} = ${d.contrastRatio}:1 (mínimo ${d.expectedContrastRatio})`);
  }
}

async function ingresarComo(rol) {
  await ir('/login');
  await click(`^Entrar como ${rol}`);
  await hasta(`!location.pathname.startsWith('/login')`, `login ${rol}`);
  await quieta();
}

async function salir() {
  await click('^Salir$');
  await hasta(`location.pathname === '/login'`, 'logout');
}

// ------------------------------------------------------------------ recorrido

async function recorrido() {
  // Público
  await ir('/login');
  await auditar('Login + selector de rol demo');
  await ir('/registro');
  await auditar('Registro de cliente (consentimiento, link en pestaña nueva)');
  await click('^Crear cuenta$', 'button[type="submit"], button');
  await auditar('Registro de cliente con errores de validación');
  await ir('/politica-de-privacidad');
  await auditar('Política de Privacidad');
  await ir('/');
  await auditar('Portal público: negocios');

  // Cliente: reserva → checkout
  await ingresarComo('Cliente');
  await ir('/');
  const negocio = await cdp.evaluar(`[...document.querySelectorAll('a[href^="/negocios/"]')].map((a) => a.getAttribute('href'))`);
  if (!negocio.length) throw new Error('No hay negocios en el portal (¿backend sin seed dev?)');
  let reservado = false;
  for (const href of negocio) {
    await ir(href);
    await click('.', '[role="radiogroup"][aria-label="Servicio"] [role="radio"]');
    // Primer día con horarios libres (máximo 14).
    for (let d = 0; d < 14 && !reservado; d++) {
      await cdp.evaluar(`document.querySelectorAll('[role="radiogroup"][aria-label="Día"] [role="radio"]')[${d}]?.click(); true`);
      await esperar(300);
      await quieta();
      if (await hayControl('.', '[role="radiogroup"][aria-label="Horario"] [role="radio"]')) {
        await click('.', '[role="radiogroup"][aria-label="Horario"] [role="radio"]');
        reservado = true;
      }
    }
    if (reservado) break;
  }
  if (!reservado) throw new Error('No encontré horarios libres para reservar');
  await auditar('Reserva: servicio → prestador → día → horario elegidos');
  await click('^Reservar y pagar$');
  await hasta(`location.pathname.startsWith('/checkout/')`, 'checkout');
  await quieta();
  await auditar('Checkout: pestaña Mercado Pago (contador 15:00)');
  await click('Transferencia', '[role="tab"]');
  await quieta();
  await auditar('Checkout: pestaña Transferencia (CBU/alias o aviso "solo Mercado Pago")');

  await ir('/mis-turnos');
  await auditar('Mis turnos (cliente)');
  await ir('/privacidad');
  await auditar('Privacidad / ARCO');
  await click('^Solicitar supresión$');
  await auditar('Privacidad: modal de supresión');
  await cdp.evaluar(`document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true })); true`);
  await esperar(300);
  await ir('/bandeja');
  if (await hayControl('.', '[aria-label="Emails"] button, ul button')) {
    await click('.', '[aria-label="Emails"] button, ul button');
  }
  await auditar('Bandeja de emails simulados (cliente, con detalle)');
  await salir();

  // Admin
  await ingresarComo('Admin');
  await auditar('Admin: métricas');
  await ir('/admin/servicios');
  await auditar('Admin: servicios');
  await click('^Nuevo servicio$');
  await auditar('Admin: modal de servicio');
  await click('^Cancelar$');
  if (await hayControl('^Desactivar$')) {
    await click('^Desactivar$');
    await auditar('Admin: confirmación "Desactivar el servicio"');
    await click('^Cancelar$');
  }
  await ir('/admin/empleados');
  await auditar('Admin: equipo');
  await ir('/admin/agendas');
  await auditar('Admin: agendas');
  if (await hayControl('^Eliminar franja de')) {
    await click('^Eliminar franja de');
    await auditar('Admin: confirmación "Eliminar franja"');
    await click('^Cancelar$');
  }
  await ir('/admin/turnos');
  await auditar('Admin: turnos');
  await ir('/bandeja');
  await auditar('Bandeja de emails simulados (admin)');
  await salir();

  // Empleado
  await ingresarComo('Empleado');
  await auditar('Empleado: agenda');
  await ir('/empleado/disponibilidad');
  await auditar('Empleado: disponibilidad');
  await salir();

  // Owner
  await ingresarComo('Owner');
  await auditar('Owner: métricas globales');
  await ir('/owner/negocios');
  await auditar('Owner: negocios');
}

// ------------------------------------------------------------------ main

const chrome = CANDIDATOS_CHROME.find((c) => existsSync(c));
if (!chrome) {
  console.error('No encontré Chrome ni Edge. Pasá la ruta con --chrome.');
  process.exit(2);
}
const perfil = mkdtempSync(join(tmpdir(), 'milo-contraste-'));
const proceso = spawn(chrome, ['--headless=new', `--remote-debugging-port=${PUERTO}`, `--user-data-dir=${perfil}`, '--no-first-run', '--no-default-browser-check', '--window-size=1280,900', 'about:blank'], { stdio: 'ignore' });

let codigo = 0;
try {
  let pagina;
  for (let i = 0; i < 50 && !pagina; i++) {
    await esperar(200);
    const lista = await fetch(`http://127.0.0.1:${PUERTO}/json/list`).then((r) => r.json()).catch(() => []);
    pagina = lista.find((t) => t.type === 'page');
  }
  if (!pagina) throw new Error('Chrome no expuso el puerto de depuración');
  cdp = new Cdp(pagina.webSocketDebuggerUrl);
  await cdp.abierto();
  await cdp.enviar('Runtime.enable');
  await cdp.enviar('Page.enable');
  await cdp.enviar('Emulation.setDeviceMetricsOverride', { width: 1280, height: 900, deviceScaleFactor: 1, mobile: false });
  await cdp.enviar('Page.navigate', { url: `${APP}/` });
  await hasta(`document.readyState === 'complete' && document.querySelector('main')`, 'carga inicial de la app', 30_000);
  await recorrido();
  const total = resultados.reduce((t, r) => t + r.violaciones.length, 0);
  console.log(`\n${resultados.length} pantallas auditadas · ${total} violaciones de color-contrast (Chrome headless, 1280×900).`);
  if (total > 0) codigo = 1;
} catch (e) {
  console.error(`\nERROR: ${e.message}`);
  codigo = 2;
} finally {
  if (SALIDA) writeFileSync(SALIDA, JSON.stringify(resultados, null, 2));
  cdp?.cerrar();
  proceso.kill();
  await esperar(500);
  try {
    rmSync(perfil, { recursive: true, force: true });
  } catch {
    /* Chrome puede tardar en soltar el perfil temporal */
  }
}
process.exit(codigo);
