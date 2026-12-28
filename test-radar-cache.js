// Run offline with node --test test-radar-cache.js (Node 20+).
const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs'),vm=require('node:vm');
const source=fs.readFileSync(__dirname+'/app.js','utf8');
const code=source.slice(source.indexOf('const radarURL='),source.indexOf('async function loadRadar('));
const now=Date.now();
function sample(ms){
  return {checked_at:new Date(ms).toISOString(),sources:{test:{ok:true,entries:1}},
    items:[{title:'Synthetic only',source:'test',url:'https://example.org/news'}]};
}
function setup(){
  let stored=null,marker=null,reply=null;
  const cache={match:async url=>{const value=url.includes('?orion-local-outage=1')?marker:stored;return value&&new Response(value)},put:async(url,res)=>{if(url.includes('?orion-local-outage=1'))marker=await res.text();else stored=await res.text()}};
  const context={AbortSignal,URL,Response,TextDecoder,caches:{open:async()=>cache},
    fetch:async()=>{if(!reply)throw Error('offline');return new Response(JSON.stringify(reply))}};
  vm.runInNewContext(code,context);
  return {read:d=>{reply=d;return context.readRadar()},cache,stored:()=>stored,marker:()=>marker};
}
test('Public snapshot available offline, no regression or poisoned fallback',async()=>{
  const io=setup();
  await assert.rejects(io.read(),/Aucune copie/);
  const good=sample(now-100000);
  assert.equal((await io.read(good)).label,'Flux public');
  for(const candidate of [null,sample(now-300000),sample(now+86400000),
      {...good,items:[{...good.items[0],url:'javascript:alert(0)'}]},
      {...good,sources:{test:{ok:false}}},{...good,checked_at:'wrong'},
      {...good,items:[] ,junk:'x'.repeat(530000)}]){
    const view=await io.read(candidate);
    assert.match(view.label,/Copie locale/);
    assert.equal(JSON.stringify(view.data),JSON.stringify(good));
    assert.equal(io.stored(),JSON.stringify(good));
  }
  assert.equal((await io.read(sample(now))).data.checked_at,new Date(now).toISOString());
});
test('Cache blocked or corrupt never prevents a live reading',async()=>{
  const io=setup();
  io.cache.match=async()=>new Response('invalid');
  io.cache.put=async()=>{throw Error('quota')};
  assert.match((await io.read(sample(now))).label,/copie hors ligne indisponible/);
  await assert.rejects(io.read(),/Aucune copie/);
});
test('Stale snapshot stays marked after network loss and live refresh',async()=>{
  function element(){
    return {children:[],append(...items){this.children.push(...items)},
      replaceChildren(...items){this.children=items},setAttribute(){}};
  }
  let raw,data=sample(now-4*3600000);
  let marker;
  const el=element(),cache={match:async url=>{const value=url.includes('?orion-local-outage=1')?marker:raw;return value&&new Response(value)},put:async(url,res)=>{if(url.includes('?orion-local-outage=1'))marker=await res.text();else raw=await res.text()}};
  const context={AbortSignal,URL,Response,TextDecoder,caches:{open:async()=>cache},
    fetch:async()=>new Response(JSON.stringify(data)),setInterval:()=>0,
    document:{createElement:element,createTextNode:text=>({textContent:text})}};
  vm.runInNewContext(source.slice(source.indexOf('function showTpexCoverage'),source.indexOf('async function loadRadar('))
    +source.slice(source.indexOf('async function loadRadar(')).split('\n}\n')[0]+'\n}',context);
  await context.loadRadar(el);
  const [,status,refresh,,list]=el.children;
  assert.match(status.textContent,/Données périmées/);
  data=null;
  await refresh.onclick();
  assert.match(status.textContent,/Copie locale.*Données périmées/);
  assert.equal(list.children[1].children[0].textContent,'Synthetic only');
  data=sample(now);
  await refresh.onclick();
  assert.match(status.textContent,/Flux public.*moins de 3 h/);
});

test('Total outage reports its check separately without replacing a usable cache',async()=>{
  const io=setup(),good=sample(now-4*3600000);
  const outage={...sample(now-1000),sources:{test:{ok:false}},items:[]};
  await assert.rejects(io.read(outage),e=>e.failedCheckAt===outage.checked_at);
  await io.read(good);
  const view=await io.read(outage);
  assert.equal(view.failedCheckAt,outage.checked_at);
  assert.equal(view.data.checked_at,good.checked_at);
  assert.equal(io.stored(),JSON.stringify(good));
  const older={...outage,checked_at:new Date(now-5*3600000).toISOString()};
  assert.equal((await io.read(older)).failedCheckAt,outage.checked_at);
});
test('View preserves outage observation during offline fallback until recovery',async()=>{
  function element(){return {children:[],append(...items){this.children.push(...items)},
    replaceChildren(...items){this.children=items},setAttribute(){}}}
  let raw,data={...sample(now-1000),sources:{test:{ok:false}},items:[]};
  let marker;
  const el=element(),cache={match:async url=>{const value=url.includes('?orion-local-outage=1')?marker:raw;return value&&new Response(value)},put:async(url,res)=>{if(url.includes('?orion-local-outage=1'))marker=await res.text();else raw=await res.text()}};
  const context={AbortSignal,URL,Response,TextDecoder,caches:{open:async()=>cache},
    fetch:async()=>new Response(JSON.stringify(data)),setInterval:()=>0,
    document:{createElement:element,createTextNode:text=>({textContent:text})}};
  vm.runInNewContext(source.slice(source.indexOf('function showTpexCoverage'),source.indexOf('async function loadRadar('))
    +source.slice(source.indexOf('async function loadRadar(')).split('\n}\n')[0]+'\n}',context);
  await context.loadRadar(el);
  const [,status,refresh,,list]=el.children;
  assert.match(status.textContent,/contrôle en échec total.*aucune copie locale valide/i);
  assert.equal(list.children.length,0);
  assert.equal(raw,undefined);
  // A usable but older bulletin may become available without proving recovery.
  data=sample(now-4*3600000);
  await refresh.onclick();
  assert.match(status.textContent,/Données périmées.*contrôle en échec total/);
  data=null;
  await refresh.onclick();
  assert.match(status.textContent,/Copie locale.*contrôle en échec total/);
  assert.equal(list.children[1].children[0].textContent,'Synthetic only');
  data=sample(now);
  await refresh.onclick();
  assert.match(status.textContent,/Flux public.*moins de 3 h/);
  assert.doesNotMatch(status.textContent,/échec total/);
});
test('Outage after a live reading with blocked storage keeps newer in-memory articles',async()=>{
  function element(){return {children:[],append(...items){this.children.push(...items)},
    replaceChildren(...items){this.children=items},setAttribute(){}}}
  let raw,data=sample(now-100000);
  let marker;
  const el=element(),cache={match:async url=>{const value=url.includes('?orion-local-outage=1')?marker:raw;return value&&new Response(value)},put:async(url,res)=>{if(url.includes('?orion-local-outage=1'))marker=await res.text();else raw=await res.text()}};
  const context={AbortSignal,URL,Response,TextDecoder,caches:{open:async()=>cache},
    fetch:async()=>new Response(JSON.stringify(data)),setInterval:()=>0,
    document:{createElement:element,createTextNode:text=>({textContent:text})}};
  vm.runInNewContext(source.slice(source.indexOf('function showTpexCoverage'),source.indexOf('async function loadRadar('))
    +source.slice(source.indexOf('async function loadRadar(')).split('\n}\n')[0]+'\n}',context);
  await context.loadRadar(el);
  const [,status,refresh,,list]=el.children;
  cache.put=async()=>{throw Error('quota')};
  data=sample(now-2000);data.items[0].title='Newer synthetic article';
  await refresh.onclick();
  data={...sample(now-1000),sources:{test:{ok:false}},items:[]};
  await refresh.onclick();
  assert.match(status.textContent,/Affichage antérieur.*contrôle en échec total/);
  assert.equal(list.children[1].children[0].textContent,'Newer synthetic article');
  assert.equal(JSON.parse(raw).checked_at,new Date(now-100000).toISOString());
});


test('A total outage persists across fresh reads, without replacing the usable snapshot',async()=>{
  const io=setup(),good=sample(now-5000),bad={...sample(now-2000),sources:{test:{ok:false}},items:[]};
  await io.read(good);await io.read(bad);
  const marker=JSON.parse(io.marker());
  assert.deepEqual(marker,{checked_at:bad.checked_at,sources:{observed_outage:{ok:false}},items:[]});
  assert.equal((await io.read()).failedCheckAt,bad.checked_at);
  assert.equal((await io.read({...bad,checked_at:new Date(now-3000).toISOString()})).failedCheckAt,bad.checked_at);
  assert.equal((await io.read(sample(now-2500))).failedCheckAt,bad.checked_at);
  assert.equal((await io.read(sample(now-1000))).failedCheckAt,undefined);
  assert.equal((await io.read()).failedCheckAt,undefined);
  assert.equal(JSON.parse(io.stored()).checked_at,new Date(now-1000).toISOString());
});
test('Outage without any usable snapshot survives loss of network; corrupted marker is ignored',async()=>{
  const io=setup(),bad={...sample(now-1000),sources:{test:{ok:false}},items:[]};
  await assert.rejects(io.read(bad),e=>e.failedCheckAt===bad.checked_at);
  await assert.rejects(io.read(),e=>e.failedCheckAt===bad.checked_at);
  assert.equal(io.stored(),null);
  const match=io.cache.match;
  io.cache.match=async url=>url.includes('?orion-local-outage=1')?new Response('invalid'):match(url);
  await assert.rejects(io.read(),e=>e.failedCheckAt===undefined);
});

/* Service worker shell: deterministic failure, scope and version isolation tests. */
const shellHtml=fs.readFileSync(__dirname+'/index.html','utf8');
const installedScripts=[...shellHtml.matchAll(/<script\s+src="([^"\s]+\.js\?v=(\d+))"/g)];
const shellVersion=Number(installedScripts[0]?.[2]);
assert.ok(Number.isSafeInteger(shellVersion)&&shellVersion>2,'versioned HTML scripts');
assert.deepEqual(installedScripts.map(m=>m[1]),['private-registry.js','private-history.js','private-portfolio.js','app.js'].map(name=>name+'?v='+shellVersion));
const shellCache='orion-v1-'+shellVersion;
const obsoleteCaches=[shellVersion-2,shellVersion-1].map(v=>'orion-v1-'+v);
function shellSetup(text=fs.readFileSync(__dirname+'/sw.js','utf8')){
 const scope='https://example.org/Orion/', handlers={}, removed=[], reads=[], fetched=[];
 const stored=new Map(), reply={status:200,body:'live'}, error={status:0,body:'error'};
 let offline=false,cacheBlocked=false,next=reply;
 const caches={
  open:async name=>{if(cacheBlocked)throw Error('cache blocked');return {match:async key=>{reads.push([name,key]);return stored.get(typeof key==='string'?new URL(key,scope).href:key.url)},addAll:async()=>{}}},
  match:async key=>stored.get(typeof key==='string'?new URL(key,scope).href:key.url),
  keys:async()=>[...obsoleteCaches,shellCache,'orion-other-app','public-orion-radar-v1','other'],
  delete:async k=>removed.push(k)
 };
 const self={registration:{scope},addEventListener:(name,fn)=>handlers[name]=fn,skipWaiting:async()=>{},clients:{claim:async()=>{}}};
 vm.runInNewContext(text,{URL,self,caches,location:{origin:new URL(scope).origin},Response:{error:()=>error},fetch:async r=>{fetched.push(r.url);if(offline)throw Error('offline');return next}});
 const request=(path,mode='same-origin',method='GET')=>{let response;handlers.fetch({request:{url:new URL(path,scope).href,mode,method},respondWith:p=>response=p});return response};
 const activate=()=>{let p;handlers.activate({waitUntil:value=>p=value});return p};
 return {scope,stored,removed,reads,fetched,reply,error,request,activate,setOffline:v=>offline=v,setBlocked:v=>cacheBlocked=v,setReply:v=>next=v};
}
test('Shell retains offline navigation on temporary hosting errors',async()=>{
 const io=shellSetup(),cached={status:200,body:'cached shell'};
 io.stored.set(io.scope+'index.html',cached);
 io.setReply({status:503});
 assert.equal(await io.request('./?view=local','navigate'),cached);
 io.setOffline(true);
 assert.equal(await io.request('index.html','navigate'),cached);
 assert.equal(io.request('../other/','navigate'),undefined);
 assert.equal(io.request('unknown','navigate'),undefined);
 assert.equal(io.request('data/radar.json'),undefined);
 assert.equal(io.request('https://raw.githubusercontent.com/example/data'),undefined);
 assert.equal(io.request('index.html','navigate','POST'),undefined);
});
test('Shell does not disguise HTTP client errors or blocked cache',async()=>{
 const io=shellSetup(),cached={status:200,body:'cached shell'};
 io.stored.set(io.scope+'index.html',cached);
 for(const status of [401,403,404,429]){
  const response={status};io.setReply(response);
  assert.equal(await io.request('./','navigate'),response);
 }
 io.setBlocked(true);io.setReply(io.reply);
 assert.equal(await io.request('./','navigate'),io.reply);
 io.setOffline(true);
 assert.equal(await io.request('./','navigate'),io.error);
});
test('Installed versioned scripts remain coherent; unknown versions go to network normally',async()=>{
 const io=shellSetup(),cached={status:200,body:'installed script'};
 for(const [,script] of installedScripts){
  io.stored.set(io.scope+script,cached);
  assert.equal(await io.request(script),cached);
 }
 assert.equal(io.fetched.length,0);
 assert.equal(io.reads.length,installedScripts.length);
 for(const [name] of io.reads)assert.equal(name,shellCache);
 assert.equal(io.request('app.js?v='+(shellVersion-1)),undefined);
 assert.equal(io.request('app.js?v='+(shellVersion+1)),undefined);
 io.setReply({status:502});
 io.stored.set(io.scope+'style.css',cached);
 assert.equal(await io.request('style.css'),cached);
});
test('Activation removes only obsolete numeric ORION shell caches',async()=>{
 const io=shellSetup();await io.activate();
 assert.equal(JSON.stringify(io.removed),JSON.stringify(obsoleteCaches));
});

test('Radar PWA filters every cached headline and paginates locally without extra fetches',async()=>{
  function element(){return {children:[],value:'',append(...items){this.children.push(...items)},
    replaceChildren(...items){this.children=items},setAttribute(){}}}
  let raw,marker,calls=0;
  const data=sample(now-100000);
  data.items=Array.from({length:500},(_,i)=>({title:i===499?'Énergie spéciale':'Title '+i,
    source:i===499?'BCE':'SEC',url:'https://example.org/news/'+i}));
  let reply=data;
  const cache={match:async url=>{const value=url.includes('?orion-local-outage=1')?marker:raw;return value&&new Response(value)},
    put:async(url,res)=>{if(url.includes('?orion-local-outage=1'))marker=await res.text();else raw=await res.text()}};
  const context={AbortSignal,URL,Response,TextDecoder,caches:{open:async()=>cache},
    fetch:async()=>{calls++;if(!reply)throw Error('offline');return new Response(JSON.stringify(reply))},
    setInterval:()=>0,document:{createElement:element,createTextNode:text=>({textContent:text})}};
  const el=element();
  vm.runInNewContext(source.slice(source.indexOf('function showTpexCoverage'),source.indexOf('async function loadRadar('))
    +source.slice(source.indexOf('async function loadRadar(')).split('\n}\n')[0]+'\n}',context);
  await context.loadRadar(el);
  const [,status,refresh,controls,list]=el.children;
  const [search,previous,next,count]=controls.children;
  assert.equal(list.children.length,51);
  assert.match(count.textContent,/500 résultat\(s\).*Page 1 \/ 10/);
  assert.equal(previous.disabled,true);
  for(let i=0;i<9;i++)next.onclick();
  assert.equal(list.children.at(-1).children[0].textContent,'Énergie spéciale');
  assert.equal(next.disabled,true);
  assert.equal(calls,1);
  search.value='ENERGIE bce';search.oninput();
  assert.match(count.textContent,/1 résultat\(s\) sur 500.*Page 1 \/ 1/);
  assert.equal(list.children[1].children[0].textContent,'Énergie spéciale');
  reply=null;await refresh.onclick();
  assert.match(status.textContent,/Copie locale/);
  assert.equal(list.children[1].children[0].textContent,'Énergie spéciale');
  search.value='absent';search.oninput();
  assert.equal(list.children.length,1);
  assert.match(count.textContent,/0 résultat\(s\)/);
  search.value='';search.oninput();
  for(let i=0;i<9;i++)next.onclick();
  reply={...data,checked_at:new Date(now).toISOString(),items:data.items.slice(0,52)};
  await refresh.onclick();
  assert.match(count.textContent,/52 résultat\(s\).*Page 2 \/ 2/);
  assert.equal(list.children.length,3);
  assert.equal(next.disabled,true);
  assert.equal(calls,3);
});

test('Radar rejects oversized item counts and invalid publication fields without poisoning the local copy',async()=>{
  const io=setup(),good=sample(now-100000);
  good.items=Array.from({length:500},(_,i)=>({title:'Synthetic '+i,source:'test',url:'https://example.org/'+i,published:null}));
  assert.equal((await io.read(good)).data.items.length,500);
  const recent=sample(now);
  for(const items of [
    [...good.items,good.items[0]],
    ...[false,0,'','2026-02-30T09:00:00Z',new Date(now+10000).toISOString(),'2026-12-28T09:00:00'].map(published=>[{...recent.items[0],published}]),
    [{...recent.items[0],title:' '}],
    [{...recent.items[0],source:' '}]
  ]){
    const view=await io.read({...recent,items});
    assert.match(view.label,/Copie locale/);
    assert.equal(view.data.items.length,500);
    assert.equal(JSON.parse(io.stored()).checked_at,good.checked_at);
  }
  const recovered={...recent,items:[{...recent.items[0],published:recent.checked_at}]};
  assert.equal((await io.read(recovered)).label,'Flux public');
  assert.equal((await io.read()).data.items[0].published,recent.checked_at);
});
