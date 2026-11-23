// Recompute persisted metrics from metadata, without querying a model or database.
export function recompute(run) {
  const resolved = run.cases.filter(c => c.expectationResolved);
  if (!resolved.length) throw Error('No resolved cases');
  let recall=0, precision=0, hitRate=0, mrr=0;
  for (const c of resolved) {
    if (!c.audit || c.expectedCount < 1 || c.topK < 1) throw Error('Missing audit or denominator');
    const hits=c.audit.hits;
    if (hits.length>c.topK || hits.some((h,i)=>h.rank!==i+1)) throw Error('Invalid ranks');
    const relevant=hits.filter(h=>h.relevant).length;
    if (relevant!==c.relevantRetrieved) throw Error('Relevant count differs');
    const first=hits.find(h=>h.relevant);
    recall+=relevant/c.expectedCount; precision+=relevant/c.topK;
    hitRate+=first?1:0; mrr+=first?1/first.rank:0;
  }
  const n=resolved.length;
  return {totalCases:run.cases.length,resolvedCases:n,recallAtK:recall/n,precisionAtK:precision/n,hitRateAtK:hitRate/n,meanReciprocalRank:mrr/n};
}
export function verify(run) {
  const metrics=recompute(run);
  for(const [key,value] of Object.entries(metrics)) {
    if(Math.abs(run[key]-value)>0.0000011)throw Error(`Saved ${key} differs from evidence`);
  }
  return metrics;
}
