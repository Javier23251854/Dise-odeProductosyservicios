/* MeduDHAI P2-C: bounded, session-local observability for lazy workspace modules.
 * Never records credentials, tenants, account identifiers, URLs, payloads or raw errors.
 * Not a server audit log or a source of financial truth. */
'use strict';
(function(global){
  const MODULES=new Set([
    'directory','orders','data','finance','risk','origination','conditional',
    'goods','servicing','receipts','financing'
  ]);
  function viewName(name){return MODULES.has(name)?name:'other';}
  function classify(error){
    const code=error?.httpStatus;
    if(Number.isInteger(code)&&code>=400&&code<=599)
      return {kind:'http',httpStatus:code};
    if(error?.name==='AbortError')return {kind:'aborted',httpStatus:null};
    if(error?.name==='TimeoutError')return {kind:'timeout',httpStatus:null};
    if(error?.name==='TypeError')return {kind:'network',httpStatus:null};
    return {kind:'unexpected',httpStatus:null};
  }
  function create({now,capacity=80}={}){
    const clock=typeof now==='function'?now:()=>performance.now();
    const limit=Number.isSafeInteger(capacity)&&capacity>=1&&capacity<=500?capacity:80;
    let generation=0;
    const events=[];
    function clear(){generation++;events.length=0;}
    function duration(start){
      const value=clock()-start;
      return Number.isFinite(value)&&value>=0?Math.round(value*10)/10:null;
    }
    function push(module,outcome,retry,start,reason){
      events.push(Object.freeze({
        module, outcome, retry:Boolean(retry), latencyMs:duration(start),
        errorKind:reason?.kind||null, httpStatus:reason?.httpStatus||null
      }));
      if(events.length>limit)events.shift();
    }
    function measure(module,task,{retry=false}={}){
      if(typeof task!=='function')throw new TypeError('Expected module loader function');
      const name=viewName(module),epoch=generation,start=clock();
      return Promise.resolve().then(task).then(value=>{
        if(epoch===generation)push(name,'ok',retry,start,null);
        return value;
      },error=>{
        if(epoch===generation){
          const reason=classify(error);
          push(name,reason.kind==='aborted'?'cancelled':'error',retry,start,reason);
        }
        throw error;
      });
    }
    function snapshot(){return events.map(event=>({...event}));}
    function summary(){
      const modules={};
      for(const event of events){
        const item=modules[event.module]??={
          attempts:0,ok:0,errors:0,cancelled:0,retries:0,p95Ms:null
        };
        item.attempts++;
        if(event.outcome==='ok')item.ok++;
        else if(event.outcome==='error')item.errors++;
        else item.cancelled++;
        if(event.retry)item.retries++;
      }
      for(const [name,item] of Object.entries(modules)){
        const durations=events.filter(x=>x.module===name&&x.latencyMs!==null)
          .map(x=>x.latencyMs).sort((a,b)=>a-b);
        if(durations.length)item.p95Ms=durations[Math.ceil(durations.length*0.95)-1];
      }
      return {sampleCount:events.length,modules};
    }
    return Object.freeze({clear,measure,snapshot,summary,classify});
  }
  global.MeduDHAIWorkspaceObservability=Object.freeze({create});
})(window);
