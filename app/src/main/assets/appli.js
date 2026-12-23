'use strict';
const $=s=>document.querySelector(s),vue=$('#vue'),tete=$('#tete'),esc=s=>String(s).replace(/[&<>"']/g,c=>'&#'+c.charCodeAt()+';');
const I=n=>IC[n]?`<svg viewBox="0 0 24 24" aria-hidden="true">${IC[n]}</svg>`:'',uid=()=>Date.now().toString(36)+Math.random().toString(36).slice(2,6);
const DEPOT='https://github.com/ThousandLabs-Games/Sunny-Deck';
let E={},pile=[{v:'accueil'}],index,clims,essais;
const lireE=()=>{try{E=JSON.parse(A.lire())||{}}catch(e){E={}}for(const k of['appareils','sequences','programmes','favoris'])if(!Array.isArray(E[k]))E[k]=[]};
const garder=()=>A.ecrire(JSON.stringify(E),true,true);
const fichier=n=>JSON.parse(A.fichier(n)),idx=()=>index||(index=fichier('index.json')),clm=()=>clims||(clims=fichier('clims.json')),ess=()=>essais||(essais=fichier('essais.json'));
const app=id=>E.appareils.find(a=>a.id==id);
function theme(){const n=E.theme=='nuit'||E.theme!='jour'&&A.nuit();document.body.classList.toggle('nuit',n);A.barres(n)}
let motT;function dire(t){const m=$('#mot');m.textContent=t;m.classList.add('v');clearTimeout(motT);motT=setTimeout(()=>m.classList.remove('v'),2600)}
function envoye(e){if(e)dire(e)}
// Le téléphone a pu changer l'état d'une clim ou d'un programme : on reporte ces seuls champs, sans remplacer les objets en cours d'édition.
function recharger(){let n;try{n=JSON.parse(A.lire())}catch(e){return}for(const x of n.appareils||[]){const a=app(x.id);if(a&&a.clim&&x.clim)a.clim.etat=x.clim.etat}for(const x of n.programmes||[]){const p=E.programmes.find(z=>z.id==x.id);if(p){p.on=x.on;p.dernier=x.dernier;p.erreur=x.erreur}}
 if(!$('#feuille').hidden)return;const p=pile[pile.length-1];if(p.v=='clim')dessinerClim();else if(p.v=='accueil'||p.v=='programmes')dessiner()}
const pas=(p,rep)=>{if(!rep)A.vibrer();A.envoyer(JSON.stringify(p),!!rep)};

/* navigation */
function aller(v,o){pile.push(Object.assign({v},o));dessiner();vue.scrollTop=0}
function retour(){if(!$('#feuille').hidden){fermer();return true}if(pile.length>1){arreterAuto();pile.pop();dessiner();return true}if(pile[0].v!='accueil'){pile=[{v:'accueil'}];dessiner();return true}return false}
function onglet(v){pile=[{v}];dessiner();vue.scrollTop=0}
function dessiner(){const p=pile[pile.length-1];A.volume(false);$('#bas').hidden=pile.length>1;
 $('#bas').innerHTML=[['accueil','Appareils','smartphone'],['sequences','Séquences','list-video'],['programmes','Programmes','clock'],['guide','Guide','book-open']].map(x=>`<button data-o="${x[0]}" class="${p.v==x[0]?'on':''}">${I(x[2])}${x[1]}</button>`).join('');V[p.v](p)}
const titre=(t,b='')=>{const r=pile.length>1;tete.className=r?'r':'';tete.innerHTML=(r?`<button class="ic" data-retour aria-label="Retour">${I('arrow-left')}</button>`:'')+`<h1>${esc(t)}</h1>`+b};
const ib=(id,i,l)=>`<button class="ic" id="${id}" aria-label="${l}">${I(i)}</button>`;
function feuille(h){$('#voile').hidden=$('#feuille').hidden=false;$('#feuille').innerHTML=h;$('#feuille').scrollTop=0}
function fermer(){$('#voile').hidden=$('#feuille').hidden=true;$('#feuille').innerHTML=''}
function choisir(t,l,f){feuille(`<h3>${esc(t)}</h3><div class="li">${l.map((x,i)=>`<button data-i="${i}">${x.i?I(x.i):''}<span class="g ${x.r?'rg':''}">${esc(x.t)}${x.p?`<small>${esc(x.p)}</small>`:''}</span>${x.ok?I('check'):''}</button>`).join('')}</div>`);$('#feuille').querySelectorAll('[data-i]').forEach(b=>b.onclick=()=>{fermer();const x=l[b.dataset.i];x.f?x.f():f(x,+b.dataset.i)})}
function demander(t,v,f,bouton='Enregistrer'){feuille(`<h3>${esc(t)}</h3><input class="in" id="ch" maxlength="40" value="${esc(v)}"><button class="bt" id="okk">${bouton}</button>`);$('#ch').select();const ok=()=>{const x=$('#ch').value.trim();if(x){fermer();f(x)}};$('#okk').onclick=ok;$('#ch').onkeydown=e=>{if(e.key=='Enter')ok()}}
function confirmer(t,p,b,f){feuille(`<h3>${esc(t)}</h3><p class="pt">${esc(p)}</p><button class="bt" id="oui">${b}</button><button class="bt s" id="non">Annuler</button>`);$('#oui').onclick=()=>{fermer();f()};$('#non').onclick=fermer}
$('#voile').onclick=fermer;
document.addEventListener('click',e=>{const b=e.target.closest('button');if(!b)return;if(b.dataset.o)onglet(b.dataset.o);else if('retour'in b.dataset)retour()});

/* appuis : court = envoyer, maintenu = répéter (volume, flèches...) ou ajouter aux raccourcis */
const REP=/^(vol|ch|temp|lum|zoom|focus|basses|aigus|vitesse|keyst)[+-]$|^(haut|bas|gauche|droite)$/;
let app0,tenue,longue;
vue.addEventListener('pointerdown',e=>{const b=e.target.closest('[data-k]');if(!b)return;finir();const k=b.dataset.k,a=app0;longue=false;const c=a&&a.t[k];if(!c)return;b.classList.add('a');
 if(REP.test(k)){pas({c});tenue=setTimeout(()=>{tenue=setInterval(()=>pas({c},1),170)},420);longue='rep'}
 else tenue=setTimeout(()=>{longue=true;b.classList.remove('a');menuTouche(a,k)},520)});
const finir=()=>{clearTimeout(tenue);clearInterval(tenue);tenue=0;vue.querySelectorAll('.a').forEach(x=>x.classList.remove('a'))};
for(const t of['pointerup','pointercancel','pointerleave'])vue.addEventListener(t,finir);
vue.addEventListener('scroll',finir,{passive:true});
vue.addEventListener('click',e=>{const b=e.target.closest('[data-k]');if(!b||longue===true||longue=='rep'){longue=false;return}const c=app0&&app0.t[b.dataset.k];if(c)pas({c})});
function volPhysique(plus){const c=app0&&app0.t[plus?'vol+':'vol-'];if(c)pas({c},1)}
function favori(nom,cat,p){if(E.favoris.length>=8){dire('Le widget est plein : 8 raccourcis au maximum');return}demander('Nom du raccourci',nom,n=>{E.favoris.push({id:uid(),nom:n,cat,pas:p});garder();dire('Ajouté aux raccourcis')},'Ajouter')}
function menuTouche(a,k){A.vibrer();choisir(nomT(k),[{t:'Ajouter aux raccourcis',p:'Sur l’accueil de l’appli et dans le widget',i:'star',f:()=>favori(nomT(k)+' '+a.nom,a.cat,{c:a.t[k]})},{t:'Renommer la touche',i:'pencil',f:()=>demander('Nom de la touche',(a.n||{})[k]||nomT(k),n=>{(a.n=a.n||{})[k]=n;garder();dessiner()})},{t:'Supprimer la touche',i:'x',r:1,f:()=>{delete a.t[k];garder();dessiner()}}])}

const V={};
/* ACCUEIL */
V.accueil=()=>{titre('Sunny Deck',ib('plus','ellipsis-vertical','Options'));$('#plus').onclick=options;const a=E.appareils;app0=null;
 vue.innerHTML=(A.ir()?'':'<div class="av">Aucun émetteur infrarouge détecté : les touches s’affichent, mais rien ne sera envoyé.</div>')+
 (a.length?`<div class="gr">${a.map(x=>{const on=x.clim&&x.clim.etat[0]=='1';return`<div class="ap"><button data-ap="${x.id}"><span class="ico">${I(CAT[x.cat][1])}</span><span><b>${esc(x.nom)}</b><small>${x.clim?(on?degre(x)+' °C, '+MODE[x.clim.etat.split(',')[1]][0].toLowerCase():'Éteint'):esc(CAT[x.cat][0])}</small></span></button>${x.clim||x.t.on_off||x.t.on?`<button class="ic m ${on?'on':''}" data-ma="${x.id}" aria-label="Marche ou arrêt : ${esc(x.nom)}">${I('power')}</button>`:''}</div>`}).join('')}</div>`:
 `<div class="vi">${I('smartphone')}<b>Aucun appareil</b><p class="pt">Ajoutez votre télévision, votre climatiseur ou tout autre appareil à télécommande.</p></div><button class="bt" id="aj">${I('plus')}Ajouter un appareil</button>`)+
 (E.favoris.length?`<h2>Raccourcis</h2><div class="t2">${E.favoris.map(f=>`<button class="k" data-f="${f.id}">${esc(f.nom)}</button>`).join('')}</div>`:'')+(a.length?`<button class="fab" id="aj" aria-label="Ajouter un appareil">${I('plus')}</button><div style="height:70px"></div>`:'');
 $('#aj').onclick=()=>aller('types');vue.querySelectorAll('[data-ap]').forEach(b=>b.onclick=()=>ouvrirAp(b.dataset.ap));
 vue.querySelectorAll('[data-ma]').forEach(b=>b.onclick=()=>{const x=app(b.dataset.ma);if(x.clim)reglerClim(x,{0:x.clim.etat[0]=='1'?0:1});else pas({c:x.t.on_off||x.t.on})});
 vue.querySelectorAll('[data-f]').forEach(b=>{const f=E.favoris.find(z=>z.id==b.dataset.f);let t,l;b.onclick=()=>{if(l){l=0;return}pas(f.pas)};b.onpointerdown=()=>{l=0;t=setTimeout(()=>{l=1;choisir(f.nom,[{t:'Renommer',i:'pencil',f:()=>demander('Nom du raccourci',f.nom,n=>{f.nom=n;garder();dessiner()})},{t:'Mettre en premier',i:'arrow-up',f:()=>{E.favoris.sort((x,y)=>(y==f)-(x==f));garder();dessiner()}},{t:'Supprimer',i:'x',r:1,f:()=>{E.favoris=E.favoris.filter(z=>z!=f);garder();dessiner()}}])},520)};b.onpointerup=b.onpointercancel=()=>clearTimeout(t)})};
const ouvrirAp=id=>aller(app(id).clim?'clim':'tele',{id});
function options(){choisir('Options',[{t:'Importer une télécommande',p:'Fichier .ir (format Flipper Zero)',i:'download',f:()=>{attente='ir';A.importer()}},{t:'Enregistrer une sauvegarde',i:'save',f:()=>A.sauver(JSON.stringify(E))},{t:'Restaurer une sauvegarde',i:'upload',f:()=>{attente='etat';A.importer()}},{t:'Apparence',p:{jour:'Claire',nuit:'Sombre'}[E.theme]||'Comme le téléphone',i:'moon',f:()=>choisir('Apparence',[['','Comme le téléphone'],['jour','Claire'],['nuit','Sombre']].map(x=>({t:x[1],ok:(E.theme||'')==x[0],f:()=>{E.theme=x[0];garder();theme()}})))},{t:'Dépôt officiel sur GitHub',p:'Code source et nouvelles versions',i:'send',f:()=>A.ouvrir(DEPOT)}])}

/* AJOUT */
V.types=()=>{titre('Quel appareil ?');vue.innerHTML=`<div class="ty">${Object.keys(CAT).map(c=>`<button data-c="${c}">${I(CAT[c][1])}${CAT[c][0]}</button>`).join('')}</div><h2>Autre possibilité</h2><div class="li"><button id="im">${I('download')}<span class="g">Importer un fichier .ir<small>Des milliers de télécommandes sont partagées dans ce format</small></span></button></div>`;
 $('#im').onclick=()=>{attente='ir';A.importer()};vue.querySelectorAll('[data-c]').forEach(b=>b.onclick=()=>aller('marques',{c:b.dataset.c}))};
const norm=s=>s.toLowerCase().normalize('NFD').replace(/[^a-z0-9]/g,'');
function marques(c){const m={};for(const x of idx()[c]||[])m[norm(x[0])]={n:x[0],x};if(c=='clim')for(const n in clm().marques){const k=norm(n);m[k]=Object.assign(m[k]||{},{n,k:clm().marques[n]})}return Object.values(m).sort((a,b)=>a.n.localeCompare(b.n,'fr',{sensitivity:'base'}))}
V.marques=p=>{titre('Quelle marque ?');const l=marques(p.c);vue.innerHTML=`<div class="ch">${I('search')}<input id="q" placeholder="Chercher parmi ${l.length} marques" value="${esc(p.q||'')}"></div><div class="li" style="margin-bottom:12px"><button id="inc">${I('search')}<span class="g">Marque absente ou inconnue<small>Essayer les codes les plus répandus, toutes marques confondues</small></span></button></div><div class="li mq" id="l"></div>`;
 const f=()=>{const q=norm($('#q').value);p.q=$('#q').value;const r=l.filter(x=>norm(x.n).includes(q)).sort((a,b)=>q?norm(b.n).startsWith(q)-norm(a.n).startsWith(q):0);$('#l').innerHTML=r.map(x=>`<button data-m="${l.indexOf(x)}"><span class="g">${esc(x.n)}</span>${I('chevron-right')}</button>`).join('')||'<div class="pt">Aucune marque à ce nom. Utilisez « Marque absente ou inconnue ».</div>'};f();
 $('#q').oninput=f;$('#inc').onclick=()=>aller('essai',{c:p.c,m:'',l:p.c=='clim'?candClim(clm().tous):ess()[p.c].map(x=>({code:x[0],m:x[1],mod:x[2]}))});
 $('#l').onclick=e=>{const b=e.target.closest('[data-m]');if(!b)return;const x=l[b.dataset.m];aller('essai',{c:p.c,m:x.n,l:candidats(p.c,x)})}};
const candClim=l=>l.map(x=>({clim:x}));
const lireMarque=(c,x)=>JSON.parse(A.marque(c,x[2],x[3]));
/* Un candidat = un code de marche différent ; toutes les télécommandes qui partagent ce code sont regroupées. */
function candidats(c,x){let r=x.k?candClim(x.k):[];if(x.x){const g={};for(const t of lireMarque(c,x.x)){const k=['on_off','on','off','source','vol+','menu','vitesse','lecture'].find(z=>t[1][z])||Object.keys(t[1])[0];(g[t[1][k]]=g[t[1][k]]||{code:t[1][k],k,r:[]}).r.push(t)}r=r.concat(Object.values(g).sort((a,b)=>/^(on_off|on|off)$/.test(b.k)-/^(on_off|on|off)$/.test(a.k)||b.r.length-a.r.length))}
 if(c=='clim'&&x.k){const d=new Set(x.k.map(String));r=r.concat(candClim(clm().tous.filter(z=>!d.has(String(z)))).map(z=>Object.assign(z,{autre:1})))}return r}

/* ESSAI */
let auto=0;const arreterAuto=()=>{clearInterval(auto);auto=0};
const ETAT0='1,1,48,0,-1,-1,0,0,0,0,0,0,0,0';
V.essai=p=>{p.i=p.i||0;const n=p.l.length;titre(p.m||'Marque inconnue');app0=null;
 if(p.i>=n){arreterAuto();vue.innerHTML=`<div class="vi">${I('search')}<b>Aucun code n’a réagi</b><p class="pt">Vérifiez que le haut du téléphone vise bien l’appareil, à moins de 5 mètres, puis recommencez. Vous pouvez aussi essayer les codes toutes marques confondues.</p></div><button class="bt" id="re">${I('rotate-cw')}Recommencer</button>${p.m?`<button class="bt s" id="to">Essayer toutes les marques</button>`:''}`;$('#re').onclick=()=>{p.i=0;dessiner()};if(p.m)$('#to').onclick=()=>{pile.pop();aller('essai',{c:p.c,m:'',l:p.c=='clim'?candClim(clm().tous):ess()[p.c].map(x=>({code:x[0],m:x[1],mod:x[2]}))})};return}
 const x=p.l[p.i],k=x.k&&!/^(on_off|on|off)$/.test(x.k)?nomT(x.k):x.clim?'Allumer à 24 °C':'Marche / arrêt';
 vue.innerHTML=`<div class="es"><p>Visez l’appareil avec le haut du téléphone, puis appuyez.</p><button class="gros" id="go">${I('power')}<span style="max-width:112px;line-height:1.15">${esc(k)}</span></button><p class="pt">Code ${p.i+1} sur ${n}${x.autre?', hors de cette marque':''}</p><div class="pr"><i style="width:${(p.i+1)/n*100}%"></i></div><div class="du"><button class="bt s" id="no">Rien ne se passe</button><button class="bt" id="ok">Il a réagi</button></div><div class="du" style="margin-top:10px"><button class="bt s" id="pv" ${p.i?'':'disabled style="opacity:.4"'}>${I('chevron-left')}Précédent</button><button class="bt s" id="au">${auto?I('pause')+'Arrêter':I('play')+'Défiler seul'}</button></div><p class="pt" style="margin-top:14px">« Défiler seul » envoie un code toutes les 2 secondes. Dès que l’appareil réagit, appuyez sur « Il a réagi ».</p></div>`;
 const env=()=>{const y=p.l[p.i];if(!y)return;pas({c:y.clim?`C${y.clim};${ETAT0};`:y.code});p.env=p.i},suivant=()=>{p.i++;dessiner()};
 $('#go').onclick=env;$('#no').onclick=()=>{arreterAuto();suivant();if(p.i<n)env()};$('#pv').onclick=()=>{arreterAuto();if(p.i){p.i--;dessiner();env()}};
 $('#au').onclick=()=>{if(auto){arreterAuto();dessiner();return}auto=setInterval(()=>{if(pile[pile.length-1]!=p){arreterAuto();return}p.i++;dessiner();if(p.i<n)env()},2000);env();dessiner()};
 $('#ok').onclick=()=>{const a=auto;arreterAuto();if(a){dessiner();choisir('Lequel l’a fait réagir ?',[p.i,p.i-1,p.i-2].filter(i=>i>=0).map((i,j)=>({t:['Le dernier envoyé','Celui d’avant','Encore avant'][j],p:'Code '+(i+1)+' : appuyez pour le vérifier',f:()=>{p.i=i;dessiner();pas({c:p.l[i].clim?`C${p.l[i].clim};${ETAT0};`:p.l[i].code})}})))}else trouve(p,x)}};
function trouve(p,x){if(x.clim){const c=`C${x.clim};`;feuille(`<h3>Vérifions ce code</h3><p class="pt">Appuyez sur ces trois touches. Si le climatiseur les suit toutes, c’est le bon.</p><div class="t3"><button class="k" id="v1">20 °C</button><button class="k" id="v2">26 °C</button><button class="k p" id="v3">${I('power')}Éteindre</button></div><button class="bt" id="oui">Tout fonctionne</button><button class="bt s" id="non">Non, essayer le suivant</button>`);
  let av=ETAT0;const e=s=>{pas({c:c+s+';'+av});av=s};$('#v1').onclick=()=>e(ETAT0.replace('48','40'));$('#v2').onclick=()=>e(ETAT0.replace('48','52'));$('#v3').onclick=()=>e(av.replace(/^1/,'0'));
  $('#oui').onclick=()=>{fermer();creer({cat:'clim',marque:p.m,t:{},clim:{p:x.clim[0],m:x.clim[1],f:A.fonctions(x.clim[0],x.clim[1]),etat:av}},p.m?'Clim '+p.m:'Climatiseur')};$('#non').onclick=()=>{fermer();p.i++;dessiner()};return}
 let r=x.r;if(!r){const y=(idx()[p.c]||[]).find(z=>z[0]==x.m);r=y?lireMarque(p.c,y).filter(t=>Object.values(t[1]).includes(x.code)):[]}
 r=r.slice().sort((a,b)=>score(b)-score(a));if(!r.length)return;const m=p.m||x.m;
 creer({cat:p.c,marque:m,modele:r[0][0],t:Object.assign({},r[0][1])},(p.c=='tv'?'TV':p.c=='autre'?'':CAT[p.c][0].split(',')[0])+' '+m)}
const UTILES=['vol+','vol-','muet','ch+','ch-','ok','haut','bas','menu','source','retour','accueil','1','lecture','lecpause','vitesse','osciller','minuterie','mode'];
const score=t=>UTILES.filter(k=>t[1][k]).length*20+Math.min(60,Object.keys(t[1]).length);
function creer(a,nom){demander('Donnez-lui un nom',nom.trim(),n=>{a.id=uid();a.nom=n;E.appareils.push(a);garder();pile=[{v:'accueil'}];ouvrirAp(a.id);dire('Appareil ajouté')},'Ajouter')}

/* TÉLÉCOMMANDE */
V.tele=p=>{const a=app(p.id);if(!a){pile=[{v:'accueil'}];return dessiner()}app0=a;titre(a.nom,ib('rg','settings','Réglages de l’appareil'));$('#rg').onclick=()=>reglages(a);A.volume(!!(a.t['vol+']&&a.t['vol-']));
 const vus=new Set(),t=a.t,lib=k=>esc((a.n||{})[k]||nomT(k));
 const K=(k,court)=>{vus.add(k);const i=icoT(k);return`<button class="k ${/^(on_off|on|off)$/.test(k)?'p':''}" data-k="${esc(k)}" aria-label="${lib(k)}">${i?I(i):''}${i&&court?'':i?`<small>${lib(k)}</small>`:lib(k)}</button>`},bloc=(l,cl='t3')=>{l=l.filter(k=>t[k]&&!vus.has(k));return l.length?`<div class="${cl}">${l.map(k=>K(k)).join('')}</div>`:''};
 const bascule=(k,n)=>{if(!t[k+'+']||!t[k+'-'])return'';vus.add(k+'+');vus.add(k+'-');return`<div class="bs"><button data-k="${k}+" aria-label="${n} plus">${I(k=='ch'?'chevron-up':'plus')}</button><span>${n}</span><button data-k="${k}-" aria-label="${n} moins">${I(k=='ch'?'chevron-down':'minus')}</button></div>`};
 let h=bloc(['on_off','on','off','source','muet']);
 if(t.haut&&t.bas&&t.gauche&&t.droite){const f=(k)=>{vus.add(k);return`<button data-k="${k}" aria-label="${lib(k)}">${I(icoT(k))}</button>`};h+=bloc(['menu','accueil','retour']);h+=`<div class="cr"><i></i>${f('haut')}<i></i>${f('gauche')}${t.ok?(vus.add('ok'),`<button class="ok" data-k="ok">OK</button>`):'<i></i>'}${f('droite')}<i></i>${f('bas')}<i></i></div>`}
 const bs=[['vol','Volume'],['ch','Chaîne'],['temp','Temp.'],['vitesse','Vitesse'],['lum','Lumière'],['zoom','Zoom'],['focus','Netteté'],['basses','Basses'],['aigus','Aigus'],['keyst','Trapèze']].map(x=>bascule(...x)).filter(Boolean);for(let i=0;i<bs.length;i+=3)h+=`<div class="ba">${bs.slice(i,i+3).join('')}</div>`;
 const vent=['mode','vitesse','bas_v','moyen_v','haut_v','osciller','minuterie','sommeil','turbo','eco','ioniseur','lumiere','froid','chaud','sec','auto'];if(/ventilo|clim|radiateur|purif|humid/.test(a.cat))h+=bloc(vent);
 if(a.cat=='photo')h+=bloc(['declencher','decl2s'],'t2');if(a.cat=='robot')h+=bloc(['nettoyer','base','spot']);
 if(a.cat=='lampe'){const l=Object.keys(t).filter(k=>COUL[k.replace(/^=/,'')]);if(l.length){l.forEach(k=>vus.add(k));h+=`<div class="co">${l.map(k=>`<button data-k="${k}" aria-label="${lib(k)}" style="background:${COUL[k]}"></button>`).join('')}</div>`}h+=bloc(['flash','strobe','fondu','doux'],'t4')}
 h+=bloc(['menu','accueil','retour','ok','quitter','info','guide','liste','reglages']);
 const ch=['1','2','3','4','5','6','7','8','9','0'].filter(k=>t[k]);if(ch.length>7){ch.forEach(k=>vus.add(k));h+=`<h2>Chiffres</h2><div class="t3 chf">${['1','2','3','4','5','6','7','8','9','','0'].map(k=>k&&t[k]?K(k):'<i></i>').join('')}</div>`}
 h+=bloc(['netflix','youtube','prime','disney']);
 const med=['recul','lecture','lecpause','pause','stop','avance','prec','suiv','enreg'].filter(k=>t[k]);if(med.length)h+='<h2>Lecture</h2>'+`<div class="t4">${med.map(k=>K(k,1)).join('')}</div>`;
 const cs=['rouge','vert','jaune','bleu'].filter(k=>t[k]&&!vus.has(k));if(cs.length){cs.forEach(k=>vus.add(k));h+=`<div class="co" style="grid-template-columns:repeat(${cs.length},1fr)">${cs.map(k=>`<button data-k="${k}" aria-label="${lib(k)}" style="background:${COUL[k]}"></button>`).join('')}</div>`}
 const re=Object.keys(t).filter(k=>!vus.has(k)).sort((x,y)=>(x[0]=='=')-(y[0]=='='));if(re.length)h+=`<h2>Autres touches</h2>`+bloc(re);
 vue.innerHTML=h};
function reglages(a){const l=[{t:'Renommer',i:'pencil',f:()=>demander('Nom de l’appareil',a.nom,n=>{a.nom=n;garder();dessiner()})}];
 if(a.clim)l.push({t:'Remettre à niveau',p:'Si l’appli affiche allumé alors que la clim est éteinte, ou l’inverse',i:'refresh-cw',f:()=>{const s=a.clim.etat;a.clim.etat=(s[0]=='1'?'0':'1')+s.slice(1);garder();dessiner();dire('Affichage corrigé, rien n’a été envoyé')}});
 else if(a.marque)l.push({t:'Changer de modèle',p:a.modele?'Actuel : '+a.modele:'',i:'smartphone',f:()=>modeles(a)});
 l.push({t:'Mettre en premier',i:'arrow-up',f:()=>{E.appareils.sort((x,y)=>(y==a)-(x==a));garder();dire('Placé en tête de liste')}},{t:'Chercher un autre code',i:'search',f:()=>{const x=marques(a.cat).find(m=>m.n==a.marque);aller(x?'essai':'marques',x?{c:a.cat,m:x.n,l:candidats(a.cat,x)}:{c:a.cat})}},{t:'Supprimer l’appareil',i:'x',r:1,f:()=>confirmer('Supprimer « '+a.nom+' » ?','Ses étapes dans les séquences, ses programmes et ses raccourcis de climatiseur ne marcheront plus.','Supprimer',()=>{E.appareils=E.appareils.filter(x=>x!=a);garder();pile=[{v:'accueil'}];dessiner()})});
 choisir(a.nom,l)}
function modeles(a){const y=(idx()[a.cat]||[]).find(z=>z[0]==a.marque);if(!y)return dire('Aucun autre modèle');const s=new Set(Object.values(a.t)),r=lireMarque(a.cat,y).map(t=>({t,c:Object.values(t[1]).filter(v=>s.has(v)).length})).sort((x,z)=>(z.c>0)-(x.c>0)||score(z.t)-score(x.t));
 choisir('Modèles '+a.marque,r.map(x=>({t:x.t[0],p:Object.keys(x.t[1]).length+' touches'+(x.c?', compatible avec votre appareil':''),ok:x.t[0]==a.modele,f:()=>{a.modele=x.t[0];a.t=Object.assign({},x.t[1]);garder();dessiner();dire('Modèle changé')}})))}

/* CLIMATISEUR : état = marche,mode,degrés*2,vitesse,volets V,volets H,silence,turbo,éco,lumière,filtre,nettoyage,bip,sommeil */
const degre=a=>+a.clim.etat.split(',')[2]/2;
function fct(a){const f=(a.clim.f||'16,30|13420|0134|0||').split('|'),b=f[0].split(',');return{mn:Math.max(10,+b[0]),mx:+b[1],mo:[...f[1]],vi:[...f[2]],vv:[...f[3]],vh:[...f[4]],op:[...f[5]].filter(x=>x!='b')}}
function reglerClim(a,ch){const e=a.clim.etat.split(',');for(const i in ch)e[i]=ch[i];const s=e.join(',');const envoi=e[0]=='1'||a.clim.etat[0]=='1';
 if(envoi){A.vibrer();A.envoyer(JSON.stringify({a:a.id,clim:s}),false)}else{a.clim.etat=s;garder();recharger()}}
const resume=e=>{e=e.split(',');return e[0]=='1'?`${e[2]/2} °C, ${MODE[e[1]][0].toLowerCase()}`:'Éteindre'};
V.clim=p=>{const a=app(p.id);if(!a){pile=[{v:'accueil'}];return dessiner()}app0=null;titre(a.nom,ib('rg','settings','Réglages de l’appareil'));$('#rg').onclick=()=>reglages(a);dessinerClim()};
let tDeg,degA=null;
function dessinerClim(){const p=pile[pile.length-1],a=app(p.id);if(!a)return;const f=fct(a),e=a.clim.etat.split(','),on=e[0]=='1',d=degA==null?+e[2]/2:degA,R=t=>({0:'Ventilation auto'}[t]||'Ventilation '+VIT[t].toLowerCase());const sx=[...vue.querySelectorAll('.sg')].map(x=>x.scrollLeft);
 const sg=(t,l,i,lab)=>l.length>1?`<h2>${t}</h2><div class="sg">${l.map(x=>`<button data-r="${i}:${x}" class="${e[i]==x?'on':''}">${lab(x)}</button>`).join('')}</div>`:'';
 vue.innerHTML=`<div class="ec ${on?'':'off'}"><div class="dg"><button data-d="-1" aria-label="Moins chaud">${I('minus')}</button><strong>${d}<i>°C</i></strong><button data-d="1" aria-label="Plus chaud">${I('plus')}</button></div><div class="re"><span>${on?MODE[e[1]][0]:'Éteint'}</span><span>${R(e[3])}</span>${f.op.filter(o=>e[OPT[o][2]]=='1').map(o=>`<span>${OPT[o][0]}</span>`).join('')}</div></div>
 <div class="ma"><button class="bt ${on?'s':''}" id="ma">${I('power')}${on?'Éteindre':'Allumer'}</button></div>`+
 sg('Mode',f.mo,1,x=>I(MODE[x][1])+MODE[x][0])+sg('Ventilation',f.vi,3,x=>VIT[x])+sg('Volets haut et bas',f.vv.length?['-1',...f.vv]:[],4,x=>VV[x])+sg('Volets gauche et droite',f.vh.length?['-1',...f.vh]:[],5,x=>VH[x])+
 (f.op.length?`<h2>Options</h2><div class="t3">${f.op.map(o=>`<button class="k ${e[OPT[o][2]]=='1'?'a2':''}" data-t="${OPT[o][2]}" aria-pressed="${e[OPT[o][2]]=='1'}">${I(OPT[o][1])}<small>${OPT[o][0]}</small></button>`).join('')}</div>`:'')+
 `<h2>Réglages en un geste</h2><div class="t2">${pre(a).map((x,i)=>`<button class="k" data-p="${i}">${esc(x.nom)}<small>${resume(x.e)}</small></button>`).join('')}<button class="k" id="np">${I('plus')}<small>Garder le réglage actuel</small></button></div>`+(on?'':'<p class="pt">La clim est éteinte : vos choix seront envoyés quand vous l’allumerez.</p>');
 [...vue.querySelectorAll('.sg')].forEach((x,i)=>x.scrollLeft=sx[i]||0);
 $('#ma').onclick=()=>reglerClim(a,{0:on?0:1});
 vue.querySelectorAll('[data-d]').forEach(b=>b.onclick=()=>{A.vibrer();const n=Math.min(f.mx,Math.max(f.mn,d+ +b.dataset.d));if(n==d)return dire(n==f.mx?'Maximum : '+n+' °C':'Minimum : '+n+' °C');degA=n;dessinerClim();clearTimeout(tDeg);tDeg=setTimeout(()=>{const v=degA;degA=null;reglerClim(a,{2:v*2})},380)});
 vue.querySelectorAll('[data-r]').forEach(b=>b.onclick=()=>{const[i,v]=b.dataset.r.split(':');reglerClim(a,{[i]:v})});
 vue.querySelectorAll('[data-t]').forEach(b=>b.onclick=()=>reglerClim(a,{[b.dataset.t]:e[b.dataset.t]=='1'?0:1}));
 vue.querySelectorAll('[data-p]').forEach(b=>{const x=pre(a)[b.dataset.p];let t,l;b.onclick=()=>{if(l){l=0;return}A.vibrer();A.envoyer(JSON.stringify({a:a.id,clim:x.e}),false);dire(x.nom+' : envoyé')};b.onpointerdown=()=>{l=0;t=setTimeout(()=>{l=1;const o=[{t:'Ajouter aux raccourcis',i:'star',f:()=>favori(x.nom+' '+a.nom,'clim',{a:a.id,clim:x.e})}];if(+b.dataset.p>=2)o.push({t:'Supprimer ce réglage',i:'x',r:1,f:()=>{a.pre.splice(b.dataset.p-2,1);garder();dessinerClim()}});choisir(x.nom,o)},520)};b.onpointerup=b.onpointercancel=()=>clearTimeout(t)});
 $('#np').onclick=()=>demander('Nom de ce réglage',resume('1'+e.join(',').slice(1)),n=>{(a.pre=a.pre||[]).push({nom:n,e:'1'+e.join(',').slice(1)});garder();dessinerClim()})}
function pre(a){const f=fct(a),b=(d,v,s,t)=>{const x=['1','1',d*2,f.vi.includes(v)?v:'0','-1','-1',0,0,0,0,0,0,0,0];if(s&&f.op.includes('s'))x[13]=1;if(t&&f.op.includes('t'))x[7]=1;return x.join(',')};return[{nom:'Nuit',e:b(25,f.vi.includes('1')?'1':'2',1)},{nom:'Froid rapide',e:b(Math.max(18,f.mn),f.vi.includes('5')?'5':'4',0,1)},...(a.pre||[])]}

/* SÉQUENCES */
const nomPas=p=>{if(p.nom)return p.nom;const a=app(p.a);return(a?a.nom:'Appareil supprimé')+' : '+(p.clim?resume(p.clim):'')};
V.sequences=()=>{titre('Séquences');vue.innerHTML=(E.sequences.length?`<div class="li">${E.sequences.map(s=>`<div><button class="g" data-e="${s.id}" style="text-align:left">${esc(s.nom)}<small>${s.pas.length} étape${s.pas.length>1?'s':''}</small></button><button class="ic" data-j="${s.id}" aria-label="Lancer ${esc(s.nom)}" style="color:var(--b)">${I('play')}</button></div>`).join('')}</div>`:`<div class="vi">${I('list-video')}<b>Plusieurs commandes d’un seul geste</b><p class="pt">Exemple : « Soirée film » allume la télé, choisit HDMI 1 et règle la clim à 24 °C.</p></div>`)+`<button class="bt" id="n" style="margin-top:16px">${I('plus')}Nouvelle séquence</button>`;
 $('#n').onclick=()=>{if(!E.appareils.length)return dire('Ajoutez d’abord un appareil');demander('Nom de la séquence','Soirée film',n=>{const s={id:uid(),nom:n,pas:[]};E.sequences.push(s);garder();aller('sequence',{id:s.id})},'Créer')};
 vue.querySelectorAll('[data-e]').forEach(b=>b.onclick=()=>aller('sequence',{id:b.dataset.e}));vue.querySelectorAll('[data-j]').forEach(b=>b.onclick=()=>{pas({s:b.dataset.j});dire('Séquence lancée : gardez le téléphone vers les appareils')})};
V.sequence=p=>{const s=E.sequences.find(x=>x.id==p.id);if(!s)return retour();titre(s.nom,ib('rg','ellipsis-vertical','Options'));
 vue.innerHTML=(s.pas.length?`<div class="li">${s.pas.map((x,i)=>`<button data-i="${i}"><b>${i+1}</b><span class="g">${esc(nomPas(x))}<small>puis attendre ${(x.d/1000).toLocaleString('fr')} s</small></span>${I('ellipsis-vertical')}</button>`).join('')}</div>`:'<p class="pt" style="margin:8px 4px 16px">Ajoutez les commandes dans l’ordre où elles doivent partir.</p>')+`<button class="bt s" id="aj" style="margin-top:14px">${I('plus')}Ajouter une étape</button>${s.pas.length?`<button class="bt" id="jo">${I('play')}Lancer</button>`:''}`;
 $('#aj').onclick=()=>choixPas(x=>{x.d=700;s.pas.push(x);garder();dessiner()});if(s.pas.length)$('#jo').onclick=()=>{pas({s:s.id});dire('Séquence lancée')};
 $('#rg').onclick=()=>choisir(s.nom,[{t:'Renommer',i:'pencil',f:()=>demander('Nom de la séquence',s.nom,n=>{s.nom=n;garder();dessiner()})},{t:'Ajouter aux raccourcis',i:'star',f:()=>favori(s.nom,'sequence',{s:s.id})},{t:'Supprimer',i:'x',r:1,f:()=>confirmer('Supprimer « '+s.nom+' » ?','Les programmes et raccourcis qui l’utilisent ne marcheront plus.','Supprimer',()=>{E.sequences=E.sequences.filter(x=>x!=s);garder();retour()})}]);
 vue.querySelectorAll('[data-i]').forEach(b=>b.onclick=()=>{const i=+b.dataset.i,x=s.pas[i];choisir(nomPas(x),[{t:'Attente après cette étape',p:(x.d/1000).toLocaleString('fr')+' s',i:'clock',f:()=>choisir('Attendre combien ?',[300,700,1500,3000,5000,10000,20000].map(d=>({t:(d/1000).toLocaleString('fr')+' s',ok:x.d==d,f:()=>{x.d=d;garder();dessiner()}})))},...(i?[{t:'Monter',i:'arrow-up',f:()=>{s.pas.splice(i-1,0,s.pas.splice(i,1)[0]);garder();dessiner()}}]:[]),{t:'Dupliquer',i:'plus',f:()=>{s.pas.splice(i,0,Object.assign({},x));garder();dessiner()}},{t:'Supprimer',i:'x',r:1,f:()=>{s.pas.splice(i,1);garder();dessiner()}}])})};
/* Choisir une commande : appareil puis touche */
function choixPas(f,seq){if(!E.appareils.length&&!E.sequences.length)return dire('Ajoutez d’abord un appareil');choisir('Quel appareil ?',[...(seq?E.sequences.map(s=>({t:s.nom,p:'Séquence',i:'list-video',f:()=>f({s:s.id,nom:s.nom})})):[]),...E.appareils.map(a=>({t:a.nom,i:CAT[a.cat][1],f:()=>{if(a.clim){const e=a.clim.etat;choisir(a.nom,[...pre(a).map(x=>({t:x.nom,p:resume(x.e),f:()=>f({a:a.id,clim:x.e,nom:a.nom+' : '+x.nom})})),{t:'Réglage actuel',p:resume('1'+e.slice(1)),f:()=>f({a:a.id,clim:'1'+e.slice(1),nom:a.nom+' : '+resume('1'+e.slice(1))})},{t:'Éteindre',f:()=>f({a:a.id,clim:'0'+e.slice(1),nom:a.nom+' : éteindre'})}])}else{const o=Object.keys(T);const r=k=>k[0]=='='?999:o.includes(k)?o.indexOf(k):500;choisir(a.nom,Object.keys(a.t).sort((x,y)=>r(x)-r(y)).map(k=>{const n=(a.n||{})[k]||nomT(k);return{t:n,i:icoT(k),f:()=>f({c:a.t[k],nom:a.nom+' : '+n})}}))}}}))])}

/* PROGRAMMES */
const JO=['L','M','M','J','V','S','D'],JL=['lun.','mar.','mer.','jeu.','ven.','sam.','dim.'],hh=p=>String(p.h).padStart(2,'0')+':'+String(p.m).padStart(2,'0');
const quand=p=>{const n=p.jours.reduce((a,b)=>a+b,0);return n==7?'Tous les jours':n==0?'Une seule fois':p.jours.map((x,i)=>x?JL[i]:'').filter(Boolean).join(' ')};
V.programmes=()=>{titre('Programmes');vue.innerHTML=(E.programmes.length?`<div class="li">${E.programmes.map(p=>`<div><button class="g" data-e="${p.id}" style="text-align:left"><span style="font:400 26px Titre">${hh(p)}</span><small>${esc(p.pas.nom)}<br>${quand(p)}${p.dernier?'. '+(p.erreur?'Échec':'Envoyé')+' le '+new Date(p.dernier).toLocaleString('fr',{day:'numeric',month:'short',hour:'2-digit',minute:'2-digit'}):''}</small></button><button class="sw ${p.on?'on':''}" data-s="${p.id}" role="switch" aria-checked="${!!p.on}" aria-label="Actif"></button></div>`).join('')}</div>`:`<div class="vi">${I('clock')}<b>Allumer ou éteindre à l’heure choisie</b><p class="pt">Exemple : éteindre la clim à 3 h du matin.</p></div>`)+`<button class="bt" id="n" style="margin:16px 0">${I('plus')}Nouveau programme</button><div class="av">C’est le téléphone qui envoie le signal : à l’heure prévue, il doit être allumé, dans la pièce, le haut tourné vers l’appareil.</div>`;
 $('#n').onclick=()=>choixPas(x=>{const d=new Date();edP({id:uid(),h:d.getHours(),m:d.getMinutes(),jours:[1,1,1,1,1,1,1],on:true,pas:x},1)},1);
 vue.querySelectorAll('[data-e]').forEach(b=>b.onclick=()=>edP(E.programmes.find(x=>x.id==b.dataset.e)));vue.querySelectorAll('[data-s]').forEach(b=>b.onclick=()=>{const p=E.programmes.find(x=>x.id==b.dataset.s);p.on=!p.on;garder();dessiner()})};
function edP(p,neuf){const j=p.jours.slice();feuille(`<h3>${esc(p.pas.nom)}</h3><input class="in" type="time" id="h" value="${hh(p)}"><p class="pt" id="qd"></p><div class="jr">${JO.map((x,i)=>`<button data-j="${i}" aria-label="${JL[i]}">${x}</button>`).join('')}</div><button class="bt" id="okk">Enregistrer</button>${neuf?'':'<button class="bt d" id="su">Supprimer</button>'}`);
 const f=()=>{$('#qd').textContent=quand({jours:j});document.querySelectorAll('.jr button').forEach((b,i)=>b.className=j[i]?'on':'')};f();document.querySelectorAll('.jr button').forEach((b,i)=>b.onclick=()=>{j[i]=j[i]?0:1;f()});
 $('#okk').onclick=()=>{const v=$('#h').value.split(':');if(v.length<2)return;p.h=+v[0];p.m=+v[1];p.jours=j;p.on=true;delete p.dernier;if(neuf)E.programmes.push(p);E.programmes.sort((a,b)=>a.h*60+a.m-b.h*60-b.m);garder();fermer();dessiner();dire('Programme enregistré')};if(!neuf)$('#su').onclick=()=>{E.programmes=E.programmes.filter(x=>x!=p);garder();fermer();dessiner()}}

/* IMPORT d'un fichier .ir */
let attente='ir';
function fichierLu(nom,t){if(attente=='etat'){let x;try{x=JSON.parse(t)}catch(e){}if(!x||!Array.isArray(x.appareils))return dire('Ce fichier n’est pas une sauvegarde Sunny Deck');return confirmer('Remplacer vos réglages ?','Les appareils, séquences et programmes actuels seront remplacés par ceux de la sauvegarde.','Remplacer',()=>{E=x;garder();lireE();theme();pile=[{v:'accueil'}];dessiner();dire('Sauvegarde restaurée')})}
 const r=lireIr(t),n=Object.keys(r).length;if(!n)return dire('Aucune touche reconnue dans ce fichier');choisir('Quel type d’appareil ?',Object.keys(CAT).map(c=>({t:CAT[c][0],i:CAT[c][1],f:()=>creer({cat:c,marque:'',t:r},nom.replace(/\.ir$/i,'').replace(/_/g,' ').slice(0,30))})))}
function lireIr(t){const P={NEC42:'M',Samsung32:'S',RC5:'5',RC5X:'X',RC6:'6',SIRC:'Y',SIRC15:'F',SIRC20:'V',Kaseikyo:'K',RCA:'A',Pioneer:'P'},r={},al='0123456789abcdefghijklmnopqrstuvwxyz';let c={};
 const h=s=>parseInt((s||'0').trim().split(/\s+/).reverse().join(''),16),x=n=>n.toString(16),fin=()=>{if(!c.name)return;let s;
  if(c.type=='parsed'){let a=h(c.address),b=h(c.command);if(c.protocol=='NEC'){a&=255;b&=255;s='E'+x(a|(~a&255)<<8)+','+x(b|(~b&255)<<8)}else if(c.protocol=='NECext')s='E'+x(a&65535)+','+x(b&65535);else if(P[c.protocol])s=P[c.protocol]+x(a)+','+x(b)}
  else if(c.data){let d=c.data.trim().split(/\s+/).map(z=>Math.abs(+z)).filter(z=>z>0).slice(0,999),so=0;d=d.filter(z=>(so+=z)<1.9e6);if(d.length%2==0)d.pop();if(d.length>9){const v=[];const q=d.map(z=>{let i=v.findIndex(w=>Math.abs(w-z)<=w*.12+20);if(i<0){v.push(z);i=v.length-1}return i});if(v.length<=36)s='R'+Math.round((+c.frequency||38000)/100)+','+v.join('.')+','+q.map(i=>al[i]).join('')}}
  if(s){let k=cle(c.name),n=2;while(r[k])k='='+c.name.slice(0,20)+' '+n++;r[k]=s}};
 for(const l of t.split(/\r?\n/)){if(l[0]=='#')continue;const i=l.indexOf(':');if(i<0)continue;const k=l.slice(0,i).trim().toLowerCase(),v=l.slice(i+1).trim();if(k=='name'){fin();c={name:v}}else c[k]=v}fin();return r}
function cle(n){const m=n.toLowerCase().replace(/[_ ]+/g,'_');const D={power:'on_off',on_off:'on_off',vol_up:'vol+','vol+':'vol+',vol_dn:'vol-',vol_down:'vol-','vol-':'vol-',mute:'muet',ch_next:'ch+',ch_up:'ch+','ch+':'ch+',ch_prev:'ch-',ch_down:'ch-','ch-':'ch-',up:'haut',down:'bas',left:'gauche',right:'droite',ok:'ok',enter:'ok',menu:'menu',home:'accueil',back:'retour',return:'retour',exit:'quitter',source:'source',input:'source',info:'info',guide:'guide',play:'lecture',pause:'pause',stop:'stop',play_pause:'lecpause',next:'suiv',prev:'prec',red:'rouge',green:'vert',blue:'bleu',yellow:'jaune',white:'blanc',speed:'vitesse',swing:'osciller',rotate:'osciller',timer:'minuterie',mode:'mode',sleep:'sommeil','temp+':'temp+',temp_up:'temp+','temp-':'temp-',temp_down:'temp-'};return/^\d$/.test(m)?m:D[m]||'='+n.slice(0,22)}

/* GUIDE */
const G=[['Ajouter un appareil',['Touchez le bouton + puis choisissez le type et la marque.','Visez l’appareil avec le haut du téléphone et appuyez sur le gros bouton.','S’il ne se passe rien, passez au code suivant. « Défiler seul » le fait pour vous toutes les 2 secondes.','Marque absente ? « Marque absente ou inconnue » essaie les codes les plus répandus.']],
['Il réagit, mais certaines touches ne marchent pas',['Ouvrez l’appareil, puis les réglages en haut à droite.','« Changer de modèle » montre les autres télécommandes de la marque. Celles marquées « compatible » partagent des codes avec la vôtre.']],
['Climatiseur',['Seuls les réglages connus pour votre modèle de code sont affichés.','Chaque appui envoie le réglage complet : température, mode et ventilation partent ensemble.','L’appli ne peut pas lire l’état de la clim. Si l’affichage est décalé, utilisez « Remettre à niveau » dans les réglages.','« Garder le réglage actuel » crée un bouton à vous.']],
['La clim affiche E1, E3, F1…',['C’est en général un code de panne, dont le sens change selon la marque et le modèle. Une télécommande ne peut pas le réparer.','Coupez l’appareil, cherchez le code dans sa notice et prévenez un technicien ou le responsable du lieu s’il revient.','Dans un bâtiment, la température peut aussi être limitée par une commande centrale : c’est au responsable de la changer.']],
['Raccourcis et widget',['Maintenez une touche, un réglage de clim ou ouvrez les options d’une séquence, puis « Ajouter aux raccourcis ».','Pour le widget : appui long sur l’accueil du téléphone, Widgets, Sunny Deck.','Huit raccourcis au maximum.']],
['Séquences',['Une séquence envoie plusieurs commandes à la suite.','Laissez assez d’attente après un allumage : une télé met souvent 5 à 10 secondes à répondre.']],
['Programmes',['Le téléphone envoie la commande à l’heure choisie, même écran éteint.','Il doit être allumé et viser l’appareil. Au-delà de 30 minutes de retard, rien n’est envoyé.']],
['Touches de volume',['Quand une télécommande avec réglage du son est ouverte, les boutons de volume du téléphone règlent le son de l’appareil.']],
['Importer une télécommande',['Options, puis « Importer une télécommande » : l’appli lit les fichiers .ir du format Flipper Zero.']],
['Nouveautés de la version 3',['Sunny Deck devient une télécommande universelle.','La Vigie et Log Pose sont conservés dans une branche d’archive du dépôt.']]];
V.guide=()=>{titre('Guide');const n=Object.values(idx());vue.innerHTML=G.map(g=>`<details><summary>${g[0]}${I('chevron-down')}</summary><ul>${g[1].map(x=>`<li>${x}</li>`).join('')}</ul></details>`).join('')+`<h2>À propos</h2><p class="pt" style="margin:0 4px 12px">Sunny Deck ${esc(A.version())}, par Thousand Labs Games. Aucune connexion à internet, aucune donnée envoyée. ${n.reduce((a,l)=>a+l.reduce((b,m)=>b+m[1],0),0).toLocaleString('fr')} télécommandes issues de Flipper-IRDB (CC0). Climatiseurs : bibliothèque IRremoteESP8266 (LGPL 2.1). Icônes Lucide (ISC). Police Lilita One (OFL).</p><button class="bt s" id="gh">Dépôt officiel sur GitHub</button>`;$('#gh').onclick=()=>A.ouvrir(DEPOT)};
lireE();theme();dessiner();
