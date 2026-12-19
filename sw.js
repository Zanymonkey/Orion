// Cache only the installed application shell, never market data or private records.
const C='orion-v1-31';
const shell=['./','index.html','style.css','private-registry.js?v=31','private-history.js?v=31','private-portfolio.js?v=31','app.js?v=31','manifest.webmanifest','icon.svg'];
const scope=new URL(self.registration.scope);
const shellURLs=new Set(shell.map(path=>new URL(path,scope).href));
self.addEventListener('install',e=>e.waitUntil(caches.open(C).then(c=>c.addAll(shell)).then(()=>self.skipWaiting())));
self.addEventListener('activate',e=>e.waitUntil(caches.keys().then(ks=>Promise.all(ks.filter(k=>/^orion-v1-\d+$/.test(k)&&k!==C).map(k=>caches.delete(k)))).then(()=>self.clients.claim())));
async function shellResponse(request,url,navigate){
 const key=navigate?new URL('index.html',scope).href:url.href;
 let cached;
 try{cached=await (await caches.open(C)).match(key)}catch{}
 // An installed versioned script must match the installed shell, even during deployment.
 if(!navigate&&url.search&&cached)return cached;
 try{
  const response=await fetch(request,{cache:'no-store'});
  return response.status>=500&&response.status<=599&&cached?cached:response;
 }catch{return cached||Response.error()}
}
self.addEventListener('fetch',e=>{
 const request=e.request;
 if(request.method!=='GET')return;
 const url=new URL(request.url);
 if(url.origin!==scope.origin)return;
 const navigate=request.mode==='navigate';
 if(navigate){
  if(url.pathname!==scope.pathname&&url.pathname!==new URL('index.html',scope).pathname)return;
 }else if(!shellURLs.has(url.href))return;
 e.respondWith(shellResponse(request,url,navigate));
});
