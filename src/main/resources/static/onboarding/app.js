
    function showToast(message, isError = false) {
        const container = document.getElementById('toast-container');
        if (!container) return;
        const toast = document.createElement('div');
        toast.className = 'toast' + (isError ? ' error' : '');
        toast.innerText = message;
        container.appendChild(toast);
        setTimeout(() => {
            toast.classList.add('fade-out');
            setTimeout(() => toast.remove(), 300);
        }, 4000);
    }
const email = document.getElementById('email');
const commerceName = document.getElementById('commerceName');
const dni = document.getElementById('dni');
const dob = document.getElementById('dob');
const address = document.getElementById('address');
const fullName = document.getElementById('fullName');

const steps = document.querySelectorAll('.step');
function showStep(index) {
    steps.forEach(s => s.classList.remove('active'));
    document.getElementById('step' + (index === 0 ? '1' : index === 1 ? '1b' : index)).classList.add('active');
}

function goToStep(id) {
    steps.forEach(s => s.classList.remove('active'));
    const el = document.getElementById(id);
    if(!el || !Array.from(steps).includes(el)) throw new Error('Paso de registro desconocido');
    el.classList.add('active');
    currentStep = id;
    syncRestart();

    const pId = 'p_' + id;
    let foundActive = false;
    document.querySelectorAll('.progress-step').forEach(p => {
        p.classList.remove('active');
        p.removeAttribute('aria-current');
        if (!foundActive && p.id !== pId) {
            p.style.backgroundColor = 'var(--green-700, #15803d)';
            p.style.color = 'white';
        } else if (p.id === pId) {
            p.classList.add('active');
            p.setAttribute('aria-current','step');
            p.style.backgroundColor = '';
            p.style.color = '';
            foundActive = true;
        } else {
            p.style.backgroundColor = '';
            p.style.color = '';
        }
    });
}

let currentSessionId = null;
let currentSecretKey = null;
let currentEntityId = null;
let basicMode = false;
let disposeBasicCamera = null;
let refreshBasicCamera = null;
window.addEventListener('pagehide', () => { if(disposeBasicCamera) disposeBasicCamera(); });
let identityProvenance = 'LAB_SIMULATED';
let startBusy = false;
let resendTimer = null;
let finalizing = false;
let finalOutcomeUnknown = false;
let currentStep = 'step1';
let resendReady = false;
const restartButton = document.getElementById('btnRestartRegistration');
function activeStep(id) { return currentStep === id; }
function syncRestart() {
    restartButton.hidden = currentStep === 'step1' || currentStep === 'step6' || finalOutcomeUnknown;
    restartButton.disabled = startBusy || finalizing || finalOutcomeUnknown;
}
function setStartBusy(value) {
    startBusy = value;
    syncRestart();
    document.getElementById('btnResendOtp').disabled = value || !resendReady;
    if(refreshBasicCamera) refreshBasicCamera();
}
function stopOtpTimer() {
    clearInterval(resendTimer);
    resendTimer = null;
    resendReady = false;
    document.getElementById('btnResendOtp').disabled = true;
}
function clearCredentials() {
    currentSessionId = null;
    currentSecretKey = null;
    document.getElementById('otpCode').value = '';
    document.getElementById('password').value = '';
    document.getElementById('confirmPassword').value = '';
}
function clearBasicPhotos() {
    if (disposeBasicCamera) { disposeBasicCamera(); disposeBasicCamera=null; }
    document.getElementById('biometricStatus').classList.remove('identity-result-success','identity-result-error','identity-result-pending');
    if (!basicMode) return;
    const panel = document.getElementById('basicPhotoPanel');
    panel.replaceChildren(); panel.hidden = true;
    document.getElementById('btnCapture').hidden = false;
    document.getElementById('basicStepTitle').textContent = 'Paso 4: Simulación de identidad';
    document.getElementById('basicStepLabel').textContent = 'Simulación';
}
function clearDraft() {
    clearCredentials();
    clearBasicPhotos();
    basicMode = false;
    identityProvenance = 'LAB_SIMULATED';
    for (const id of ['commerceName','email','fullName','dni','dob','address','ruc','activity','monthlySales','businessAgeMonths','operatingExpenses','externalDebt','bureauConsent'])
        document.getElementById(id).value = '';
    document.getElementById('legalConsent').checked = false;
    for (const id of ['lblEmail','lblEntity','biometricStatus','passwordError','otpError'])
        document.getElementById(id).textContent = '';
    for (const id of ['otpError','dobError','rucError','passwordError']) document.getElementById(id).style.display = 'none';
    document.getElementById('btnCapture').disabled = false;
    document.getElementById('btnContinueSimulation').hidden = true;
    document.getElementById('btnFinalize').disabled = true;
    document.getElementById('registrationEntity').value = '';
    document.querySelector('#step2 button[type="submit"]').disabled = false;
    document.querySelector('#step4 button[type="submit"]').disabled = false;
    currentEntityId = null;
}
function markFinalUnknown() {
    finalOutcomeUnknown = true;
    finalizing = false;
    clearCredentials();
    syncRestart();
    document.getElementById('uncertainLogin').hidden = false;
    document.getElementById('btnFinalize').disabled = true;
}
restartButton.addEventListener('click', () => {
    if (restartButton.hidden || startBusy || finalizing || finalOutcomeUnknown) return;
    if (!window.confirm('¿Reiniciar el registro? Se borrarán los datos de esta pantalla. La sesión anterior puede permanecer hasta su caducidad.')) return;
    stopOtpTimer();
    clearDraft();
    document.getElementById('completedEntity').textContent = '';
    goToStep('step1');
    loadDestinations();
});

const entitySelect = document.getElementById('registrationEntity');
async function loadDestinations() {
    const button = document.querySelector('#step1 button[type="submit"]');
    button.disabled = true;
    entitySelect.replaceChildren(new Option('Cargando destinos...', ''));
    try {
        const response = await fetch('/api/credistock/v1/public/onboarding/destinations', {cache:'no-store'});
        const data = await response.json();
        if (!response.ok || !Array.isArray(data.entities) || data.entities.length === 0 ||
            data.entities.some(id => typeof id !== 'string' || !/^[A-Za-z0-9_-]{1,36}$/.test(id))) {
            throw new Error('No hay entidades habilitadas para el registro de laboratorio.');
        }
        entitySelect.replaceChildren(new Option('Seleccione una entidad', ''));
        data.entities.forEach(id => entitySelect.add(new Option(id, id)));
        if (data.entities.length === 1) entitySelect.value = data.entities[0];
        document.getElementById('destinationStatus').textContent = '';
        button.disabled = false;
    } catch (error) {
        document.getElementById('destinationStatus').textContent = error.message;
    }
}
function validStart(data, entity) {
    return data && data.status === 'OTP_SENT' && data.entityId === entity &&
        typeof data.sessionId === 'string' && data.sessionId.length > 0 &&
        typeof data.secretKey === 'string' && data.secretKey.length > 0 &&
        typeof data.email === 'string' && data.email.length > 0 && data.simulated === true;
}
loadDestinations();
document.getElementById('btnCorrectContact').addEventListener('click', () => {
    if (startBusy || !activeStep('step1b')) return;
    stopOtpTimer();
    currentSessionId = null;
    currentSecretKey = null;
    currentEntityId = null;
    document.getElementById('otpCode').value = '';
    document.getElementById('otpError').style.display = 'none';
    goToStep('step1');
    loadDestinations();
});

document.getElementById('step1').addEventListener('submit', async (e) => {
    e.preventDefault();
    if (startBusy || !activeStep('step1') || !entitySelect.value) return;
    setStartBusy(true);
    const requestedEntity = entitySelect.value;
    document.querySelector('#step1 button').disabled = true;
    try {
        const response = await fetch('/api/credistock/v1/public/onboarding/start', {
            method: 'POST', headers: {'Content-Type':'application/json'},
            body: JSON.stringify({email: email.value, commerceName: commerceName.value, entityId: requestedEntity})
        });
        const data = await response.json();
        if (!response.ok) {
            showToast(data.message || data.error || 'Error de registro', true);
            document.querySelector('#step1 button').disabled = false;
            return;
        }
        if (!validStart(data, requestedEntity)) throw new Error('Respuesta de inicio no conforme.');
        currentSessionId = data.sessionId;
        currentSecretKey = data.secretKey;
        currentEntityId = data.entityId;
        email.value = data.email;
        document.getElementById('lblEntity').textContent = currentEntityId;
        document.getElementById('otpCode').value = '';
        document.querySelector('#step1b button[type="submit"]').disabled = false;
        document.getElementById('otpError').style.display = 'none';

        document.getElementById('lblEmail').innerText = email.value;
        if(document.getElementById('otpDeliveryText')) document.getElementById('otpDeliveryText').textContent = data.delivery === 'EMAIL' ? 'Revisa tu correo electrónico: ' : 'Consulta el código de laboratorio para ';
        goToStep('step1b');
        
        const btnResend = document.getElementById('btnResendOtp');
        const countdown = () => {
            stopOtpTimer();
            let secs = 60;
            btnResend.disabled = true;
            btnResend.textContent = 'Nuevo código (' + secs + 's)';
            resendTimer = setInterval(() => {
                secs--;
                if (secs <= 0) {
                    stopOtpTimer();
                    resendReady = true;
                    btnResend.disabled = startBusy;
                    btnResend.textContent = 'Solicitar nuevo código';
                } else btnResend.textContent = 'Nuevo código (' + secs + 's)';
            }, 1000);
        };
        countdown();
        btnResend.onclick = async () => {
            if (startBusy || !activeStep('step1b') || btnResend.disabled || !currentEntityId) return;
            setStartBusy(true);
            btnResend.disabled = true;
            const verify = document.querySelector('#step1b button[type="submit"]');
            verify.disabled = true;
            const correct = document.querySelector('#step1b button[type="button"]');
            correct.disabled = true;
            const destination = currentEntityId;
            try {
                const response = await fetch('/api/credistock/v1/public/onboarding/start', {
                    method: 'POST', headers: {'Content-Type':'application/json'},
                    body: JSON.stringify({email: email.value, commerceName: commerceName.value, entityId: destination})
                });
                const data = await response.json();
                if (!response.ok) throw new Error(data.message || 'Nuevo código no disponible.');
                if (!validStart(data, destination)) throw new Error('Respuesta de inicio no conforme.');
                currentSessionId = data.sessionId;
                currentSecretKey = data.secretKey;
                email.value = data.email;
                document.getElementById('lblEmail').textContent = data.email;
                if(document.getElementById('otpDeliveryText')) document.getElementById('otpDeliveryText').textContent = data.delivery === 'EMAIL' ? 'Revisa tu correo electrónico: ' : 'Consulta el código de laboratorio para ';
                document.getElementById('otpCode').value = '';
                document.getElementById('otpError').style.display = 'none';
                countdown();
            } catch (error) {
                // A replacement may have committed even if the response was lost.
                // Never continue with the previous challenge after an uncertain resend.
                clearCredentials();
                stopOtpTimer();
                countdown();
                document.getElementById('otpError').textContent = 'No se confirmó el nuevo código. Solicita otro cuando esté disponible o corrige el contacto.';
                document.getElementById('otpError').style.display = 'block';
            } finally {
                setStartBusy(false);
                verify.disabled = !currentSessionId;
                correct.disabled = false;
            }
        };
    } catch(err) {
        showToast(err.message || 'Error al conectar', true);
    } finally {
        setStartBusy(false);
        document.querySelector('#step1 button').disabled = false;
    }
});

document.getElementById('step1b').addEventListener('submit', async (e) => {
    e.preventDefault();
    if (startBusy || !activeStep('step1b') || !currentSessionId || !currentSecretKey) return;
    setStartBusy(true);
    const btn = document.querySelector('#step1b button');
    const correct = document.querySelector('#step1b button[type="button"]');
    correct.disabled = true;
    btn.disabled = true;
    
    try {
        const res = await fetch('/api/credistock/v1/public/onboarding/verify-otp', {
            method: 'POST', headers: {'Content-Type':'application/json'},
            body: JSON.stringify({sessionId: currentSessionId, secretKey: currentSecretKey, code: document.getElementById('otpCode').value})
        });
        
        const data = await res.json();
        if (res.ok && data.status === 'OTP_VERIFIED') {
            document.getElementById('otpError').style.display = 'none';
            stopOtpTimer();
            document.getElementById('otpCode').value = '';
            goToStep('step2');
        } else {
            document.getElementById('otpError').textContent = data.message || 'Respuesta de OTP no conforme.';
            document.getElementById('otpError').style.display = 'block';
            btn.disabled = false;
        }
    } catch(err) {
        document.getElementById('otpError').innerText = "Error de red";
        document.getElementById('otpError').style.display = 'block';
        btn.disabled = false;
    } finally {
        setStartBusy(false);
        correct.disabled = false;
    }
});

document.getElementById('step2').addEventListener('submit', async (e) => {
    e.preventDefault();
    if (startBusy || !activeStep('step2') || !currentSessionId || !currentSecretKey) return;
    setStartBusy(true);
    const btn = document.querySelector('#step2 button[type="submit"]');
    btn.disabled = true;
    try {
        const res = await fetch('/api/credistock/v1/public/onboarding/submit-data', {
            method: 'POST', headers: {'Content-Type':'application/json'},
            body: JSON.stringify({sessionId: currentSessionId, secretKey: currentSecretKey,
                dni: dni.value, name: fullName.value, dob: dob.value, address: address.value})
        });
        const data = await res.json();
        if (!res.ok || data.status !== 'BIOMETRICS_REQUIRED')
            throw new Error(data.message || 'Respuesta de datos no conforme.');
        basicMode = data.screeningRequired === true;
        identityProvenance = basicMode ? 'LAB_FACE_SCREENED' : 'LAB_SIMULATED';
        if (basicMode) setupBasicPhotos();
        goToStep('step3');
    } catch (error) {
        showToast(error.message || 'Error al procesar datos', true);
    } finally {
        setStartBusy(false);
        btn.disabled = false;
    }
});

function setupBasicPhotos() {
    const panel = document.getElementById('basicPhotoPanel');
    if(disposeBasicCamera) disposeBasicCamera();
    panel.replaceChildren(); panel.hidden = false;
    document.getElementById('btnCapture').hidden = true;
    document.getElementById('basicStepTitle').textContent = 'Paso 4: Captura y comprobación de identidad';
    document.getElementById('basicStepLabel').textContent = 'Captura';
    const notice = document.createElement('p');
    notice.className='identity-lab-note';
    notice.textContent = 'Solo fotografías ficticias de laboratorio. Se comprueban datos y similitud facial experimental; no se acredita identidad, titularidad ni prueba de vida.';
    panel.appendChild(notice);
    const fields = [['faceImageBase64','Selfie de prueba','user'],['dniImageBase64','DNI ficticio: anverso','environment'],['dniBackImageBase64','DNI ficticio: reverso','environment']];
    const alternative = document.createElement('details');
    alternative.className='identity-upload';
    const summary=document.createElement('summary'); summary.textContent='Alternativa: subir fotografías'; alternative.appendChild(summary);
    const inputs = fields.map(([key,text,camera]) => {
        const label = document.createElement('label');
        label.textContent = text;
        const input = document.createElement('input');
        input.type = 'file'; input.accept = 'image/jpeg,image/png';
        input.setAttribute('capture',camera);
        label.appendChild(input); alternative.appendChild(label);
        return [key,input];
    });
    const verify = document.createElement('button');
    verify.type = 'button'; verify.textContent = 'Comprobar fotografías';
    const camera = document.createElement('section'); camera.className='identity-camera';
    const header=document.createElement('div'); header.className='identity-section-head';
    const eyebrow=document.createElement('span'); eyebrow.className='identity-eyebrow'; eyebrow.textContent='CAPTURA GUIADA';
    const count=document.createElement('span'); count.className='identity-count';
    header.append(eyebrow,count);
    const progress=document.createElement('progress'); progress.className='identity-progress'; progress.max=3;progress.value=0;
    progress.setAttribute('aria-label','Fotografías capturadas');
    const instruction=document.createElement('p'); instruction.className='identity-instruction';
    const tip=document.createElement('p'); tip.className='identity-tip';
    const placeholder=document.createElement('div'); placeholder.className='identity-camera-placeholder';
    const placeholderIcon=document.createElement('span');placeholderIcon.className='identity-camera-symbol';placeholderIcon.setAttribute('aria-hidden','true');
    const placeholderTitle=document.createElement('strong'),placeholderText=document.createElement('span');
    placeholder.append(placeholderIcon,placeholderTitle,placeholderText);
    instruction.setAttribute('aria-live','polite');
    const video=document.createElement('video'); video.playsInline=true; video.muted=true; video.autoplay=true; video.hidden=true;
    const guide=document.createElement('div'); guide.className='identity-camera-guide';
    const frame=document.createElement('div'); frame.className='identity-camera-frame'; frame.hidden=true; guide.setAttribute('aria-hidden','true'); frame.append(video,guide);
    const cameraStatus=document.createElement('p'); cameraStatus.className='muted identity-camera-status'; cameraStatus.setAttribute('role','status');
    const buttons=document.createElement('div'); buttons.className='identity-camera-actions';
    function action(label){const b=document.createElement('button');b.type='button';b.textContent=label;return b;}
    const open=action('Encender cámara'), take=action('Capturar fotografía'), stop=action('Apagar cámara');
    open.className='identity-primary';take.className='identity-primary';stop.className='identity-secondary';verify.className='identity-verify';
    take.disabled=true; take.hidden=true; stop.hidden=true; buttons.append(open,take,stop);
    const previews=document.createElement('div'); previews.className='identity-previews';
    const slots=fields.map(([,label],index)=>{
        const tile=document.createElement('div'), title=document.createElement('strong'), img=document.createElement('img'), redo=action('Repetir');
        title.textContent=label; img.alt=label; img.hidden=true; redo.hidden=true;
        const marker=document.createElement('span'); marker.className='identity-slot-marker';marker.setAttribute('aria-hidden','true');marker.textContent=String(index+1);
        const state=document.createElement('span');state.className='identity-slot-state';state.textContent='Pendiente';
        tile.className='identity-slot';tile.append(marker,title,img,state,redo); previews.appendChild(tile);
        return {tile,marker,state,img,redo,url:null,index};
    });
    camera.append(header,progress,instruction,tip,placeholder,frame,buttons,cameraStatus,previews);
    panel.append(camera,alternative,verify);
    let stream=null, revision=0, disposed=false, opening=false, capturing=false;
    let next=0;
    let checking=false;
    // The on-screen guide and source crop use the same coordinates inside the
    // displayed video, excluding object-fit letterboxing.
    function documentRegion(){
        const w=video.videoWidth,h=video.videoHeight,vw=video.clientWidth,vh=video.clientHeight;
        if(!w||!h||!vw||!vh)return null;
        const scale=Math.min(vw/w,vh/h),cw=w*scale,ch=h*scale;
        const width=Math.min(cw*.90,ch*.86*1.586),height=width/1.586;
        const x=(vw-width)/2,y=(vh-height)/2;
        return {left:video.offsetLeft+x,top:video.offsetTop+y,width,height,
            sx:(cw-width)/(2*scale),sy:(ch-height)/(2*scale),sw:width/scale,sh:height/scale};
    }
    function syncDocumentGuide(){
        if(next===0||next===3){
            for(const key of ['left','top','width','height','right','bottom'])guide.style.removeProperty(key);
            return;
        }
        const region=documentRegion();
        if(!region)return;
        Object.assign(guide.style,{left:region.left+'px',top:region.top+'px',width:region.width+'px',height:region.height+'px',right:'auto',bottom:'auto'});
    }
    video.addEventListener('resize',syncDocumentGuide);
    video.addEventListener('loadedmetadata',syncDocumentGuide);
    window.addEventListener('resize',syncDocumentGuide);
    const guideObserver=typeof ResizeObserver==='function'?new ResizeObserver(syncDocumentGuide):null;
    if(guideObserver)guideObserver.observe(video);
    const tips=['Centra el rostro en el óvalo con buena iluminación.','Coloca el documento completo dentro de la guía, sin reflejos.','Mantén el reverso completo y el texto enfocado.'];
    const labels=['Selfie de prueba','Anverso del DNI ficticio','Reverso del DNI ficticio'];
    function stopCamera(){
        revision++;opening=false;capturing=false;
        if(stream)stream.getTracks().forEach(t=>t.stop());
        stream=null;video.srcObject=null;video.hidden=true;frame.hidden=true;
        take.disabled=true;stop.hidden=true;open.disabled=disposed || startBusy || next===3;
    }
    function refresh(){
        next=inputs.findIndex(([,input])=>!input.files[0]); if(next<0)next=3;
        if(next===3 && stream)stopCamera();
        const total=inputs.filter(([,input])=>!!input.files[0]).length;
        progress.value=total;count.textContent=total+' de 3 listas';
        instruction.textContent=next===3?'Captura completada':labels[next];
        tip.textContent=next===3?'Revisa las miniaturas y comprueba las fotografías.':tips[next];
        guide.classList.toggle('identity-face-guide',next===0);
        syncDocumentGuide();
        placeholder.hidden=!!stream;
        placeholder.classList.toggle('is-opening',opening);
        placeholder.classList.toggle('is-complete',next===3);
        placeholderTitle.textContent=checking?'Comprobando fotografías…':opening?'Conectando con la cámara…':next===3?'Todo listo para comprobar':'Cámara apagada';
        placeholderText.textContent=checking?'Esperando la respuesta del verificador.':opening?'Acepta el permiso del navegador.':next===3?'Las tres imágenes están preparadas.':'Actívala cuando estés preparado.';
        open.hidden=!!stream || next===3;
        open.disabled=disposed || opening || startBusy || next===3;
        open.textContent=opening?'Conectando…':'Encender cámara';
        take.hidden=!stream;
        take.disabled=!stream || capturing || startBusy || next===3 || opening;
        verify.disabled=startBusy || capturing || opening || next!==3;
        verify.textContent=checking?'Comprobando fotografías…':'Comprobar fotografías';
        verify.classList.toggle('is-checking',checking);
        slots.forEach((slot,index)=>{
            const ready=!!inputs[index][1].files[0];
            slot.tile.classList.toggle('is-ready',ready);
            slot.tile.classList.toggle('is-current',index===next);
            slot.marker.textContent=ready?'✓':String(index+1);
            slot.state.textContent=ready?'Capturada':index===next?'Siguiente':'Pendiente';
        });
    }
    function preview(index){
        const slot=slots[index],file=inputs[index][1].files[0];
        if(slot.url)URL.revokeObjectURL(slot.url);
        slot.url=file?URL.createObjectURL(file):null;
        if(slot.url)slot.img.src=slot.url;else slot.img.removeAttribute('src');
        slot.img.hidden=!file;slot.redo.hidden=!file;
        if(file && typeof slot.img.animate==='function' && !(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches))slot.img.animate([{opacity:0,transform:'scale(.96)'},{opacity:1,transform:'scale(1)'}],{duration:220,easing:'ease-out'});
    }
    async function openCamera(){
        if(disposed || opening || startBusy || !activeStep('step3') || next===3)return;
        stopCamera(); const attempt=++revision;opening=true;refresh();
        try {
            if(!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia)throw Error('Camera unavailable');
            const acquired=await navigator.mediaDevices.getUserMedia({audio:false,video:{facingMode:{ideal:fields[next][2]},width:{ideal:1920},height:{ideal:1080}}});
            if(disposed || attempt!==revision || !activeStep('step3')){acquired.getTracks().forEach(t=>t.stop());return;}
            stream=acquired;video.srcObject=stream;frame.hidden=false;video.hidden=false;stop.hidden=false;
            await video.play();
            syncDocumentGuide();
            if(disposed || attempt!==revision)return;
            cameraStatus.textContent='Encuadra la fotografía y pulsa Capturar. Si no puedes usar la cámara, sube un archivo.';
        } catch(error) {
            if(disposed || attempt!==revision)return;
            stopCamera();alternative.open=true;cameraStatus.textContent='No se pudo abrir la cámara. Revisa los permisos o utiliza la alternativa.';refresh();
        } finally {if(!disposed && attempt===revision){opening=false;refresh();}}
    }
    open.addEventListener('click',openCamera);
    stop.addEventListener('click',()=>{stopCamera();refresh();});
    take.addEventListener('click',async()=>{
        if(disposed || capturing || startBusy || !stream || next===3 || !video.videoWidth || !video.videoHeight)return;
        const index=next,attempt=revision;capturing=true;refresh();
        try{
            if(typeof frame.animate==='function' && !(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches))frame.animate([{opacity:1},{opacity:.65},{opacity:1}],{duration:180});
            const canvas=document.createElement('canvas');
            let sx=0,sy=0,sw=video.videoWidth,sh=video.videoHeight;
            if(index!==0){
                const r=documentRegion();
                if(!r)throw Error('Document guide unavailable');
                // Small margin keeps document corners and printed edge data.
                sx=Math.max(0,Math.floor(r.sx-r.sw*.04));sy=Math.max(0,Math.floor(r.sy-r.sh*.04));
                sw=Math.min(video.videoWidth-sx,Math.ceil(r.sw*1.08));sh=Math.min(video.videoHeight-sy,Math.ceil(r.sh*1.08));
                if(Math.min(sw,sh)<240)throw Error('Document resolution too low');
            }
            const factor=Math.min(1,(index===0?1600:2400)/Math.max(sw,sh));
            canvas.width=Math.max(1,Math.round(sw*factor));canvas.height=Math.max(1,Math.round(sh*factor));
            canvas.getContext('2d').drawImage(video,sx,sy,sw,sh,0,0,canvas.width,canvas.height);
            let blob=await new Promise(resolve=>canvas.toBlob(resolve,'image/jpeg',index===0?.90:.94));
            if(blob && blob.size>2*1024*1024)blob=await new Promise(resolve=>canvas.toBlob(resolve,'image/jpeg',.85));
            if(blob && blob.size>2*1024*1024)blob=await new Promise(resolve=>canvas.toBlob(resolve,'image/jpeg',.72));
            canvas.width=0;canvas.height=0;
            if(disposed || attempt!==revision || !activeStep('step3'))return;
            if(!blob || blob.size>2*1024*1024)throw Error('Image size');
            const transfer=new DataTransfer();
            transfer.items.add(new File([blob],'captura-'+(index+1)+'.jpg',{type:'image/jpeg'}));
            inputs[index][1].files=transfer.files;preview(index);
            stopCamera();refresh();cameraStatus.textContent=next===3?'Captura completada.':'Fotografía guardada. Encender cámara para la siguiente.';
        }catch(error){if(!disposed && attempt===revision)cameraStatus.textContent=index===0?'No se pudo capturar. Reintenta o sube una fotografía.':'No se pudo capturar el documento con resolución suficiente. Usa una cámara de mayor resolución o sube una fotografía nítida.';}
        finally{if(!disposed && attempt===revision){capturing=false;refresh();}}
    });
    inputs.forEach(([,input],index)=>{
        input.addEventListener('change',()=>{stopCamera();preview(index);refresh();});
        slots[index].redo.addEventListener('click',()=>{
            if(startBusy || disposed)return;
            stopCamera();input.value='';preview(index);refresh();cameraStatus.textContent='Puedes repetir la fotografía.';
        });
    });
    disposeBasicCamera=()=>{
        refreshBasicCamera=null;
        window.removeEventListener('resize',syncDocumentGuide);
        if(guideObserver)guideObserver.disconnect();
        disposed=true;stopCamera();
        slots.forEach(slot=>{if(slot.url)URL.revokeObjectURL(slot.url);slot.url=null;slot.img.removeAttribute('src');});
        inputs.forEach(([,input])=>input.value='');
    };
    refreshBasicCamera=refresh;
    refresh();
    function describeScreening(data, fallback) {
        const names={selfie:'Selfie',front:'Anverso del DNI',back:'Reverso del DNI',faceDetected:'Detección de rostro',
            dniMatch:'Número de DNI',nameMatch:'Nombres y apellidos',dobMatch:'Fecha de nacimiento',faceMatch:'Comparación facial selfie–DNI'};
        const states={PASS:'Correcto',RECAPTURE:'Repite la captura',DUPLICATE:'Imagen duplicada',ERROR:'Comprobación no disponible',
            MISMATCH:'No coincide',SELFIE_FACE_UNCLEAR:'Rostro de selfie no identificable; repite la selfie',DOCUMENT_FACE_UNCLEAR:'Retrato del documento no identificable; repite el anverso',UNREADABLE:'No se pudo leer o confirmar',CONFLICT:'Lecturas contradictorias',NOT_RUN:'Sin evaluar'};
        const reasons={IMAGE_QUALITY:'La fotografía indicada presenta calidad insuficiente. Mejora la iluminación y el enfoque.',
            IMAGE_INVALID:'La fotografía indicada no cumple los requisitos de formato o tamaño.',
            DUPLICATE_IMAGE:'Las fotografías marcadas están duplicadas. Captura cada vista por separado.',
            ONE_FACE_REQUIRED:'Se requiere un solo rostro frontal visible en la selfie.',
            DOCUMENT_FIELDS_NOT_CONFIRMED:'Revisa los campos indicados. Repite las fotos si el texto es ilegible; si los datos declarados son incorrectos, reinicia el registro.',
            OCR_UNAVAILABLE:'No se pudo ejecutar el OCR local. Revisa Tesseract y el idioma español.',
            FACE_MODEL_UNAVAILABLE:'No se pudo ejecutar el modelo de comparación facial. Revisa el lanzador y los modelos locales.',
            FACE_NOT_CONFIRMED:'No se confirmó la similitud facial. Repite la selfie y el anverso con buena luz y el retrato legible.',
            FACE_ENGINE_UNAVAILABLE:'No se pudo ejecutar el detector de rostro.',
            IMAGE_ENGINE_UNAVAILABLE:'No se pudo procesar la imagen.',
            VALIDATION_ENGINE_UNAVAILABLE:'El verificador local no respondió correctamente.',
            INVALID_INPUT:'Los datos o imágenes no cumplen el formato requerido.',
            DOCUMENT_DATA_CONSISTENT:'Comprobaciones documentales y comparación facial completadas en laboratorio.'};
        const lines=[Object.hasOwn(reasons,data?.reason)?reasons[data.reason]:fallback];
        if(data?.details && typeof data.details==='object'){
            for(const [key,label] of Object.entries(names)){
                const value=data.details[key];
                if(Object.hasOwn(states,value))lines.push(label+': '+states[value]);
            }
        }
        lines.push('Comparación facial experimental de dos imágenes. Prueba de vida: aún no implementada. No acredita identidad real.');
        return lines.join('\n');
    }
    verify.addEventListener('click', async () => {
        if (!basicMode || !activeStep('step3') || startBusy || !currentSessionId || !currentSecretKey) return;
        const status = document.getElementById('biometricStatus');
        status.classList.remove('identity-result-success','identity-result-error','identity-result-pending');
        document.getElementById('btnContinueSimulation').hidden = true;
        if (inputs.some(([,input])=> !input.files[0] || input.files[0].size > 2*1024*1024 || !['image/jpeg','image/png'].includes(input.files[0].type))) {
            status.classList.add('identity-result-error');status.textContent = 'Selecciona las tres imágenes JPEG o PNG de hasta 2 MB cada una.'; return;
        }
        stopCamera();setStartBusy(true); verify.disabled=true;
        [open,take,stop,...slots.map(slot=>slot.redo)].forEach(b=>b.disabled=true);
        inputs.forEach(([,input])=>input.disabled=true);
        checking=true;refresh();status.classList.add('identity-result-pending');
        status.textContent = 'Comprobando fotografías de laboratorio. Esperando la respuesta del verificador…';
        let payload={sessionId:currentSessionId,secretKey:currentSecretKey};
        try {
            for(const [key,input] of inputs) {
                payload[key]=await new Promise((resolve,reject)=>{
                    const reader=new FileReader();reader.onload=()=>resolve(reader.result);reader.onerror=reject;reader.onabort=reject;
                    reader.readAsDataURL(input.files[0]);
                });
            }
            const res=await fetch('/api/credistock/v1/public/identity/basic-screening',{
                method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(payload),cache:'no-store'
            });
            const data=await res.json();
            if(res.ok && data.status==='BASIC_CHECKS_PASSED' && data.simulated===true &&
                    data.identityVerified===false && data.allowNonSynthetic===false && data.identityProvenance==='LAB_FACE_SCREENED' && data.details?.faceMatch==='PASS') {
                status.classList.remove('identity-result-pending');status.classList.add('identity-result-success');
                status.textContent=describeScreening(data,'Comprobación básica completada. No acredita identidad real.');
                if(disposeBasicCamera){disposeBasicCamera();disposeBasicCamera=null;}
                panel.replaceChildren();panel.hidden=true;
                document.getElementById('btnContinueSimulation').hidden=false;
            } else {
                const messages={RECAPTURE:'Revisa la calidad de las fotografías y vuelve a intentar.',
                    REVIEW_REQUIRED:'No se confirmaron todos los datos del documento. Revisa las fotografías.',
                    UNAVAILABLE:'El verificador no está disponible. Reintenta más tarde.'};
                status.classList.remove('identity-result-pending');status.classList.add('identity-result-error');
                status.textContent=describeScreening(data,res.status===429?'Validación ocupada o intentos agotados. Si persiste, reinicia el registro.':messages[data.status] || 'No se completó la comprobación. Reintenta o reinicia el registro.');
            }
        } catch(e) {status.classList.remove('identity-result-pending');status.classList.add('identity-result-error');status.textContent='No se confirmó la comprobación. Puedes reintentar.';}
        finally {checking=false;payload=null;inputs.forEach(([,input])=>input.disabled=false);setStartBusy(false);slots.forEach(slot=>slot.redo.disabled=false);if(!disposed)refresh();}
    });
}

document.getElementById('btnCapture').addEventListener('click', async () => {
    const btn = document.getElementById('btnCapture');
    const status = document.getElementById('biometricStatus');
    if (basicMode || startBusy || !activeStep('step3') || btn.disabled || !currentSessionId || !currentSecretKey) return;
    setStartBusy(true);
    btn.disabled = true;
    status.innerText = 'Ejecutando validación sintética de laboratorio...';
    status.style.color = 'black';
    
    try {
        const payload = JSON.stringify({ sessionId: currentSessionId, secretKey: currentSecretKey });
        const res = await fetch('/api/credistock/v1/public/identity/mock-biometrics', {
            method: 'POST', 
            headers: {'Content-Type':'application/json'},
            body: payload
        });
        const data = await res.json();
        
        if(res.ok && data.status === 'PASSED' && data.simulated === true && data.identityProvenance === 'LAB_SIMULATED') {
            status.innerText = 'Paso simulado completado. No se verificó identidad, rostro, OCR ni RENIEC.';
            status.style.color = 'green';
            document.getElementById('btnContinueSimulation').hidden = false;
        } else {
            status.innerText = 'No se completó la validación sintética: ' + (data.reason || data.error || 'Adaptador de laboratorio no disponible.');
            status.style.color = 'red';
            btn.disabled = false;
        }
    } catch (e) {
        status.innerText = 'Error de conexión durante validación.';
        status.style.color = 'red';
        btn.disabled = false;
    } finally {
        setStartBusy(false);
    }
});

document.getElementById('btnContinueSimulation').addEventListener('click', () => {
    if (activeStep('step3') && !startBusy && !document.getElementById('btnContinueSimulation').hidden) goToStep('step4');
});

function declaredFinancialFields() {
    return Object.fromEntries(['monthlySales','businessAgeMonths','operatingExpenses','externalDebt','bureauConsent']
        .map(id => [id, document.getElementById(id).value]));
}
document.getElementById('step4').addEventListener('submit', (e) => {
    e.preventDefault();
    if (!activeStep('step4') || startBusy || !currentSessionId) return;
    try {
        window.MeduDHAIOnboardingFinancial.financial(declaredFinancialFields());
        goToStep('step5');
    } catch (error) {
        showToast(error.message, true);
    }
});

document.getElementById('step5').addEventListener('submit', async (e) => {
    e.preventDefault();
    if (!activeStep('step5') || startBusy || finalizing || finalOutcomeUnknown || !currentSessionId || !currentSecretKey) return;
    validateFinalStep();
    if (document.getElementById('btnFinalize').disabled) return;
    const pw = document.getElementById('password').value;
    const pw2 = document.getElementById('confirmPassword').value;
    const err = document.getElementById('passwordError');
    const btn = document.getElementById('btnFinalize');
    
    if (pw !== pw2) {
        if(err) err.style.display = 'block'; else alert('Error en la contrasea o red');
        return;
    }
    if(err) err.style.display = 'none';

    let requestBody;
    try {
        requestBody = window.MeduDHAIOnboardingFinancial.finalizeBody({
            ...declaredFinancialFields(),
            sessionId: currentSessionId,
            secretKey: currentSecretKey,
            password: pw,
            ruc: document.getElementById('ruc').value,
            activity: document.getElementById('activity').value
        });
    } catch (error) {
        if (err) { err.innerText = error.message; err.style.display = 'block'; }
        else showToast(error.message, true);
        return;
    }

    finalizing = true;
    syncRestart();
    btn.disabled = true;
    btn.classList.add('loading');

    // Finalize Registration
    try {
        const res = await fetch('/api/credistock/v1/public/onboarding/finalize', {
            method: 'POST', headers: {'Content-Type':'application/json'},
            body: requestBody
        });
        
        if (!res.ok) {
            const errData = await res.json();
            if(err) err.innerText = errData.message || 'Error al crear la cuenta'; else alert(errData.message || 'Error al crear la cuenta');
            if(err) err.style.display = 'block'; else alert('Error en la contrasea o red');
            finalizing = false;
            if (res.status >= 500) {
                markFinalUnknown();
                if (err) err.innerText += ' Consulte el estado antes de reintentar.';
            }
            syncRestart();
            validateFinalStep();
            btn.classList.remove('loading');
            return;
        }

        const completed = await res.json();
        if (completed.status !== 'ONBOARDING_COMPLETED' || completed.simulated !== true ||
            completed.identityProvenance !== identityProvenance || typeof completed.accountId !== 'string' || !completed.accountId) {
            if(err) {
                err.innerText = 'Respuesta de registro no conforme. No se acredita identidad real; consulte el estado antes de reintentar.';
                err.style.display = 'block';
            } else {
                alert('Respuesta de registro no conforme. Consulte el estado antes de reintentar.');
            }
            markFinalUnknown();
            btn.classList.remove('loading');
            return;
        }
        document.getElementById('completedEntity').textContent = currentEntityId;
        clearDraft();
        finalizing = false;
        stopOtpTimer();
        btn.classList.remove('loading');
        goToStep('step6');
    } catch(e) {
        markFinalUnknown();
        const text = 'No se confirmó el resultado del registro. Consulte el estado antes de reintentar.';
        if (err) { err.innerText = text; err.style.display = 'block'; } else alert(text);
        btn.disabled = true;
        btn.classList.remove('loading');
    }
});

    // OTP Box Logic
    const otpInputs = document.querySelectorAll('#onboardingOtpGroup input');
    if (otpInputs.length > 0) {
        otpInputs.forEach((input, index) => {
            input.addEventListener('input', (e) => {
                e.target.value = e.target.value.replace(/[^0-9]/g, '');
                if (e.target.value !== '' && index < otpInputs.length - 1) {
                    otpInputs[index + 1].focus();
                }
                updateHiddenOtp();
            });
            input.addEventListener('keydown', (e) => {
                if (e.key === 'Backspace' && e.target.value === '' && index > 0) {
                    otpInputs[index - 1].focus();
                }
            });
            input.addEventListener('paste', (e) => {
                e.preventDefault();
                let paste = (e.clipboardData || window.clipboardData).getData('text').replace(/[^0-9]/g, '');
                for (let i = 0; i < otpInputs.length && i < paste.length; i++) {
                    otpInputs[i].value = paste[i];
                }
                if (paste.length > 0) {
                    otpInputs[Math.min(paste.length - 1, otpInputs.length - 1)].focus();
                }
                updateHiddenOtp();
            });
        });
        function updateHiddenOtp() {
            let val = '';
            otpInputs.forEach(i => val += i.value);
            document.getElementById('otpCode').value = val;
        }
    }

    // Password Real-time Validation
    const pwdInput = document.getElementById('password');
    if (pwdInput) {
        pwdInput.addEventListener('input', (e) => {
            if (e.target.value.length >= 12) {
                e.target.className = 'valid';
            } else {
                e.target.className = 'invalid';
            }
        });
    }


// --- BLOQUE 1: VALIDACIONES INTELIGENTES ---

// Validación 1: Calcular edad (mayor de 18 años)
const dobInput = document.getElementById('dob');
const dobError = document.getElementById('dobError');
const step2Btn = document.querySelector('#step2 button[type="submit"]');

if (dobInput) {
    dobInput.addEventListener('change', () => {
        const birthDate = new Date(dobInput.value);
        const today = new Date();
        let age = today.getFullYear() - birthDate.getFullYear();
        const m = today.getMonth() - birthDate.getMonth();
        if (m < 0 || (m === 0 && today.getDate() < birthDate.getDate())) {
            age--;
        }
        
        if (age < 18) {
            dobError.style.display = 'block';
            step2Btn.disabled = true;
        } else {
            dobError.style.display = 'none';
            step2Btn.disabled = false;
        }
    });
}

// Validación 2: RUC = 10 + DNI + Digito si empieza con 10
const rucInput = document.getElementById('ruc');
const rucError = document.getElementById('rucError');
const step4Btn = document.querySelector('#step4 button[type="submit"]');
const dniGlobal = document.getElementById('dni'); // From step 2

if (rucInput) {
    rucInput.addEventListener('input', () => {
        const ruc = rucInput.value;
        const currentDni = dniGlobal.value;
        
        if (ruc.startsWith('10') && ruc.length >= 10) {
            // El RUC 10 debe contener el DNI exactamente en el centro
            const rucDniPart = ruc.substring(2, 10);
            if (rucDniPart !== currentDni && currentDni.length === 8) {
                rucError.style.display = 'block';
                step4Btn.disabled = true;
                return;
            }
        }
        rucError.style.display = 'none';
        step4Btn.disabled = false;
    });
}

// Validación 3: Termómetro de Contraseña
const passInput = document.getElementById('password');
const confirmInput = document.getElementById('confirmPassword');
const btnFinalize = document.getElementById('btnFinalize');
const legalConsent = document.getElementById('legalConsent');
const pwBar = document.getElementById('pw-strength-bar');
const pwText = document.getElementById('pw-strength-text');

function validateFinalStep() {
    if (!passInput || !confirmInput) return;
    
    const pw = passInput.value;
    let strength = 0;
    
    if (pw.length >= 12) strength += 1;
    if (pw.match(/[A-Z]/)) strength += 1;
    if (pw.match(/[0-9]/)) strength += 1;
    if (pw.match(/[^A-Za-z0-9]/)) strength += 1;
    
    let color = '#ef4444'; // Red
    let txt = 'Débil';
    let w = '25%';
    let isStrongEnough = false;
    
    if (pw.length === 0) {
        w = '0%'; txt = 'Ninguna'; color = '#e2e8f0';
    } else if (strength === 2) {
        w = '50%'; txt = 'Media'; color = '#eab308'; // Yellow
    } else if (strength >= 3) {
        w = '100%'; txt = 'Fuerte'; color = '#22aa44'; // Green
        isStrongEnough = true;
    }
    
    pwBar.style.width = w;
    pwBar.style.backgroundColor = color;
    pwText.innerText = `Fuerza: ${txt}`;
    pwText.style.color = color;
    
    // Check if passwords match and are strong enough, and consent is checked
    const passwordsMatch = (pw === confirmInput.value) && pw.length >= 12 && pw.length <= 128;
    
    if (!finalizing && !finalOutcomeUnknown && currentSessionId && passwordsMatch && isStrongEnough && legalConsent.checked) {
        btnFinalize.disabled = false;
    } else {
        btnFinalize.disabled = true;
    }
}

if (passInput) passInput.addEventListener('input', validateFinalStep);
if (confirmInput) confirmInput.addEventListener('input', validateFinalStep);
if (legalConsent) legalConsent.addEventListener('change', validateFinalStep);
