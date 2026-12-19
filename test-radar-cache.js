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
  let stored=null,reply=null;
  const cache={match:async()=>stored&&new Response(stored),put:async(url,res)=>{stored=await res.text()}};
  const context={AbortSignal,URL,Response,TextDecoder,caches:{open:async()=>cache},
    fetch:async()=>{if(!reply)throw Error('offline');return new Response(JSON.stringify(reply))}};
  vm.runInNewContext(code,context);
  return {read:d=>{reply=d;return context.readRadar()},cache,stored:()=>stored};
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
  const el=element(),cache={match:async()=>raw&&new Response(raw),put:async(url,res)=>{raw=await res.text()}};
  const context={AbortSignal,URL,Response,TextDecoder,caches:{open:async()=>cache},
    fetch:async()=>new Response(JSON.stringify(data)),setInterval:()=>0,
    document:{createElement:element,createTextNode:text=>({textContent:text})}};
  vm.runInNewContext(source.slice(source.indexOf('function showTpexCoverage'),source.indexOf('async function loadRadar('))
    +source.slice(source.indexOf('async function loadRadar(')).split('\n}\n')[0]+'\n}',context);
  await context.loadRadar(el);
  const [,status,refresh,list]=el.children;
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
  assert.equal((await io.read(older)).failedCheckAt,undefined);
});
test('View preserves outage observation during offline fallback until recovery',async()=>{
  function element(){return {children:[],append(...items){this.children.push(...items)},
    replaceChildren(...items){this.children=items},setAttribute(){}}}
  let raw,data={...sample(now-1000),sources:{test:{ok:false}},items:[]};
  const el=element(),cache={match:async()=>raw&&new Response(raw),put:async(url,res)=>{raw=await res.text()}};
  const context={AbortSignal,URL,Response,TextDecoder,caches:{open:async()=>cache},
    fetch:async()=>new Response(JSON.stringify(data)),setInterval:()=>0,
    document:{createElement:element,createTextNode:text=>({textContent:text})}};
  vm.runInNewContext(source.slice(source.indexOf('function showTpexCoverage'),source.indexOf('async function loadRadar('))
    +source.slice(source.indexOf('async function loadRadar(')).split('\n}\n')[0]+'\n}',context);
  await context.loadRadar(el);
  const [,status,refresh,list]=el.children;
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
  const el=element(),cache={match:async()=>raw&&new Response(raw),put:async(url,res)=>{raw=await res.text()}};
  const context={AbortSignal,URL,Response,TextDecoder,caches:{open:async()=>cache},
    fetch:async()=>new Response(JSON.stringify(data)),setInterval:()=>0,
    document:{createElement:element,createTextNode:text=>({textContent:text})}};
  vm.runInNewContext(source.slice(source.indexOf('function showTpexCoverage'),source.indexOf('async function loadRadar('))
    +source.slice(source.indexOf('async function loadRadar(')).split('\n}\n')[0]+'\n}',context);
  await context.loadRadar(el);
  const [,status,refresh,list]=el.children;
  cache.put=async()=>{throw Error('quota')};
  data=sample(now-2000);data.items[0].title='Newer synthetic article';
  await refresh.onclick();
  data={...sample(now-1000),sources:{test:{ok:false}},items:[]};
  await refresh.onclick();
  assert.match(status.textContent,/Affichage antérieur.*contrôle en échec total/);
  assert.equal(list.children[1].children[0].textContent,'Newer synthetic article');
  assert.equal(JSON.parse(raw).checked_at,new Date(now-100000).toISOString());
});
