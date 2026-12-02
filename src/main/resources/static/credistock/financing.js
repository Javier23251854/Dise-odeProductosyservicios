/* MeduDHAI P1-D · Financial journey. Read-only orchestration across existing C4 APIs.
   The backend alone authorizes requests, evaluations, offers and financial events. */
'use strict';
window.MeduDHAIFinancing=(()=>{
  let chosenCommerce=null, chosenOrder=null, revision=0;
  let cache={};
  const endpoint={
    commerces:'/commercial/commerces',
    orders:'/commercial/orders',
    simulations:'/finance/simulations',
    evaluations:'/risk/evaluations',
    offers:'/origination/offers',
    accounts:'/servicing/accounts'
  };
  const sourceLabel={
    commerces:'comercios',orders:'pedidos',simulations:'escenarios',
    evaluations:'evaluaciones',offers:'ofertas',accounts:'seguimiento'
  };
  const text=(id,value)=>{$(id).textContent=String(value);};
  const safeRows=(key)=>Array.isArray(cache[key])?cache[key]:[];
  const hasError=(key)=>cache[key]===null;
  const statusLabel={
    BORRADOR:'Borrador guardado',ENVIADO:'Enviado al proveedor',
    CONFIRMADO:'Confirmado por proveedor',SOLICITADO:'Evaluación solicitada',
    RECHAZADO:'Rechazado',APROBADA_SIMULACION:'Aprobada en simulación',
    OFERTADA:'Oferta disponible',ACEPTADA:'Oferta aceptada'
  };
  function readableStatus(raw){return statusLabel[raw]||String(raw||'Estado no informado').replaceAll('_',' ').toLowerCase();}
  function fillSelect(id,items,empty,textFor){
    const select=$(id),previous=select.value;
    select.replaceChildren();
    const start=node('option',empty);start.value='';select.append(start);
    for(const item of items){const option=node('option',textFor(item));option.value=item.id;select.append(option);}
    if(items.some(item=>item.id===previous))select.value=previous;
  }
  function sectionStatus(card,label,details,state,actionLabel,actionFn){
    const item=node('article',undefined,'financial-hub__step');
    item.dataset.state=state;
    const top=node('div',undefined,'financial-hub__step-top');
    const indicator=node('span',state==='complete'?'✓':state==='unavailable'?'!':'·','financial-hub__step-symbol');
    const heading=node('div');
    heading.append(node('h3',label),node('p',details,'muted'));
    const badge=node('span',state==='complete'?'Registrado':state==='unavailable'?'Sin consulta':'Pendiente','financial-hub__stage-badge');
    top.append(indicator,heading,badge);item.append(top);
    if(actionFn){
      const button=node('button',actionLabel,'product-inline-action');button.type='button';
      button.onclick=run(actionFn);item.append(button);
    }
    card.append(item);
  }
  const futureNames=['Pedido comercial','Solicitud de evaluación','Simulación financiera',
    'Evaluación V1/V2','Oferta de crédito','Seguimiento de crédito'];
  function upcoming(board,fromIndex){
    for(let i=fromIndex;i<futureNames.length;i++)
      sectionStatus(board,(i+1)+' · '+futureNames[i],
        'Esta etapa requiere completar o verificar las anteriores en C4.','waiting');
  }
  function primary(label,description,handler,authority){
    text('finHubNextTitle',label);
    text('finHubNextDescription',description);
    const button=$('finHubPrimaryAction');
    button.textContent=handler?'Continuar →':'Consultar operaciones';
    button.disabled=!handler;
    button.onclick=handler?run(handler):null;
    text('finHubAuthority',authority||'Las operaciones están sujetas a autorización y reglas de C4.');
  }
  function goOrder(id){
    show('orders');
    if(id)return detail(id);
  }
  async function goSimulation(intent,commerceId){
    await loadFinance();
    setFinancialIntent(commerceId,intent);
    show('finance');
  }
  function showOffer(id){
    show('origination');
    return openOffer(id);
  }
  function showAccount(id){
    show('servicing');
    return openServicing(id);
  }
  function formatAmount(value){
    const n=Number(value);
    return value===null||value===undefined||!Number.isFinite(n)?'Importe no informado':money(n);
  }
  function commerceVisible(){
    const list=safeRows('commerces');
    return list.find(c=>c.id===chosenCommerce)||null;
  }
  function commercialOrders(){
    return safeRows('orders').filter(o=>o.commerce_id===chosenCommerce);
  }
  function selectedOrder(){
    return commercialOrders().find(o=>o.id===chosenOrder)||null;
  }
  function renderCounts(){
    if(!chosenCommerce){
      for(const id of ['finHubOrdersCount','finHubSimCount','finHubEvalCount','finHubOfferCount'])text(id,'—');
      return;
    }
    const ownOrders=commercialOrders();
    const sims=safeRows('simulations').filter(s=>s.commerce_id===chosenCommerce);
    const evals=safeRows('evaluations').filter(e=>e.commerce_id===chosenCommerce);
    const ids=new Set(evals.map(e=>e.id));
    const offers=safeRows('offers').filter(o=>ids.has(o.evaluation_id));
    text('finHubOrdersCount',hasError('orders')?'No disponible':ownOrders.length);
    text('finHubSimCount',hasError('simulations')?'No disponible':sims.length);
    text('finHubEvalCount',hasError('evaluations')?'No disponible':evals.length);
    text('finHubOfferCount',hasError('offers')||hasError('evaluations')?'No disponible':offers.length);
  }
  async function renderJourney(requestIndex){
    const board=$('finHubJourney');board.replaceChildren();
    const o=selectedOrder(),commerce=commerceVisible();
    if(!commerce||!chosenCommerce){
      primary('Selecciona tu comercio','Primero necesitamos localizar un comercio asociado a tu cuenta.',()=>show('directory'));
      board.append(node('p',hasError('commerces')
        ?'No se pudo consultar el directorio. Intenta actualizar.'
        :'No hay comercios visibles para esta cuenta.','muted'));
      text('finHubOrderSummary','La información financiera se organiza por comercio y pedido.');
      return;
    }
    if(hasError('orders')){
      primary('Reintenta la consulta','No podemos determinar qué pedidos existen: C4 no respondió.',refresh);
      board.append(node('p','La consulta de pedidos falló; no podemos concluir que no tengas solicitudes.','muted'));
      text('finHubOrderSummary','Historial comercial temporalmente no disponible.');
      return;
    }
    if(!o){
      text('finHubOrderSummary','Escoge un pedido del comercio '+(commerce.display_name||commerce.id)+' o prepara uno nuevo.');
      primary('Comienza por una operación comercial',
        'El financiamiento para reposición parte de un pedido registrado en C4.',
        ()=>show('marketplace'));
      sectionStatus(board,'1 · Pedido comercial','Todavía no hay un pedido seleccionado.','waiting','Explorar proveedores',()=>show('marketplace'));
      upcoming(board,1);
      return;
    }
    const validStatus=readableStatus(o.status);
    text('finHubOrderSummary','Pedido '+String(o.id).slice(0,14)+' · '+validStatus+' · '+
      formatAmount(o.total)+' · revisión '+o.current_revision+'.');
    sectionStatus(board,'1 · Pedido comercial',
      validStatus+'. Importe registrado: '+formatAmount(o.total)+'.','complete','Ver pedido y sus revisiones',()=>goOrder(o.id));
    let details=null;
    try{details=await api('/commercial/orders/'+encodeURIComponent(o.id));}
    catch(error){
      if(requestIndex!==revision)return;
      sectionStatus(board,'2 · Solicitud financiera','El detalle autorizado de este pedido no respondió.','unavailable','Reintentar consulta',refresh);
      primary('Consulta pendiente','No crearemos una nueva solicitud mientras su estado sea desconocido.',refresh);
      return;
    }
    if(requestIndex!==revision)return;
    // Only a current-revision intent is valid for the current order context.
    const intents=Array.isArray(details?.intents)?details.intents.filter(i=>Number(i.revision)===Number(o.current_revision)):[];
    const intent=intents[0];
    if(!intent){
      const canRequest=ctx?.identity?.role==='COMERCIO'&&o.status==='CONFIRMADO';
      sectionStatus(board,'2 · Solicitud de evaluación',
        canRequest?'El proveedor confirmó el pedido. Puedes solicitar una evaluación desde el detalle.'
          :'Aún no hay una solicitud asociada a la revisión actual. El pedido debe seguir sus transiciones autorizadas.',
        'waiting','Ver estado del pedido',()=>goOrder(o.id));
      primary(canRequest?'Solicita la evaluación de tu pedido':'Continúa con tu pedido',
        'El comando de solicitud se ejecuta en Pedidos, y C4 verifica estado, aportes y elegibilidad.',
        ()=>goOrder(o.id),'Solicitar una evaluación no reserva fondos ni aprueba un crédito.');
      upcoming(board,2);
      return;
    }
    sectionStatus(board,'2 · Solicitud de evaluación',
      'Solicitud '+String(intent.id).slice(0,14)+' · '+formatAmount(intent.amount)+' · revisión '+intent.revision+'.',
      'complete','Consultar el pedido',()=>goOrder(o.id));
    if(hasError('simulations')){
      sectionStatus(board,'3 · Escenario de cuotas','No fue posible verificar los escenarios financieros.','unavailable','Actualizar',refresh);
      primary('Escenarios no disponibles','Reintenta consultar el servicio antes de crear un escenario nuevo.',refresh);
      upcoming(board,3);
      return;
    }
    const simulations=safeRows('simulations').filter(s=>s.intent_id===intent.id&&s.commerce_id===o.commerce_id);
    const simulation=simulations[0];
    if(!simulation){
      sectionStatus(board,'3 · Simulación financiera','Falta vincular un escenario de cuotas a esta solicitud.','waiting',
        'Preparar escenario',()=>goSimulation(intent,o.commerce_id));
      primary('Prepara un escenario de cuotas',
        'Utiliza la solicitud y el importe de C4 como origen del simulador; tasas y vencimientos siguen siendo supuestos.',
        ()=>goSimulation(intent,o.commerce_id),
        'Guardar un escenario no crea deuda, decisión ni oferta.');
      upcoming(board,3);
      return;
    }
    sectionStatus(board,'3 · Simulación financiera','Escenario '+String(simulation.id).slice(0,14)+
      ' · '+(simulation.policy_id||'Política financiera C4')+'.','complete',
      'Ver cronograma',async()=>{show('finance');await openFinancial(simulation.id);});
    if(hasError('evaluations')){
      sectionStatus(board,'4 · Revisión de riesgo','La bandeja de evaluaciones no respondió.','unavailable','Actualizar',refresh);
      primary('Revisión no disponible','No podemos afirmar que falte una evaluación sin consultar la fuente.',refresh);
      upcoming(board,4);
      return;
    }
    const evaluations=safeRows('evaluations').filter(e=>e.simulation_id===simulation.id);
    const evaluation=evaluations[0];
    if(!evaluation){
      const staff=['ENTIDAD_ADMIN','ANALISTA'].includes(ctx?.identity?.role);
      sectionStatus(board,'4 · Evaluación V1/V2',staff?'La entidad aún no ha registrado una evaluación para este escenario.'
        :'Pendiente de revisión por parte de un operador autorizado de la entidad.','waiting',
        'Ver bandeja de evaluaciones',()=>show('risk'));
      primary(staff?'Revisa el escenario y prepara la evaluación':'Esperando revisión de la entidad',
        'V1/V2 utiliza evidencia declarada y reglas del backend. V3 no interviene.',()=>show('risk'),
        'Solo personal autorizado puede evaluar y registrar decisiones.');
      upcoming(board,4);
      return;
    }
    sectionStatus(board,'4 · Evaluación V1/V2',
      readableStatus(evaluation.status)+' · '+(evaluation.policy_id||'Política C4')+' · sin predicción V3.',
      'complete','Ver evaluación',async()=>{show('risk');await openRisk(evaluation.id);});
    if(hasError('offers')){
      sectionStatus(board,'5 · Oferta de crédito','No se pudieron consultar las ofertas autorizadas.','unavailable','Reintentar',refresh);
      primary('Ofertas no disponibles','Vuelve a consultar C4 para conocer el estado exacto.',refresh);
      upcoming(board,5);
      return;
    }
    const offers=safeRows('offers').filter(f=>f.evaluation_id===evaluation.id);
    const offer=offers[0];
    if(!offer){
      sectionStatus(board,'5 · Oferta de crédito','No hay una oferta vinculada a esta evaluación en los registros visibles.','waiting',
        'Consultar ofertas',()=>show('origination'));
      primary('Consulta el resultado de evaluación',
        'La decisión humana y una reserva válida son necesarias antes de emitir una oferta.',
        ()=>show('risk'),'Una recomendación V1/V2 no equivale a la aprobación de una oferta.');
      upcoming(board,5);
      return;
    }
    sectionStatus(board,'5 · Oferta de crédito',
      readableStatus(offer.status)+' · '+String(offer.id).slice(0,14)+
      '. Consulta su contrato y condiciones exactas en Originación.',
      'complete','Abrir oferta',()=>showOffer(offer.id));
    if(hasError('accounts')){
      sectionStatus(board,'6 · Seguimiento de crédito','No se pudo consultar servicing.','unavailable','Actualizar',refresh);
      primary('Revisa tu oferta','El estado de servicing está temporalmente no disponible.',()=>showOffer(offer.id));
      return;
    }
    // Never infer that any account belongs to this order without confirming the offer-credit relationship.
    let offerDetail;
    try{offerDetail=await api('/origination/offers/'+encodeURIComponent(offer.id));}
    catch(error){
      if(requestIndex!==revision)return;
      sectionStatus(board,'6 · Seguimiento de crédito','El detalle de oferta no respondió; no podemos asociar cuentas al pedido.','unavailable',
        'Ver ofertas',()=>showOffer(offer.id));
      primary('Revisa la oferta existente','La oferta es visible, pero falta una confirmación fiable de sus créditos vinculados.',()=>showOffer(offer.id));
      return;
    }
    if(requestIndex!==revision)return;
    const creditIds=new Set((Array.isArray(offerDetail?.credit)?offerDetail.credit:[]).map(c=>c.id).filter(Boolean));
    const linked=safeRows('accounts').filter(a=>creditIds.has(a.credit_id));
    if(!linked.length){
      sectionStatus(board,'6 · Seguimiento de crédito',
        creditIds.size?'No hay cuentas de servicing asociadas aún a los créditos de esta oferta.'
          :'Esta oferta no presenta todavía créditos originados en su detalle.',
        'waiting','Ver oferta',()=>showOffer(offer.id));
      primary('Continúa con la oferta',
        'La aceptación, autorización, confirmación de fondos y servicing son pasos distintos y controlados por C4.',
        ()=>showOffer(offer.id),'Aceptar una oferta no prueba que se haya desembolsado dinero.');
      return;
    }
    const account=linked[0];
    sectionStatus(board,'6 · Seguimiento de crédito',
      linked.length+' cuenta(s) asociada(s) mediante crédito originado. Estado: '+readableStatus(account.status)+
      '. Las posiciones se verifican por fecha de corte.',
      'complete','Ver saldos y cronograma',()=>showAccount(account.id));
    primary('Consulta tu seguimiento financiero',
      'Visualiza movimientos y posiciones conciliadas en Servicing. No inferimos saldos a partir del estado.',
      ()=>showAccount(account.id),'Las cifras conciliadas corresponden a un corte, no a saldo bancario en tiempo real.');
  }
  async function render(requestIndex){
    const commerces=safeRows('commerces');
    const linkedOrder=safeRows('orders').find(o=>o.id===chosenOrder);
    const previous=linkedOrder?.commerce_id||chosenCommerce||$('finHubCommerce').value||dashCommerceSelection;
    fillSelect('finHubCommerce',commerces,'Selecciona un comercio',c=>c.display_name||c.id);
    chosenCommerce=commerces.some(c=>c.id===previous)?previous:commerces[0]?.id||null;
    $('finHubCommerce').value=chosenCommerce||'';
    const available=commercialOrders();
    const orderChoice=chosenOrder||$('finHubOrder').value;
    fillSelect('finHubOrder',available,'Selecciona un pedido',o=>(o.supplier_name||'Proveedor')+
      ' · '+readableStatus(o.status)+' · '+String(o.id).slice(0,10));
    chosenOrder=available.some(o=>o.id===orderChoice)?orderChoice:null;
    $('finHubOrder').value=chosenOrder||'';
    renderCounts();
    const failed=Object.keys(endpoint).filter(hasError);
    const status=$('finHubDataStatus');
    status.dataset.state=failed.length?'warning':'ok';
    status.textContent=failed.length
      ?'Consultas sin respuesta: '+failed.map(k=>sourceLabel[k]).join(', ')+
      '. No se interpretan fallos como ausencia de operaciones.'
      :'Información obtenida de las fuentes C4 según los permisos de tu cuenta.';
    await renderJourney(requestIndex);
  }
  async function refresh(){
    const seq=++revision;
    text('finHubDataStatus','Consultando módulos financieros de C4…');
    const keys=Object.keys(endpoint);
    const results=await Promise.allSettled(keys.map(k=>api(endpoint[k])));
    if(seq!==revision)return;
    cache={};
    results.forEach((result,i)=>{
      cache[keys[i]]=result.status==='fulfilled'&&Array.isArray(result.value)?result.value:null;
    });
    await render(seq);
  }
  function selectCommerce(id){
    if(chosenCommerce===id)return;
    revision++;
    chosenCommerce=id||null;
    chosenOrder=null;
    cache={};
  }
  function reset(){
    revision++;
    chosenCommerce=null;chosenOrder=null;cache={};
    const board=$('finHubJourney');if(board)board.replaceChildren();
  }
  function open(id){
    chosenOrder=id||chosenOrder;
    show('financing'); // show() invokes refresh; never a second POST or financing action.
  }
  if($('finHubRefresh'))$('finHubRefresh').onclick=run(refresh);
  if($('finHubCommerce'))$('finHubCommerce').onchange=()=>{
    chosenCommerce=$('finHubCommerce').value;
    dashCommerceSelection=chosenCommerce;
    workspaceRuntime.invalidateModules('finance','risk','origination','servicing','receipts');
    chosenOrder=null;
    render(++revision).catch(e=>notice(e.message,true));
  };
  if($('finHubOrder'))$('finHubOrder').onchange=()=>{
    chosenOrder=$('finHubOrder').value;render(++revision).catch(e=>notice(e.message,true));
  };
  for(const [id,view] of [['finHubGoSimulation','finance'],['finHubGoRisk','risk'],
    ['finHubGoOffers','origination'],['finHubGoServicing','servicing']]){
    if($(id))$(id).onclick=()=>show(view);
  }
  return {open,refresh,reset,selectCommerce};
})();
