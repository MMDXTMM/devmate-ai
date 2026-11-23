import test from 'node:test';
import assert from 'node:assert/strict';
import {recompute,verify} from './metrics.mjs';
const fixture=()=>({totalCases:2,resolvedCases:1,recallAtK:.5,precisionAtK:1/3,hitRateAtK:1,meanReciprocalRank:.5,cases:[{expectationResolved:true,expectedCount:2,topK:3,relevantRetrieved:1,audit:{hits:[{rank:1,relevant:false},{rank:2,relevant:true}]}},{expectationResolved:false}]});
test('uses K even when fewer results, first relevant rank, and excludes unresolved labels',()=>{
 const result=verify(fixture());assert.equal(result.precisionAtK,1/3);assert.equal(result.meanReciprocalRank,.5);assert.equal(result.resolvedCases,1);
});
test('rejects missing evidence, inconsistent rank and modified saved metrics',()=>{
 const noAudit=fixture();delete noAudit.cases[0].audit;assert.throws(()=>verify(noAudit));
 const badRank=fixture();badRank.cases[0].audit.hits[0].rank=2;assert.throws(()=>verify(badRank));
 const altered=fixture();altered.hitRateAtK=0;assert.throws(()=>verify(altered));
 assert.throws(()=>recompute({cases:[{expectationResolved:false}]}));
});
