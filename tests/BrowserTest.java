package dev.pocket;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

/**
 * Standalone. Never launches a real browser, accesses clipboard, opens a site
 * or downloads Chromium. "api" verifies signatures against the Modrinth binary
 * plus its nested JCEF and Minecraft intermediary jars, without initializing it.
 */
public final class BrowserTest {
    static int assertions;
    static void check(boolean ok,String what){
        if(!ok)throw new AssertionError(what);
        assertions++;
    }
    static void accept(String raw,String target){
        var d=BrowserVideos.parse(raw);
        check(d!=null&&target.equals(d.uri.toASCIIString()),raw);
    }
    static void signatures() throws Exception {
        ClassLoader loader=BrowserTest.class.getClassLoader();
        Class<?> api=Class.forName("net.dimaskama.mcef.api.MCEFApi",false,loader);
        Class<?> init=Class.forName("net.dimaskama.mcef.api.MCEFApi$Initialization",false,loader);
        Class<?> web=Class.forName("net.dimaskama.mcef.api.MCEFBrowser",false,loader);
        check(api.getMethod("initialize").getReturnType()==init,"initializer");
        check(init.getMethod("getFuture").getReturnType()==java.util.concurrent.CompletableFuture.class,"async");
        check(init.getMethod("getStage").getReturnType().isEnum(),"progress stage");
        check(init.getMethod("getPercentage").getReturnType()==float.class,"progress percent");
        check(api.getMethod("createBrowser",String.class,boolean.class).getReturnType()==web,"browser factory");
        web.getMethod("resize",int.class,int.class);
        web.getMethod("onMouseMoved",int.class,int.class);
        web.getMethod("close");
        check(web.getMethod("getTexture").getReturnType().getSimpleName().equals("GpuTexture"),"GPU texture");
        check(web.getMethod("getTextureView").getReturnType().getSimpleName().equals("GpuTextureView"),"GPU view");
    }
    public static void main(String[] args) throws Exception {
        var yt="https://www.youtube.com/watch?v=ABC123-_abc";
        accept("https://youtu.be/ABC123-_abc?si=123",yt);
        accept(" https://m.youtube.com/watch?t=10&v=ABC123-_abc&list=ignored ",yt);
        accept("https://www.youtube.com/watch?v=ABC123-_abc&next=https%3A%2F%2Fexample.org",yt);
        accept("https://youtube.com/shorts/ABC123-_abc#fragment","https://www.youtube.com/shorts/ABC123-_abc");
        accept("https://instagram.com/reels/Abcde23_123/?igsh=z","https://www.instagram.com/reel/Abcde23_123/");
        accept("https://WWW.INSTAGRAM.COM/reel/Abcde23_123/","https://www.instagram.com/reel/Abcde23_123/");
        accept("https://m.tiktok.com/@abc.def/video/1234567890123456789?_t=test","https://www.tiktok.com/@abc.def/video/1234567890123456789");
        for(String raw:new String[]{null,""," ", "x".repeat(2049),"http://youtu.be/ABC123-_abc",
            "https://youtube.com.evil.test/watch?v=ABC123-_abc","https://fixture@youtube.com/watch?v=ABC123-_abc",
            "https://fixture@evil.test/watch?v=ABC123-_abc","https://youtube.com:443/watch?v=ABC123-_abc",
            "https://youtube.com:/watch?v=ABC123-_abc", "https://youtube.com./watch?v=ABC123-_abc",
            "https://you\u0442ube.com/watch?v=ABC123-_abc","https://youtu.be/a%2fb",
            "https://youtu.be/ABC123-_abc%23","https://youtu.be/ABC123-_abc/../settings",
            "https://www.youtube.com/watch?v=ABC123-_abc&v=ABC123-_def",
            "https://www.youtube.com/redirect?url=https://example.com",
            "https://www.youtube.com/results?search_query=ABC123-_abc",
            "https://www.youtube.com/watch?v=1", "https://www.youtube.com/channel/home",
            "https://www.instagram.com/example/","https://www.instagram.com/p/Abcde23_123/",
            "https://www.instagram.com/reel/../../test","https://l.instagram.com/?u=https://example.com",
            "https://www.tiktok.com/@user/photo/1234567890123456789","https://vm.tiktok.com/1234",
            "https://www.tiktok.com/@user/video/abc","https://tiktok.com/tag/foryou",
            "file:///C:/video","javascript:alert(1)","data:text/html,hello","https://127.0.0.1/",
            "https://www.youtube.com\\evil.test/watch?v=ABC123-_abc","https://youtu.be/ABC123-_abc\nmore",
            "https://www.google.com/search?q=abc"}){
            check(BrowserVideos.parse(raw)==null,"should reject "+raw);
        }
        var services=BrowserVideos.Service.values();
        check(services.length==3,"only three destinations");
        String[] feeds={"https://www.youtube.com/shorts/","https://www.instagram.com/reels/","https://www.tiktok.com/foryou"};
        for(int i=0;i<services.length;i++){
            check(services[i].feed().uri.toString().equals(feeds[i]),"feed "+i);
            check(BrowserVideos.serviceAt(.5,.32+.24*i)==services[i],"card "+i);
            check(BrowserVideos.serviceAt(.5,.45+.24*i)==null,"gap "+i);
        }
        check(BrowserVideos.serviceAt(.02,.3)==null&&BrowserVideos.serviceAt(.5,.15)==null,"outside");
        String data=BrowserVideos.LOCAL;
        check(data.startsWith("data:text/html;charset=utf-8;base64,"),"local page only");
        String html=new String(Base64.getDecoder().decode(data.substring(data.indexOf(',')+1)),StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
        check(html.contains("default-src 'none'")&&html.contains("form-action 'none'")&&html.contains("connect-src 'none'"),"deny network");
        for(String token:new String[]{"<script","<iframe","<video","<audio","<form","href=","src=","url(","https:","http:","javascript:","@import"}){
            check(!html.contains(token),"forbidden external element "+token);
        }
        if(args.length>0&&args[0].equals("api"))signatures();
        else {
            check(Browser.missing(),"MCEF gate without mod");
            Browser.open(); Browser.tick(); Browser.close(); Browser.close();
            check(Browser.MOD_PAGE.equals("https://modrinth.com/mod/mcef-modern/version/NfheQM6w"),"official Fabric 1.21.11 link");
        }
        System.out.println("PASS "+assertions+" video allowlist, local page, "+(args.length>0?"MCEF binary API":"missing MCEF gate"));
    }
}