// Pocket Phone for Windows. A single off-screen Evergreen WebView2 per game session.
// The only transport is the spawning game's private pipes. Never expose an arbitrary
// protocol method, JS evaluator, listening port, host object or native bridge.
using System;
using System.Collections.Generic;
using System.Drawing;
using System.Globalization;
using System.IO;
using System.Net;
using System.Text;
using System.Threading;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;

sealed class PocketPhoneWeb : Form {
    const int PortraitW=684,PortraitH=882,WideW=1024,WideH=576;
    int W=PortraitW,H=PortraitH;
    // Low 2 bits: 0 portrait, 1 manual Wide, 2 native, 3 fitted video. Higher bits
    // distinguish transitions even for rapid portrait -> wide -> portrait.
    int view;
    bool manualWide,changingView;
    int checkGeometry;
    PhoneVideo video;
    bool fitted;
    long pollUntil,nextPoll;
    const int LineMax=8192;
    readonly bool fixture;
    readonly bool fixtureFail;
    bool navMarked,doneMarked,contentMarked,firstSent,inputWarned;
    string fault="";
    int fatal;
    readonly Stream output=Console.OpenStandardOutput();
    readonly object writer=new object();
    readonly HashSet<int> held=new HashSet<int>();
    CoreWebView2Controller controller;
    CoreWebView2 web;
    bool active=true,pressed,loaded;
    volatile bool quitting;
    int mx,my;
    double zoom=1.5;
    protected override bool ShowWithoutActivation {get{return true;}}

    [STAThread]
    static void Main(string[] args){
        if(args.Length!=1 || (args[0]!="--phone" && args[0]!="--fixture" && args[0]!="--fixture-fail" && args[0]!="--fixture-glitch" && args[0]!="--fixture-fallback" && args[0]!="--fixture-stuck"))return;
        CultureInfo.DefaultThreadCurrentCulture=CultureInfo.InvariantCulture;
        Application.SetUnhandledExceptionMode(UnhandledExceptionMode.CatchException);
        try{
            var form=new PocketPhoneWeb(args[0]!="--phone",args[0]=="--fixture-fail");
            if(args[0]=="--fixture-glitch"||args[0]=="--fixture-fallback"||args[0]=="--fixture-stuck")form.fault=args[0];
            form.Step("DOTNET_MAIN");
            Application.ThreadException+=(s,e)=>{form.Fatal("UI_THREAD",e.Exception,21);form.Finish();};
            Application.Run(form);
        }catch(Exception ex){
            Environment.ExitCode=20;
            try{
                byte[] bytes=Encoding.ASCII.GetBytes("DOTNET_MAIN:"+Kind(ex)+":"+Hex(ex)+":0");
                var stdout=Console.OpenStandardOutput();
                stdout.WriteByte((byte)'X');stdout.Write(BitConverter.GetBytes(bytes.Length),0,4);
                stdout.Write(bytes,0,bytes.Length);stdout.Flush();
            }catch(Exception){}
        }
    }

    PocketPhoneWeb(bool offline,bool fail){
        fixture=offline;fixtureFail=fail;
        ShowInTaskbar=false;FormBorderStyle=FormBorderStyle.None;
        StartPosition=FormStartPosition.Manual;Location=new Point(-25000,-25000);
        ClientSize=new Size(W,H);Text="Pocket Phone Search";
    }

    static bool Allowed(string s){
        Uri u;
        if(String.IsNullOrEmpty(s)||s.Length>8192||!Uri.TryCreate(s,UriKind.Absolute,out u)
          ||u.Scheme!="https"||!u.IsDefaultPort||u.IsLoopback||!String.IsNullOrEmpty(u.UserInfo)
          ||u.HostNameType!=UriHostNameType.Dns)return false;
        string h=u.IdnHost.TrimEnd('.').ToLowerInvariant();
        if(h.IndexOf('.')<1)return false;
        foreach(string suffix in new[]{".local",".localhost",".internal",".home",".lan",".arpa"})
            if(h.EndsWith(suffix,StringComparison.Ordinal))return false;
        return true;
    }

    // Fixed names + numeric fields only. Never forward exception text, paths,
    // command bodies, DOM state, addresses, response headers or crash reports.
    static string Kind(Exception x){
        if(x is WebView2RuntimeNotFoundException)return "RUNTIME_MISSING";
        if(x is DllNotFoundException)return "DLL_MISSING";
        if(x is BadImageFormatException)return "BAD_IMAGE";
        if(x is TypeLoadException||x is MissingMethodException)return "TYPE_LOAD";
        if(x is System.Runtime.InteropServices.COMException)return "COM";
        if(x is System.ComponentModel.Win32Exception)return "WIN32";
        if(x is FileNotFoundException)return "MISSING";
        if(x is IOException)return "IO";
        if(x is UnauthorizedAccessException)return "DENIED";
        if(x is System.Security.SecurityException)return "SECURITY";
        if(x is OperationCanceledException)return "CANCELLED";
        if(x is TimeoutException)return "TIMEOUT";
        if(x is InvalidOperationException)return "NOT_READY";
        if(x is ArgumentException)return "ARGUMENT";
        return "DOTNET";
    }
    static string Hex(Exception x){return x==null?"-":x.HResult.ToString("X8",CultureInfo.InvariantCulture);}
    void Signal(char type,string stage,string reason,Exception x,int detail){
        Status(type,stage+":"+reason+":"+Hex(x)+":"+detail.ToString(CultureInfo.InvariantCulture));
    }
    void Step(string stage){Signal('P',stage,"OK",null,0);}
    void Fatal(string stage,Exception x,int exit){
        Fatal(stage,Kind(x),x,exit,0);
    }
    void Fatal(string stage,string kind,Exception x,int exit,int detail){
        if(quitting||Interlocked.Exchange(ref fatal,1)!=0)return;
        Environment.ExitCode=exit;
        Signal('X',stage,kind,x,detail);
    }
    void Send(char type,byte[] payload){Send(type,payload,0);}
    void Send(char type,byte[] payload,int viewport){
        if(quitting || payload.Length>2097152)return;
        try{
            lock(writer){
                output.WriteByte((byte)type);
                byte[] len=BitConverter.GetBytes(payload.Length+(type=='F'?4:0));
                output.Write(len,0,4);
                if(type=='F')output.Write(BitConverter.GetBytes(viewport),0,4);
                output.Write(payload,0,payload.Length);output.Flush();
            }
        }catch(IOException){if(Environment.ExitCode==0)Environment.ExitCode=41;StopFromPipe();}
    }
    void Status(char type,string msg){Send(type,Encoding.UTF8.GetBytes(msg));}
    void StopFromPipe(){
        if(!quitting)try{BeginInvoke(new Action(Finish));}catch(InvalidOperationException){}
    }
    void Finish(){
        if(quitting)return;
        quitting=true;
        try{if(controller!=null)controller.Close();}catch(Exception){}
        Close();
    }

    protected override async void OnShown(EventArgs e){
        base.OnShown(e);
        string stage="FORM";
        try{
            Step(stage);
            string data=Path.Combine(AppDomain.CurrentDomain.BaseDirectory,"profile");
            Step(stage="RUNTIME");
            var env=await CoreWebView2Environment.CreateAsync(null,data,null);
            Step(stage="PRIVATE_OPTIONS");
            var options=env.CreateCoreWebView2ControllerOptions();
            options.IsInPrivateModeEnabled=true;
            Step(stage="CONTROLLER");
            if(fixtureFail)throw new InvalidOperationException("Synthetic fixture only");
            controller=await env.CreateCoreWebView2ControllerAsync(Handle,options);
            Step(stage="PROFILE");
            controller.ShouldDetectMonitorScaleChanges=false;controller.RasterizationScale=1;
            controller.Bounds=new Rectangle(0,0,W,H);controller.AllowExternalDrop=false;
            controller.IsVisible=true;controller.ZoomFactor=zoom;
            web=controller.CoreWebView2;
            if(!web.Profile.IsInPrivateModeEnabled)throw new InvalidOperationException();
            Step(stage="SETTINGS");
            var s=web.Settings;
            s.AreDevToolsEnabled=false;s.AreHostObjectsAllowed=false;s.IsWebMessageEnabled=false;
            s.IsPasswordAutosaveEnabled=false;s.IsGeneralAutofillEnabled=false;
            s.AreBrowserAcceleratorKeysEnabled=false;s.AreDefaultContextMenusEnabled=false;
            s.AreDefaultScriptDialogsEnabled=false;s.IsStatusBarEnabled=false;
            s.IsPinchZoomEnabled=false;s.IsSwipeNavigationEnabled=false;s.IsZoomControlEnabled=false;
            Step(stage="POLICY");
            web.NavigationStarting+=(sender,a)=>{
                if(!navMarked){navMarked=true;Step("NAV_START");}
                if(fixture ? (a.Uri!="about:blank" && !a.Uri.StartsWith("data:text/html",StringComparison.OrdinalIgnoreCase)) : !Allowed(a.Uri)){
                    a.Cancel=true;Status('E',"Blocked link");
                }else Starting(a.NavigationId);
            };
            web.FrameNavigationStarting+=(sender,a)=>{
                if(!(Allowed(a.Uri)||a.Uri=="about:blank"||a.Uri=="about:srcdoc"||a.Uri.StartsWith("blob:https://",StringComparison.Ordinal)))a.Cancel=true;
            };
            web.AddWebResourceRequestedFilter("*",CoreWebView2WebResourceContext.All);
            web.WebResourceRequested+=(sender,a)=>{
                string u=a.Request.Uri;
                if((fixture||!Allowed(u))&&!u.StartsWith("blob:https://",StringComparison.Ordinal)&&!u.StartsWith("data:",StringComparison.Ordinal)&&u!="about:blank"&&u!="about:srcdoc")
                    a.Response=env.CreateWebResourceResponse(null,403,"Blocked","Content-Type: text/plain");
            };
            web.SourceChanged+=(sender,a)=>{if(!fixture&&Allowed(web.Source))Status('U',web.Source);};
            web.NavigationCompleted+=(sender,a)=>{
                if(a.NavigationId!=navigation)return;
                if(!doneMarked){
                    doneMarked=true;
                    if(a.IsSuccess)Step("NAV_DONE");
                    else Signal('W',"NAV_DONE","NAV_ERROR",null,(int)a.WebErrorStatus);
                }
                Status('D',"");
                // An aborted navigation can leave its previous document in place.
                // Never capture before this tab's first ContentLoading event.
                if(!loaded&&!a.IsSuccess&&haveContent){
                    loaded=true;readyAt=clock.ElapsedMilliseconds+120;
                }
                if(!a.IsSuccess&&a.WebErrorStatus!=CoreWebView2WebErrorStatus.OperationCanceled
                    &&a.WebErrorStatus!=CoreWebView2WebErrorStatus.Unknown)Status('E',"Page unavailable");
            };
            web.ContentLoading+=(sender,a)=>Content(a.NavigationId);
            // A native HTML player or same-tab site element changes fullscreen.
            // Do not maximize, activate, or resize any Minecraft/desktop window.
            web.ContainsFullScreenElementChanged+=(sender,a)=>{
                if(!quitting)BeginInvoke(new Action(SyncFullscreen));
            };
            web.PermissionRequested+=(sender,a)=>{a.State=CoreWebView2PermissionState.Deny;a.Handled=true;a.SavesInProfile=false;};
            web.FrameCreated+=(sender,a)=>a.Frame.PermissionRequested+=(child,b)=>{b.State=CoreWebView2PermissionState.Deny;b.Handled=true;b.SavesInProfile=false;};
            web.ServerCertificateErrorDetected+=(sender,a)=>a.Action=CoreWebView2ServerCertificateErrorAction.Cancel;
            web.BasicAuthenticationRequested+=(sender,a)=>a.Cancel=true;
            web.ClientCertificateRequested+=(sender,a)=>{a.Cancel=true;a.Handled=true;};
            web.NewWindowRequested+=(sender,a)=>{a.Handled=true;Status('E',"Popup blocked");};
            web.LaunchingExternalUriScheme+=(sender,a)=>a.Cancel=true;
            web.DownloadStarting+=(sender,a)=>{a.Cancel=true;a.Handled=true;};
            web.SaveAsUIShowing+=(sender,a)=>{a.Cancel=true;a.SuppressDefaultDialog=true;};
            web.ProcessFailed+=(sender,a)=>{
                if(a.ProcessFailedKind==CoreWebView2ProcessFailedKind.BrowserProcessExited){
                    Fatal("WEB_PROCESS","PROCESS_EXIT",null,24,a.ExitCode);Finish();
                }else Signal('W',"RENDERER","RENDER_ERROR",null,(int)a.ProcessFailedKind);
            };
            // Intercept OS file pickers before any live document can be displayed.
            Step(stage="PAGE_INPUT");
            await web.CallDevToolsProtocolMethodAsync("Page.enable","{}");
            Step(stage="FILE_GUARD");
            await web.CallDevToolsProtocolMethodAsync("Page.setInterceptFileChooserDialog","{\"enabled\":true,\"cancel\":true}");
            // These calls use the built-in in-process API, NOT a debug server/socket.
            Step(stage="FOCUS_INPUT");
            await web.CallDevToolsProtocolMethodAsync("Emulation.setFocusEmulationEnabled","{\"enabled\":true}");
            Step(stage="INPUT_LOOP");
            new Thread(Read){IsBackground=true,Name="Phone controls"}.Start();
            Step(stage="READY");Status('R',"");
            if(fixture)Step(stage="NAVIGATE");
            if(fixture)web.NavigateToString(@"<!doctype html><style>body{background:#113d81;color:white;font:26px Arial;margin:0}video{display:block;width:100%}input{width:320px;font-size:28px}</style><video id='v' autoplay muted playsinline controls></video><div id='t'>Video starting</div><input autofocus><button style='font-size:26px' onclick='document.getElementById(&quot;v&quot;).requestFullscreen()'>Expand</button><script>
            let c=document.createElement('canvas');c.width=450;c.height=310;
            let ctx=c.getContext('2d'),v=document.getElementById('v');
            v.srcObject=c.captureStream(22);v.play();
            setInterval(()=>{let x=performance.now()/480;
            ctx.fillStyle='hsl('+Math.floor(x*47%360)+',65%,35%)';ctx.fillRect(0,0,450,310);
            ctx.fillStyle='white';ctx.beginPath();ctx.arc(220+135*Math.sin(x),145,42,0,2*Math.PI);ctx.fill();
            document.getElementById('t').textContent='Offline video '+v.currentTime.toFixed(2)+' s';},40);
            </script>");
            Frames();
        }catch(Exception ex){Fatal(stage,ex,22);Finish();}
    }

    // The off-screen WebView and game agree on exact pixel sizes. Do not
    // trust a page to provide dimensions or choose a native window.
    void SyncFullscreen(){
        if(quitting||changingView)return;
        try{
            bool full=web.ContainsFullScreenElement;
            if(full){manualWide=false;fitted=false;}
            ChangeView(full?2:fitted?3:manualWide?1:0);
        }catch(Exception ex){Signal('W',"CMD_INPUT",Kind(ex),ex,0);}
    }
    void ChangeView(int mode){
        if((view&3)==mode)return;
        changingView=true;
        try{
            ++generation;
            if(pressed){
                pressed=false;
                // Release an old drag before the resized surface accepts new input.
                ReleaseAfterResize();
            }
            int w=mode==0?PortraitW:WideW,h=mode==0?PortraitH:WideH;
            if(W!=w||H!=h){
                ClientSize=new Size(w,h);
                controller.Bounds=new Rectangle(0,0,w,h);
                W=w;H=h;
            }
            mx=w/2;my=h/2;
            view=(((view&~3)+4)&0x7ffffffc)|mode;
            checkGeometry=2;
            readyAt=clock.ElapsedMilliseconds+115;
            Send('V',BitConverter.GetBytes(view));
        }finally{changingView=false;}
    }
    async void ReleaseAfterResize(){
        try{await Mouse("mouseReleased",0);}catch(Exception){}
    }
    async Task LeaveWide(){
        manualWide=false;fitted=false;pollUntil=0;
        if(video!=null)await video.Close();
        if(web.ContainsFullScreenElement){
            await Key(27,true,0);
            await Key(27,false,0);
        }
        SyncFullscreen();
    }

    // Everything except the final pipe write runs on the initiating STA.
    // A single awaited loop owns both paths; there is never a competing timer,
    // "timeout" task or second request racing the captured page/navigation.
    readonly System.Diagnostics.Stopwatch clock=System.Diagnostics.Stopwatch.StartNew();
    readonly int[] waits={100,220,450,700,950,1200};
    ulong navigation;
    int generation,failures,pressure,delivered;
    long readyAt,slowUntil,lastNativeFailure,tryPrimaryAt;
    bool haveContent,paused,alternate,seenCapture,recovering;
    const int Unexpected=unchecked((int)0x8000FFFF);

    void Starting(ulong id){
        navigation=id;
        ++generation;
        loaded=false;
        Status('L',"");
    }
    void Content(ulong id){
        if(id!=navigation)return; // Late event for an earlier, replaced document.
        if(!contentMarked){contentMarked=true;Step("CONTENT");}
        haveContent=true;loaded=true;readyAt=clock.ElapsedMilliseconds+85;
        video=new PhoneVideo(web);fitted=false;pollUntil=0;
        if((view&3)!=0){manualWide=false;BeginInvoke(new Action(SyncFullscreen));}
    }
    void ResumeCapture(){
        if(!paused)return;
        paused=false;pressure=0;failures=0;alternate=false;tryPrimaryAt=0;
        slowUntil=clock.ElapsedMilliseconds+12000;
        // Offline-only deterministic test: user retry restores the good source.
        if(fixture)fault="";
        Step("CAPTURE_RESUME");
    }

    // Fixed in-process operation, no URL, JS, parameters from sites, or debug port.
    // Only viewport JPEG is accepted, with strict base64/size/geometry checks.
    async Task<byte[]> AlternateFrame(){
        const string begin="{\"data\":\"";
        const string end="\"}";
        string result=await web.CallDevToolsProtocolMethodAsync("Page.captureScreenshot",
            "{\"format\":\"jpeg\",\"quality\":77,\"fromSurface\":true,\"captureBeyondViewport\":false}");
        if(result==null||result.Length>2800000||!result.StartsWith(begin,StringComparison.Ordinal)
            ||!result.EndsWith(end,StringComparison.Ordinal))throw new InvalidDataException();
        byte[] b=Convert.FromBase64String(result.Substring(begin.Length,result.Length-begin.Length-end.Length));
        if(b.Length<4||b.Length>2097152||b[0]!=255||b[1]!=216)throw new InvalidDataException();
        using(var ms=new MemoryStream(b,false))
        using(var img=System.Drawing.Image.FromStream(ms,false,false)){
            if(img.Width!=W||img.Height!=H)throw new InvalidDataException();
        }
        return b;
    }
    async Task<byte[]> Snapshot(bool fallback){
        if(fixture&&delivered>=8&&fault!=""&&(!fallback||fault=="--fixture-stuck")){
            if(fault=="--fixture-glitch")fault="";
            throw new System.Runtime.InteropServices.COMException("Offline fixture",Unexpected);
        }
        if(fallback)return await AlternateFrame();
        using(var ms=new MemoryStream()){
            await web.CapturePreviewAsync(CoreWebView2CapturePreviewImageFormat.Jpeg,ms);
            if(ms.Length==0||ms.Length>2097152)throw new InvalidDataException();
            return ms.ToArray();
        }
    }
    async void Frames(){
        try{
            while(!quitting){
                long start=clock.ElapsedMilliseconds;
                if(paused||!loaded||start<readyAt){await Task.Delay(paused?100:25);continue;}
                if(video!=null&&(fitted||start<pollUntil)&&start>=nextPoll){
                    nextPoll=start+(fitted&&start>=pollUntil?500:115);
                    int before=generation;
                    bool state=await video.Active();
                    if(quitting)return;
                    if(before!=generation||!loaded)continue;
                    if(state!=fitted){
                        fitted=state;manualWide=false;
                        SyncFullscreen();
                        continue;
                    }
                }
                int epoch=generation,viewport=view;
                bool fallback=alternate&&start<tryPrimaryAt;
                string phase=fallback?"CAPTURE_FALLBACK":firstSent?"CAPTURE_LIVE":"CAPTURE_FIRST";
                if(!seenCapture){seenCapture=true;Step("CAPTURE_FIRST");}
                Exception issue=null;
                byte[] frame=null;
                try{
                    frame=await Snapshot(fallback);
                    if(checkGeometry>0&&generation==epoch){
                        // A compositor may briefly retain the previous surface.
                        using(var ms=new MemoryStream(frame,false))
                        using(var img=Image.FromStream(ms,false,false)){
                            if(img.Width!=W||img.Height!=H)throw new InvalidDataException();
                        }
                        --checkGeometry;
                    }
                }catch(Exception x){issue=x;}
                if(quitting)return;
                if(epoch!=generation||!loaded)continue;
                if(issue!=null){
                    // This is frame acquisition only. Never retry startup, certificate,
                    // isolation, authorization or navigation policy failures here.
                    if(!fallback&&issue.HResult!=Unexpected&&!(issue is InvalidDataException)){
                        Fatal(phase,issue,23);Finish();return;
                    }
                    string category=issue is InvalidDataException?"CAPTURE_SIZE":Kind(issue);
                    ++failures;recovering=true;
                    long now=clock.ElapsedMilliseconds;
                    slowUntil=now+12000;
                    if(fallback)tryPrimaryAt=0; // Alternate failed: re-probe the original method.
                    else{
                        pressure=(now-lastNativeFailure<8000)?pressure+1:1;
                        lastNativeFailure=now;
                        if(failures>=3||pressure>=3||alternate){
                            alternate=true;tryPrimaryAt=now+12000;
                        }
                    }
                    if(failures>waits.Length){
                        paused=true;
                        Signal('S',phase,category,issue,failures);
                        continue;
                    }
                    Signal('B',phase,category,issue,failures);
                    await Task.Delay(waits[failures-1]);
                    continue;
                }
                await Task.Run(()=>Send('F',frame,viewport));
                if(quitting)return;
                ++delivered;
                if(!firstSent){firstSent=true;Step("FRAME_SENT");}
                if(epoch!=generation||!loaded)continue;
                if(recovering){
                    recovering=false;
                    Signal('Y',phase,"OK",null,failures);
                }
                if(!fallback&&alternate){alternate=false;pressure=0;Step("CAPTURE_PRIMARY");}
                failures=0;
                int period=fallback?115:start<slowUntil?85:50;
                await Task.Delay(Math.Max(1,period-(int)(clock.ElapsedMilliseconds-start)));
            }
        }catch(Exception ex){if(!quitting){Fatal(firstSent?"CAPTURE_LIVE":"CAPTURE_FIRST",ex,23);Finish();}}
    }

    void Read(){
        try{
            using(var input=new BufferedStream(Console.OpenStandardInput(),8192)){
                var bytes=new byte[LineMax];
                while(!quitting){
                    int n=0;
                    for(;;){
                        int c=input.ReadByte();if(c<0){Fatal("PIPE_IN","EOF",null,31,0);return;}
                        if(c==10)break;if(c==13)continue;
                        if(n==bytes.Length||c<32||c>126){Fatal("PIPE_IN","PROTOCOL",null,32,n);return;}
                        bytes[n++]=(byte)c;
                    }
                    string line=Encoding.ASCII.GetString(bytes,0,n);
                    if(line=="QUIT")return;
                    string command=line.Split(' ')[0];
                    string phase=command=="GO"?"CMD_NAV":command=="BLUR"?"CMD_BLUR":command=="FOCUS"?"CMD_OTHER":"CMD_INPUT";
                    var ack=new TaskCompletionSource<bool>();
                    BeginInvoke(new Action(async delegate {
                        try{if(!quitting)await Command(line);}
                        catch(Exception ex){
                            if(!quitting){
                                if(!inputWarned){inputWarned=true;Signal('W',phase,Kind(ex),ex,0);}
                                Status('E',"Input unavailable");
                            }
                        }
                        finally{ack.TrySetResult(true);}
                    }));
                    if(!ack.Task.Wait(5000)){Fatal(phase,"TIMEOUT",null,33,5000);return;}
                }
            }
        }catch(Exception ex){Fatal("PIPE_IN",ex,34);}finally{StopFromPipe();}
    }

    static int Int(string value,int min,int max){
        return Math.Max(min,Math.Min(max,Int32.Parse(value,CultureInfo.InvariantCulture)));
    }
    static string Decode(string s){return Encoding.UTF8.GetString(Convert.FromBase64String(s));}
    static string Escape(string s){
        var b=new StringBuilder();foreach(char c in s)b.Append("\\u").Append(((int)c).ToString("X4"));
        return b.ToString();
    }
    Task Mouse(string type,int wheel){
        string extra=type=="mouseWheel"?",\"deltaX\":0,\"deltaY\":"+wheel:
            ((type=="mousePressed"||type=="mouseReleased")?",\"button\":\"left\",\"clickCount\":1":"");
        return web.CallDevToolsProtocolMethodAsync("Input.dispatchMouseEvent",
            "{\"type\":\""+type+"\",\"x\":"+(mx/zoom)+",\"y\":"+(my/zoom)+",\"buttons\":"+(pressed?1:0)+extra+"}");
    }
    Task Key(int key,bool down,int mods){
        string name;
        switch(key){
            case 8:name="Backspace";break;case 9:name="Tab";break;case 13:name="Enter";break;
            case 27:name="Escape";break;case 32:name=" ";break;
            case 33:name="PageUp";break;case 34:name="PageDown";break;case 35:name="End";break;case 36:name="Home";break;
            case 37:name="ArrowLeft";break;case 38:name="ArrowUp";break;case 39:name="ArrowRight";break;case 40:name="ArrowDown";break;
            case 46:name="Delete";break;
            default:if(key>=48&&key<=57||key>=65&&key<=90)name=((char)key).ToString().ToLowerInvariant();
                else throw new ArgumentException();break;
        }
        string type=down?"rawKeyDown":"keyUp";
        return web.CallDevToolsProtocolMethodAsync("Input.dispatchKeyEvent","{\"type\":\""+type+"\",\"windowsVirtualKeyCode\":"+key+
            ",\"key\":\""+name+"\",\"modifiers\":"+mods+"}");
    }
    async Task Command(string line){
        string[] p=line.Split(' ');
        switch(p[0]){
            case "BLUR":
                active=false;
                if(pressed){pressed=false;await Mouse("mouseReleased",0);}
                foreach(int k in held)await Key(k,false,0);
                held.Clear();return;
            case "FOCUS":active=true;return;
        }
        if(!active)return;
        if(p[0]=="RESUME"){ResumeCapture();return;}
        if(p[0]=="EXITWIDE"&&p.Length==2&&Int(p[1],0,Int32.MaxValue)==view){
            await LeaveWide();return;
        }
        if(paused&&p[0]!="MUTE"&&p[0]!="UP"&&p[0]!="KU")return;
        switch(p[0]){
            case "WIDE":
                if(!web.ContainsFullScreenElement){manualWide=true;SyncFullscreen();}break;
            case "GO":string target=Decode(p[1]);
                if(!fixture&&Allowed(target)){if(!navMarked)Step("NAVIGATE");web.Navigate(target);}else Status('E',"HTTPS only");break;
            case "BACK":if(web.CanGoBack)web.GoBack();break;
            case "NEXT":if(web.CanGoForward)web.GoForward();break;
            case "RELOAD":web.Reload();break;
            case "MUTE":web.IsMuted=!web.IsMuted;break;
            case "ZOOM":zoom=Int(p[1],8,24)/10.0;controller.ZoomFactor=zoom;break;
            case "MOVE":case "DOWN":case "UP":case "SCROLL":
                if(p.Length<4||Int(p[p.Length-1],0,Int32.MaxValue)!=view)return;
                mx=Int(p[1],0,W-1);my=Int(p[2],0,H-1);
                if(p[0]=="DOWN"){
                    int before=generation;
                    if(video!=null)await video.Install();
                    if(before!=generation||quitting)return;
                    pressed=true;await Mouse("mousePressed",0);
                }
                else if(p[0]=="UP"){
                    if(pressed){pressed=false;await Mouse("mouseReleased",0);}
                    pollUntil=clock.ElapsedMilliseconds+1450;nextPoll=0;
                }
                else if(p[0]=="MOVE")await Mouse("mouseMoved",0);
                else await Mouse("mouseWheel",Int(p[3],-1000,1000));break;
            case "KD":case "KU":
                int key=Int(p[1],8,90);bool down=p[0]=="KD";
                if(down&&(key==70||key==13||key==32)){
                    if(video!=null)await video.Install();
                    pollUntil=clock.ElapsedMilliseconds+1450;nextPoll=0;
                }
                if(down)held.Add(key);else held.Remove(key);
                await Key(key,down,Int(p[2],0,10));
                if(down&&key==13)await web.CallDevToolsProtocolMethodAsync("Input.dispatchKeyEvent","{\"type\":\"char\",\"text\":\"\\r\",\"windowsVirtualKeyCode\":13}");
                break;
            case "TEXT":
                string text=Decode(p[1]);
                if(text.Length>0&&text.Length<=2048)
                    await web.CallDevToolsProtocolMethodAsync("Input.insertText","{\"text\":\""+Escape(text)+"\"}");
                break;
        }
    }
}
