// A denied OS/tab fullscreen request is never granted or reissued. In the
// top document only, offer an in-page video fit instead. No messages to/from
// page scripts, no subframe access, no callbacks into the host. The isolated
// context observes trusted events and returns just its own boolean fit state.
using System;
using System.Globalization;
using System.IO;
using System.Runtime.Serialization;
using System.Runtime.Serialization.Json;
using System.Text;
using System.Threading.Tasks;
using Microsoft.Web.WebView2.Core;

sealed class PhoneVideo {
    readonly CoreWebView2 web;
    int context;
    bool tried;
    public PhoneVideo(CoreWebView2 tab){web=tab;}

    [DataContract] sealed class Tree {[DataMember] public Parent frameTree {get;set;}}
    [DataContract] sealed class Parent {[DataMember] public Frame frame {get;set;}}
    [DataContract] sealed class Frame {[DataMember] public string id {get;set;}}
    [DataContract] sealed class Context {[DataMember] public int executionContextId {get;set;}}
    static T Parse<T>(string json){
        if(json==null||json.Length>131072)throw new InvalidDataException();
        using(var stream=new MemoryStream(Encoding.UTF8.GetBytes(json)))
            return (T)new DataContractJsonSerializer(typeof(T)).ReadObject(stream);
    }
    public async Task Install(){
        if(tried){await Run(Action.Mark);return;}
        tried=true;
        try{
            // Read only the top frame id, not child frame identities or media.
            string id=Parse<Tree>(await web.CallDevToolsProtocolMethodAsync("Page.getFrameTree","{}")).frameTree.frame.id;
            if(id==null||id.Length!=32||!Array.TrueForAll(id.ToCharArray(),Uri.IsHexDigit))return;
            context=Parse<Context>(await web.CallDevToolsProtocolMethodAsync("Page.createIsolatedWorld",
                "{\"frameId\":\""+id+"\",\"worldName\":\"PocketPhoneViewport\"}")).executionContextId;
            if(context<=0||!await Run(Action.Init))context=0;
        }catch(Exception){context=0;}
    }
    public Task<bool> Active(){return Run(Action.Status);}
    public Task<bool> Close(){return Run(Action.Restore);}
    enum Action { Init,Status,Restore,Mark }
    async Task<bool> Run(Action action){
        if(context<=0)return false;
        // Fixed operations only, no caller expressions or user-controlled strings.
        string js=action==Action.Init?Setup:action==Action.Mark?"globalThis.phoneGesture()":action==Action.Restore?"globalThis.phoneFit(false)":"globalThis.phoneFit(true)";
        try{
            string result=await web.CallDevToolsProtocolMethodAsync("Runtime.evaluate",
                "{\"contextId\":"+context.ToString(CultureInfo.InvariantCulture)+",\"silent\":true,\"userGesture\":false,\"returnByValue\":true,\"allowUnsafeEvalBlockedByCSP\":false,\"expression\":\""+
                js.Replace("\\","\\\\").Replace("\"","\\\"").Replace("\r","").Replace("\n","\\n")+"\"}");
            return result=="{\"result\":{\"type\":\"boolean\",\"value\":true}}";
        }catch(Exception){return false;}
    }

    // Keep the original playing element and its controls; don't read media
    // URLs, clone, reload, start playback, or interfere with DRM or site policy.
    const string Setup=@"(()=>{
      // Browser media controls in a user-agent shadow tree do not always expose
      // pointer events to the document. Only the host's real Down/Key command
      // in this same isolated context opens the short response window.
      let fit=null,last=performance.now(),intent=null;
      globalThis.phoneGesture=()=>{last=performance.now();intent=null;return true};
      function apply(node,key,value){
        const before=node.style.getPropertyValue(key),pri=node.style.getPropertyPriority(key);
        node.style.setProperty(key,value,'important');
        fit.saved.push([node,key,before,pri,node.style.getPropertyValue(key)]);
      }
      function reset(){
        if(!fit)return;
        const {node,saved,popped}=fit;fit=null;
        if(popped){
          if(node.matches(':popover-open'))node.hidePopover();
          if(node.getAttribute('popover')==='manual')node.removeAttribute('popover');
        }
        for(const [node,key,value,priority,ours] of saved){
          if(node.style.getPropertyValue(key)!==ours)continue;
          if(value)node.style.setProperty(key,value,priority);
          else node.style.removeProperty(key);
        }
      }
      function player(node){
        if(!(node instanceof HTMLElement))return false;
        const v=node instanceof HTMLVideoElement?node:node.querySelector('video');
        if(!v||!v.isConnected||!v.videoWidth||!v.videoHeight)return false;
        const b=v.getBoundingClientRect();
        return b.width>=48&&b.height>=32&&b.bottom>0&&b.right>0&&b.left<innerWidth&&b.top<innerHeight;
      }
      // The watch-page button can ask to expand <html> rather than its
      // player. Never stretch that page: bind one genuine user gesture to the
      // visible player containing that button. Keep all site controls intact.
      const youtube=['https://www.youtube.com','https://m.youtube.com','https://youtube.com'].includes(location.origin);
      const recent=()=>performance.now()-last<1400&&!document.fullscreenElement;
      if(youtube)addEventListener('click',e=>{
        if(!e.isTrusted||e.button!==0||!recent())return;
        const ctl=e.composedPath().find(t=>t instanceof Element&&t.matches('.ytp-fullscreen-button'));
        if(!ctl||ctl.matches(':disabled,[aria-disabled=true]'))return;
        const node=ctl.closest('#movie_player,.html5-video-player');
        if(!player(node))return;
        const token=intent={node};
        // Some player versions handle rejection without bubbling an error.
        // Wait for the genuine fullscreen event first. Never invoke a site API.
        setTimeout(()=>{if(intent===token&&recent())toggle(node)},260);
      },true);
      addEventListener('fullscreenerror',e=>{
        if(!e.isTrusted||!recent())return;
        let node=intent?intent.node:e.target;
        if(youtube&&!intent&&(node===document.documentElement||node===document.body||node===document)){
          // Keyboard F or a double click can follow the same rejection path.
          const active=document.activeElement;
          if(!active||active.isContentEditable||active.matches('input, textarea, select'))return;
          const p=document.querySelector('#movie_player.html5-video-player');
          if(!(active===document.body||active===document.documentElement||p?.contains(active)))return;
          node=p;
        }
        toggle(node);
      },true);
      function toggle(node){
        intent=null;last=-10000;
        if(fit){reset();return}
        if(!player(node)||node===document.body||node===document.documentElement)return;
        const saved=[];
        fit={node,saved,popped:false};
        try{
          if(youtube){
            // The player alone should fill the phone. The underlying watch
            // page must not leave a scrollbar or scroll under its controls.
            apply(document.documentElement,'overflow-y','hidden');
            apply(document.documentElement,'overflow-x','hidden');
            apply(document.documentElement,'scrollbar-gutter','auto');
          }
          // A top-layer popover is scoped to this document, never the desktop.
          // It keeps the original node connected, even inside clipped players.
          if(node.showPopover&&!node.hasAttribute('popover')){
            node.setAttribute('popover','manual');fit.popped=true;
            node.showPopover();
          }
          for(const [key,value] of Object.entries({position:'fixed',top:'0',left:'0',bottom:'auto',right:'auto',
             width:'100vw',height:'100vh','max-width':'none','max-height':'none','min-width':'0','min-height':'0',
             margin:'0',padding:'0',border:'0',transform:'none','z-index':'2147483647',
             'object-fit':'contain','background-color':'black','box-sizing':'border-box'})){
            apply(node,key,value);
          }
        }catch(_){reset()}
      }
      addEventListener('pagehide',reset,true);
      globalThis.phoneFit=keep=>{
        if(!keep){intent=null;last=-10000}
        if(fit&&(!keep||!fit.node.isConnected||document.fullscreenElement||
          (fit.popped&&!fit.node.matches(':popover-open'))))reset();
        if(!keep&&document.fullscreenElement)document.exitFullscreen().catch(()=>{});
        return !!fit;
      };
      return true;
    })()";
}
