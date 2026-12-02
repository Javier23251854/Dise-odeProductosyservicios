/* Mi negocio: owner-scoped declarations, independent revision; no persistent browser state. */
'use strict';
(function(global){
 const mapping={monthlySales:'monthly_sales',operatingExpenses:'operating_expenses',externalDebt:'external_debt',businessAgeMonths:'business_age_months'};
 const amount=/^[0-9]{1,15}(?:\.[0-9]{1,4})?$/;
 const age=/^[0-9]{1,10}$/;
 const valid=(k,v)=>v===''||(k==='businessAgeMonths'?age.test(v)&&Number(v)<=1200:amount.test(v));
 const shown=v=>v===null?'No declarado':String(v);
 const shownMoney=v=>v===null?'No declarado':'S/ '+v;
 function payload(revision,values){
   if(!Number.isSafeInteger(revision)||revision<0)throw Error('Revisión inválida');
   const p={expectedRevision:revision};
   for(const k of Object.keys(mapping)){
     const v=values[k];
     if(typeof v!=='string'||!valid(k,v))throw Error('Revisa los importes y la antigüedad. Usa números no negativos, hasta cuatro decimales y un máximo de 1200 meses.');
     p[k]=v;
   }
   return p;
 }
 function validProfile(data,id){
   if(!data||data.commerce_id!==id||!Number.isSafeInteger(data.economic_revision)||data.economic_revision<0||
     !['display_name','activity','representation_status'].every(k=>typeof data[k]==='string')||
     !Array.isArray(data.history)||data.history.length>20)return false;
   const fields=r=>Object.entries(mapping).every(([k,f])=>Object.hasOwn(r,f)&&
     (r[f]===null||(k==='businessAgeMonths'?Number.isSafeInteger(r[f])&&r[f]>=0&&r[f]<=2147483647:typeof r[f]==='string'&&amount.test(r[f]))));
   return fields(data)&&data.history.every(r=>r&&Number.isSafeInteger(r.revision)&&r.revision>=0&&r.revision<=data.economic_revision&&Number.isSafeInteger(r.recorded_at)&&fields(r));
 }
 let revision=0,instance=null;
 function create({panel,load,body,form,save,status,fields,history,makeNode}){
   let bound=null,profile=null,busy=false,serial=0;
   const field=k=>form.elements.namedItem(k);
   function clear(){profile=null;body.hidden=true;form.reset();fields.replaceChildren();history.replaceChildren();save.disabled=true;}
   function reset(){serial++;bound=null;busy=false;clear();panel.hidden=true;load.disabled=true;load.onclick=null;form.onsubmit=null;status.textContent='';panel.setAttribute('aria-busy','false');}
   function render(data){
     profile=data;fields.replaceChildren();history.replaceChildren();
     for(const [label,value] of [
       ['Nombre comercial',data.display_name],['Actividad económica',data.activity],
       ['Representación',data.representation_status],['Revisión económica',String(data.economic_revision)],
       ['Ventas mensuales declaradas',shownMoney(data.monthly_sales)],['Gastos operativos declarados',shownMoney(data.operating_expenses)],
       ['Deuda externa declarada',shownMoney(data.external_debt)],['Antigüedad declarada',data.business_age_months===null?'No declarado':shown(data.business_age_months)+' meses']]){
       const row=makeNode('div',undefined,'commerce-profile__field');row.append(makeNode('dt',label),makeNode('dd',value));fields.append(row);
     }
     for(const [k,f] of Object.entries(mapping))field(k).value=data[f]===null?'':String(data[f]);
     if(!data.history.length)history.append(makeNode('p','Aún no hay revisiones guardadas.'));
     for(const r of data.history){
       const date=new Date(r.recorded_at).toLocaleString('es-PE');
       const row=makeNode('div',undefined,'commerce-profile__history');
       row.append(makeNode('strong','Revisión '+r.revision+' · '+date+(r.revision===0?' · ficha anterior capturada':''),
         undefined),makeNode('p','Ventas: '+shownMoney(r.monthly_sales)+' · Gastos: '+shownMoney(r.operating_expenses)+' · Deuda: '+shownMoney(r.external_debt)+' · Meses: '+shown(r.business_age_months)));
       history.append(row);
     }
     body.hidden=false;
   }
   function bind(context){
     reset();
     if(context.role!=='COMERCIO')return;
     bound=context;panel.hidden=false;
     if(!context.id){status.textContent='No hay un comercio disponible para consultar.';return;}
     load.disabled=false;status.textContent='Consulta la ficha del comercio activo.';
     const n=serial, current=()=>n===serial&&bound===context&&context.isCurrent();
     function setBusy(value){busy=value;panel.setAttribute('aria-busy',String(value));load.disabled=value;save.disabled=value||!profile;for(const k of Object.keys(mapping))field(k).disabled=value;}
     load.onclick=async()=>{
       if(busy||!current())return;clear();setBusy(true);status.textContent='Consultando ficha…';
       try{
         const data=await context.request(context.id,'GET');
         if(!current())return;if(!validProfile(data,context.id))throw Error('Respuesta no reconocida');
         render(data);status.textContent='Ficha consultada. Los importes son declaraciones del negocio.';
       }catch(e){if(current()){clear();status.textContent='No se pudo consultar la ficha. Vuelve a intentar.';}}
       finally{if(current())setBusy(false);}
     };
     form.onsubmit=async event=>{
       event.preventDefault();if(busy||!profile||!current())return;
       let data;
       try{data=payload(profile.economic_revision,Object.fromEntries(Object.keys(mapping).map(k=>[k,field(k).value.trim()])));}
       catch(e){status.textContent=e.message;return;}
       setBusy(true);status.textContent='Guardando declaración…';
       try{
         const saved=await context.request(context.id,'PUT',data);
         if(!current())return;if(!validProfile(saved,context.id))throw Error('Respuesta no reconocida');
         render(saved);status.textContent='Ficha guardada. Revisión económica '+saved.economic_revision+'.';
       }catch(e){if(current()){clear();status.textContent='No se confirmó el guardado. Consulta la ficha antes de repetir; no se reenviará automáticamente.';}}
       finally{if(current())setBusy(false);}
     };
   }
   reset();return {bind,reset};
 }
 function bind(context){
   if(!instance){
     const ids=['dashProfile','dashProfileLoad','dashProfileBody','dashProfileForm','dashProfileSave','dashProfileStatus','dashProfileFields','dashProfileHistory'];
     const els=ids.map(id=>global.document.getElementById(id));if(els.some(e=>!e))return;
     const [panel,load,body,form,save,status,fields,history]=els;
     instance=create({panel,load,body,form,save,status,fields,history,makeNode:(tag,value,cls)=>{const e=global.document.createElement(tag);if(value!==undefined)e.textContent=value;if(cls)e.className=cls;return e;}});
   }
   instance.bind(context);
 }
 const api=Object.freeze({create,payload,validProfile,bind,reset:()=>instance?.reset()});
 if(typeof module!=='undefined'&&module.exports)module.exports=api;else global.MeduDHAICommerceProfile=api;
})(typeof window!=='undefined'?window:globalThis);
