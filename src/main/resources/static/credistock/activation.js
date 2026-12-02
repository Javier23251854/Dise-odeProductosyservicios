'use strict';
// P1-E2: activation is a C4-controlled workflow, not a fake self-service approval.
function activationPending(rows){
  return rows.filter(c=>c.representation_status!=='VALIDADO_SIMULACION');
}
function activationReviewable(c){
  return !!c?.id&&c.version!==null&&c.version!==undefined
    &&Number.isInteger(Number(c.version))&&Number(c.version)>=0
    &&c.representation_status!=='VALIDADO_SIMULACION'&&!!c.display_name;
}
async function activationValidateCommerce(commerce){
  if(ctx?.commercialFixtures!==true)throw new Error('Utiliza la gestión documental real.');
  if(!admin())throw new Error('Solo la entidad administradora puede validar la representación comercial.');
  if(!activationReviewable(commerce))throw new Error('Falta perfil o versión; actualiza la información antes de validar.');
  // Version check, actor and audit logging are authoritative in C4.
  try{
    await call('/commerces/'+encodeURIComponent(commerce.id)+'/validate','POST',
      {expectedVersion:Number(commerce.version)});
  }catch(error){
    // C4 may reject stale optimistic versions. Never claim a success or reuse that version.
    if([409,422].includes(error.httpStatus)){
      try{await reload();}catch(refreshError){/* Preserve original C4 rejection. */}
    }
    throw error;
  }
  notice('Representación validada en entorno de simulación. No equivale a verificar identidad real.');
  await reload();
}
function renderActivationPanel(){
  const role=ctx?.identity?.role,adminRole=role==='ENTIDAD_ADMIN';
  const queue=$('activationQueue');
  queue.replaceChildren();
  $('activationRefresh').onclick=run(reload);
  if(ctx?.commercialFixtures===false){$('activationCount').textContent='Revisión documental';$('activationDescription').textContent='La representación comercial requiere revisión real.';$('activationDataStatus').textContent=platformLoadFailures.includes('Comercios')?'Consulta no disponible.':'Estados de representación consultados.';$('activationPolicyNote').textContent='No constituye aprobación financiera.';for(const c of shops)queue.append(node('p',(c.display_name||c.id)+' · '+(c.representation_status||'Sin perfil')));return;}
  if(platformLoadFailures.includes('Comercios')){
    $('activationCount').textContent='Consulta no disponible';
    $('activationDescription').textContent='C4 no respondió sobre los perfiles comerciales. No se puede concluir que no haya pendientes.';
    $('activationDataStatus').dataset.state='warning';
    $('activationDataStatus').textContent='No fue posible consultar comercios. Actualiza para volver a intentarlo.';
    queue.append(node('p','No es posible gestionar habilitaciones sin verificar los estados actuales.','muted'));
    return;
  }
  $('activationDataStatus').dataset.state='ok';
  $('activationDataStatus').textContent='Estados comerciales consultados en C4. Solo ENTIDAD_ADMIN puede validar; la aprobación es exclusivamente sintética.';
  const pending=activationPending(shops);
  if(adminRole){
    $('activationCount').textContent=pending.length+' pendiente(s)';
    $('activationDescription').textContent='Revisa perfiles registrados antes de permitir pedidos de simulación. Cada validación queda autorizada y auditada por C4.';
    if(!pending.length){
      queue.append(node('p',shops.length?'No quedan perfiles pendientes de validación sintética.':'No hay comercios visibles en esta entidad.','muted'));
    }
    for(const c of pending){
      const item=node('article',undefined,'product-activation__entry');
      item.dataset.state='pending';
      const body=node('div');
      body.append(node('strong',c.display_name||'Perfil comercial incompleto'),
        node('p','Actividad: '+(c.activity||'No informada')+
          ' · Estado: '+(c.representation_status||'SIN PERFIL')+
          ' · Versión: '+(c.version??'No informada')));
      item.append(body);
      if(activationReviewable(c)){
        action(item,'Validar representación de prueba',()=>activationValidateCommerce(c),false);
      }else{
        item.append(node('span','Requiere completar perfil o versión','product-status'));
      }
      queue.append(item);
    }
    $('activationPolicyNote').textContent='Validación sintética C4: no equivale a KYC real ni concede una línea crediticia. Comprueba las evidencias del expediente antes de autorizar.';
  }else if(role==='COMERCIO'){
    $('activationCount').textContent=pending.length?pending.length+' por habilitar':'Estado consultado';
    $('activationDescription').textContent='El registro de tu negocio se conserva en C4. La habilitación operativa es una revisión distinta que ejecuta el administrador de la entidad.';
    if(!shops.length)queue.append(node('p','No se encontró un comercio asociado. Consulta la vinculación de tu cuenta con la entidad.','muted'));
    for(const c of shops){
      const ready=c.representation_status==='VALIDADO_SIMULACION';
      const item=node('article',undefined,'product-activation__entry');
      item.dataset.state=ready?'validated':'pending';
      const body=node('div');
      body.append(node('strong',c.display_name||'Mi comercio'),
        node('p',ready?'Habilitado para crear pedidos de simulación.':
          'Pendiente de validación por ENTIDAD_ADMIN. El registro no habilita automáticamente pedidos.'));
      item.append(body);
      if(ready)action(item,'Explorar proveedores',()=>show('marketplace'));
      else item.append(node('span','Pendiente de revisión de la entidad','product-status'));
      queue.append(item);
    }
    $('activationPolicyNote').textContent='Este panel muestra el estado existente: no envía una solicitud, no verifica biometría real y no aprueba financiamiento. La entidad es responsable de la habilitación.';
  }else{
    $('activationCount').textContent=pending.length+' pendiente(s)';
    $('activationDescription').textContent='Vista de consulta para análisis. La validación de representación corresponde exclusivamente a ENTIDAD_ADMIN.';
    for(const c of shops){
      const item=node('article',undefined,'product-activation__entry');
      item.dataset.state=c.representation_status==='VALIDADO_SIMULACION'?'validated':'pending';
      item.append(node('strong',c.display_name||'Perfil pendiente'),
        node('span',c.representation_status||'SIN PERFIL','product-status'));
      queue.append(item);
    }
    if(!shops.length)queue.append(node('p','No hay comercios visibles para este rol.','muted'));
    $('activationPolicyNote').textContent='Solo lectura. Sin acción de validación para este rol.';
  }
}
