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
  // Only absence of an explicit basis permits the legacy adjusted declaration.
  // JSON null is an explicit unknown, matching Android's JSONObject.NULL.
  const adjusted=!Object.prototype.hasOwnProperty.call(d,"price_basis")&&d.adjusted===true;
  if(!Array.isArray(d.bars)||d.bars.length<15||d.bars.length>MAX_BARS)throw Error("Entre 15 et 20 000 séances requises");
  let prev="";
  const bars=d.bars.map(x=>{
   if(!x||!validDate(x.date)||x.date>today||x.date<=prev||!["open","high","low","close"].every(k=>Number.isFinite(x[k])&&x[k]>0)||x.low>Math.min(x.open,x.close)||x.high<Math.max(x.open,x.close))throw Error("OHLC ou dates invalides");
   if(twse&&(x.date<"2017-05-23"||typeof x.csv_sha256!=="string"||!/^[0-9a-f]{64}$/.test(x.csv_sha256)||!["unknown","not_compared","unflagged_numeric"].includes(x.comparison_hint)))throw Error("Provenance ou séance de l’archive TWSE invalide");
   prev=x.date;return {date:x.date,open:x.open,high:x.high,low:x.low,close:x.close};
  });
  return {symbol,currency,source,adjusted,twse,raw:d.price_basis==="raw"&&d.adjusted===false&&!twse,bars};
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
 const MAX_BACKTEST_BARS=2000;
 function backtestAllowed(d){return d.adjusted===true&&!d.twse&&d.bars.length>=62&&d.bars.length<=MAX_BACKTEST_BARS;}
 // Historical experiment only. Signals use strictly preceding bars, as in backtest.py.
 function backtest(d){
  if(!backtestAllowed(d))throw Error("Backtest : 62 à 2 000 séances ajustées déclarées, hors archives TWSE brutes");
  const bars=d.bars,capital=10000,risk=.01,fee=.001;
  let cash=capital,position=null,peak=capital,drawdown=0;
  const trades=[],equity=[capital];
  for(let i=60;i<bars.length;i++){
   const b=bars[i];
   if(!position&&cash>0){
    const p=calculate(bars.slice(0,i));
    if(p.candidate&&p.stop<b.open&&b.open<p.tp1&&(p.tp1-b.open)/(b.open-p.stop)>=2){
     const units=Math.min(Math.floor(finite(cash*risk/(b.open-p.stop))),Math.floor(finite(cash/(b.open*(1+fee)))));
     if(!Number.isSafeInteger(units)||units<0)throw Error("Quantité hors plage numérique");
     if(units){
      const cost=finite(units*b.open*(1+fee));cash=finite(cash-cost);
      position={units,entry:b.open,stop:p.stop,target:p.tp1,cost,opened:b.date};
     }
    }
   }
   if(position){
    const p=position;
    const reason=b.open<=p.stop?'STOP_GAP':b.open>=p.target?'TARGET_GAP':b.low<=p.stop?'STOP':b.high>=p.target?'TARGET':null;
    const price=reason==='STOP_GAP'?b.open:reason==='STOP'?p.stop:reason!==null?p.target:null;
    if(price!==null){
     const proceeds=finite(p.units*price*(1-fee));cash=finite(cash+proceeds);
     trades.push({opened:p.opened,closed:b.date,pnl:finite(proceeds-p.cost),units:p.units,entry:p.entry,exit:price,reason});position=null;
    }
   }
   const value=finite(cash+(position?position.units*b.close*(1-fee):0));
   if(value<0)throw Error("Valeur du portefeuille simulé négative");
   equity.push(value);peak=Math.max(peak,value);drawdown=Math.max(drawdown,1-value/peak);
  }
  let final_trade=null;
  if(position){
   const p=position,last=bars.at(-1),net_value=finite(p.units*last.close*(1-fee));
   final_trade={opened:p.opened,marked:last.date,units:p.units,entry:p.entry,stop:p.stop,target:p.target,
    last_close:last.close,net_value,net_pnl:finite(net_value-p.cost)};
  }
  return {return_fraction:finite(equity.at(-1)/capital-1),max_drawdown:finite(drawdown),trades,
   benchmark_fraction:finite(bars.at(-1).close/bars[60].open*(1-fee)/(1+fee)-1),
   open_position:position!==null,final_trade,observations:bars.length-60,equity};
 }
 // Match Android BacktestRisk: sample deviation and downside RMS per observation,
 // zero risk-free rate, no assumption about the number of sessions per year.
 function riskMetrics(equity){
  if(!Array.isArray(equity)||equity.length<3||equity.length>MAX_BACKTEST_BARS||!equity.every(v=>Number.isFinite(v)&&v>0))return null;
  const n=equity.length-1,returns=[];
  let mean=0;
  for(let i=1;i<=n;i++){
   const r=equity[i]/equity[i-1]-1;
   if(!Number.isFinite(r))return null;
   returns.push(r);mean+=(r-mean)/i;
  }
  let volatility=0,downside=0;
  const sampleScale=Math.sqrt(n-1),downsideScale=Math.sqrt(n);
  for(const r of returns){
   volatility=Math.hypot(volatility,(r-mean)/sampleScale);
   if(r<0)downside=Math.hypot(downside,r/downsideScale);
  }
  if(!Number.isFinite(volatility)||!Number.isFinite(downside))return null;
  const ratio=d=>d!==0&&Number.isFinite(mean/d)?mean/d:null;
  return {volatility,downside,sharpe:ratio(volatility),sortino:ratio(downside)};
 }
 // Closed trades only; the final open position remains in equity, not this summary.
 function tradeSummary(trades){
  if(!Array.isArray(trades)||trades.length>MAX_BACKTEST_BARS)throw Error("Journal simulé invalide");
  let wins=0,losses=0,neutral=0,grossProfit=0,grossLoss=0;
  for(const t of trades){
   if(!t||!Number.isFinite(t.pnl))throw Error("Résultat simulé invalide");
   if(t.pnl>0){wins++;grossProfit=finite(grossProfit+t.pnl);}
   else if(t.pnl<0){losses++;grossLoss=finite(grossLoss-t.pnl);}
   else neutral++;
  }
  return {wins,losses,neutral,net:finite(grossProfit-grossLoss),
   winRate:trades.length?wins/trades.length:null,
   profitFactor:grossLoss>0&&Number.isFinite(grossProfit/grossLoss)?grossProfit/grossLoss:null};
 }
 // Display the actual simulated fills, not rounded thresholds or live orders.
 function describeTrade(trade,currency){
  const exact=v=>Number.isFinite(v)?String(v===0?0:v).replace('.',','):'indisponible';
  const labels={STOP_GAP:"Stop franchi à l’ouverture (cours d’ouverture)",TARGET_GAP:"Objectif franchi à l’ouverture (prix limité à l’objectif)",STOP:"Stop touché en séance",TARGET:"Objectif touché en séance"};
  return trade.opened+' → '+trade.closed+' : '+exact(trade.pnl)+' '+currency+' (frais inclus) · Quantité : '+exact(trade.units)+' · Entrée : '+exact(trade.entry)+' '+currency+' · Sortie : '+exact(trade.exit)+' '+currency+' · '+labels[trade.reason];
 }
 // Historical mark only, separate from the closed ledger and real positions.
 function describeFinalTrade(trade,currency){
  if(trade===null)return '';
  const exact=v=>Number.isFinite(v)?String(v===0?0:v).replace('.',','):'indisponible';
  return 'Position simulée encore ouverte · entrée le '+trade.opened+' · valorisation au '+trade.marked
   +' · Quantité : '+exact(trade.units)+' · Entrée : '+exact(trade.entry)+' '+currency
   +' · Dernière clôture importée : '+exact(trade.last_close)+' '+currency
   +' · Stop historique : '+exact(trade.stop)+' '+currency+' · Objectif historique : '+exact(trade.target)+' '+currency
   +' · Valeur estimée nette de frais : '+exact(trade.net_value)+' '+currency+' · Résultat latent simulé : '+exact(trade.net_pnl)+' '+currency
   +' · Non réalisé, exclu des trades clôturés ; aucune cotation actuelle ni instruction d’ordre.';
 }
 function formatNumber(value){
  if(!Number.isFinite(value))return "indisponible";
  const a=Math.abs(value);
  return new Intl.NumberFormat("fr-FR",{maximumFractionDigits:4,notation:a>1e6||(a>0&&a<1e-4)?"scientific":"standard"}).format(value);
 }
 function formatPercent(value){
  if(!Number.isFinite(value))return "indisponible";
  const a=Math.abs(value);
  return new Intl.NumberFormat("fr-FR",{style:"percent",maximumFractionDigits:4,notation:a>1e6||(a>0&&a<1e-6)?"scientific":"standard"}).format(value);
 }
 return {MAX_BYTES,TWSE_SOURCE,parse,calculate,planAllowed,backtestAllowed,backtest,riskMetrics,tradeSummary,describeTrade,describeFinalTrade,formatNumber,formatPercent};
})();
if(typeof module!=='undefined'&&module.exports)module.exports=PrivateHistory;
