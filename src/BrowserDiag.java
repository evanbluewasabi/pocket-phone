package dev.pocket;

import java.io.*;
import java.nio.file.*;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import static java.nio.charset.StandardCharsets.US_ASCII;

/** Release 2.0.30 diagnostic. Only allowlisted names, HRESULTs and integer counters
 * may reach the game log. Never log IPC bodies, paths, exception text or URLs. */
final class BrowserDiag {
    private static final AtomicInteger NEXT=new AtomicInteger();
    private static final Set<String> STAGES=Set.of(
        "JAVA_SUPPORT","TEMP_DIR","EXTRACT_EXE","EXTRACT_CORE","EXTRACT_LOADER","HELPER_START",
        "HANDSHAKE","DOTNET_MAIN","FORM","RUNTIME","PRIVATE_OPTIONS","CONTROLLER","PROFILE","SETTINGS",
        "POLICY","PAGE_INPUT","FILE_GUARD","FOCUS_INPUT","INPUT_LOOP","READY","NAVIGATE","NAV_START",
        "NAV_DONE","CONTENT","CAPTURE_FIRST","CAPTURE_LIVE","FRAME_SENT","FRAME_READ","FRAME_DECODE",
        "FRAME_UPLOAD","IPC_READ","IPC_WRITE","IPC_FRAME","CMD_NAV","CMD_INPUT","CMD_BLUR","CMD_OTHER",
        "TIMEOUT_INIT","TIMEOUT_FRAME","UI_THREAD","RENDERER","WEB_PROCESS","HELPER_EXIT","PIPE_IN","CLOSE","CAPTURE_FALLBACK","CAPTURE_PRIMARY","CAPTURE_RESUME"
    );
    private static final Set<String> KINDS=Set.of(
        "OK","DISABLED","PLATFORM","DENIED","MISSING","DIGEST","IO","EOF","PROTOCOL","WAIT",
        "TIMEOUT","SECURITY","JAVA_LINK","JAVA_OTHER","RUNTIME_MISSING","DLL_MISSING","BAD_IMAGE",
        "TYPE_LOAD","COM","WIN32","CANCELLED","NOT_READY","ARGUMENT","DOTNET","NAV_ERROR",
        "PROCESS_EXIT","RENDER_ERROR","CAPTURE_EMPTY","CAPTURE_SIZE","CALLBACK","UI_EXIT","USER_CLOSE"
    );
    final int id=NEXT.incrementAndGet();
    final long start=System.nanoTime();
    private volatile String last="JAVA_SUPPORT";
    private volatile String stage,reason,hr;
    private volatile long launched;
    private boolean late;
    volatile String recovery="";
    private int reported;
    BrowserDiag(){
        log("BEGIN","JAVA_SUPPORT","OK","-",0," java="+Runtime.version().feature());
    }
    private long ms(){return (System.nanoTime()-start)/1_000_000;}
    private void log(String event,String s,String kind,String code,int n,String extra){
        if(!STAGES.contains(s)||!KINDS.contains(kind)||!(code.equals("-")||code.matches("[0-9A-F]{8}")))return;
        System.out.println("[PocketWebDiag] v=2.0.30 run="+id+" ms="+ms()+" event="+event+
            " stage="+s+" kind="+kind+" hr="+(code.equals("-")?"-":"0x"+code)+(n==0?"":" detail="+n)+extra);
    }
    void step(String name){
        if(!STAGES.contains(name))return;
        if(name.equals("HELPER_START"))launched=System.nanoTime();
        last=name;
        log("STEP",name,"OK","-",0,"");
    }
    void failure(String where,Throwable t){
        String category=t instanceof SecurityException?"SECURITY":t instanceof AccessDeniedException?"DENIED":
            t instanceof NoSuchFileException||t instanceof FileNotFoundException?"MISSING":
            t instanceof java.security.DigestException?"DIGEST":t instanceof EOFException?"EOF":
            t instanceof StreamCorruptedException?"PROTOCOL":t instanceof IOException?"IO":
            t instanceof LinkageError?"JAVA_LINK":"JAVA_OTHER";
        fail(where,category,"-",0);
    }
    synchronized void fail(String where,String why,String code,int detail){
        if(stage!=null)return;
        if(!STAGES.contains(where)||!KINDS.contains(why)||!(code.equals("-")||code.matches("[0-9A-F]{8}"))){
            where="IPC_FRAME";why="PROTOCOL";code="-";detail=0;
        }
        String prior=last;
        reason=why;hr=code;stage=where;
        log("FAIL",stage,reason,hr,detail," last="+prior);
    }
    void nativeEvent(int type,byte[] bytes) throws StreamCorruptedException{
        if(bytes.length>84)throw new StreamCorruptedException();
        String[] f=new String(bytes,US_ASCII).split(":",-1);
        if(f.length!=4||!STAGES.contains(f[0])||!KINDS.contains(f[1])||!f[2].matches("-|[0-9A-F]{8}")||!f[3].matches("-?[0-9]{1,10}"))
            throw new StreamCorruptedException();
        int n;
        try{n=Integer.parseInt(f[3]);}catch(NumberFormatException e){throw new StreamCorruptedException();}
        if(type=='X')fail(f[0],f[1],f[2],n);
        else{
            if(type=='P')last=f[0];
            if(type=='S')recovery=f[2].equals("-")?f[1]:"0x"+f[2];
            String event=switch(type){case 'P'->"STEP";case 'B'->"RETRY";case 'S'->"PAUSED";
                case 'Y'->"RECOVERED";default->"WARN";};
            if((type=='B'||type=='Y')&&++reported>48)return;
            log(event,f[0],f[1],f[2],n,"");
        }
    }
    void delayed(){
        if(!late){late=true;log("WARN","TIMEOUT_FRAME","WAIT","-",0," last="+last);}
    }
    void exit(Process p,boolean requested){
        long elapsed=launched==0?-1:(System.nanoTime()-launched)/1_000_000;
        String exit=p==null?"none":p.isAlive()?"pending":Integer.toString(p.exitValue());
        log("EXIT","HELPER_EXIT",requested?"USER_CLOSE":"PROCESS_EXIT","-",0,
            " exit="+exit+" helper_ms="+elapsed+" last="+last+" first_failure="+(stage==null?"none":stage));
    }
    String code(){return stage==null?last:stage;}
    String cause(){return reason==null?"WAIT":reason;}
    String detail(){return hr==null||hr.equals("-")?"Log: PocketWebDiag":"HRESULT 0x"+hr;}
    String title(){
        return switch(code()){
            case "JAVA_SUPPORT"->"Windows x64 required";
            case "TEMP_DIR","EXTRACT_EXE","EXTRACT_CORE","EXTRACT_LOADER"->"Helper file error";
            case "HELPER_START","HANDSHAKE","DOTNET_MAIN","FORM"->"Helper did not start";
            case "RUNTIME"->"WebView2 startup";
            case "CONTROLLER","PROFILE","PRIVATE_OPTIONS"->"Private tab setup";
            case "SETTINGS","POLICY","PAGE_INPUT","FILE_GUARD","FOCUS_INPUT"->"Browser setup";
            case "TIMEOUT_INIT","TIMEOUT_FRAME"->"Startup timed out";
            case "CMD_NAV","CMD_INPUT","CMD_BLUR","CMD_OTHER"->"Command failed";
            case "CAPTURE_FIRST","CAPTURE_LIVE","FRAME_DECODE","FRAME_UPLOAD"->"Display error";
            case "IPC_READ","IPC_WRITE","IPC_FRAME","PIPE_IN"->"Helper disconnected";
            default->"Browser stopped";
        };
    }
}
