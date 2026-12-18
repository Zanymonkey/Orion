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
 function summarize(trades){
  if(!Array.isArray(trades))throw Error("Journal invalide");
  const groups=new Map();let invalid=0;
  for(const x of trades){
   if(!x||typeof x.asset!=="string"||!x.asset.trim()||typeof x.currency!=="string"||!/^[A-Z]{3}$/.test(x.currency)||!["achat","vente"].includes(x.side)||!Number.isFinite(x.qty)||x.qty<=0||!Number.isFinite(x.price)||x.price<=0||typeof x.date!=="string"||!Number.isFinite(Date.parse(x.date))||(x.account!=null&&typeof x.account!=="string")){invalid++;continue;}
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
 return {summarize};
})();
if(typeof module!=='undefined'&&module.exports)module.exports=PrivatePortfolio;
