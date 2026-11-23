import {readFile} from 'node:fs/promises';
import {verify} from './metrics.mjs';
const data=JSON.parse(await readFile(new URL('./results/itsdangerous-20261123.json',import.meta.url),'utf8'));
for(const {run} of data.runs)verify(run);
const groups=Map.groupBy(data.runs,e=>e.budget);
for(const [budget,entries] of groups){
 const times=entries.flatMap(e=>e.run.cases.filter(c=>c.expectationResolved).map(c=>c.audit.elapsedMs)).sort((a,b)=>a-b);
 const mean=key=>entries.reduce((a,e)=>a+e.run[key],0)/entries.length;
 console.log(JSON.stringify({budget,repeats:entries.length,recallAtK:mean('recallAtK'),precisionAtK:mean('precisionAtK'),hitRateAtK:mean('hitRateAtK'),meanReciprocalRank:mean('meanReciprocalRank'),queryObservations:times.length,meanMs:times.reduce((a,b)=>a+b,0)/times.length,p95Ms:times[Math.ceil(times.length*.95)-1]}));
}
