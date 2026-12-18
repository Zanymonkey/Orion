'use strict';
function runChecks(R){
 let n=0;function check(ok){if(!ok)throw Error('Check '+(n+1)+' failed');n++;}function rejects(fn){let bad=false;try{fn();}catch{bad=true;}check(bad);}
 const assets=[{name:'公司甲',ticker:'0050',market:'XTAI'},{name:'Énergie fictive',ticker:'EF',market:'XPAR',cik:123},{name:'Énergie fictive',ticker:'EF',market:'XBRU',cik:'0000000123'}];
 const raw=JSON.stringify({source:'Fixture synthétique',updated_at:'2026-12-17T00:00:00+00:00',assets:[...assets,assets[0]]}),d=R.parse(raw);
 check(d.assets.length===3);check(R.parse(R.serialize(d)).assets.length===3);rejects(()=>R.serialize({assets:[]}));rejects(()=>R.parse(JSON.stringify({assets:[{name:'界'.repeat(300),ticker:'X',market:'X'}],padding:'界'.repeat(1700000)})));check(R.search(d,'0050').entries[0].ticker==='0050');check(R.search(d,'XTAI:0050').total===1);check(R.search(d,'公司甲').total===1);check(R.search(d,'50 @XTAI').entries[0].ticker==='0050');check(R.search(d,'energie').total===2);check(R.search(d,'fictive energie @XPAR').total===1);check(R.search(d,'CIK=123').total===2);check(R.search(d,'CIK=123 @XBRU').total===1);check(R.search(d,'EF @XTAI').total===0);check(R.search(d,'EF @').total===0);check(R.search(d,'CIK=0').total===0);check(R.search(d,'inconnu').total===0);
 rejects(()=>R.search(d,'a'.repeat(101)));rejects(()=>R.parse('{"assets":[]}'));rejects(()=>R.parse(JSON.stringify({assets:[{...assets[0],ticker:50}]})));rejects(()=>R.parse(JSON.stringify({assets:[{...assets[0],name:'a\nb'}]})));rejects(()=>R.parse(JSON.stringify({assets:[{...assets[0],name:'a\u202eb'}]})));rejects(()=>R.parse(JSON.stringify({assets:[{...assets[0],cik:true}]})));rejects(()=>R.parse(JSON.stringify({assets:[{...assets[0],isin:'invalid'}]})));rejects(()=>R.parse(JSON.stringify({updated_at:'2026-12-17',assets})));rejects(()=>R.parse(JSON.stringify({assets:Array(20001).fill(assets[0])})));rejects(()=>R.parse(' '.repeat(R.MAX_BYTES+1)));
 for(const timestamp of ['2026-12-18T06:56:31.341597+00:00','2026-12-18T00:15:00.123456+05:30','2026-12-17T23:45:00-03:30','2026-12-18T06:56:31Z','2024-02-29T23:59:59.123456789Z','2000-02-29T00:00:00+18:00','2026-01-01T00:00:00-18:00']){
  const parsed=R.parse(JSON.stringify({assets,updated_at:timestamp}));
  check(parsed.updated_at===timestamp);
  check(R.parse(R.serialize(parsed)).updated_at===timestamp);
 }
 for(const timestamp of ['2026-02-30T06:56:31+00:00','2025-02-29T06:56:31Z','1900-02-29T00:00:00Z','2026-04-31T00:00:00Z','2026-01-00T00:00:00Z','2026-13-01T00:00:00Z','2026-01-01T24:00:00Z','2026-01-01T00:60:00Z','2026-01-01T00:00:60Z','2026-01-01T00:00:00+18:01','2026-01-01T00:00:00-19:00','2026-01-01T00:00:00+05:60','2026-01-01T00:00:00+25:00','2026-01-01T00:00:00','2026-01-01T00:00Z','2026-01-01T00:00:00.1234567890Z']){
  rejects(()=>R.parse(JSON.stringify({assets,updated_at:timestamp})));
 }
 check(R.parse(JSON.stringify({assets})).updated_at==='');
 const big=R.parse(JSON.stringify({assets:Array.from({length:1401},(_,i)=>({name:'Société fictive '+i,ticker:String(i).padStart(4,'0'),market:'XTAI'}))}));
 check(big.assets.length===1401);check(R.search(big,'Société').total===1401);check(R.search(big,'Société').entries.length===30);check(R.search(big,'XTAI:1400').entries[0].ticker==='1400');check(R.parse(JSON.stringify({assets:[{...assets[0],privateNote:'discard'}]})).assets[0].privateNote===undefined);
 let calls=0;const node=tag=>({tag,children:[],textContent:'',append(...a){this.children.push(...a)},replaceChildren(...a){this.children=a}}),doc={createElement:node},root=node('div'),online=(name,panel)=>{calls++;check(panel!==root);};
 R.render('absent',root,{getItem:()=>raw},online,doc);check(calls===0);check(root.children.some(x=>x.textContent.includes('0 résultat')));root.children.at(-1).onclick();check(calls===1);
 R.render('EF',root,{getItem:()=>raw},online,doc);check(calls===1);check(root.children.filter(x=>x.tag==='button').length===3);
 R.render('secret',root,{getItem:()=>'{broken'},online,doc);check(calls===1);check(root.children.some(x=>x.textContent.includes('indisponible')));
 R.render('secret',root,{getItem:()=>null},online,doc);check(calls===1);check(root.children.some(x=>x.textContent.includes('Aucun registre')));return n;
}
console.log('Private registry: '+runChecks(require('./private-registry.js'))+' checks passed');

if(process.argv[2]){
 const R=require('./private-registry.js');
 const d=R.parse(require('node:fs').readFileSync(process.argv[2],'utf8'));
 let count=0;const check=ok=>{if(!ok)throw Error('Export integration check '+(count+1)+' failed');count++;};
 check(d.assets.length===1401);
 check(Number.isFinite(Date.parse(d.updated_at))&&d.updated_at.endsWith('+00:00'));
 check(R.parse(R.serialize(d)).updated_at===d.updated_at);
 check(d.source.includes('11549')&&d.source.includes('session 2026-12-17')&&/CSV SHA-256 [0-9a-f]{64}/.test(d.source));
 const result=R.search(d,'測試基金');
 check(result.total===1&&result.entries[0].ticker==='0050'&&result.entries[0].market==='XTAI');
 check(JSON.stringify(R.search(d,'XTAI:0050').entries)===JSON.stringify(result.entries));
 check(R.search(d,'Fixture synthétique @XTAI').total===1400&&R.search(d,'Fixture synthétique @XTAI').entries.length===30);
 check(!('currency' in result.entries[0])&&!('close' in result.entries[0]));
 check(R.parse(R.serialize(d)).assets.length===1401);
 console.log('Python-exported synthetic registry: '+count+' integration checks passed');
}
