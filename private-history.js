'use strict';
const PrivateHistory = (function historyFactory(){
 const MAX_BYTES=5000000,MAX_BARS=20000;
 const TWSE_SOURCE="TWSE / FSC, jeu 11549 (2017), https://data.gov.tw/en/datasets/11549 ; Open Government Data License v1.0, https://data.gov.tw/license ; OHLC bruts non certifiés pour les seuils ; séances disponibles uniquement.";
 const twseCodes=["XTAI:2330","XTAI:2317","XTAI:2454"];
 function text(v,n){if(typeof v!=="string"||!v.trim()||v.length>n||/[\p{Cc}]/u.test(v))throw Error("Champ texte invalide");return v.trim();}
 function validDate(v){if(typeof v!=="string"||!/^\d{4}-\d{2}-\d{2}$/.test(v)||v.startsWith("0000"))return false;const t=Date.parse(v);return Number.isFinite(t)&&new Date(t).toISOString().slice(0,10)===v;}
 function parse(raw,today){
  if(typeof raw!=="string"||raw.length>MAX_BYTES)throw Error("Fichier supérieur à 5 Mo");
  let bytes=0;for(const c of raw){const n=c.codePointAt(0);bytes+=n<128?1:n<2048?2:n<65536?3:4;if(bytes>MAX_BYTES)throw Error("Fichier supérieur à 5 Mo");}
  if(!validDate(today))throw Error("Date de référence invalide");
  const d=JSON.parse(raw.replace(/^\uFEFF/,""));
  if(!d||typeof d!=="object"||Array.isArray(d))throw Error("Format invalide");
  const symbol=text(d.symbol,100),currency=text(d.currency,3),source=text(d.source,500);
  if(!/^[A-Z]{3}$/.test(currency))throw Error("Devise invalide");
  if(twseCodes.includes(symbol.toUpperCase())&&currency!=="TWD")throw Error("Devise incompatible avec la cotation connue");
  const twse=source===TWSE_SOURCE;
  if(twse&&(!twseCodes.includes(symbol)||currency!=="TWD"||d.adjusted!==false||Object.prototype.hasOwnProperty.call(d,"price_basis")))throw Error("Métadonnées de l’archive TWSE incompatibles");
  if(d.price_basis==="raw"&&d.adjusted!==false)throw Error("Base de prix contradictoire ou incomplète");
  const adjusted=d.price_basis==null&&d.adjusted===true;
  if(!Array.isArray(d.bars)||d.bars.length<15||d.bars.length>MAX_BARS)throw Error("Entre 15 et 20 000 séances requises");
  let prev="";
  const bars=d.bars.map(x=>{
   if(!x||!validDate(x.date)||x.date>today||x.date<=prev||!["open","high","low","close"].every(k=>Number.isFinite(x[k])&&x[k]>0)||x.low>Math.min(x.open,x.close)||x.high<Math.max(x.open,x.close))throw Error("OHLC ou dates invalides");
   if(twse&&(x.date<"2017-05-23"||typeof x.csv_sha256!=="string"||!/^[0-9a-f]{64}$/.test(x.csv_sha256)||!["unknown","not_compared","unflagged_numeric"].includes(x.comparison_hint)))throw Error("Provenance ou séance de l’archive TWSE invalide");
   prev=x.date;return {date:x.date,open:x.open,high:x.high,low:x.low,close:x.close};
  });
  return {symbol,currency,source,adjusted,twse,bars};
 }
 function finite(x){if(!Number.isFinite(x))throw Error("Calcul hors plage numérique");return x;}
 function calculate(b){
  const c=b.map(x=>x.close), avg=n=>c.length>=n?finite(c.slice(-n).reduce((a,v)=>a+v,0)/n):null;
  const w=a=>a.slice(14).reduce((p,v)=>finite((p*13+v)/14),finite(a.slice(0,14).reduce((p,v)=>p+v,0)/14));
  const delta=c.slice(1).map((v,i)=>v-c[i]),atr=w(b.slice(1).map((x,i)=>Math.max(x.high-x.low,Math.abs(x.high-c[i]),Math.abs(x.low-c[i])))),g=w(delta.map(x=>Math.max(0,x))),l=w(delta.map(x=>Math.max(0,-x)));
  const close=c.at(-1),sma20=avg(20),sma50=avg(50),sma200=avg(200),support=Math.min(...b.slice(-61,-1).map(x=>x.low)),resistance=Math.max(...b.slice(-61,-1).map(x=>x.high)),stop=Math.min(support,close-2*atr);
  const candidate=b.length>=60&&atr>0&&sma20>sma50&&close>support&&close<resistance&&stop>0&&(resistance-close)/(close-stop)>=2;
  return {close,atr,rsi:g===0&&l===0?50:l===0?100:100-100/(1+g/l),sma20,sma50,sma200,support,resistance,candidate,stop:candidate?finite(stop):null,tp1:candidate?finite(close+2*(close-stop)):null,tp2:candidate?resistance:null};
 }
 function planAllowed(d,r,nowMs){const age=nowMs-Date.parse(d.bars.at(-1).date);return !!(Number.isFinite(nowMs)&&r.candidate&&d.adjusted&&!d.twse&&age>=0&&age<=7*86400000);}
 return {MAX_BYTES,TWSE_SOURCE,parse,calculate,planAllowed};
})();
if(typeof module!=='undefined'&&module.exports)module.exports=PrivateHistory;
