import {readFile,writeFile,mkdir} from 'node:fs/promises';
import {dirname,resolve} from 'node:path';
import {createHash} from 'node:crypto';
import {verify} from './metrics.mjs';
const args=Object.fromEntries(process.argv.slice(2).reduce((a,v,i,all)=>i%2?a:[...a,[v,all[i+1]]],[]));
if(!args['--session']||!args['--project']||!args['--output'])throw Error('Use --session private-session.json --project ID --output result.json');
const session=JSON.parse(await readFile(args['--session'],'utf8'));
const datasetBytes=await readFile(new URL('./itsdangerous-v1.json',import.meta.url));
const dataset=JSON.parse(datasetBytes);
const token=session.token;
if(!token)throw Error('Session requires token');
const base='http://127.0.0.1:8080/api';
const projectId=args['--project'];
async function call(path,body){
  const r=await fetch(base+path,{method:body?'POST':'GET',headers:{'Content-Type':'application/json',Authorization:`Bearer ${token}`},...(body?{body:JSON.stringify(body)}:{}),signal:AbortSignal.timeout(30000)});
  const value=await r.json();if(!r.ok)throw Error(`HTTP ${r.status}: ${value.message}`);return value.data;
}
const project=await call(`/projects/${projectId}`);
if(project.currentRevision!==dataset.revision)throw Error('Import the pinned repository revision before running');
const root=`/projects/${projectId}/retrieval`;
const existing=await call(`${root}/evaluation-cases?datasetVersion=${dataset.datasetVersion}`);
for(const item of dataset.cases){
  if(existing.some(c=>c.name===item.name))continue;
  const {group,...definition}=item;
  await call(`${root}/evaluation-cases`,{datasetVersion:dataset.datasetVersion,...definition});
}
const saved=await call(`${root}/evaluation-cases?datasetVersion=${dataset.datasetVersion}`);
if(saved.length!==dataset.cases.length)throw Error('Dataset contains unexpected cases; use a new version');
for(const item of dataset.cases){
  const found=saved.find(c=>c.name===item.name);
  for(const key of ['query','expectedFilePath','topK'])if(found?.[key]!==item[key])throw Error(`Dataset definition differs: ${item.name}/${key}`);
  if(found.expectedSymbolName)throw Error('Unexpected symbol restriction');
}
const runs=[];
for(const budget of [800,4000]){
  for(let repeat=1;repeat<=3;repeat++){
    const run=await call(`${root}/evaluation-runs`,{datasetVersion:dataset.datasetVersion,retrievalMode:'LEXICAL',tokenBudget:budget});
    verify(run);runs.push({budget,repeat,run});
    console.log(`budget=${budget} repeat=${repeat} resolved=${run.resolvedCases}/${run.totalCases} HitRate=${run.hitRateAtK} MRR=${run.meanReciprocalRank}`);
  }
}
const output={schemaVersion:1,recordedAt:new Date().toISOString(),appCommit:process.env.DEVMATE_APP_COMMIT||null,environment:{node:process.version,platform:process.platform,architecture:process.arch},datasetFileSha256:createHash('sha256').update(datasetBytes).digest('hex'),repository:dataset.repository,revision:dataset.revision,retrievalMode:'LEXICAL',semanticEmbeddingUsed:false,answerGenerationUsed:false,protocol:'Two fixed budgets, three sequential repeats each; no warmup discarded; one public Python repository; not a semantic-model or user-study comparison.',runs};
const path=resolve(args['--output']);await mkdir(dirname(path),{recursive:true});await writeFile(path,JSON.stringify(output,null,2)+'\n');
console.log(`Saved ${runs.length} runs to ${path}`);
