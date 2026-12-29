'use strict';
const H=require('./private-history.js');
let count=0;
function check(v,label){if(!v)throw Error(label);count++;}
function close(a,b,label){check(Math.abs(a-b)<=1e-9*Math.max(1,Math.abs(b)),label+': '+a+' vs '+b);}
const day=i=>new Date(Date.UTC(2025,0,1+i)).toISOString().slice(0,10);
const flat=Array.from({length:100},(_,i)=>({date:day(i),open:100,high:101,low:99,close:100}));
function scenario(){const b=flat.slice(0,62).map(x=>({...x}));for(let i=0;i<60;i++){const c=100+i*.1;Object.assign(b[i],{open:c,high:c+1,low:c-1,close:c});}b[0].high=150;return b;}
function data(b,extra={}){return H.parse(JSON.stringify({symbol:'XTEST:DEMO',currency:'EUR',source:'Synthetic',adjusted:true,bars:b,...extra}),'2026-12-18');}
const r=H.backtest(data(flat));check(r.final_trade===null&&H.describeFinalTrade(r.final_trade,'EUR')==='','no phantom mark');check(r.trades.length===0,'flat trades');close(r.return_fraction,0,'flat return');close(r.max_drawdown,0,'flat drawdown');check(r.benchmark_fraction<0,'benchmark fees');
const s=scenario();Object.assign(s[60],{open:105.9,high:125,low:98,close:110});Object.assign(s[61],{open:110,high:111,low:109,close:110});
const stop=H.backtest(data(s));check(stop.trades.length===1&&stop.trades[0].pnl<0&&stop.max_drawdown>0,'stop first');check(stop.trades[0].opened===day(60)&&stop.trades[0].closed===day(60),'next-day entry');
for(const [first,last,reason,label] of [
 [[105.9,125,98,110],[110,111,109,110],'STOP','Stop touché en séance'],
 [[105.9,125,105,120],[120,121,119,120],'TARGET','Objectif touché en séance'],
 [[105.9,107,104,106],[90,92,89,91],'STOP_GAP','Stop franchi à l’ouverture'],
 [[105.9,107,104,106],[130,131,129,130],'TARGET_GAP','Objectif franchi à l’ouverture'],
 [[105.9,107,104,106],[106,107,105,106],null,null]
]){
 const bars=scenario();
 for(const [i,v] of [[60,first],[61,last]])Object.assign(bars[i],{open:v[0],high:v[1],low:v[2],close:v[3]});
 const result=H.backtest(data(bars));
 const mark=result.final_trade;
 check((mark!==null)===result.open_position,'open mark agrees with simulation');
 if(reason===null||reason==='STOP'){
  const reentered=reason==='STOP';
  check(mark!==null&&mark.units===(reentered?9:14)&&mark.opened===day(reentered?61:60)&&mark.marked===day(61),'mark dates and units');
  const plan=H.calculate(bars.slice(0,60));
  check(mark.entry===(reentered?last[0]:first[0])&&mark.last_close===last[3]&&mark.stop===(reentered?99:plan.stop)&&mark.target===(reentered?132:plan.tp1),'mark historical execution');
  close(mark.net_value,mark.units*last[3]*(1-.001),'mark value');
  close(mark.net_pnl,mark.net_value-mark.units*mark.entry*(1+.001),'mark latent PnL');
  close(result.equity.at(-1),10000+result.trades.reduce((a,t)=>a+t.pnl,0)+mark.net_pnl,'equity reconciliation');
  const description=H.describeFinalTrade(mark,'EUR');
  check(description.includes('Non réalisé')&&description.includes('aucune cotation actuelle')&&description.includes(day(61)),'mark non-realized and dated');
 }else check(mark===null,'closed-only fixture');
 if(reason===null){check(result.open_position&&result.trades.length===0,'open position not in closed ledger');continue;}
 check(result.trades.length===1,'one closed execution '+reason);
 const t=result.trades[0],plan=H.calculate(bars.slice(0,60));
 const exit=reason==='STOP_GAP'?last[0]:reason==='STOP'?plan.stop:plan.tp1;
 check(t.reason===reason&&t.units===14&&t.entry===first[0]&&t.exit===exit,'actual execution '+reason);
 close(t.pnl,14*exit*(1-.001)-14*first[0]*(1+.001),'net execution '+reason);
 const ledger=H.describeTrade(t,'EUR');
 check(ledger.includes(label)&&ledger.includes('Quantité : 14')&&ledger.includes('Entrée : 105,9 EUR')&&ledger.includes('Sortie : '+String(exit).replace('.',',')+' EUR')&&ledger.includes('frais inclus'),'ledger '+reason);
}
const g=scenario();Object.assign(g[60],{open:104,high:105,low:98,close:100});Object.assign(g[61],{open:200,high:201,low:199,close:200});
close(H.backtest(data(g)).trades[0].pnl,-104.06,'gross risk excludes fees');
for(const d of [data(flat,{adjusted:false}),data(flat.slice(0,61)),{...data(flat),twse:true},{...data(flat),bars:Array(2001).fill(flat[0])}]){
 check(!H.backtestAllowed(d),'blocked input');let failed=false;try{H.backtest(d)}catch{failed=true}check(failed,'engine rejects blocked input');
}
for(const price_basis of [null,false,0,[],{},'other']){
 const unknown=data(flat,{price_basis});check(!H.backtestAllowed(unknown),'explicit unknown basis blocks simulation');
 let failed=false;try{H.backtest(unknown)}catch{failed=true}check(failed,'engine rejects explicit unknown basis');
}
const tiny=data(g.map(b=>({...b,open:b.open*1e-20,high:b.high*1e-20,low:b.low*1e-20,close:b.close*1e-20})));
check(H.calculate(tiny.bars.slice(0,60)).candidate,'tiny fixture candidate');
let quantityRejected=false;try{H.backtest(tiny)}catch(e){quantityRejected=e.message.includes('Quantité hors plage numérique')}
check(quantityRejected,'inexact simulated whole-unit quantity refused');
const flatRisk=H.riskMetrics(r.equity);
check(flatRisk.volatility===0&&flatRisk.downside===0&&flatRisk.sharpe===null&&flatRisk.sortino===null,'flat risk ratios undefined');
const mixed=H.riskMetrics([100,110,99]);
close(mixed.volatility,Math.sqrt(.02),'sample volatility');close(mixed.downside,Math.sqrt(.005),'downside RMS');
close(mixed.sharpe,0,'zero mean sharpe');close(mixed.sortino,0,'zero mean sortino');
const large=H.riskMetrics([1,1e200,1]);close(large.volatility/1e200,1/Math.sqrt(2),'large finite deviation');
close(large.downside,1/Math.sqrt(2),'large path downside');close(large.sharpe,1/Math.sqrt(2),'large path sharpe');
const maximum=H.riskMetrics([1,Number.MAX_VALUE,1]);close(maximum.volatility/Number.MAX_VALUE,1/Math.sqrt(2),'maximum finite deviation');
for(const bad of [null,[],[1,2],[1,0,2],[1,NaN,2],[1,Infinity,2],[Number.MIN_VALUE,Number.MAX_VALUE,1],Array(2001).fill(1)])
 check(H.riskMetrics(bad)===null,'invalid equity refused');
check(H.riskMetrics(stop.equity)!==null,'risk of actual synthetic stop simulation');
check(H.formatNumber(0)==='0','zero number');
check(H.formatNumber(12.34567)==='12,3457','ordinary number rounding');
check(H.formatNumber(0.0001)==='0,0001','number threshold');
check(H.formatNumber(1e-20)!==H.formatNumber(0),'tiny positive price not displayed as zero');
check(H.formatNumber(-1e-20).startsWith('-')&&H.formatNumber(-1e-20)!=='-0','tiny negative sign');
check(H.formatNumber(Number.MIN_VALUE)!=='0','subnormal number');
check(!/∞|Infinity/.test(H.formatNumber(Number.MAX_VALUE)),'largest finite number');
check([null,undefined,NaN,Infinity,-Infinity,'0.1'].every(v=>H.formatNumber(v)==='indisponible'),'invalid number unavailable');
check(H.formatNumber(H.calculate(tiny.bars.slice(0,60)).close)!==H.formatNumber(0),'real technical calculation display');
check(H.formatPercent(Infinity)==='indisponible','nonfinite percent');
check(!/[∞]|Infinity/.test(H.formatPercent(Number.MAX_VALUE)),'largest finite percentage');
check(H.formatPercent(1e-10)!==H.formatPercent(0),'tiny nonzero percentage not rounded to zero');
check(H.formatPercent(-1e-10).startsWith('-'),'negative tiny percentage sign');
const emptySummary=H.tradeSummary([]);
check(emptySummary.wins===0&&emptySummary.losses===0&&emptySummary.neutral===0&&emptySummary.net===0&&emptySummary.winRate===null&&emptySummary.profitFactor===null,'empty trade summary');
const summary=H.tradeSummary([{pnl:12},{pnl:-4},{pnl:0},{pnl:8}]);
check(summary.wins===2&&summary.losses===1&&summary.neutral===1,'mixed trade counts');
close(summary.net,16,'mixed net');close(summary.winRate,.5,'win rate includes neutral');close(summary.profitFactor,5,'profit factor');
const onlyWin=H.tradeSummary([{pnl:10}]);check(onlyWin.profitFactor===null&&onlyWin.winRate===1,'no losses undefined factor');
const onlyLoss=H.tradeSummary([{pnl:-5}]);check(onlyLoss.profitFactor===0&&onlyLoss.winRate===0,'no wins zero factor');
const neutral=H.tradeSummary([{pnl:0}]);check(neutral.profitFactor===null&&neutral.winRate===0,'neutral');
close(H.tradeSummary(stop.trades).net,stop.trades[0].pnl,'actual stop trade summary');
check(H.tradeSummary([{pnl:Number.MAX_VALUE},{pnl:-Number.MIN_VALUE}]).profitFactor===null,'overflow ratio unavailable');
for(const invalid of [null,[null],[{pnl:NaN}],[{pnl:'1'}],[{pnl:Number.MAX_VALUE},{pnl:Number.MAX_VALUE}]]){
 let rejected=false;try{H.tradeSummary(invalid)}catch{rejected=true}check(rejected,'invalid summary rejected');
}
if(process.argv[2]){
 const cases=JSON.parse(require('node:fs').readFileSync(process.argv[2],'utf8'));
 for(const {name,bars,expected} of cases){
  const got=H.backtest(data(bars));
  for(const key of ['return_fraction','max_drawdown','benchmark_fraction'])close(got[key],expected[key],name+' '+key);
  for(const key of ['open_position','observations'])check(got[key]===expected[key],name+' '+key);
  check(got.trades.length===expected.trades.length,name+' trade count');check(got.equity.length===expected.equity.length,name+' equity length');
  got.equity.forEach((v,i)=>close(v,expected.equity[i],name+' equity '+i));
  got.trades.forEach((t,i)=>{check(t.opened===expected.trades[i].opened&&t.closed===expected.trades[i].closed,name+' trade dates');close(t.pnl,expected.trades[i].pnl,name+' trade pnl');check(t.units===expected.trades[i].units&&t.reason===expected.trades[i].reason,name+' exact units and reason');close(t.entry,expected.trades[i].entry,name+' entry');close(t.exit,expected.trades[i].exit,name+' exit');});
  const m=got.final_trade,e=expected.final_trade;
  check((m===null)===(e===null),name+' final mark presence');
  if(e!==null){
   check(m.opened===e.opened&&m.marked===e.marked&&m.units===e.units,name+' final mark dates and units');
   for(const key of ['entry','stop','target','last_close','net_value','net_pnl'])close(m[key],e[key],name+' final mark '+key);
  }
  const summary=H.tradeSummary(got.trades),pnls=expected.trades.map(t=>t.pnl);
  check(summary.wins===pnls.filter(v=>v>0).length&&summary.losses===pnls.filter(v=>v<0).length&&summary.neutral===pnls.filter(v=>v===0).length,name+' summary counts');
  close(summary.net,pnls.reduce((a,b)=>a+b,0),name+' summary net');
  const profit=pnls.filter(v=>v>0).reduce((a,b)=>a+b,0),loss=-pnls.filter(v=>v<0).reduce((a,b)=>a+b,0);
  if(pnls.length)close(summary.winRate,pnls.filter(v=>v>0).length/pnls.length,name+' win rate');else check(summary.winRate===null,name+' undefined win rate');
  if(loss)close(summary.profitFactor,profit/loss,name+' profit factor');else check(summary.profitFactor===null,name+' undefined factor');
 }
}
console.log('Private backtest: '+count+' checks passed');
