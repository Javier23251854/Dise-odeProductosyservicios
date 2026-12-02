'use strict';
/* M7 Modelo A: opt-in views over existing domain services. No banking outside SIM. */
(function () {
  let selected=null, goodsCase=null, acceptanceEvents=[];
  const route=(path,method='GET',data)=>api(path,method,data);
  const isAdmin=()=>ctx?.identity?.role==='ENTIDAD_ADMIN';
  const isCommerce=()=>ctx?.identity?.role==='COMERCIO';
  const amount=x=>money(Number(x||0));
  const btn=(parent,text,fn)=>action(parent,text,async()=>{await fn();await refreshSelected();});
  const title=(container,text)=>container.append(node('h2',text));
  const p=(container,text,cl='note')=>container.append(node('p',text,cl));
  const ver=c=>Number(c.version);
  const cmd=c=>({expectedVersion:ver(c),requestKey:key()});
  const path=id=>`/conditional-commitments/${encodeURIComponent(id)}`;
  async function reloadConditional(){
    if(!ctx || !$('conditionalQueue'))return;
    const items=await route('/conditional-commitments');
    const queue=$('conditionalQueue');queue.replaceChildren();
    if(!items.length)p(queue,'No hay compromisos del Modelo A visibles para esta cuenta.');
    for(const item of items){
      const r=node('div',undefined,'row');
      r.append(node('strong',item.status),node('small',`${item.id} · ${amount(item.fundedConfirmed)} confirmado · tope ${amount(item.approvedCap)}`));
      action(r,'Ver recorrido',async()=>{selected=item.id;await refreshSelected();});queue.append(r);
    }
    $('conditionalPropose').hidden=!isAdmin();
    if(isAdmin()){
      const evaluations=await route('/risk/evaluations');
      const used=new Set(items.map(i=>i.evaluationId).filter(Boolean));
      options('conditionalEvaluation',evaluations.filter(e=>e.status==='APROBADA_SIMULACION'&&!used.has(e.id)),e=>`${e.id} · ${new Date(e.created_at).toLocaleDateString('es-PE')}`);
    }
    if(selected && items.some(i=>i.id===selected))await refreshSelected();
  }
  async function refreshSelected(){
    if(!selected)return;
    const c=await route(path(selected));
    const box=$('conditionalDetail');box.hidden=false;box.replaceChildren();
    title(box,'Compromiso · '+c.status);
    p(box,`${c.id} · versión ${c.version} · vence ${new Date(c.expiresAt).toLocaleString('es-PE')}`);
    box.append(table(['Tope aprobado','Capital confirmado','Tramos pendientes','Cupo restante','Remanente liberado'],
      [[amount(c.approvedCap),amount(c.fundedConfirmed),amount(c.allocatedPending),amount(c.undisbursedAvailable),amount(c.released)]]));
    p(box,'El cupo restante NO significa mercadería aceptada, ni autoriza por sí solo un pago.');
    if(c.contractPreview){
      const terms=node('details');
      terms.append(node('summary','Ver pedido, condiciones financieras y cronograma congelados'));
      const pre=node('pre',JSON.stringify(c.contractPreview,null,2),'conditional-contract');
      terms.append(pre);box.append(terms);
      p(box,'Huella SHA-256 del contrato que se acepta: '+c.contractHash);
    }
    if(c.supplierView)p(box,'Vista de proveedor: no incluye evaluación de riesgo ni cronogramas del comercio.');
    if(isCommerce()&&!c.supplierView&&c.status==='PROPUESTO'){
      const consent=node('label','Confirmo que he revisado el compromiso identificado por la huella contractual.');
      const check=node('input');check.type='checkbox';check.id='conditionalConsent';consent.prepend(check);box.append(consent);
      const b=action(box,'Aceptar compromiso',async()=>{
        if(!check.checked)throw new Error('Confirma la aceptación del compromiso.');
        await route(path(c.id)+'/accept','POST',{...cmd(c),contractHash:c.contractHash,accepted:true});
        await reloadConditional();notice('Aceptación registrada; aún no existe deuda.');
      });b.disabled=false;
    }
    if(isAdmin()){
      if(c.status==='ACEPTADO')btn(box,'Autorizar compromiso',()=>route(path(c.id)+'/authorize','POST',cmd(c)));
      if(['PROPUESTO','ACEPTADO','VIGENTE'].includes(c.status)&&!c.goodsCases.length&&!c.tranches.length)
        btn(box,'Cancelar sin desembolso',()=>route(path(c.id)+'/cancel','POST',cmd(c)));
      if(['VIGENTE','PARCIALMENTE_DESEMBOLSADO','TOTALMENTE_DESEMBOLSADO'].includes(c.status)&&Number(c.fundedConfirmed)>0)
        btn(box,'Cerrar remanente no financiado',()=>route(path(c.id)+'/close-remainder','POST',cmd(c)));
    }
    if(c.status==='VIGENTE' && !c.goodsCases.length && (isCommerce()||isAdmin()))
      btn(box,'Abrir expediente de entrega (sin desembolso)',()=>route(path(c.id)+'/goods-cases','POST',{requestKey:key()}));
    const gb=$('conditionalGoods');gb.hidden=!c.goodsCases.length;gb.replaceChildren();
    for(const g of c.goodsCases)await renderGoods(gb,g,c);
    const tb=$('conditionalTranches');tb.hidden=!c.tranches.length;tb.replaceChildren();
    if(c.tranches.length)title(tb,'Desembolsos simulados por tramo');
    for(const t of c.tranches)await renderTranche(tb,t,c);
  }
  async function renderGoods(parent,g,c){
    goodsCase=await route(`/conditional-goods-cases/${encodeURIComponent(g.id)}`);
    const events=await route(`/conditional-goods-cases/${encodeURIComponent(g.id)}/events`);
    acceptanceEvents=events.filter(e=>e.kind==='ACEPTACION');
    title(parent,'Entrega y conformidad · '+g.status);
    p(parent,'El proveedor registra el despacho; el titular del comercio acepta o rechaza unidades recibidas.');
    parent.append(table(['Línea','Pedido','Despachado','Aceptado','Rechazado','Pendiente'],
      (goodsCase.positions||[]).map(x=>[x.line,x.ordered,x.dispatched,x.accepted,x.rejected,x.pendingReceipt])));
    if(isCommerce()){
      const f=node('form',undefined,'conditional-form');
      const kind=node('select');
      const choices=c.supplierView?['DESPACHO','RETORNO_PROVEEDOR']:['ACEPTACION','RECHAZO'];
      choices.forEach(x=>{const o=node('option',x);o.value=x;kind.append(o);});
      const line=node('select');(goodsCase.positions||[]).forEach(x=>{const o=node('option',`Línea ${x.line}`);o.value=String(x.line);line.append(o);});
      const quantity=node('input');quantity.type='number';quantity.required=true;quantity.min='0.001';quantity.step='0.001';quantity.placeholder='Cantidad en unidad base';
      const evidence=node('input');evidence.type='text';evidence.required=true;evidence.value='SIM-EVIDENCIA-'+key().slice(0,8);evidence.pattern='SIM-[A-Za-z0-9_-]+';
      const b=node('button','Registrar movimiento');b.type='submit';
      f.append(labelled('Movimiento',kind),labelled('Línea',line),labelled('Cantidad',quantity),labelled('Referencia sintética',evidence),b);
      f.onsubmit=run(async()=>{
        await route(`/conditional-goods-cases/${g.id}/movements`,'POST',{
          expectedVersion:Number(goodsCase.version),line:Number(line.value),kind:kind.value,
          quantity:Number(quantity.value),evidenceRef:evidence.value,requestKey:key()
        });await reloadConditional();notice('Movimiento comercial registrado. No se ha creado deuda.');
      });parent.append(f);
    }
    if(acceptanceEvents.length){
      p(parent,'Aceptaciones documentadas (elegibles para asignación solo después de comprobar el tope autorizado):');
      parent.append(table(['Evento de conformidad','Línea','Unidades aceptadas'],acceptanceEvents.map(e=>[e.id,e.line_no,e.quantity])));
      if(isAdmin() && ['VIGENTE','PARCIALMENTE_DESEMBOLSADO'].includes(c.status)){
        const f=node('form',undefined,'conditional-form');
        const ev=node('select');acceptanceEvents.forEach(e=>{const o=node('option',`Línea ${e.line_no} · ${e.quantity} u. · ${e.id.slice(0,8)}`);o.value=e.id;ev.append(o);});
        const qty=node('input');qty.type='number';qty.required=true;qty.min='0.001';qty.step='0.001';qty.value=String(acceptanceEvents[0]?.quantity||'');
        const select=()=>{qty.value=String(acceptanceEvents.find(e=>e.id===ev.value)?.quantity||'');};ev.onchange=select;
        const b=node('button','Reservar tramo sobre conformidad');b.type='submit';
        f.append(labelled('Evento aceptado',ev),labelled('Cantidad a financiar',qty),b);
        f.onsubmit=run(async()=>{await route(path(c.id)+'/funding-allocations','POST',{
          acceptanceEventId:ev.value,quantity:Number(qty.value),expectedVersion:ver(c),requestKey:key()});
          await reloadConditional();notice('Tramo reservado sin crear deuda.');});parent.append(f);
      }
    }
  }
  function labelled(text,el){const wrap=node('label',text);wrap.append(el);return wrap;}
  async function renderTranche(parent,t,c){
    const panel=node('div',undefined,'row');panel.append(node('strong',`Tramo ${t.id.slice(0,8)} · ${t.status}`),node('small',amount(t.amount)));
    parent.append(panel);
    if(isAdmin() && ['ASIGNADO','AUTORIZADO'].includes(t.status)){
      if(t.status==='ASIGNADO')btn(panel,'Autorizar tramo',()=>route(`/conditional-tranches/${t.id}/authorize`,'POST',cmd(t)));
      if(t.status==='AUTORIZADO')btn(panel,'Enviar al banco SIMULADO',()=>route(`/conditional-tranches/${t.id}/send-simulated`,'POST',cmd(t)));
      btn(panel,'Cancelar antes del envío',()=>route(`/conditional-tranches/${t.id}/cancel-before-send`,'POST',cmd(t)));
    }
    if(isAdmin() && ['EN_PROCESO','INCIERTO'].includes(t.status)){
      const sel=node('select');['PENDIENTE','CONFIRMADO','RECHAZADO'].forEach(s=>{const o=node('option',s);o.value=s;sel.append(o);});
      panel.append(labelled('Resultado del banco sintético',sel));
      btn(panel,'Registrar resultado simulado',()=>route(`/conditional-tranches/${t.id}/resolve-simulation`,'POST',{
        eventId:'SIM-'+key(),outcome:sel.value,externalRef:'SIMBANK-'+t.id}));
      p(panel,'PENDIENTE e INCIERTO no generan capital. Ante DISCREPANCIA, requiere conciliación fuera de este formulario.');
    }
    if(t.credit_id && !c.supplierView){
      const position=await route(`/conditional-credits/${t.credit_id}/position`);
      const cr=node('div');cr.append(node('strong',`Obligación del tramo: ${t.credit_id}`));
      const pos=position.position; p(cr,`Capital restante: ${amount(pos.principal)} · intereses devengados: ${amount(pos.earnedInterest)} · mora: ${amount(pos.lateInterest)}`);
      if(isCommerce()||isAdmin()){
        const f=node('form',undefined,'conditional-form');const pay=node('input');pay.type='number';pay.min='0.01';pay.step='0.01';pay.required=true;
        const button=node('button','Registrar pago simulado');button.type='submit';f.append(labelled('Importe S/',pay),button);
        f.onsubmit=run(async()=>{
          const fresh=await route(`/conditional-credits/${t.credit_id}/position`);
          const payments=await route(`/conditional-credits/${t.credit_id}/payment-version`);
          await route(`/conditional-credits/${t.credit_id}/payments-simulated`,'POST',{
            expectedVersion:payments.version,amount:Number(pay.value),requestKey:key()});
          await reloadConditional();notice('Pago de cuota registrado solo en simulación.');
        });cr.append(f);
      }
      panel.append(cr);
    }
    if(t.credit_id)await renderRefunds(panel,t,c);
  }
  async function renderRefunds(parent,t,c){
    const creditId=encodeURIComponent(t.credit_id);
    const disputes=await route(`/conditional-credits/${creditId}/disputes`);
    const panel=node('div',undefined,'conditional-refunds');
    title(panel,'Devoluciones y reintegros del tramo');
    p(panel,'Una disputa o una nota de reintegro NO reducen el capital. Solo la confirmación bancaria simulada genera el ajuste.');
    if(isCommerce()&&!c.supplierView){
      const f=node('form',undefined,'conditional-form');
      const line=node('input');line.type='number';line.min='1';line.step='1';line.required=true;
      const qty=node('input');qty.type='number';qty.min='0.001';qty.step='0.001';qty.required=true;
      const amt=node('input');amt.type='number';amt.min='0.01';amt.step='0.01';amt.required=true;
      const reason=node('input');reason.type='text';reason.maxLength=100;reason.required=true;
      const submit=node('button','Abrir disputa por devolución');submit.type='submit';
      f.append(labelled('Línea financiada',line),labelled('Cantidad devuelta',qty),labelled('Importe S/',amt),labelled('Motivo',reason),submit);
      f.onsubmit=run(async()=>{
        await route(`/conditional-credits/${creditId}/disputes`,'POST',{
          line:Number(line.value),quantity:qty.value,amount:amt.value,reason:reason.value,requestKey:key()});
        await refreshSelected();notice('Disputa registrada. El capital permanece intacto.');
      });panel.append(f);
    }
    if(!disputes.length)p(panel,'Todavía no hay disputas para este tramo.');
    for(const d of disputes){
      const row=node('div',undefined,'row');
      row.append(node('strong',`Disputa ${d.id.slice(0,8)} · ${d.status}`));
      p(row,`Línea ${d.line_no} · ${d.quantity} unidades · ${amount(d.amount)} · ${d.reason}`);
      const note=await route(`/conditional-disputes/${encodeURIComponent(d.id)}/supplier-refund`);
      if(!note.id && d.status==='ABIERTA' && ((isCommerce() && c.supplierView) || isAdmin())){
        const f=node('form',undefined,'conditional-form');
        const amt=node('input');amt.type='number';amt.min='0.01';amt.step='0.01';amt.required=true;amt.value=String(d.amount);
        const ref=node('input');ref.type='text';ref.required=true;ref.maxLength=100;ref.value='SIM-NOTA-'+key().slice(0,8);
        const submit=node('button','Registrar nota del proveedor');submit.type='submit';
        f.append(labelled('Reintegro S/',amt),labelled('Referencia',ref),submit);
        f.onsubmit=run(async()=>{
          await route(`/conditional-disputes/${encodeURIComponent(d.id)}/supplier-refunds`,'POST',{
            amount:amt.value,reference:ref.value,requestKey:key()});
          await refreshSelected();notice('Nota registrada; todavía no hay ajuste de deuda.');
        });row.append(f);
      }
      if(note.id){
        p(row,`Nota de reintegro ${note.id.slice(0,8)} · ${note.status} · ${amount(note.amount)}`);
        if(isAdmin()&&note.status==='REGISTRADA')
          btn(row,'Autorizar reintegro simulado',()=>route(`/conditional-supplier-refunds/${encodeURIComponent(note.id)}/dispatch-simulated`,'POST',{expectedVersion:0,requestKey:key()}));
        const outbox=await route(`/conditional-supplier-refunds/${encodeURIComponent(note.id)}/outbox`);
        if(outbox.id){
          p(row,`Banco simulado · ${outbox.status}`);
          if(isAdmin()&&['EN_PROCESO','INCIERTO'].includes(outbox.status)){
            const sel=node('select');['PENDIENTE','CONFIRMADO','RECHAZADO'].forEach(x=>{const o=node('option',x);o.value=x;sel.append(o);});
            row.append(labelled('Respuesta bancaria sintética',sel));
            btn(row,'Conciliar reintegro',()=>route(`/conditional-refund-outbox/${encodeURIComponent(outbox.id)}/resolve-simulation`,'POST',{
              eventId:'SIM-'+key(),outcome:sel.value,externalRef:outbox.external_ref}));
          }
        }
      }
      panel.append(row);
    }
    if(!c.supplierView){
      const adjustments=await route(`/conditional-credits/${creditId}/adjustments`);
      if(adjustments.length){
        title(panel,'Ajustes contables confirmados');
        panel.append(table(['Secuencia','Fecha de valor','Ajuste de capital'],adjustments.map(a=>[a.sequence_no,a.value_date,amount(a.delta)])));
      }
    }
    parent.append(panel);
  }
  $('conditionalPropose').onsubmit=run(async()=>{
    const id=$('conditionalEvaluation').value;if(!id)throw new Error('No existe evaluación elegible.');
    const c=await route('/conditional-commitments','POST',{evaluationId:id,requestKey:key()});
    selected=c.id;await reloadConditional();notice('Compromiso propuesto. Todavía no hay desembolso.');
  });
  $('conditionalReload').onclick=run(reloadConditional);
  window.conditionalReload=reloadConditional;
  window.conditionalReset=()=>{selected=null;goodsCase=null;acceptanceEvents=[];
    ['conditionalQueue','conditionalDetail','conditionalGoods','conditionalTranches'].forEach(id=>{$(id)?.replaceChildren();if(id!=='conditionalQueue')$(id).hidden=true;});};
})();
