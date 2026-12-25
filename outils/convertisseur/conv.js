// Dessine un PowerPoint ou un Word dans une page cachée ; Android l'enregistre ensuite en PDF (Convertir.java).
import { PptxViewer, RECOMMENDED_ZIP_LIMITS } from '@aiden0z/pptx-renderer';
import { renderAsync } from 'docx-preview';

// La page n'est jamais affichée : sans ceci, les graphiques animés n'avanceraient pas.
window.requestAnimationFrame = f => setTimeout(() => f(performance.now()), 16);
window.cancelAnimationFrame = clearTimeout;
const attendre = ms => new Promise(z => setTimeout(z, ms));
const P = window.Pont || { pret: (...a) => { window.RESULTAT = a; }, erreur: m => { window.ERREUR = m; } };
const type = new URLSearchParams(location.search).get('t');

async function images() {
  await Promise.all([...document.images].map(i => i.complete ? 0 : new Promise(z => { i.onload = i.onerror = z; })).concat(0));
  await Promise.race([document.fonts.ready, attendre(4000)]);
}

async function pptx(donnees) {
  const cache = document.createElement('div');
  cache.style.cssText = 'position:absolute;left:-99999px;width:960px;height:10px;overflow:hidden'; cache.id = 'reserve';
  document.body.append(cache);
  const v = await PptxViewer.open(donnees, cache, {
    zipLimits: { ...RECOMMENDED_ZIP_LIMITS, maxEntryUncompressedBytes: 96 << 20, maxTotalUncompressedBytes: 400 << 20, maxMediaBytes: 320 << 20 },
    renderMode: 'slide', lazySlides: true, lazyMedia: true, pdfjs: false, externalMedia: 'block'
  });
  const L = v.slideWidth || v.presentationData?.width || 960, H = v.slideHeight || v.presentationData?.height || 540;
  const s = document.createElement('style');
  s.textContent = `@page{size:${L}px ${H}px;margin:0}#reserve{display:none}.d{width:${L}px;height:${H}px}`; document.head.append(s);
  let rates = 0;
  for (let i = 0; i < v.slideCount; i++) {
    const d = document.createElement('div'); d.className = 'd'; document.body.append(d);
    try { v.renderSlideToContainer(i, d, 1); } catch (e) { rates++; }
    if (i % 5 === 4) await attendre(0);
  }
  if (!v.slideCount || rates === v.slideCount) throw new Error('aucune diapo lisible');
  await images();
  await attendre(document.querySelector('.d canvas') ? 1600 : 250);
  P.pret(L, H);
}

async function docx(donnees) {
  const b = document.createElement('div'); document.body.append(b);
  await renderAsync(donnees, b, null, { className: 'docx', inWrapper: false, ignoreLastRenderedPageBreak: true, renderHeaders: false, renderFooters: false, useBase64URL: true });
  console.log('CONV rendu');const s = [...b.querySelectorAll('section.docx')]; if (!s.length) throw new Error('document vide');
  const c = getComputedStyle(s[0]), n = x => parseFloat(x) || 0;
  const L = n(c.width) || 794, H = n(c.minHeight) || 1123, m = [c.paddingLeft, c.paddingTop, c.paddingRight, c.paddingBottom].map(n);
  // Les marges passent de la page dessinée à la page imprimée : elles sont ainsi respectées sur chaque page.
  const st = document.createElement('style');
  st.textContent = `@page{size:${L}px ${H}px;margin:${m[1]}px ${m[2]}px ${m[3]}px ${m[0]}px}section.docx{padding:0!important;width:auto!important;min-height:0!important;margin:0!important;box-shadow:none!important}section.docx:not(:last-of-type){break-after:page}img,table{max-width:100%}`;
  document.head.append(st);
  console.log('CONV images '+[...document.images].map(i=>i.complete+' '+i.src.slice(0,40)).join());await images();console.log('CONV chargées'); await attendre(200);console.log('CONV pret');
  P.pret(L, H);
}

(async () => {
  try {
    console.log('CONV debut '+document.visibilityState);const d = await (await fetch('/doc')).arrayBuffer();
    console.log('CONV octets '+d.byteLength);await (type === 'docx' ? docx(d) : pptx(new Uint8Array(d)));
  } catch (e) { P.erreur(String(e && e.message || e)); }
})();
