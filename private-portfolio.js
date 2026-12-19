'use strict';
const PrivatePortfolio = (function portfolioFactory(){
 // Exact addition of the decimal representations of stored JS quantities.
 // No identity inference, currency conversion, market valuation or cost basis.
 function decimal(n){
  const [mantissa,exponent="0"]=String(n).split("e");
  const [whole,fraction=""]=mantissa.split(".");
  return {units:BigInt(whole+fraction),scale:fraction.length-Number(exponent)};
 }
 function add(a,b,sign){
  const scale=Math.max(a.scale,b.scale);
  return {units:a.units*10n**BigInt(scale-a.scale)+BigInt(sign)*b.units*10n**BigInt(scale-b.scale),scale};
 }
 function display(a){
  if(a.units===0n)return "0";
  const neg=a.units<0n,s=(neg?-a.units:a.units).toString();
  if(a.scale<=0)return (neg?"-":"")+s+"0".repeat(-a.scale);
  const t=s.padStart(a.scale+1,"0");
  return (neg?"-":"")+t.slice(0,-a.scale)+"."+t.slice(-a.scale).replace(/0+$/,"") .replace(/^$/,"0");
 }
 // Refuse silent changes to typed decimal values in the existing numeric journal.
 function tradeNumber(value){
  if(typeof value!=="string")throw Error("Nombre absent ou invalide");
  const s=value.trim().replace(",",".").toLowerCase();
  if(s.length>64||!/^(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/.test(s))throw Error("Nombre absent ou invalide");
  const exponent=Number(s.split("e")[1]||0),n=Number(s);
  if(!Number.isFinite(n)||n<=0||Math.abs(exponent)>324)throw Error("Nombre hors plage : quantité et prix strictement positifs");
  if(add(decimal(s),decimal(n),-1).units!==0n)throw Error("Précision non conservable : réduisez le nombre de décimales ou corrigez la saisie");
  return n;
 }
 // Parse a single explicit current-day transaction, never a substring.
 function parseAssistantTrade(message, now){
  if(typeof message!=="string"||message.length>1024||/[\r\n\u0000-\u0008\u000b-\u001f\u007f]/.test(message))throw Error("Phrase unique requise");
  const m=message.trim().match(/^(?:(?:aujourd[’']hui[ \t]+)?à[ \t]+(\d{1,2})[h:](\d{2})[ \t]+|aujourd[’']hui[ \t]+)?(?:j[’']ai[ \t]+)?(acheté|vendu)[ \t]+(\d+(?:[.,]\d+)?)[ \t]+(?:actions?[ \t]+|titres?[ \t]+)?(.+?)[ \t]+à[ \t]+(\d+(?:[.,]\d+)?)[ \t]*(€|EUR|USD|\$)\.?$/i);
  if(!m)throw Error("Phrase non reconnue : utilisez une transaction du jour ou le Portefeuille");
  const asset=m[5].trim();
  if(!asset||/^(?:\d+(?:[.,]\d+)?[ \t]|[.,]\d|actions?$|titres?$)/i.test(asset)||/(?:^|[ \t])(?:acheté|vendu|à)(?:[ \t]|$)/i.test(asset)||/[ \t]et[ \t]+\d+(?:[.,]\d+)?[ \t]/i.test(asset))throw Error("Actif ou quantité ambiguë : utilisez le Portefeuille");
  if(typeof now!=="number"||!Number.isFinite(now))throw Error("Horloge indisponible");
  const d=new Date(now);
  if(!Number.isFinite(+d))throw Error("Horloge indisponible");
  if(m[1]!==undefined){
   const h=Number(m[1]),min=Number(m[2]),day=d.getDate();
   if(h>23||min>59)throw Error("Heure invalide");
   d.setHours(h,min,0,0);
   if(d.getDate()!==day||d.getHours()!==h||d.getMinutes()!==min)throw Error("Heure locale inexistante");
  }
  return {asset,side:m[3].toLowerCase()==="acheté"?"achat":"vente",qty:tradeNumber(m[4]),price:tradeNumber(m[6]),currency:m[7]==="€"?"EUR":m[7]==="$"?"USD":m[7].toUpperCase(),date:d.toISOString(),account:"non précisé"};
 }
 // Manual long-only sizing with exact decimal input, no implied market recommendation.
 function manualSizing(values){
  if(!Array.isArray(values)||values.length!==5)throw Error("Cinq paramètres requis");
  const parts=values.map(v=>{
   if(typeof v!=="string")throw Error("Paramètre absent ou invalide");
   const s=v.trim().replace(",",".").toLowerCase();
   if(s.length>64||!/^(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/.test(s))throw Error("Paramètre absent ou invalide");
   const exponent=Number(s.split("e")[1]||0),n=Number(s);
   if(!Number.isFinite(n)||Math.abs(exponent)>324||(n===0&&/[1-9]/.test(s.split("e")[0])))throw Error("Paramètre hors plage numérique");
   return decimal(s);
  });
  const scale=Math.max(0,...parts.map(x=>x.scale)),base=10n**BigInt(scale);
  const [e,s,p,c,r]=parts.map(x=>x.units*10n**BigInt(scale-x.scale));
  if(!(e>s&&s>=0n&&p>e&&c>0n&&r>0n&&r<=100n*base))throw Error("Paramètres invalides");
  const loss=e-s,gain=p-e,byCapital=c/e,byRisk=c*r/(loss*100n*base);
  const q=byCapital<byRisk?byCapital:byRisk;
  if(q>BigInt(Number.MAX_SAFE_INTEGER))throw Error("Quantité hors plage numérique");
  const amount=units=>display({units,scale});
  return {quantity:q.toString(),loss:amount(q*loss),gain:amount(q*gain),ratio:display({units:gain*10000n/loss,scale:4})};
 }
 // Historical purchases minus sales, exact arithmetic on the stored decimal values.
 // This is not a valuation, a cost basis, or a realized profit calculation.
 function cashFlows(trades){
  if(!Array.isArray(trades))throw Error("Journal invalide");
  const totals=new Map();let invalid=0;
  for(const x of trades){
   if(!validTrade(x)){invalid++;continue;}
   const q=decimal(x.qty),price=decimal(x.price);
   const product={units:q.units*price.units,scale:q.scale+price.scale};
   totals.set(x.currency,add(totals.get(x.currency)||{units:0n,scale:0},product,x.side==="achat"?1:-1));
  }
  if(invalid)return {invalid,flows:[]};
  return {invalid,flows:[...totals].sort(([a],[b])=>a<b?-1:a>b?1:0).map(([currency,value])=>({currency,amount:display(value)}))};
 }
 function summarize(trades){
  if(!Array.isArray(trades))throw Error("Journal invalide");
  const groups=new Map();let invalid=0;
  for(const x of trades){
   if(!validTrade(x)){invalid++;continue;}
   const account=x.account??null,key=JSON.stringify([x.asset,account,x.currency]);
   if(!groups.has(key))groups.set(key,{asset:x.asset,account,currency:x.currency,events:[]});
   groups.get(key).events.push(x);
  }
  // An invalid record could belong to any position. Do not present partial quantities.
  if(invalid)return {invalid,positions:[]};
  const positions=[];
  for(const g of groups.values()){
   const ordered=g.events.slice().sort((a,b)=>Date.parse(a.date)-Date.parse(b.date));
   let net={units:0n,scale:0},oversold=false;
   // Same timestamp has no reliable ordering. Flag only the net at that timestamp.
   for(let i=0;i<ordered.length;){
    const time=Date.parse(ordered[i].date);
    do{const x=ordered[i++];net=add(net,decimal(x.qty),x.side==="achat"?1:-1);}while(i<ordered.length&&Date.parse(ordered[i].date)===time);
    if(net.units<0n)oversold=true;
   }
   positions.push({asset:g.asset,account:g.account,currency:g.currency,quantity:display(net),status:oversold?"incomplete":net.units===0n?"closed":"open",transactions:g.events.length});
  }
  return {invalid,positions};
 }
 // Explicit, ephemeral reference estimate, never a mark, P/L or threshold observation.
 function referenceEstimate(trades,d,now,confirmed){
  if(confirmed!==true)return {status:"confirmation_required",positions:[]};
  // A declared raw basis is necessary, not proof. Exclude all XTAI, even if a different source is declared.
  if(!d||d.raw!==true||d.adjusted!==false||d.twse!==false||typeof d.symbol!=="string"||! /^[A-Z0-9]{4}:[A-Z0-9][A-Z0-9._-]{0,31}$/.test(d.symbol)||d.symbol.startsWith("XTAI:")||! /^[A-Z]{3}$/.test(d.currency)||!Array.isArray(d.bars))return {status:"incompatible",positions:[]};
  const b=d.bars.at(-1),cutoff=Date.parse(b?.date);
  if(!b||typeof b.date!=="string"||! /^\d{4}-\d{2}-\d{2}$/.test(b.date)||!Number.isFinite(cutoff)||new Date(cutoff).toISOString().slice(0,10)!==b.date||!Number.isFinite(b.close)||b.close<=0||!Number.isFinite(now)||now<cutoff||now-cutoff>7*86400000)return {status:"stale_or_invalid",positions:[]};
  const summary=summarize(trades);
  if(summary.invalid)return {status:"invalid_journal",positions:[]};
  const positions=[],blocked=new Set();
  for(const x of trades){
   if(x.asset!==d.symbol||x.currency!==d.currency)continue;
   const time=Date.parse(x.date),iso=new Date(time).toISOString();
   if((iso!==x.date&&iso.replace(/\.000Z$/,"Z")!==x.date)||time>=cutoff)blocked.add(JSON.stringify([x.asset,x.account??null,x.currency]));
  }
  let excluded=0;
  for(const p of summary.positions){
   if(p.asset!==d.symbol||p.currency!==d.currency)continue;
   // Do not apply a close to a quantity that changed during or after that UTC date.
   if(p.status!=="open"||blocked.has(JSON.stringify([p.asset,p.account,p.currency]))){excluded++;continue;}
   const qty=decimal(p.quantity),price=decimal(b.close);
   positions.push({...p,referenceValue:display({units:qty.units*price.units,scale:qty.scale+price.scale})});
  }
  return {status:positions.length?"ok":"no_eligible_position",positions,excluded,date:b.date,close:String(b.close)};
 }
 // Local backup restore: validate before confirmation, persist before changing UI state.
 const BACKUP_MAX_BYTES=5000000;
 const record=x=>x!==null&&typeof x==="object"&&!Array.isArray(x);
 function validTrade(x){
  return record(x)&&typeof x.asset==="string"&&!!x.asset.trim()&&typeof x.currency==="string"&&/^[A-Z]{3}$/.test(x.currency)&&["achat","vente"].includes(x.side)&&Number.isFinite(x.qty)&&x.qty>0&&Number.isFinite(x.price)&&x.price>0&&typeof x.date==="string"&&Number.isFinite(Date.parse(x.date))&&(x.account==null||typeof x.account==="string");
 }
 function parseBackup(raw){
  if(typeof raw!=="string"||raw.length>BACKUP_MAX_BYTES)throw Error("Sauvegarde supérieure à 5 Mo");
  let bytes=0;for(const c of raw){const n=c.codePointAt(0);bytes+=n<128?1:n<2048?2:n<65536?3:4;if(bytes>BACKUP_MAX_BYTES)throw Error("Sauvegarde supérieure à 5 Mo");}
  const d=JSON.parse(raw.replace(/^\uFEFF/,""));
  const optionalText=(x,k)=>x[k]==null||typeof x[k]==="string";
  if(!record(d)||!Array.isArray(d.trades)||!Array.isArray(d.signals)||!Array.isArray(d.journal)||
     !d.trades.every(validTrade)||
     !d.signals.every(x=>record(x)&&typeof x.title==="string"&&typeof x.note==="string"&&optionalText(x,"url")&&optionalText(x,"date"))||
     !d.journal.every(x=>record(x)&&typeof x.text==="string"&&optionalText(x,"date")))throw Error("Sauvegarde invalide : journal, transactions ou signaux incompatibles");
  return d;
 }
 function persistBackup(storage,key,expectedRaw,raw){
  // Revalidate the exact confirmed text. No write when validation or serialization fails.
  const d=parseBackup(raw),encoded=JSON.stringify(d);
  if(storage.getItem(key)!==expectedRaw)throw Error("Données locales modifiées pendant la lecture : recommencez");
  storage.setItem(key,encoded);
  return d;
 }
 // Append one record and its audit event together, without mutating the displayed state.
 function appendRecord(storage,key,expectedRaw,kind,entry,event){
  if(expectedRaw!==null&&typeof expectedRaw!=="string")throw Error("Stockage initial indisponible");
  if(kind!=="trades"&&kind!=="signals")throw Error("Type d’enregistrement invalide");
  if(storage.getItem(key)!==expectedRaw)throw Error("Données locales modifiées : rechargez la page");
  const d=expectedRaw===null?{trades:[],signals:[],journal:[]}:parseBackup(expectedRaw);
  d[kind].push(entry);d.journal.push(event);
  const raw=JSON.stringify(d),data=parseBackup(raw);
  if(storage.getItem(key)!==expectedRaw)throw Error("Données locales modifiées : rechargez la page");
  storage.setItem(key,raw);
  return {data,raw};
 }
 return {tradeNumber,parseAssistantTrade,manualSizing,cashFlows,summarize,referenceEstimate,validTrade,parseBackup,persistBackup,appendRecord,BACKUP_MAX_BYTES};
})();
if(typeof module!=='undefined'&&module.exports)module.exports=PrivatePortfolio;
