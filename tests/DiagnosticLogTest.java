package dev.pocket;
import java.io.*;
import java.nio.charset.StandardCharsets;

public final class DiagnosticLogTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        PrintStream old=System.out;
        var capture=new ByteArrayOutputStream();
        String secret="PRIVATE_DO_NOT_LOG_314159";
        try(var ps=new PrintStream(capture,true,StandardCharsets.UTF_8)){
            System.setOut(ps);
            var a=new BrowserDiag();
            a.nativeEvent('P',"CONTROLLER:OK:-:0".getBytes(StandardCharsets.US_ASCII));
            a.nativeEvent('X',"CMD_INPUT:TIMEOUT:-:5000".getBytes(StandardCharsets.US_ASCII));
            check(a.code().equals("CMD_INPUT")&&a.cause().equals("TIMEOUT"));
            a.failure("IPC_READ",new EOFException(secret));
            check(a.code().equals("CMD_INPUT"));
            var b=new BrowserDiag();
            b.failure("FRAME_DECODE",new IOException("https://example.invalid/?q="+secret));
            check(b.cause().equals("IO"));
            for(String raw:new String[]{"RUNTIME:"+secret+":-:0",secret+":OK:-:0",
               "RUNTIME:OK:"+secret+":0","RUNTIME:OK:-:0\n"+secret,"RUNTIME:OK:-:9999999999"}){
                try{b.nativeEvent('W',raw.getBytes(StandardCharsets.US_ASCII));throw new AssertionError();}
                catch(StreamCorruptedException expected){}
            }
            var c=new BrowserDiag();
            c.nativeEvent('X',"CAPTURE_FIRST:COM:80070005:0".getBytes(StandardCharsets.US_ASCII));
            check(c.code().equals("CAPTURE_FIRST")&&c.detail().equals("HRESULT 0x80070005"));
        }finally{System.setOut(old);}
        String log=capture.toString(StandardCharsets.UTF_8);
        check(!log.contains(secret)&&!log.contains("http"));
        check(log.contains("stage=CMD_INPUT kind=TIMEOUT hr=- detail=5000 last=CONTROLLER"));
        check(log.contains("stage=FRAME_DECODE kind=IO"));
        System.out.println("PASS allowlisted markers, command timeout, stage distinction, HRESULT, first-cause retention and redaction");
    }
}
