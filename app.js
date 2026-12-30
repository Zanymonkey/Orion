'use strict';
const $=id=>document.getElementById(id), main=$('main'), key='orion-v1';
let db={trades:[],signals:[],journal:[]},loadedRaw;try{loadedRaw=localStorage.getItem(key);const d=JSON.parse(loadedRaw);if(d&&Array.isArray(d.trades)&&Array.isArray(d.signals)&&Array.isArray(d.journal))db=d}catch{}
const esc=x=>String(x??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const num=x=>Number(String(x).replace(',','.')), fmt=x=>Number(x).toLocaleString('fr-FR',{maximumFractionDigits:4});
const tabs=['Assistant','Radar','Analyse','Stratégies & Lab','Portefeuille & Risque','Journal','Connect'];
for(const t of tabs){const b=document.createElement('button');b.textContent=t;b.onclick=()=>show(t);$('nav').append(b)}
function field(id,label,type='text'){return '<label>'+label+'<input id="'+id+'" type="'+type+'" '+(type==='number'?'step="any"':'')+'></label>'}
function recordLocal(kind,entry,text){try{const next=PrivatePortfolio.appendRecord(localStorage,key,loadedRaw,kind,entry,{date:new Date().toISOString(),text});db=next.data;loadedRaw=next.raw;return true}catch(e){alert('Enregistrement refusé : '+e.message+'. Conservez votre saisie ; vérifiez le stockage ou rechargez après avoir sauvegardé vos données.');return false}}
function show(t){const groups=[{title:'Stratégies & Lab',views:['Stratégie','Lab'],labels:['Stratégies','Laboratoire']},{title:'Portefeuille & Risque',views:['Portefeuille','Risque'],labels:['Positions et transactions','Centre de risque']}];const g=groups.find(g=>g.title===t||g.views.includes(t));if(g&&g.title===t)t=g.views[0];main.innerHTML='<h2>'+esc(g?g.title:t)+'</h2>';if(g){const nav=document.createElement('section');nav.setAttribute('aria-label','Volets');g.views.forEach((v,i)=>{const b=document.createElement('button');b.textContent=g.labels[i];b.disabled=v===t;b.onclick=()=>show(v);nav.append(b)});main.append(nav)}
if(t==='Analyse')analysisView();
if(t==='Assistant'){main.innerHTML+='<section><p>Assistant local à règles : une seule transaction du jour, sans modèle IA. Pour une autre date, des frais ou plusieurs transactions, utilisez le Portefeuille.</p><textarea id="msg" placeholder="Aujourd’hui à 16h09 j’ai acheté 3 actions Tesla à 257 €"></textarea><button id="parse">Comprendre</button><div id="result"></div></section>';$('msg').oninput=()=>{$('result').textContent=''};$('parse').onclick=()=>{const message=$('msg').value;let tr;try{tr=PrivatePortfolio.parseAssistantTrade(message,Date.now())}catch(e){$('result').textContent='Saisie refusée : '+e.message;return}$('result').innerHTML='<pre>'+esc(JSON.stringify(tr,null,2))+'</pre><p>Vérifiez actif, compte, date et devise.</p><button id="confirm">Confirmer</button>';$('confirm').onclick=()=>{if($('msg').value!==message){$('result').textContent='Saisie modifiée : cliquez de nouveau sur Comprendre.';return}addTrade(tr)}} }
if(t==='Portefeuille'){main.innerHTML+='<section>'+field('asset','Actif / ticker / ISIN')+field('account','Compte')+'<label>Sens<select id="side"><option>achat</option><option>vente</option></select></label>'+field('qty','Quantité','number')+field('price','Prix unitaire','number')+field('currency','Devise (EUR, USD…)')+field('date','Date et heure','datetime-local')+'<button id="add">Enregistrer</button></section>'+db.trades.map(x=>'<article>'+esc(x.asset)+' · '+esc(x.side)+' · '+esc(x.qty)+' × '+esc(x.price)+' '+esc(x.currency)+'<br><small>'+esc(x.account)+' · '+esc(x.date)+'</small></article>').join('');$('add').onclick=()=>{const d=new Date($('date').value);if(!Number.isFinite(+d))return alert('Date requise');let qty,price;try{qty=PrivatePortfolio.tradeNumber($('qty').value);price=PrivatePortfolio.tradeNumber($('price').value)}catch(e){return alert('Saisie refusée : '+e.message)}addTrade({asset:$('asset').value,account:$('account').value,side:$('side').value,qty,price,currency:$('currency').value.toUpperCase(),date:d.toISOString()})}}
if(t==='Portefeuille')positionSummaryView();
if(t==='Radar'){main.innerHTML+='<p>Sources manuelles et flux publics non vérifiés.</p><section id="public-radar">Chargement du flux automatique…</section>'+ (t==='Radar'?'<section>'+field('title','Titre du signal')+field('url','URL de la source')+'<textarea id="note" placeholder="Faits, hypothèses, risques, date et invalidation"></textarea><button id="signal">Ajouter</button></section>':'')+db.signals.map(x=>'<article><h3>'+esc(x.title)+'</h3><p>'+esc(x.note)+'</p><p>'+esc(x.url)+'</p><small>'+esc(x.date)+'</small></article>').join('');if(t==='Radar')$('signal').onclick=()=>{if(!$('title').value.trim())return;if(recordLocal('signals',{title:$('title').value,url:$('url').value,note:$('note').value,date:new Date().toISOString()},'Signal ajouté'))show(t)}}
if(t==='Radar'||t==='Audit'){const radar=$('public-radar');const alerts=document.createElement('section');radar.before(alerts);loadStrategicAlerts(alerts);loadRadar(radar);}
if(t==='Stratégie'){main.innerHTML+='<section><h3>Stratégie automatique</h3>'+field('strategy-asset','Nom, ticker ou ISIN')+'<button id="strategy-auto">Analyser et préparer la stratégie</button><p>Les niveaux seront calculés à partir de données vérifiées lorsque le moteur sera disponible.</p></section><h3>Simulation manuelle (optionnelle)</h3>'; main.innerHTML+='<section><p>Simulation acheteuse, niveaux fournis par vous. Aucun objectif inventé.</p>'+field('entry','Entrée','number')+field('stop','Stop','number')+field('tp','Objectif','number')+field('capital','Capital','number')+field('risk','Budget risque (%)','number')+'<button id="calc">Calculer</button><pre id="out"></pre></section>';$('strategy-auto').onclick=()=>{const name=$('strategy-asset').value.trim();if(name){openAnalysis(name);const b=[...$('analysis-tabs').querySelectorAll('button')].find(b=>b.textContent==='Stratégie');if(b)b.click()}};$('calc').onclick=()=>{try{const result=PrivatePortfolio.manualSizing(['entry','stop','tp','capital','risk'].map(k=>$(k).value));$('out').textContent='Quantité maximale : '+result.quantity+'\nPerte théorique : '+result.loss+'\nGain théorique : '+result.gain+'\nRatio (tronqué à 4 décimales) : '+result.ratio+'\nHors frais, gaps et glissement. Toutes les valeurs doivent être dans la même devise.'}catch(e){$('out').textContent='Simulation refusée : '+e.message}}}
if(t==='Risque'){main.innerHTML+='<section><h3>Vue globale</h3><p>Valorisation, volatilité et drawdown : données de marché indisponibles.</p><h3>Expositions</h3><p>Répartition sectorielle et géographique non calculée.</p><h3>Corrélations</h3><p>Historique des cours nécessaire.</p><h3>Simulation</h3><p>Stress tests en développement.</p><h3>Alertes</h3><p>Surveillance automatique non active.</p></section>';const result=PrivatePortfolio.cashFlows(db.trades);main.innerHTML+='<p>Achats moins ventes, par devise, d’après les transactions enregistrées. Hors frais et opérations sur titres ; ni valorisation, ni prix de revient, ni exposition actuelle.</p>';if(result.invalid){main.innerHTML+='<p>'+esc(result.invalid)+' transaction(s) invalide(s) : calcul suspendu.</p>'}else if(!result.flows.length){main.innerHTML+='<p>Aucune transaction enregistrée.</p>'}else{main.innerHTML+='<pre>'+esc(result.flows.map(x=>x.currency+' : '+x.amount).join('\n'))+'</pre>'}}
if(t==='Lab'){main.innerHTML+='<section><p>Régression linéaire sur observations équidistantes, séparées par espaces ou points-virgules. Pas de prévision.</p><textarea id="series"></textarea><button id="reg">Calculer</button><pre id="out"></pre></section>';$('reg').onclick=()=>{const y=$('series').value.trim().split(/[;\s]+/).map(num),n=y.length;if(n<2||y.some(v=>!Number.isFinite(v)))return $('out').textContent='Série invalide';const mx=(n-1)/2,my=y.reduce((a,b)=>a+b,0)/n,b=y.reduce((a,v,i)=>a+(i-mx)*(v-my),0)/y.reduce((a,v,i)=>a+(i-mx)**2,0),a=my-b*mx,ss=y.reduce((z,v)=>z+(v-my)**2,0),err=y.reduce((z,v,i)=>z+(v-a-b*i)**2,0);$('out').textContent='Intercept : '+fmt(a)+'\nPente : '+fmt(b)+'\nR² : '+(ss?fmt(1-err/ss):'indéfini')}}
if(t==='Connect')backupView();
if(t==='Journal')journalView()}

function backupView(){
 const sec=document.createElement('section');
 sec.innerHTML='<p>Export local JSON non chiffré : ne pas partager publiquement. Fermez les autres onglets ORION avant une restauration. Exportez d’abord vos données actuelles. Connexions bancaires et synchronisation non disponibles.</p><button id="export">Exporter</button><label>Importer une sauvegarde JSON (remplace les données, 5 Mo maximum)<input id="import" type="file" accept=".json,application/json"></label><p id="backup-status" role="status"></p>';
 main.append(sec);
 const input=sec.querySelector('input'),status=sec.querySelector('#backup-status'),exportButton=sec.querySelector('button');
 exportButton.onclick=()=>{try{const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([JSON.stringify(db,null,2)],{type:'application/json'}));a.download='orion-private.json';a.click();setTimeout(()=>URL.revokeObjectURL(a.href),1000)}catch(e){status.textContent='Export indisponible.'}};
 let revision=0;
 input.onchange=async()=>{
  const ticket=++revision;status.textContent='Lecture locale…';
  try{
   const f=input.files[0];if(!f||f.size>PrivatePortfolio.BACKUP_MAX_BYTES)throw Error('Fichier absent ou supérieur à 5 Mo');
   const expectedRaw=localStorage.getItem(key);
   const raw=new TextDecoder('utf-8',{fatal:true}).decode(await f.arrayBuffer());
   if(ticket!==revision||!input.isConnected)return;
   const d=PrivatePortfolio.parseBackup(raw);
   if(!confirm('Remplacer les données locales par '+d.trades.length+' transaction(s), '+d.signals.length+' signal(aux) et '+d.journal.length+' événement(s) ?')){status.textContent='Restauration annulée.';return;}
   if(ticket!==revision||!input.isConnected)return;
   const restored=PrivatePortfolio.persistBackup(localStorage,key,expectedRaw,raw);
   db=restored;loadedRaw=JSON.stringify(restored);
   status.textContent='Sauvegarde restaurée localement.';
  }catch(e){if(ticket===revision&&input.isConnected)status.textContent='Restauration refusée : '+e.message;}
  finally{if(ticket===revision)input.value='';}
 };
}

function positionSummaryView(){
 const sec=document.createElement('section'),h=document.createElement('h3'),note=document.createElement('p');
 h.textContent='Positions issues du journal local';
 note.textContent='Quantités nettes déclarées, par libellé exact, compte et devise. Aucun rapprochement de ticker, valorisation, prix de revient ou ordre. Les opérations sur titres et transferts doivent être saisis séparément dans un journal cohérent.';
 sec.append(h,note);main.append(sec);
 try{
  const result=PrivatePortfolio.summarize(db.trades);
  if(result.invalid){const p=document.createElement('p');p.textContent=result.invalid+' transaction(s) invalide(s) : synthèse suspendue pour éviter un solde partiel.';sec.append(p);return;}
  if(!result.positions.length){const p=document.createElement('p');p.textContent='Aucune transaction enregistrée.';sec.append(p);return;}
  for(const x of result.positions){
   const a=document.createElement('article'),title=document.createElement('strong'),p=document.createElement('p');
   title.textContent=x.asset+' · '+(x.account===null?'Compte absent':x.account||'Compte vide')+' · '+x.currency;
   p.textContent='Quantité nette : '+x.quantity+' · '+x.transactions+' transaction(s) · '+({open:'Solde positif déclaré',closed:'Solde nul déclaré',incomplete:'Historique incomplet ou vente à découvert possible — à vérifier'}[x.status]);
   a.append(title,p);sec.append(a);
  }
 }catch(e){const p=document.createElement('p');p.textContent='Synthèse indisponible : '+e.message;sec.append(p);}
}

function validTrade(x){return PrivatePortfolio.validTrade(x)}
function addTrade(x){if(!validTrade(x))return alert('Transaction invalide');if(recordLocal('trades',x,'Transaction '+x.side+' '+x.asset))show('Portefeuille')}
show('Analyse');if('serviceWorker'in navigator)navigator.serviceWorker.register('./sw.js').catch(console.warn);
function showTpexCoverage(el,c){
  if(!c||typeof c.ok!=='boolean')return;
  const p=document.createElement('p'),a=document.createElement('a'),license=document.createElement('a');
  a.textContent='Securities and Futures Bureau (FSC, Taïwan), 2015 — Important daily information for OTC companies (jeu 18418)';
  a.href='https://data.gov.tw/en/datasets/18418';
  a.target='_blank';a.rel='noopener noreferrer';
  const edition=Number.isInteger(c.distinct_issuer_codes)&&c.distinct_issuer_codes>0&&/^\d{4}-\d{2}-\d{2}$/.test(c.edition_date)
    ?c.distinct_issuer_codes+' codes émetteurs dans l’édition du '+c.edition_date:'';
  const status=c.ok&&edition?edition:'indisponible'+(!c.ok&&edition?' · dernière édition validée : '+edition:'');
  p.append(a,document.createTextNode(' : '+status));
  license.textContent='Open Government Data License 1.0';
  license.href='https://data.gov.tw/en/license';
  license.target='_blank';license.rel='noopener noreferrer';
  p.append(document.createTextNode(' · Réutilisation selon les conditions de la '),license);
  el.append(p);
}
const radarURL='https://raw.githubusercontent.com/Zanymonkey/Orion/main/data/radar.json';
const radarCache='public-orion-radar-v1';
// Synthetic cache key only; never requested over the network.
const radarOutageKey=radarURL+'?orion-local-outage=1';
function radarUtcMillis(value){
  if(typeof value!=='string'||!/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(?:\.\d+)?(?:Z|\+00:00)$/.test(value))return NaN;
  const ms=Date.parse(value);
  return Number.isFinite(ms)&&new Date(ms).toISOString().slice(0,19)===value.slice(0,19)?ms:NaN;
}
function radarItemsValid(items,checked){
  return Array.isArray(items)&&items.length<=500&&items.every(x=>x&&
    typeof x.title==='string'&&x.title.trim().length>0&&typeof x.source==='string'&&x.source.trim().length>0&&
    typeof x.url==='string'&&(x.published==null||
      (Number.isFinite(radarUtcMillis(x.published))&&radarUtcMillis(x.published)<=checked)));
}
async function radarSnapshot(res){
  if(!res?.ok||res.redirected)throw Error('Réponse indisponible');
  const reader=res.body.getReader(),bytes=new Uint8Array(524288);
  let length=0;
  while(true){
    const {value,done}=await reader.read();
    if(done)break;
    if(length+value.length>bytes.length){await reader.cancel();throw Error('Flux trop volumineux')}
    bytes.set(value,length);length+=value.length;
  }
  const d=JSON.parse(new TextDecoder('utf-8',{fatal:true}).decode(bytes.subarray(0,length)));
  const checked=radarUtcMillis(d?.checked_at);
  if(!Number.isFinite(checked)||checked>Date.now()
      ||!d.sources||typeof d.sources!=='object'||Array.isArray(d.sources)||!Object.keys(d.sources).length
      ||!Object.values(d.sources).every(s=>s&&typeof s.ok==='boolean'&&(!s.ok||(Number.isInteger(s.entries)&&s.entries>=0)))
      ||!radarItemsValid(d.items,checked))throw Error('Flux invalide');
  for(const x of d.items){
    const u=new URL(x.url);
    if(!['http:','https:'].includes(u.protocol)||u.username||u.password)throw Error('Lien invalide');
  }
  return d;
}
async function readRadar(){
  if(globalThis.navigator?.locks?.request){
    return navigator.locks.request(radarCache,readRadarOnce);
  }
  return readRadarOnce();
}
async function readRadarOnce(){
  // Only public snapshots and a bounded local observation. Never share journal keys.
  let cache,old,failedCheckAt;
  try{
    cache=await caches.open(radarCache);
    old=await radarSnapshot(await cache.match(radarURL));
    if(!Object.values(old.sources).some(s=>s.ok))old=undefined;
  }catch{}
  try{
    const marker=await radarSnapshot(await cache.match(radarOutageKey));
    if(!Object.values(marker.sources).some(s=>s.ok))failedCheckAt=marker.checked_at;
  }catch{}
  function observation(data){
    return failedCheckAt&&(!data||Date.parse(failedCheckAt)>=Date.parse(data.checked_at))?failedCheckAt:undefined;
  }
  function unavailable(message){
    const error=Error(message);
    error.failedCheckAt=observation();
    return error;
  }
  try{
    const data=await radarSnapshot(await fetch(radarURL,{cache:'no-store',credentials:'omit',
      redirect:'error',referrerPolicy:'no-referrer',signal:AbortSignal.timeout(12000)}));
    if(old&&Date.parse(data.checked_at)<Date.parse(old.checked_at))throw Error('Collecte antérieure');
    if(!Object.values(data.sources).some(s=>s.ok)){
      if(!failedCheckAt||Date.parse(data.checked_at)>Date.parse(failedCheckAt)){
        failedCheckAt=data.checked_at;
        try{
          await cache.put(radarOutageKey,new Response(JSON.stringify({
            checked_at:failedCheckAt,sources:{observed_outage:{ok:false}},items:[]
          })));
        }catch{}
      }
      if(old)return {data:old,label:'Copie locale · toutes les sources indisponibles',failedCheckAt:observation(old)};
      throw unavailable('Aucune copie locale valide. Toutes les sources sont indisponibles.');
    }
    let saved=false;
    try{await cache.put(radarURL,new Response(JSON.stringify(data)));saved=true}catch{}
    return {data,label:saved?'Flux public':'Flux public · copie hors ligne indisponible',failedCheckAt:observation(data)};
  }catch(e){
    if(!old)throw e?.failedCheckAt?e:unavailable('Aucune copie locale valide. Réessayez avec une connexion.');
    return {data:old,label:'Copie locale · actualisation impossible ou refusée',failedCheckAt:observation(old)};
  }
}
function radarPage(items,term,page){
  const fold=value=>String(value??'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase();
  const words=fold(String(term??'').slice(0,120)).trim().split(/\s+/).filter(Boolean);
  const matches=words.length?items.filter(x=>{
    const text=fold(x.title+' '+x.source);
    return words.every(w=>text.includes(w));
  }):items;
  const pages=Math.max(1,Math.ceil(matches.length/50));
  const current=Math.max(0,Math.min(pages-1,Number.isInteger(page)?page:0));
  return {total:matches.length,pages,page:current,items:matches.slice(current*50,current*50+50)};
}
async function loadRadar(el){
  const h=document.createElement('h3'),status=document.createElement('p'),refresh=document.createElement('button'),list=document.createElement('div');
  h.textContent='Collecte automatique — informations à vérifier';
  refresh.textContent='Actualiser le radar';
  status.setAttribute('role','status');
  const controls=document.createElement('section'),search=document.createElement('input'),
    previous=document.createElement('button'),nextPage=document.createElement('button'),count=document.createElement('p');
  search.type='search';search.maxLength=120;search.autocomplete='off';
  search.setAttribute('aria-label','Filtrer les titres et sources de la copie locale');
  search.placeholder='Filtrer titre ou source (local)';
  previous.textContent='Précédent';nextPage.textContent='Suivant';
  search.disabled=previous.disabled=nextPage.disabled=true;
  count.setAttribute('role','status');
  controls.append(search,previous,nextPage,count);
  el.replaceChildren(h,status,refresh,controls,list);
  let snapshot,at=0,failedAt=0,page=0;
  function renderItems(){
    if(!snapshot)return;
    const d=snapshot.data,view=radarPage(d.items,search.value,page);
    page=view.page;search.disabled=false;
    previous.disabled=page===0;nextPage.disabled=page+1>=view.pages;
    count.textContent=view.total+' résultat(s) sur '+d.items.length+' titre(s) dans cette copie · Page '+(page+1)+' / '+view.pages+
      '. Aucun résultat ne prouve l’absence d’actualité mondiale.';
    list.replaceChildren();
    for(const [name,v] of Object.entries(d.sources)){
      const p=document.createElement('p');
      p.textContent=name+' au moment de la collecte · '+(v.ok?v.entries+' entrée(s)':'indisponible');
      list.append(p);
    }
    showTpexCoverage(list,d.tpex_coverage);
    for(const x of view.items){
      const a=document.createElement('article'),link=document.createElement('a');
      link.textContent=x.title;link.href=new URL(x.url).href;link.target='_blank';link.rel='noopener noreferrer';
      a.append(link,document.createElement('br'),document.createTextNode(x.source+' · '+(x.published||'Date inconnue')));
      list.append(a);
    }
  }
  search.oninput=()=>{page=0;renderItems()};
  previous.onclick=()=>{if(!previous.disabled){page--;renderItems()}};
  nextPage.onclick=()=>{if(!nextPage.disabled){page++;renderItems()}};
  function showAge(){
    const failure=failedAt?'Dernier contrôle en échec total du '+new Date(failedAt).toLocaleString('fr-FR'):'';
    if(!snapshot){
      if(failure)status.textContent=failure+' · aucune copie locale valide.';
      return;
    }
    const age=Date.now()-at;
    status.textContent=snapshot.label+' · Collecte du '+new Date(at).toLocaleString('fr-FR')+
      (age<0?' · Horloge incohérente':age>=10800000?' · Données périmées (3 h ou plus)':' · Collecte de moins de 3 h')+
      (failure?' · '+failure:'')+'. Les articles peuvent être plus anciens.';
  }
  async function update(){
    if(refresh.disabled)return;
    refresh.disabled=true;
    status.textContent='Actualisation…';
    try{
      const next=await readRadar(),d=next.data;
      if(next.failedCheckAt&&Date.parse(next.failedCheckAt)>=at)failedAt=Math.max(failedAt,Date.parse(next.failedCheckAt));
      if(snapshot&&Date.parse(d.checked_at)<at)throw Error('Collecte antérieure');
      snapshot=next;at=Date.parse(d.checked_at);
      if(!next.failedCheckAt&&at>failedAt)failedAt=0;
      renderItems();
    }catch(e){
      if(e?.failedCheckAt&&Date.parse(e.failedCheckAt)>=at)failedAt=Math.max(failedAt,Date.parse(e.failedCheckAt));
      if(snapshot)snapshot.label='Affichage antérieur · actualisation impossible';
      else status.textContent='Radar indisponible. Aucune copie locale valide.';
    }finally{refresh.disabled=false;showAge()}
  }
  refresh.onclick=update;
  await update();
  let nextCheck=Date.now()+300000;
  const timer=setInterval(()=>{
    if(!el.isConnected){clearInterval(timer);return}
    if(!refresh.disabled)showAge();
    if(!document.hidden&&Date.now()>=nextCheck){nextCheck=Date.now()+300000;update()}
  },60000);
}

function openAnalysis(name){show('Analyse');$('asset-search').value=name||'';if(name)$('analyze').click()}
function analysisView(){main.innerHTML+='<section><h3>Analyser un actif</h3>'+field('asset-search','Nom, ticker ou ISIN')+'<button id="analyze">Analyser</button><div id="analysis-result"></div></section>';$('analyze').onclick=()=>{const name=$('asset-search').value.trim();if(!name)return;const out=$('analysis-result');out.innerHTML='<h3>'+esc(name)+'</h3><p>Identité et cours non vérifiés — moteur automatique en développement.</p><div id="analysis-tabs"></div><article id="analysis-panel"></article>';const panels={'Synthèse':'Aucune thèse vérifiée disponible.','Fondamentaux':'Données financières non connectées.','Graphique':'Historique des cours indisponible.','Stratégie':'Zone achat, SL et TP non calculables sans données fiables.','Risques':'Liquidité, volatilité et exposition à vérifier.','Audit / Sources':'Identité, chiffres, hypothèses et calculs non vérifiés. Aucune source associée automatiquement.'};for(const [label,body] of Object.entries(panels)){const b=document.createElement('button');b.textContent=label;b.onclick=()=>$('analysis-panel').textContent=body;$('analysis-tabs').append(b)}$('analysis-panel').textContent=panels.Synthèse;const b=document.createElement('button');b.textContent='Enregistrer une transaction';b.onclick=()=>{show('Portefeuille');$('asset').value=name};out.append(b);const lookup=document.createElement('section');lookup.textContent='Recherche de correspondances…';out.append(lookup);resolveAsset(name,lookup)};const importBox=document.createElement('section');const label=document.createElement('label');label.textContent='Importer un registre privé JSON (stockage local non chiffré)';const file=document.createElement('input');file.type='file';file.accept='.json,application/json';let revision=0;file.onchange=async()=>{const ticket=++revision;try{const f=file.files[0];if(!f||f.size>PrivateRegistry.MAX_BYTES)throw Error('Fichier absent ou trop volumineux');const d=PrivateRegistry.parse(new TextDecoder('utf-8',{fatal:true}).decode(await f.arrayBuffer()));if(ticket!==revision||!file.isConnected)return;localStorage.setItem(PrivateRegistry.KEY,PrivateRegistry.serialize(d));$('analysis-result').replaceChildren();alert(d.assets.length+' identités importées localement');}catch(e){if(ticket===revision&&file.isConnected)alert(e.message)}finally{if(ticket===revision)file.value=''}};label.append(file);importBox.append(label);const forget=document.createElement('button');forget.textContent='Oublier le registre privé';forget.onclick=()=>{revision++;file.value='';try{localStorage.removeItem(PrivateRegistry.KEY);$('analysis-result').replaceChildren();alert('Registre privé oublié');}catch(e){alert(e.message)}};importBox.append(forget);main.append(importBox);priceImportView();}

function journalView(){
 const nav=document.createElement('section'),panel=document.createElement('section');nav.setAttribute('aria-label','Volets du journal');main.append(nav,panel);
 const views=['Chronologie','Décisions','Bilan','Enseignements'];
 function render(v){for(const b of nav.querySelectorAll('button'))b.disabled=b.textContent===v;
 panel.replaceChildren();const h=document.createElement('h3');h.textContent=v;panel.append(h);
 const add=(title,body,date)=>{const a=document.createElement('article'),h=document.createElement('h3'),p=document.createElement('p');h.textContent=title;p.textContent=body;a.append(h,p);if(date){const d=document.createElement('small');d.textContent=date;a.append(d)}panel.append(a)};
 if(v==='Chronologie'){const events=db.journal.slice().reverse();if(!events.length)add('Aucun événement','Les transactions et signaux enregistrés apparaîtront ici.');for(const x of events)add(x.text,'Événement enregistré localement',x.date)}
 if(v==='Décisions'){add('Historique des décisions','Les hypothèses et versions de stratégies ne sont pas encore enregistrées automatiquement.');for(const x of db.signals.slice().reverse())add(x.title,x.note,x.date)}
 if(v==='Bilan'){add('Transactions enregistrées',String(db.trades.length));add('Achats / ventes',db.trades.filter(x=>x.side==='achat').length+' / '+db.trades.filter(x=>x.side==='vente').length);add('Performance réalisée','Non calculée : rapprochement des lots, frais et devises nécessaire.')}
 if(v==='Enseignements')add('Évaluation des méthodes','Aucun résultat statistique validé. Le laboratoire devra comparer les hypothèses initiales aux résultats observés, sans modifier les archives.');
 }
 for(const v of views){const b=document.createElement('button');b.textContent=v;b.onclick=()=>render(v);nav.append(b)}render(views[0]);
}

function resolveAsset(name,el){
 PrivateRegistry.render(name,el,localStorage,wikiLookup,document);
}

async function wikiLookup(name,el){
 const url=new URL('https://www.wikidata.org/w/api.php');
 url.search=new URLSearchParams({action:'wbsearchentities',search:name,language:'fr',uselang:'fr',format:'json',origin:'*',limit:'8'});
 const res=await fetch(url,{signal:AbortSignal.timeout(10000),headers:{'Api-User-Agent':'ORION/1.0 (https://github.com/Zanymonkey/Orion)'}});
 if(!res.ok)throw Error('Wikidata HTTP '+res.status);
 const d=await res.json();el.replaceChildren();const h=document.createElement('h3');h.textContent='Wikidata — identités possibles, cotation non vérifiée';el.append(h);
 for(const x of d.search||[]){if(!/^Q[0-9]+$/.test(x.id))continue;const a=document.createElement('a');a.href='https://www.wikidata.org/wiki/'+x.id;a.target='_blank';a.rel='noopener noreferrer';a.textContent=x.label+' — '+(x.description||'Description indisponible');const p=document.createElement('p');p.append(a);el.append(p)}
 if(!d.search?.length)el.append('Aucun résultat.');
}

function priceImportView(){
 const sec=document.createElement('section');sec.innerHTML='<h3>Analyse technique locale</h3><p>Importer un JSON autorisé (15 à 20 000 séances), y compris un export privé TWSE. Aucun envoi au serveur.</p><input type="file" id="price-file" accept=".json,application/json"><article id="price-result"></article>';main.append(sec);
 const input=sec.querySelector('input'),out=sec.querySelector('article');let revision=0;
 input.onchange=async()=>{const ticket=++revision;out.textContent='Lecture locale…';try{
  const f=input.files[0];if(!f||f.size>PrivateHistory.MAX_BYTES)throw Error('Fichier invalide');
  const raw=new TextDecoder('utf-8',{fatal:true}).decode(await f.arrayBuffer());if(ticket!==revision||!input.isConnected)return;
  const now=Date.now(),today=new Date(now).toISOString().slice(0,10),d=PrivateHistory.parse(raw,today),r=PrivateHistory.calculate(d.bars),format=PrivateHistory.formatNumber;
  const lines=[d.symbol+' · '+d.currency,'Source déclarée : '+d.source,d.bars.length+' séances · Dernière séance : '+d.bars.at(-1).date,'Cours : '+format(r.close),'RSI : '+format(r.rsi),'ATR : '+format(r.atr),'MM20 / MM50 : '+format(r.sma20)+' / '+format(r.sma50),'Support / résistance (séances disponibles, hors dernière) : '+format(r.support)+' / '+format(r.resistance)];
  if(PrivateHistory.planAllowed(d,r,now))lines.push('Candidat expérimental : entrée '+format(r.close)+' · SL '+format(r.stop)+' · TP1 '+format(r.tp1)+' · TP2 '+format(r.tp2));else lines.push('Aucun plan affiché : critères techniques, fraîcheur ou ajustement non satisfaits.');
  if(d.twse)lines.push('Archive TWSE brute : consultation descriptive seulement. Séances manquantes possibles ; aucune comparabilité certifiée.');
  lines.push('Données déclarées par utilisateur, non vérifiées. Pas de validation fondamentale.');out.replaceChildren();for(const line of lines){const p=document.createElement('p');p.textContent=line;out.append(p)}
  positionReferenceView(out,d);
  const note=document.createElement('p');note.textContent='Backtest historique expérimental : 62 à 2 000 séances ajustées déclarées, hors archives TWSE brutes. Ni prévision ni ordre.';out.append(note);
  if(PrivateHistory.backtestAllowed(d)){
   const button=document.createElement('button'),report=document.createElement('article');
   button.textContent='Simuler le backtest local';out.append(button,report);
   button.onclick=()=>{try{const b=PrivateHistory.backtest(d),pct=PrivateHistory.formatPercent,risk=PrivateHistory.riskMetrics(b.equity),summary=PrivateHistory.tradeSummary(b.trades);
    const ratio=PrivateHistory.formatNumber;
    report.replaceChildren();const values=['Capital fictif : 10 000 '+d.currency+' · risque brut 1 % · frais 0,1 % par opération',
     'Fenêtre simulée : '+d.bars[60].date+' → '+d.bars.at(-1).date+' ('+b.observations+' séances)',
     'Rendement net simulé : '+pct(b.return_fraction),'Référence achat-conservation (frais inclus) : '+pct(b.benchmark_fraction),
     'Drawdown maximal : '+pct(b.max_drawdown),'Capital fictif final : '+ratio(b.equity.at(-1))+' '+d.currency,
     'Transactions closes : '+b.trades.length+' (gagnantes '+summary.wins+', perdantes '+summary.losses+', neutres '+summary.neutral+')',
     'PnL net des transactions closes : '+ratio(summary.net)+' '+d.currency,
     'Taux de réussite : '+pct(summary.winRate)+' · Facteur de profit : '+ratio(summary.profitFactor),
     risk?'Volatilité par observation : '+pct(risk.volatility)+' · Risque baissier : '+pct(risk.downside):'Indicateurs de risque indisponibles pour cette série.',
     ...(risk?['Sharpe : '+ratio(risk.sharpe)+' · Sortino : '+ratio(risk.sortino)+' (par observation, sans annualisation, taux sans risque nul)']:[]),
     'Position simulée ouverte en fin : '+(b.open_position?'oui (valorisée nette de frais estimés)':'non'),
     'Signal à la clôture précédente, entrée à l’ouverture suivante ; stop prioritaire si deux seuils touchés. Hors spread, liquidité, fiscalité et glissement. Le risque brut exclut frais et gaps. Ajustements et exhaustivité non certifiés.'];
    for(const value of values){const p=document.createElement('p');p.textContent=value;report.append(p)}
    if(b.final_trade!==null){
     const p=document.createElement('p');p.textContent=PrivateHistory.describeFinalTrade(b.final_trade,d.currency);report.append(p);
    }
    const heading=document.createElement('h4');heading.textContent='Dernières transactions simulées closes (les plus récentes d’abord)';report.append(heading);
    const journal=document.createElement('p');
    journal.textContent=b.trades.length?('Affichées : '+Math.min(10,b.trades.length)+' / '+b.trades.length):'Aucune transaction close.';
    report.append(journal);
    for(const trade of b.trades.slice(-10).reverse()){
     const p=document.createElement('p');p.textContent=PrivateHistory.describeTrade(trade,d.currency);report.append(p);
    }
   }catch(e){report.textContent=e.message}};
  }else note.textContent+=' Simulation indisponible pour ce fichier.';
 }catch(e){if(ticket===revision&&input.isConnected)out.textContent=e.message;}finally{if(ticket===revision)input.value='';}};
}

function positionReferenceView(out,d){
 const sec=document.createElement('section'),h=document.createElement('h3'),note=document.createElement('p'),button=document.createElement('button'),report=document.createElement('div');
 h.textContent='Estimation indicative des positions du journal';
 note.textContent='Uniquement si le libellé exact place:ticker et la devise concordent, avec clôture brute déclarée datant d’au plus 168 h (date UTC), hors TWSE. Confirmez que le titre, la devise et les unités de cotation correspondent réellement aux positions et que les opérations sur titres ont été prises en compte. Quantité actuelle × clôture importée : ni valorisation certifiée, ni prix de revient, ni alerte. Aucun enregistrement.';
 button.textContent='Confirmer la comparabilité et calculer localement';
 sec.append(h,note,button,report);out.append(sec);
 button.onclick=()=>{
  report.replaceChildren();
  try{
   const result=PrivatePortfolio.referenceEstimate(db.trades,d,Date.now(),true);
   const add=value=>{const p=document.createElement('p');p.textContent=value;report.append(p)};
   if(result.status!=='ok'){
    add(({incompatible:'Historique non admissible : clôture brute explicite et identité qualifiée hors TWSE requises.',stale_or_invalid:'Clôture invalide, future ou périmée.',invalid_journal:'Journal invalide : estimation suspendue.',no_eligible_position:'Aucun solde positif concordant et cohérent, sans transaction à partir de la date UTC de la clôture.',confirmation_required:'Confirmation requise.'})[result.status]||'Estimation indisponible.');return;
   }
   add('Clôture déclarée : '+result.date+' · '+result.close+' '+d.currency+' · Source déclarée : '+d.source);
   for(const p of result.positions)add(p.asset+' · '+(p.account===null?'Compte absent':p.account||'Compte vide')+' · '+p.quantity+' × '+result.close+' = '+p.referenceValue+' '+p.currency+' (indicatif)');
   if(result.excluded)add(result.excluded+' groupe(s) concordant(s) exclu(s) : solde nul, historique incomplet ou date de transaction incompatible.');
  }catch(e){report.textContent='Estimation indisponible.';}
 };
}

async function loadStrategicAlerts(el){
 const h=document.createElement('h3');h.textContent='Alertes stratégiques ORION';const status=document.createElement('p'), list=document.createElement('div'), refresh=document.createElement('button');refresh.textContent='Actualiser';el.replaceChildren(h,status,refresh,list);
 let busy=false;
 async function update(){if(busy)return;busy=true;refresh.disabled=true;status.textContent='Actualisation…';try{
 const res=await fetch('https://raw.githubusercontent.com/Zanymonkey/Orion/main/data/alerts.json?t='+Date.now(),{cache:'no-store'});if(!res.ok)throw Error('HTTP '+res.status);const d=await res.json();if(d.schema_version!==1||!Array.isArray(d.alerts))throw Error('Format invalide');
 const seen=new Set(),frag=document.createDocumentFragment();for(const x of d.alerts.slice(0,50)){if(!x||!x.id||seen.has(x.id))continue;seen.add(x.id);const a=document.createElement('article');const add=(tag,v)=>{const n=document.createElement(tag);n.textContent=v;a.append(n)};add('strong',({high:'🔴 Priorité élevée',medium:'🟠 Priorité moyenne',low:'Priorité faible'}[x.priority]||'Priorité non précisée')+(x.ticker?' · '+x.ticker:''));add('h3',x.title||'');add('small',Number.isFinite(Date.parse(x.published_at))?new Date(x.published_at).toLocaleString('fr-FR'):'Date inconnue');add('p',x.summary||'');add('p','Horizon : '+(x.horizon||'Non précisé'));add('p','Risques et vérifications : '+(x.risks||'Non précisés'));for(const src of Array.isArray(x.sources)?x.sources:[]){try{const u=new URL(src);if(u.protocol!=='https:')continue;const p=document.createElement('p'),l=document.createElement('a');l.href=u.href;l.target='_blank';l.rel='noopener noreferrer';l.textContent='Source : '+u.hostname;p.append(l);a.append(p)}catch{}}frag.append(a)}list.replaceChildren(frag);status.textContent=seen.size+' alerte(s) · Dernière publication du flux : '+(d.updated_at?new Date(d.updated_at).toLocaleString('fr-FR'):'Jamais');
 }catch(e){status.textContent='Alertes indisponibles : '+e.message+' — les éventuelles alertes précédentes restent affichées.'}finally{busy=false;refresh.disabled=false}}
 refresh.onclick=update;await update();const timer=setInterval(()=>{if(!el.isConnected){clearInterval(timer);return}if(!document.hidden)update()},300000);
}
