'use strict';
// --- P1-C: Marketplace B2B; C4 remains the only order and financial authority. ---
let mkpCurrentSupplier=null, mkpCatalog=[], mkpCart={}, mkpPendingCreate=null, mkpBusy=false;
let marketplaceCatalogRevision=0, marketplaceSearchReady=false;
let referenceCompanies=[],referenceProducts=[],referenceMode=false;
// referenceEnabled retains its historical meaning: operational real-policy checks.
function referenceEnabled(){return typeof ctx!=='undefined'&&ctx?.commercialFixtures===false;}
function canBrowseReference(){return typeof ctx!=='undefined'&&(ctx?.commercialReferenceBrowse===true||
    (ctx?.commercialReferenceBrowse===undefined&&referenceEnabled()));}
function commercialOrderEnabled(){return typeof ctx!=='undefined'&&(ctx?.commercialFixtures===true||ctx?.commercialRealOrders===true&&ctx?.identity?.role==='COMERCIO');}
function resetMarketplace(){
    marketplaceReleaseMedia();marketplaceCatalogRevision++;marketplaceSearchReady=false;referenceCompanies=[];referenceProducts=[];referenceMode=false;
    mkpCurrentSupplier=null;mkpCatalog=[];mkpCart={};mkpPendingCreate=null;mkpBusy=false;
    if($('mkpContribution'))$('mkpContribution').value='0';
    if($('mkpSearch'))$('mkpSearch').value='';
}

function marketplaceSupplierEnabled(s){return s && s.status==='HABILITADO';}
function marketplaceValidProduct(p){
    if(!p)return false;
    const price=Number(p.price_net),tax=Number(p.tax_rate),discount=Number(p.discount_rate);
    const stock=Number(p.available_base),pack=Number(p.units_per_pack),version=Number(p.version);
    if(referenceEnabled()&&(p.eligible!==false||p.base_unit!=='NIU'||!Number.isInteger(pack)||!['UNIDAD','CAJA','BOLSA','PAQUETE'].includes(p.presentation)||p.presentation==='UNIDAD'&&pack!==1||price<=0||discount>=1||!p.supplier_id))return false;
    return Number.isFinite(price)&&price>=0&&Number.isFinite(tax)&&tax>=0&&tax<=1
      &&Number.isFinite(discount)&&discount>=0&&discount<=1
      &&Number.isFinite(stock)&&stock>0&&Number.isFinite(pack)&&pack>0
      &&Number.isInteger(version)&&version>=0&&Number(p.valid_until)>Date.now();
}
function marketplaceQuantityStep(p){
    return p?.presentation==='UNIDAD'&&p?.base_unit==='KGM'?0.001:1;
}
function marketplaceMaxQuantity(p){
    if(!marketplaceValidProduct(p))return 0;
    const step=marketplaceQuantityStep(p);
    const units=(Number(p.available_base)+1e-9)/Number(p.units_per_pack);
    return Math.min(999999,Math.max(0,Math.floor(units/step)*step));
}
function marketplaceQuantityValid(p,quantity){
    const step=marketplaceQuantityStep(p);
    return Number.isFinite(quantity)&&quantity>=step&&quantity<=marketplaceMaxQuantity(p)+1e-8
      &&Math.abs(quantity/step-Math.round(quantity/step))<1e-7;
}
function marketplaceCommerceReady(c){return !!c && c.representation_status===(referenceEnabled()?'VALIDADO_REAL':'VALIDADO_SIMULACION');}
function marketplaceOrderPayload(commerce, supplier, catalog, cart, contribution, requestKey){
    if(referenceEnabled()&&!commercialOrderEnabled())throw new Error('Pedidos reales deshabilitados.');
    if(!marketplaceCommerceReady(commerce))throw new Error('El comercio necesita validación operativa de la entidad.');
    if(!marketplaceSupplierEnabled(supplier))throw new Error('Proveedor no habilitado para pedidos.');
    const amount=Number(contribution);
    if(referenceEnabled()&&amount!==0)throw new Error('Aportes reales no habilitados.');
    if(!Number.isFinite(amount)||amount<0||Math.abs(amount*100-Math.round(amount*100))>1e-7)
        throw new Error('El aporte debe ser un monto válido en soles, con máximo dos decimales.');
    const lines=Object.entries(cart).map(([productId,quantity])=>{
        const product=catalog.find(p=>p.id===productId);
        if(!product || referenceEnabled()&&product.supplier_id!==supplier.id || !marketplaceQuantityValid(product,quantity))
            throw new Error('El catálogo cambió o alguna cantidad supera el stock disponible.');
        return {productId:product.id,catalogVersion:Number(product.version),
                presentation:product.presentation,quantity};
    });
    if(!lines.length || lines.length>50)throw new Error('Selecciona entre 1 y 50 productos.');
    if(!/^[A-Za-z0-9_-]{8,80}$/.test(requestKey))throw new Error('Identificador de operación inválido.');
    return {commerceId:commerce.id,supplierId:supplier.id,requestKey,
            declaredContribution:amount,shipping:0,lines};
}
function marketplaceReconcileCart(previousCatalog,nextCatalog,cart,supplierId){
    const retained={};
    for(const [id,qty] of Object.entries(cart)){
        const before=previousCatalog.find(p=>p.id===id),after=nextCatalog.find(p=>p.id===id);
        if(before&&after&&Number(before.version)===Number(after.version)
            &&(!referenceEnabled()||after.supplier_id===supplierId)
            &&marketplaceQuantityValid(after,qty))retained[id]=qty;
    }
    return retained;
}
function marketplaceSearchText(value){
    return String(value??'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLocaleLowerCase('es-PE').trim();
}
function marketplaceReferenceMatches(p,query,category){
    const q=marketplaceSearchText(query);
    return (!category||String(p.category??'')===category)&&(!q||
        marketplaceSearchText([p.id,p.display_name,p.brand,p.category,...(p.listings||[]).map(l=>l.company_name)].join(' ')).includes(q));
}
function marketplaceSearchAvailability(ready){
    marketplaceSearchReady=ready;
    for(const id of ['mkpSearch','mkpCategory','mkpClearFilters'])$(id).disabled=!ready;
}
function marketplaceSearchMode(mode,products=[]){
    marketplaceSearchAvailability(false);
    const directory=mode==='companies';
    $('marketplace').dataset.catalogMode=mode;
    $('mkpSearchLabel').textContent=directory?'Buscar empresa':'Buscar producto';
    $('mkpSearch').placeholder=directory?'Nombre de la empresa':'Nombre, marca o producto';
    $('mkpSearch').value='';
    $('mkpCategoryGroup').hidden=mode!=='reference';
    const categories=[...new Set(products.map(p=>String(p.category??'')).filter(Boolean))].sort((a,b)=>a.localeCompare(b,'es'));
    options('mkpCategory',[{id:'',label:'Todas las categorías'},...categories.map(id=>({id,label:id}))],'label');
    $('mkpCategory').value='';
    $('mkpModeLabel').textContent=mode==='reference'||(directory&&referenceMode)
      ?'Catálogo referencial · stock y precios no confirmados'
      :referenceEnabled()?'Ofertas revisadas · sin pagos ni financiación real':'Catálogo de simulación';
    $('mkpCatalogHeading').textContent=mode==='reference'?'Publicaciones de referencia':'Ofertas del proveedor';
}
function marketplaceMessage(message){
    $('mkpStatus').textContent=message;
}
function marketplaceReadiness(){
    const selected=shops.find(c=>c.id===$('mkpCommerce').value)||
      shops.find(c=>c.id===dashCommerceSelection);
    const node=$('mkpReadiness'),label=$('mkpReadinessText'),action=$('mkpGoActivation');
    const failed=platformLoadFailures.includes('Comercios');
    const ready=!failed&&marketplaceCommerceReady(selected);
    node.dataset.state=failed?'error':ready?'ready':'pending';
    node.querySelector('.product-market-readiness__symbol').textContent=failed?'!':ready?'✓':'!';
    label.textContent=failed
      ?'No se pudo verificar la habilitación comercial. Actualiza antes de crear un pedido.'
      :ready?'Representación comercial validada. La habilitación de pedidos y financiamiento es independiente.'
      :selected?'Tu comercio está registrado, pero la entidad aún debe habilitar su representación para crear pedidos.'
      :'No se encontró un comercio asociado. Consulta tu perfil y su vinculación con la entidad.';
    action.hidden=ready||failed||!['COMERCIO','ENTIDAD_ADMIN'].includes(ctx?.identity?.role);
}
function marketplaceSetCommerce(){
    const previous=$('mkpCommerce').value;
    options('mkpCommerce',shops,c=>(c.display_name||c.id)+' · '+(c.representation_status||'SIN PERFIL'));
    if(!mkpPendingCreate&&dashCommerceSelection&&shops.some(c=>c.id===dashCommerceSelection)){
      if(previous&&previous!==dashCommerceSelection)mkpCart={};
      $('mkpCommerce').value=dashCommerceSelection;
    }
    const selected=shops.find(c=>c.id===$('mkpCommerce').value);
    marketplaceReadiness();
    $('mkpCommerceNote').textContent=!shops.length
      ? 'No hay un comercio vinculado visible. Consulta el directorio o a la entidad.'
      : marketplaceCommerceReady(selected)
        ? 'Comercio con representación validada.'
        : 'Este comercio necesita validación operativa de la entidad antes de crear pedidos. Su registro de identidad no autoriza por sí solo operaciones comerciales.';
}
function marketplaceRenderSuppliers(){
    const grid=$('mkpSuppliersGrid');
    grid.replaceChildren();
    if(canBrowseReference())action(grid,'Volver al catálogo referencial',openReferenceDirectory);
    const available=suppliers.filter(marketplaceSupplierEnabled);
    if(platformLoadFailures.includes('Proveedores')){
        grid.append(node('p','No se pudo consultar la lista de proveedores. Actualiza e inténtalo de nuevo.','muted'));
        marketplaceMessage('Consulta de proveedores no disponible. No interpretamos un fallo de red como catálogo vacío.');
        return;
    }
    if(!available.length){
        grid.append(node('p','Aún no hay proveedores habilitados para esta entidad. La entidad debe validar un proveedor y su catálogo antes de recibir pedidos.','muted'));
        marketplaceMessage('No hay proveedores habilitados.');
        return;
    }
    marketplaceMessage(available.length+' proveedor(es) habilitado(s) para explorar.');
    const q=marketplaceSearchText($('mkpSearch').value);
    for(const supplier of available){
        if(q&&!marketplaceSearchText(supplier.display_name).includes(q))continue;
        const card=node('div',undefined,'mkp-supplier-card');
        card.append(node('h3',supplier.display_name||'Proveedor'),
                    node('p','Habilitado para simulación · '+(supplier.tax_reference||'Referencia no informada'),'muted'));
        const button=node('button','Ver catálogo','button--ghost button--small');
        button.type='button';
        button.onclick=run(async()=>{await openSupplierStore(supplier);});
        card.append(button);
        grid.append(card);
    }
    if(!available.some(s=>!q||marketplaceSearchText(s.display_name).includes(q)))grid.append(node('p','No hay proveedores que coincidan con la búsqueda.','muted'));
}
async function initMarketplace(){
    if(ctx?.identity?.role!=='COMERCIO'&&ctx?.identity?.role!=='ENTIDAD_ADMIN'){
        marketplaceSearchAvailability(false);
        $('mkpSuppliersGrid').replaceChildren(node('p','Este módulo de compra requiere un comercio autorizado.','muted'));
        $('mkpStoreView').hidden=true;
        marketplaceMessage('Operación no disponible para este rol.');
        return;
    }
    marketplaceSetCommerce();
    if(mkpPendingCreate&&mkpCurrentSupplier){
        marketplaceSearchAvailability(false);
        $('mkpSuppliersGrid').hidden=true;
        $('mkpStoreView').hidden=false;
        $('mkpBack').hidden=false;
        marketplaceMessage('El guardado anterior no quedó confirmado. Reintenta con la misma clave sin cambiar el pedido.');
        updateCartUI();
        return;
    }
    $('mkpStoreView').hidden=true;
    $('mkpSuppliersGrid').hidden=false;
    $('mkpBack').hidden=true;
    $('mkpTitle').textContent='Selecciona un proveedor';
    if(canBrowseReference()){await openReferenceDirectory();return;}
    openSimulationDirectory();
}
function openSimulationDirectory(){
    if(mkpPendingCreate||mkpBusy||ctx?.commercialFixtures!==true)throw new Error('Simulación no disponible.');
    marketplaceReleaseMedia();++marketplaceCatalogRevision;
    referenceMode=false;referenceCompanies=[];referenceProducts=[];mkpCatalog=[];mkpCart={};mkpCurrentSupplier=null;
    $('mkpStoreView').hidden=true;$('mkpSuppliersGrid').hidden=false;$('mkpBack').hidden=true;
    $('mkpTitle').textContent='Proveedores de simulación';$('mkpCartPanel').hidden=false;
    marketplaceSearchMode('companies');marketplaceSearchAvailability(true);marketplaceRenderSuppliers();
}
async function openSupplierStore(supplier){
    if(mkpPendingCreate||mkpBusy)throw new Error('Primero resuelve el guardado pendiente.');
    if(referenceEnabled()&&!commercialOrderEnabled())throw new Error('Pedidos reales deshabilitados.');
    marketplaceReleaseMedia();referenceMode=false;$('mkpCartPanel').hidden=false;$('mkpBuyerPanel').hidden=false;
    if(referenceEnabled()){$('mkpContribution').value='0';$('mkpFinanceControls').hidden=true;}else $('mkpFinanceControls').hidden=false;
    if(mkpPendingCreate)throw new Error('Primero reintenta el guardado pendiente del pedido.');
    const requestId=++marketplaceCatalogRevision;
    const epoch=workspaceRuntime.current();
    marketplaceSearchMode('operational');
    if(!marketplaceSupplierEnabled(supplier))throw new Error('El proveedor ya no está habilitado.');
    const previous=mkpCurrentSupplier?.id;
    const previousCatalog=previous===supplier.id?mkpCatalog:[];
    const previousCart=previous===supplier.id?mkpCart:{};
    mkpCurrentSupplier=supplier;
    mkpCatalog=[];mkpCart={};
    updateCartUI();
    $('mkpSuppliersGrid').hidden=true;
    $('mkpStoreView').hidden=false;
    $('mkpBack').hidden=false;
    $('mkpTitle').textContent='Catálogo · '+(supplier.display_name||'Proveedor');
    $('mkpTitle').tabIndex=-1;
    $('mkpTitle').focus?.({preventScroll:true});
    $('mkpProductsGrid').replaceChildren(node('p','Cargando catálogo autorizado...','muted'));
    marketplaceMessage('Consultando productos, versiones y stock de C4.');
    try{
        const result=await call('/suppliers/'+encodeURIComponent(supplier.id)+'/catalog');
        if(requestId!==marketplaceCatalogRevision||!workspaceRuntime.isCurrent(epoch))return;
        if(!Array.isArray(result))throw new Error('Respuesta de catálogo inválida.');
        mkpCatalog=referenceEnabled()?result.filter(p=>p.supplier_id===supplier.id):result;
        mkpCart=marketplaceReconcileCart(previousCatalog,mkpCatalog,previousCart,supplier.id);
        if(Object.keys(previousCart).length!==Object.keys(mkpCart).length)
            notice('El catálogo cambió. Revisa los productos retirados del carrito.',true);
        marketplaceSearchAvailability(true);
        renderOperationalProducts();
    }catch(error){
        if(requestId!==marketplaceCatalogRevision||!workspaceRuntime.isCurrent(epoch))return;
        marketplaceSearchAvailability(false);
        mkpCatalog=[];
        mkpCart={};
        $('mkpProductsGrid').replaceChildren();
        const note=node('div',undefined,'product-empty-state');
        note.append(node('h3','No se pudo consultar el catálogo'),
                    node('p','El proveedor podría tener productos, pero C4 no respondió. No crearemos un pedido sin verificar sus versiones y el stock.'));
        const retry=node('button','Reintentar catálogo','product-state-action');
        retry.type='button';
        retry.onclick=run(()=>openSupplierStore(supplier));
        note.append(retry);
        $('mkpProductsGrid').append(note);
        marketplaceMessage('Catálogo temporalmente no disponible. Reintenta la consulta.');
    }
    updateCartUI();
}
function renderOperationalProducts(){
        const target=$('mkpProductsGrid');
        target.replaceChildren();
        const valid=mkpCatalog.filter(p=>marketplaceMaxQuantity(p)>0);
        const query=marketplaceSearchText($('mkpSearch').value);
        const visible=valid.filter(p=>!query||marketplaceSearchText([p.display_name,p.sku,p.presentation].join(' ')).includes(query));
        if(!valid.length){
            target.append(node('p',mkpCatalog.length
              ? 'No hay productos con vigencia y stock disponibles. El proveedor debe actualizar su catálogo.'
              : 'Este proveedor todavía no tiene productos registrados.','muted'));
            marketplaceMessage('Sin productos disponibles para pedir.');
        }else{
            for(const product of visible){
                const card=node('div',undefined,'mkp-product-card');
                const pack=Number(product.units_per_pack);
                card.append(node('h4',product.display_name||product.sku),
                    node('small',product.presentation+' · '+pack+' '+product.base_unit+' por presentación','muted'),
                    node('p','Neto por presentación: '+money(Number(product.price_net))+' (antes de impuestos y descuentos)','muted'),
                    node('p','Stock disponible: '+marketplaceMaxQuantity(product)+' presentaciones','muted'),
                    node('p',product.eligible?'Marcado elegible en catálogo; sujeto a evaluación.':'No elegible para financiación.','muted'));
                const button=node('button','Agregar al pedido','button--ghost button--small');
                button.type='button';
                button.setAttribute('aria-label','Agregar '+(product.display_name||product.sku)+' al pedido');
                button.onclick=()=>addToCart(product.id);
                card.append(button);
                target.append(card);
            }
            if(!visible.length)target.append(node('p','Sin productos que coincidan con la búsqueda.','muted'));
            marketplaceMessage(visible.length+' de '+valid.length+' producto(s) disponibles. Los importes finales los determina C4 al guardar el borrador.');
        }
}
function addToCart(productId){
    if(mkpPendingCreate||mkpBusy||referenceMode||(referenceEnabled()&&!commercialOrderEnabled()))return;
    const product=mkpCatalog.find(p=>p.id===productId);
    if(!product||!marketplaceValidProduct(product)||referenceEnabled()&&product.supplier_id!==mkpCurrentSupplier?.id)return;
    if(!mkpCart[productId]&&Object.values(mkpCart).filter(q=>q>0).length>=50){
        notice('Máximo 50 productos por pedido.',true);return;
    }
    const increment=marketplaceQuantityStep(product);
    if((mkpCart[productId]||0)+increment>marketplaceMaxQuantity(product)+1e-8){
        notice('La cantidad supera el stock disponible del catálogo.',true);return;
    }
    mkpCart[productId]=Number(((mkpCart[productId]||0)+increment).toFixed(3));
    updateCartUI();
}
function updateCartUI(){
    const target=$('mkpCartItems');
    target.replaceChildren();
    let estimated=0,count=0;
    for(const [id,qty] of Object.entries(mkpCart)){
        const p=mkpCatalog.find(product=>product.id===id);
        if(!p||!marketplaceQuantityValid(p,qty))continue;
        count++;
        const net=Number(p.price_net),tax=Number(p.tax_rate),discount=Number(p.discount_rate);
        estimated+=qty*net*(1-discount)*(1+tax);
        const row=node('div',undefined,'mkp-cart-item'),info=node('div');
        info.append(node('strong',p.display_name||p.sku),
                    node('small',qty+' × '+p.presentation+' · valor aproximado: '+money(qty*net*(1-discount)*(1+tax)),'muted'));
        const controls=node('div',undefined,'mkp-cart-item-controls');
        const minus=node('button','−','mkp-btn-sm'),plus=node('button','+','mkp-btn-sm');
        minus.type=plus.type='button';
        const qtyLabel=marketplaceQuantityStep(p)<1?'0.001 kg':'1 presentación';
        minus.setAttribute('aria-label','Reducir '+qtyLabel+' de '+(p.display_name||p.sku));
        plus.setAttribute('aria-label','Añadir '+qtyLabel+' de '+(p.display_name||p.sku));
        minus.disabled=!!mkpPendingCreate||mkpBusy;
        plus.disabled=!!mkpPendingCreate||mkpBusy||qty+marketplaceQuantityStep(p)>marketplaceMaxQuantity(p)+1e-8;
        minus.onclick=()=>{if(mkpPendingCreate||mkpBusy)return;mkpCart[id]=Number((mkpCart[id]-marketplaceQuantityStep(p)).toFixed(3));if(mkpCart[id]<=0)delete mkpCart[id];updateCartUI();};
        plus.onclick=()=>addToCart(id);
        controls.append(minus,node('span',String(qty)),plus);
        row.append(info,controls);target.append(row);
    }
    if(!count)target.append(node('p','El carrito está vacío. Selecciona un producto del catálogo.','muted'));
    $('mkpCartCount').textContent=count+' producto(s) seleccionado(s)';
    $('mkpSubtotal').textContent=money(estimated);
    const contribution=Number($('mkpContribution').value);
    const contributionValid=$('mkpContribution').value.trim()!==''&&Number.isFinite(contribution)
      &&contribution>=0&&Math.abs(contribution*100-Math.round(contribution*100))<1e-7
      &&contribution<=Math.round(estimated*100)/100;
    $('mkpFinanceable').textContent=contributionValid?money(Math.max(0,estimated-contribution)):'No calculable';
    const commerce=shops.find(c=>c.id===$('mkpCommerce').value);
    $('mkpCommerceNote').textContent=marketplaceCommerceReady(commerce)
      ? 'Comercio con representación validada.'
      : 'Comercio sin validación operativa. Pide al administrador de la entidad que valide su representación.';
    $('mkpCommerce').disabled=!!mkpPendingCreate||mkpBusy;
    $('mkpContribution').disabled=!!mkpPendingCreate||mkpBusy;
    $('mkpBack').disabled=!!mkpPendingCreate||mkpBusy;
    $('mkpCheckout').disabled=referenceMode||(referenceEnabled()&&!commercialOrderEnabled())||mkpBusy||(!mkpPendingCreate&&(!count||!contributionValid||!marketplaceCommerceReady(commerce)));
    $('mkpCheckout').textContent=mkpPendingCreate?'Reintentar sin duplicar el pedido':'Guardar borrador del pedido';
    $('mkpCheckout').setAttribute('aria-busy',mkpBusy?'true':'false');
    $('mkpCartNote').textContent=mkpPendingCreate
      ? 'Operación sin confirmación. No modifiques ni dupliques el pedido; vuelve a intentar con la misma clave.'
      : !contributionValid?'Introduce un aporte entre S/ 0 y el subtotal aproximado, con dos decimales.'
      : 'Los totales son orientativos. C4 determinará el importe exacto y creará un BORRADOR, no un crédito ni un envío al proveedor.';
}
async function marketplaceSaveDraft(){
    if(mkpBusy)return;
    if(referenceMode||(referenceEnabled()&&!commercialOrderEnabled()))throw new Error('Compra no habilitada.');
    if(!mkpPendingCreate){
        const commerce=shops.find(c=>c.id===$('mkpCommerce').value);
        mkpPendingCreate=marketplaceOrderPayload(commerce,mkpCurrentSupplier,mkpCatalog,mkpCart,
            $('mkpContribution').value,key());
    }
    mkpBusy=true;
    updateCartUI();
    let savedId=null;
    try{
        const saved=await call('/orders','POST',mkpPendingCreate);
        savedId=saved?.order?.id;
        if(!savedId)throw new Error('Respuesta sin identificador: consulta el historial antes de repetir.');
        // C4 responded with a committed, authorized order. Never re-POST because subsequent rendering fails.
        mkpPendingCreate=null;
        mkpCart={};
        mkpCurrentSupplier=null;
        mkpCatalog=[];
        try{
            await reload();
            show('orders');
            await detail(savedId);
        }catch(renderError){
            console.warn('Pedido guardado; la vista no pudo actualizarse',renderError);
            show('orders');
        }
        notice('Borrador registrado en C4. Envíalo desde el detalle cuando corresponda.');
    }catch(error){
        if(savedId){
            notice('Pedido registrado. Consulta su estado en Pedidos.',true);
        }else if([400,403,404,409,422].includes(error.httpStatus)){
            // A definitive 4xx rejection is not a possibly committed order.
            mkpPendingCreate=null;
            marketplaceMessage('C4 rechazó el borrador: '+error.message+'. Ajusta el pedido y vuelve a guardarlo.');
        }else{
            // Timeout, 5xx, malformed success or network failure: do not rotate the idempotency key.
            marketplaceMessage('La confirmación del guardado es desconocida. Conservamos exactamente la misma solicitud para reintentar con su clave original.');
        }
        throw error;
    }finally{
        mkpBusy=false;
        updateCartUI();
    }
}
if($('mkpContribution'))$('mkpContribution').oninput=updateCartUI;
if($('mkpCommerce'))$('mkpCommerce').onchange=()=>{
  if(mkpPendingCreate)return;
  dashCommerceSelection=$('mkpCommerce').value;
  mkpCart={};
  workspaceRuntime.invalidateModules('finance','risk','origination','servicing','receipts','financing');
  window.MeduDHAIFinancing?.selectCommerce(dashCommerceSelection);
  marketplaceReadiness();
  updateCartUI();
};
if($('mkpBack'))$('mkpBack').onclick=run(async()=>{if(!mkpPendingCreate&&!mkpBusy){if(!referenceMode&&ctx?.commercialFixtures===true)openSimulationDirectory();else await initMarketplace();}});
if($('mkpCheckout'))$('mkpCheckout').onclick=run(marketplaceSaveDraft);
function marketplaceApplySearch(){
    if(!marketplaceSearchReady||mkpBusy||mkpPendingCreate)return;
    if($('mkpStoreView').hidden){if(referenceMode)renderReferenceCompanies();else marketplaceRenderSuppliers();}
    else if(referenceMode)renderReferenceProducts();else if(mkpCurrentSupplier)renderOperationalProducts();
}
if($('mkpSearch'))$('mkpSearch').oninput=marketplaceApplySearch;
if($('mkpCategory'))$('mkpCategory').onchange=marketplaceApplySearch;
if($('mkpClearFilters'))$('mkpClearFilters').onclick=()=>{
    $('mkpSearch').value='';$('mkpCategory').value='';marketplaceApplySearch();
};
if($('mkpGoDirectory'))$('mkpGoDirectory').onclick=()=>show('directory');
if($('mkpGoActivation'))$('mkpGoActivation').onclick=()=>show('directory');


async function openReferenceDirectory(){
 if(!canBrowseReference()||mkpPendingCreate||mkpBusy)throw new Error('Consulta referencial no disponible.');
 marketplaceReleaseMedia();
 const id=++marketplaceCatalogRevision,epoch=workspaceRuntime.current();
 referenceMode=true;referenceCompanies=[];referenceProducts=[];mkpCatalog=[];mkpCart={};mkpCurrentSupplier=null;
 $('mkpStoreView').hidden=true;$('mkpSuppliersGrid').hidden=false;$('mkpBack').hidden=true;$('mkpCartPanel').hidden=true;
 marketplaceSearchMode('companies');$('mkpTitle').textContent='Empresas y productos';
 $('mkpSuppliersGrid').replaceChildren(node('p','Consultando R08…','muted'));
 try{const r=await call('/reference/companies');
 if(id!==marketplaceCatalogRevision||!workspaceRuntime.isCurrent(epoch))return;
 if(!r.available){$('mkpSuppliersGrid').replaceChildren(node('p','Catálogo R08 pendiente de carga.','muted'));marketplaceMessage('Datos no instalados.');return;}
 if(!Array.isArray(r.companies))throw new Error('Directorio inválido');
 referenceCompanies=r.companies;marketplaceSearchAvailability(true);renderReferenceCompanies();
 }catch(e){if(id!==marketplaceCatalogRevision||!workspaceRuntime.isCurrent(epoch))return;marketplaceSearchAvailability(false);marketplaceMessage('No se pudo consultar R08.');$('mkpSuppliersGrid').replaceChildren(node('p','Consulta no disponible; vuelve a intentarlo.','muted'));throw e;}
}
function renderReferenceCompanies(){
 marketplaceReleaseMedia();const grid=$('mkpSuppliersGrid'),q=marketplaceSearchText($('mkpSearch').value);grid.replaceChildren();
 let shown=0;
 const all=node('div',undefined,'mkp-supplier-card');all.append(node('h3','Todos los productos'));action(all,'Explorar catálogo',()=>openReferenceStore(null));if(ctx?.commercialFixtures===true)action(all,'Ver proveedores de simulación',openSimulationDirectory);grid.append(all);
 for(const c of referenceCompanies){
 if(q&&!marketplaceSearchText(c.display_name).includes(q))continue;
 shown++;
 const card=node('div',undefined,'mkp-supplier-card');card.append(marketplaceMedia('COMPANY',c),node('h3',c.display_name),
 node('p',(c.roles||[]).join(' · '),'muted'),node('p',c.manufacturer_product_count?c.manufacturer_product_count+' productos del fabricante':c.listing_count?c.listing_count+' publicaciones de referencia':'Catálogo pendiente','muted'));
 action(card,'Ver catálogo',()=>openReferenceStore(c));
 if(commercialOrderEnabled()&&c.can_order===true&&c.operational_supplier_id)action(card,'Ver ofertas revisadas',()=>openSupplierStore({id:c.operational_supplier_id,display_name:c.display_name,status:'HABILITADO'}));
 grid.append(card);}
 if(!shown)grid.append(node('p','Sin empresas que coincidan con la búsqueda.','muted'));
 marketplaceMessage(shown+' de '+referenceCompanies.length+' empresas y canales de referencia; no implica afiliación comercial.');
}
async function openReferenceStore(company){
 if(!canBrowseReference()||mkpPendingCreate||mkpBusy)throw new Error('Consulta referencial no disponible.');
 marketplaceReleaseMedia();
 const id=++marketplaceCatalogRevision,epoch=workspaceRuntime.current();referenceMode=true;referenceProducts=[];mkpCatalog=[];mkpCart={};mkpCurrentSupplier=null;
 $('mkpSuppliersGrid').hidden=true;$('mkpStoreView').hidden=false;$('mkpBack').hidden=false;$('mkpCartPanel').hidden=true;$('mkpBuyerPanel').hidden=true;$('mkpSearch').value='';
 marketplaceSearchMode('reference');
 $('mkpTitle').textContent=company?company.display_name:'Todos los productos';
 $('mkpProductsGrid').replaceChildren(node('p','Consultando publicaciones…','muted'));
 try{const r=await call('/reference/catalog'+(company?'?company='+encodeURIComponent(company.id):''));
 if(id!==marketplaceCatalogRevision||!workspaceRuntime.isCurrent(epoch))return;
 if(!r.available||!Array.isArray(r.products))throw new Error('Catálogo no disponible.');
 referenceProducts=r.products;marketplaceSearchMode('reference',referenceProducts);marketplaceSearchAvailability(true);renderReferenceProducts();
 }catch(e){if(id!==marketplaceCatalogRevision||!workspaceRuntime.isCurrent(epoch))return;marketplaceSearchAvailability(false);marketplaceMessage('Catálogo referencial no disponible.');$('mkpProductsGrid').replaceChildren(node('p','Consulta no disponible.','muted'));throw e;}
}
function renderReferenceProducts(){
 marketplaceReleaseMedia();const grid=$('mkpProductsGrid'),q=$('mkpSearch').value,category=$('mkpCategory').value;grid.replaceChildren();
 let shown=0;
 for(const p of referenceProducts){
 if(!marketplaceReferenceMatches(p,q,category))continue;
 shown++;
 const card=node('div',undefined,'mkp-product-card');card.append(marketplaceMedia('PRODUCT',p),node('h4',p.display_name),node('small',[p.brand,p.category].filter(Boolean).join(' · '),'muted'));
 if(p.net_content?.value!=null)card.append(node('small',p.net_content.value+' '+(p.net_content.unit||''),'muted'));
 if(!p.listings.length)card.append(node('p','Sin vendedor identificado','muted'));
 for(const l of p.listings){const line=node('div',undefined,'row');line.append(node('strong',l.company_name),node('small',l.presentation+' × '+l.factor),node('p',l.price_public_pen==null?'Precio no informado':'Precio público: '+money(Number(l.price_public_pen))),node('small',(l.price_reference==='CONSULTA_WEB_REFERENCIAL'?'Consulta web (precio referencial): ':'Observación: ')+l.observed_on+' · stock no confirmado','muted'));if(l.price_reference&&l.price_public_pen!=null&&Number(l.factor)>1)line.append(node('small','Equivalente por unidad: '+money(Number(l.price_public_pen)/Number(l.factor)),'muted'));if(l.price_regular_pen!=null)line.append(node('small','Precio regular publicado: '+money(Number(l.price_regular_pen)),'muted'));try{const url=new URL(l.source_url);if(url.protocol==='https:'){const link=node('a','Consultar fuente');link.href=url.href;link.target='_blank';link.rel='noopener noreferrer';line.append(link);}}catch(e){}card.append(line);}
 grid.append(card);}
 if(!grid.children.length)grid.append(node('p','Sin publicaciones que coincidan.','muted'));
 marketplaceMessage(shown+' de '+referenceProducts.length+' productos. Precios públicos referenciales, no ofertas de compra ni stock confirmado.');
}

// Media is fetched only for reviewed thumbnail assignments and visible cards.
let marketplaceMediaGeneration=0,marketplaceMediaObserver=null,marketplaceMediaActive=0;
const marketplaceMediaQueue=[],marketplaceMediaUrls=new Set();
function marketplaceReleaseMedia(){
    marketplaceMediaGeneration++;
    marketplaceMediaObserver?.disconnect();marketplaceMediaObserver=null;
    marketplaceMediaQueue.length=0;
    for(const u of marketplaceMediaUrls)URL.revokeObjectURL(u);
    marketplaceMediaUrls.clear();
}
function marketplaceLeave(){++marketplaceCatalogRevision;marketplaceReleaseMedia();}
function marketplaceMediaDrain(){
    while(marketplaceMediaActive<4&&marketplaceMediaQueue.length){
        const job=marketplaceMediaQueue.shift();
        if(job.generation!==marketplaceMediaGeneration)continue;
        marketplaceMediaActive++;
        (async()=>{
            try{
                const blob=await api('/commercial/reference/media/'+job.kind+'/'+encodeURIComponent(job.id),'GET',undefined,true,false,true);
                if(job.generation!==marketplaceMediaGeneration||!workspaceRuntime.isCurrent(job.epoch)||!job.box.isConnected)return;
                const actual=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',await blob.arrayBuffer())),b=>b.toString(16).padStart(2,'0')).join('');
                if(actual!==job.sha)throw Error('Medio desactualizado');
                if(job.generation!==marketplaceMediaGeneration||!workspaceRuntime.isCurrent(job.epoch)||!job.box.isConnected)return;
                const u=URL.createObjectURL(blob);marketplaceMediaUrls.add(u);
                const image=node('img');image.alt=job.name;image.width=160;image.height=120;
                image.style.objectFit='contain';image.style.maxWidth='100%';
                image.onerror=()=>{URL.revokeObjectURL(u);marketplaceMediaUrls.delete(u);job.box.replaceChildren(node('small','Imagen no disponible','muted'));};
                image.src=u;job.box.replaceChildren(image);
            }catch(e){if(job.generation===marketplaceMediaGeneration&&workspaceRuntime.isCurrent(job.epoch)&&job.box.isConnected)job.box.replaceChildren(node('small','Imagen no disponible','muted'));}
            finally{marketplaceMediaActive--;marketplaceMediaDrain();}
        })();
    }
}
function marketplaceMedia(kind,item){
    const box=node('div',undefined,'mkp-reference-media');
    box.append(node('small',kind==='COMPANY'?'Logotipo pendiente':'Fotografía pendiente','muted'));
    if(!/^[a-f0-9]{64}$/.test(item.media_sha||'')||typeof api!=='function')return box;
    const job={box,kind,id:item.id,sha:item.media_sha,name:item.display_name,epoch:workspaceRuntime.current(),generation:marketplaceMediaGeneration};
    box.replaceChildren(node('small','Imagen disponible','muted'));
    if(typeof IntersectionObserver!=='function'){marketplaceMediaQueue.push(job);queueMicrotask(marketplaceMediaDrain);return box;}
    if(!marketplaceMediaObserver)marketplaceMediaObserver=new IntersectionObserver(entries=>{
        for(const entry of entries){
            if(!entry.isIntersecting)continue;
            const queued=entry.target.__catalogMediaJob;
            if(!queued||queued.generation!==marketplaceMediaGeneration)continue;
            marketplaceMediaObserver?.unobserve(entry.target);marketplaceMediaQueue.push(queued);
        }
        marketplaceMediaDrain();
    },{rootMargin:'120px'});
    box.__catalogMediaJob=job;marketplaceMediaObserver.observe(box);
    return box;
}
