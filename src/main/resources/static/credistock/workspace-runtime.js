/* MeduDHAI P1-E3: session-bound, lazy workspace orchestration.
   No financing authority or persistence in this browser module. */
'use strict';
(function(global){
  function create(){
    let epoch=0;
    let controller=new AbortController();
    const inFlight=new Map();
    const loaded=new Set();
    const versions=new Map();
    function bump(name){versions.set(name,(versions.get(name)||0)+1);}
    function invalidateSession(){
      epoch++;
      controller.abort();
      controller=new AbortController();
      for(const name of inFlight.keys())bump(name);
      inFlight.clear();
      loaded.clear();
      return epoch;
    }
    function invalidateModules(...names){
      for(const name of names){
        bump(name);
        inFlight.delete(name);
        loaded.delete(name);
      }
    }
    function load(name,task,{force=false}={}){
      if(!name||typeof task!=='function')throw Error('Módulo no configurado.');
      if(!force&&loaded.has(name))return Promise.resolve({cached:true});
      if(inFlight.has(name))return inFlight.get(name);
      if(force){loaded.delete(name);bump(name);}
      const session=epoch, version=versions.get(name)||0;
      const promise=Promise.resolve().then(()=>{
        if(epoch!==session)return {discarded:true};
        return task();
      }).then(result=>{
        if(epoch!==session||(versions.get(name)||0)!==version)return {discarded:true};
        loaded.add(name);
        return {cached:false,value:result};
      }).finally(()=>{
        if(inFlight.get(name)===promise)inFlight.delete(name);
      });
      inFlight.set(name,promise);
      return promise;
    }
    return {
      beginSession:invalidateSession,
      invalidateSession,
      invalidateModules,
      current:()=>epoch,
      isCurrent:id=>id===epoch,
      signal:()=>controller.signal,
      load,
      isLoaded:name=>loaded.has(name),
      isLoading:name=>inFlight.has(name)
    };
  }
  global.MeduDHAIWorkspaceRuntime=Object.freeze({create});
})(window);
