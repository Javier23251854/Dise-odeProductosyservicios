/* MeduDHAI P2-E — keyboard navigation and accessible module feedback.
 * UI-only. C4 remains the authorization authority; no data collection or storage.
 */
'use strict';
(function(global){
  function create({nav,main,status,retry}){
    if(!nav||!main||!status||!retry)throw Error('P2-E: workspace elements missing.');
    let keyboardBound=false;
    const forward=new Set(['ArrowDown','ArrowRight']);
    const backward=new Set(['ArrowUp','ArrowLeft']);
    const keys=new Set([...forward,...backward,'Home','End']);
    function visibleButtons(){
      return [...nav.querySelectorAll('button[data-view]')].filter(button=>
        !button.hidden&&!button.disabled);
    }
    function keydown(event){
      if(!keys.has(event.key)||event.altKey||event.ctrlKey||event.metaKey||event.shiftKey)return;
      const target=event.target;
      if(!target||!nav.contains(target)||!target.matches('button[data-view]'))return;
      const buttons=visibleButtons(),index=buttons.indexOf(target);
      if(index<0)return;
      let next;
      if(event.key==='Home')next=0;
      else if(event.key==='End')next=buttons.length-1;
      else if(forward.has(event.key))next=(index+1)%buttons.length;
      else next=(index+buttons.length-1)%buttons.length;
      event.preventDefault();
      buttons[next]?.focus();
      // Focus only: activation remains native Enter/Space or click, never arrow keys.
    }
    function bindNavigation(){
      if(keyboardBound)return;
      keyboardBound=true;
      nav.addEventListener('keydown',keydown);
    }
    function setState(state,label){
      if(!['idle','loading','ok','error'].includes(state))throw Error('Unknown workspace status');
      status.dataset.state=state;
      status.setAttribute('role',state==='error'?'alert':'status');
      status.setAttribute('aria-live',state==='error'?'assertive':'polite');
      // Clear aria-busy before updating live text, so errors are not suppressed.
      main.setAttribute('aria-busy',state==='loading'?'true':'false');
      status.textContent=String(label);
      retry.hidden=state!=='error';
    }
    function reset(){
      setState('idle','MeduDHAI · Plataforma comercial');
      retry.onclick=null;
    }
    return Object.freeze({bindNavigation,setState,reset});
  }
  global.MeduDHAIWorkspaceAccessibility=Object.freeze({create});
})(window);
