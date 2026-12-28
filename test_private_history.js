'use strict';
function checks(H){
 let n=0;const check=x=>{if(!x)throw Error("History check "+(n+1));n++;};const rejects=fn=>{let failed=false;try{fn()}catch{failed=true}check(failed);};
 const today="2026-12-18",bars=Array.from({length:15},(_,i)=>({date:"2026-12-"+String(i+1).padStart(2,"0"),open:10,high:12,low:9,close:11}));
 const fixture={symbol:"XTAI:2454",currency:"TWD",source:"Synthetic",adjusted:false,bars},read=(patch={})=>H.parse(JSON.stringify({...fixture,...patch}),today);
 const d=read(),r=H.calculate(d.bars);check(r.close===11&&r.atr===3&&r.rsi===50);check(r.sma20===null&&r.sma50===null&&!r.candidate);check(!H.planAllowed(d,{candidate:true},Date.parse(today)));
 for(const symbol of ["XTAI:2330","XTAI:2317","xtai:2454"," XTAI:2454 "])rejects(()=>read({symbol,currency:"USD"}));
 check(read({symbol:"XNYS:2454",currency:"USD"}).currency==="USD");check(read({symbol:"XTAI:9999",currency:"USD"}).currency==="USD");
 for(const bad of ["2026-02-30","2026-12-19","0000-01-01","2026-12-00","2026-12-01T00:00:00Z"]){rejects(()=>read({bars:[...bars.slice(0,14),{...bars[14],date:bad}]}));}
 rejects(()=>read({bars:bars.slice(0,14)}));rejects(()=>read({bars:Array(20001).fill(bars[0])}));rejects(()=>read({bars:[...bars.slice(0,14),bars[0]]}));rejects(()=>read({bars:[...bars.slice(0,14),{...bars[14],close:"11"}]}));rejects(()=>read({bars:[...bars.slice(0,14),{...bars[14],high:5}]}));rejects(()=>read({symbol:123}));rejects(()=>read({source:"\n"}));rejects(()=>read({adjusted:true,price_basis:"raw"}));check(!read({price_basis:"raw"}).adjusted);check(read({price_basis:"raw"}).raw);check(!read().raw);check(!read({adjusted:true}).raw);rejects(()=>read({price_basis:"raw",adjusted:undefined}));check(!read({adjusted:true,price_basis:"other"}).adjusted);
 for(const price_basis of [null,false,0,[],{}]){const unknown=read({adjusted:true,price_basis});check(!unknown.adjusted&&!unknown.raw);check(!H.planAllowed(unknown,{candidate:true},Date.parse(today)));}
 check(read({adjusted:true}).adjusted);
 const archive=bars.map(x=>({...x,csv_sha256:"0".repeat(64),comparison_hint:"unknown"})),a=read({source:H.TWSE_SOURCE,bars:archive});check(a.twse&&!a.adjusted&&!a.raw&&!H.planAllowed(a,{candidate:true},Date.parse(today)));
 rejects(()=>read({source:H.TWSE_SOURCE,bars:archive,adjusted:true}));rejects(()=>read({source:H.TWSE_SOURCE,bars:archive,price_basis:"raw"}));rejects(()=>read({source:H.TWSE_SOURCE,bars}));rejects(()=>read({source:H.TWSE_SOURCE,bars:archive,symbol:"XTAI:9999"}));rejects(()=>read({source:H.TWSE_SOURCE,bars:[{...archive[0],date:"2017-05-22"},...archive.slice(1)]}));
 const huge=read({bars:bars.map(x=>({...x,open:1e308,high:1e308,low:1,close:1e308}))});rejects(()=>H.calculate(huge.bars));
 const long=Array.from({length:60},(_,i)=>({date:new Date(Date.UTC(2026,9,20+i)).toISOString().slice(0,10),open:100+i,high:102+i,low:99+i,close:101+i}));const q=read({bars:long,adjusted:true});check(H.calculate(q.bars).sma20===150.5);check(H.planAllowed(q,{candidate:true},Date.parse(today)));check(!H.planAllowed(q,{candidate:true},Date.parse("2026-12-30")));check(!H.planAllowed(q,{candidate:true},Date.parse("2026-12-01")));
 const last=Date.parse(q.bars.at(-1).date),candidate={candidate:true};check(H.planAllowed(q,candidate,last));check(!H.planAllowed(q,candidate,last-1));check(H.planAllowed(q,candidate,last+7*86400000));check(!H.planAllowed(q,candidate,last+7*86400000+1));check(!H.planAllowed(q,candidate,NaN));check(!H.planAllowed(q,candidate,Infinity));check(!H.planAllowed(q,candidate,today));
 return n;
}
const H=require('./private-history.js');
console.log('Private history: '+checks(H)+' checks passed');
if(process.argv[2]){const d=H.parse(require('node:fs').readFileSync(process.argv[2],'utf8'),'2026-12-18'),r=H.calculate(d.bars);if(d.symbol!==(process.argv[3]||"XTAI:2330")||d.currency!=="TWD"||!d.twse||d.adjusted||d.bars.length!==15||r.candidate||H.planAllowed(d,{candidate:true},Date.parse('2026-12-18')))throw Error('Export integration failed');console.log('Python TWSE export: descriptive PWA import passed');}
