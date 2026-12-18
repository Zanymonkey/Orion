'use strict';
const PrivateRegistry = (function registryFactory(){
 const KEY='orion-private-assets',MAX_BYTES=5000000,MAX_ENTRIES=20000;
 function clean(v,max,optional=false){
  if(optional&&(v==null||v===''))return '';
  if(typeof v!=='string'||v.length>max||!v.trim()||/[\p{Cc}\p{Cf}]/u.test(v))throw Error('Champ du registre invalide');
  return v.trim();
 }
 function validTimestamp(value){
  // Date.parse alone silently rolls some invalid civil dates into the next month.
  // Validate calendar and offset first; preserve the declared string and precision.
  const m=/^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2}):(\d{2})(?:\.\d{1,9})?(?:Z|[+-](\d{2}):(\d{2}))$/i.exec(value);
  if(!m)return false;
  const [year,month,day,hour,minute,second]=m.slice(1,7).map(Number);
  const leap=year%4===0&&(year%100!==0||year%400===0);
  const days=[31,leap?29:28,31,30,31,30,31,31,30,31,30,31];
  if(month<1||month>12||day<1||day>days[month-1]||hour>23||minute>59||second>59)return false;
  if(m[7]!==undefined){
   const h=Number(m[7]),n=Number(m[8]);
   if(h>18||n>59||(h===18&&n!==0))return false;
  }
  return Number.isFinite(Date.parse(value));
 }
 function parse(text){
  if(typeof text!=='string'||text.length>MAX_BYTES)throw Error('Registre trop volumineux');
  let bytes=0;for(const c of text){const n=c.codePointAt(0);bytes+=n<128?1:n<2048?2:n<65536?3:4;if(bytes>MAX_BYTES)throw Error('Registre trop volumineux');}
  const raw=JSON.parse(text);
  if(!raw||!Array.isArray(raw.assets)||!raw.assets.length||raw.assets.length>MAX_ENTRIES)throw Error('Taille du registre invalide');
  const source=clean(raw.source,500,true),updated_at=clean(raw.updated_at,64,true);
  if(updated_at&&!validTimestamp(updated_at))throw Error('Date déclarée invalide');
  const unique=new Map();
  for(const row of raw.assets){
   if(!row||typeof row!=='object'||Array.isArray(row))throw Error('Identité invalide');
   const name=clean(row.name,300),ticker=clean(row.ticker,64),market=clean(row.market,100),isin=clean(row.isin,12,true);
   if(isin&&!/^[A-Z]{2}[A-Z0-9]{9}[0-9]$/.test(isin))throw Error('ISIN invalide');
   const v=row.cik;let cik='';
   if(v!=null&&v!==''){
    if(!(typeof v==='string'||(typeof v==='number'&&Number.isSafeInteger(v)))||!/^\d{1,10}$/.test(String(v))||Number(v)===0)throw Error('CIK invalide');
    cik=String(v);
   }
   const a={name,ticker,market,isin,cik};unique.set(JSON.stringify(a),a);
  }
  return {source,updated_at,assets:[...unique.values()]};
 }
 const norm=s=>s.normalize('NFKD').replace(/\p{M}+/gu,'').toLowerCase().trim(),cmp=(a,b)=>a<b?-1:a>b?1:0;
 function search(data,query){
  if(typeof query!=='string'||query.length>100)throw Error('Recherche invalide');
  let q=norm(query),market='';const at=q.indexOf(' @');
  if(at>=0){market=q.slice(at+2).trim();q=q.slice(0,at).trim();if(!market)return {entries:[],total:0};}
  if(!q)return {entries:[],total:0};
  const issuer=q.startsWith('cik='),num=q.slice(4),terms=q.split(/\s+/),matches=[];
  if(issuer&&(!/^\d{1,10}$/.test(num)||Number(num)===0))return {entries:[],total:0};
  for(const a of data.assets){
   const name=norm(a.name),ticker=norm(a.ticker),m=norm(a.market),isin=norm(a.isin);if(market&&market!==m)continue;
   let rank=-1;
   if(issuer){if(a.cik&&Number(a.cik)===Number(num))rank=0;}
   else if(q===ticker||q===isin||(!m.includes(':')&&!ticker.includes(':')&&q===m+':'+ticker))rank=0;
   else if(q===name)rank=1;
   else if(name.startsWith(q)||ticker.startsWith(q))rank=2;
   else if(name.includes(q)||isin.includes(q)||ticker.includes(q))rank=3;
   else if(terms.length>1&&terms.every(t=>name.includes(t)))rank=4;
   if(rank>=0)matches.push({a,rank});
  }
  matches.sort((x,y)=>x.rank-y.rank||cmp(norm(x.a.name),norm(y.a.name))||cmp(norm(x.a.market),norm(y.a.market))||cmp(norm(x.a.ticker),norm(y.a.ticker))||cmp(JSON.stringify(x.a),JSON.stringify(y.a)));
  return {entries:matches.slice(0,30).map(x=>x.a),total:matches.length};
 }
 function render(name,el,storage,online,doc){
  const make=(tag,text)=>{const n=doc.createElement(tag);n.textContent=text;return n;};
  el.replaceChildren(make('h3','Correspondances dans le registre'));
  try{
   const raw=storage.getItem(KEY);
   if(raw===null)el.append(make('p','Aucun registre privé chargé.'));
   else{
    const data=parse(raw),result=search(data,name);
    el.append(make('p','Source déclarée : '+(data.source||'non renseignée')+' · Date déclarée : '+(data.updated_at||'inconnue')));
    el.append(make('p',result.total+' résultat(s), '+result.entries.length+' affiché(s). Identités et cotations non vérifiées.'));
    for(const a of result.entries){
     const b=make('button',a.name+' — '+a.ticker+' ('+a.market+')');
     b.onclick=()=>{el.replaceChildren(make('p','Identité sélectionnée : '+a.name+' · '+a.ticker+' · '+a.market+'. Devise, cours et fondamentaux non vérifiés.'));
      if(a.cik){const link=make('a','Consulter les publications SEC');link.href='https://www.sec.gov/edgar/browse/?CIK='+encodeURIComponent(a.cik);link.target='_blank';link.rel='noopener noreferrer';el.append(link);}
     };el.append(b);
    }
   }
  }catch(e){el.append(make('p','Registre indisponible : '+e.message));}
  const b=make('button','Rechercher sur Wikidata (transmettre cette recherche)');
  b.onclick=async()=>{b.disabled=true;const panel=make('section','Recherche externe…');el.append(panel);try{await online(name,panel);}catch(e){panel.replaceChildren(make('p','Wikidata indisponible : '+e.message));}finally{b.disabled=true;}};el.append(b);
 }
 function serialize(data){const text=JSON.stringify(data);parse(text);return text;}
 return {KEY,MAX_BYTES,parse,serialize,search,render};
})();
if(typeof module!=='undefined'&&module.exports)module.exports=PrivateRegistry;
