package dev.pocket;

import java.net.URI;
import java.util.Base64;
import java.util.Locale;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Closed destination set. Never launch the clipboard string, even for a known host. */
final class BrowserVideos {
    private BrowserVideos() {}
    enum Service {
        YOUTUBE("YouTube","www.youtube.com","/shorts/"),
        INSTAGRAM("Instagram","www.instagram.com","/reels/"),
        TIKTOK("TikTok","www.tiktok.com","/foryou");
        final String label,host,feed;
        Service(String label,String host,String feed){this.label=label;this.host=host;this.feed=feed;}
        Destination feed(){return new Destination(this,feed);}
    }

    static final class Destination {
        final Service service;
        final URI uri;
        private Destination(Service service,String path){
            this.service=service;
            this.uri=URI.create("https://"+service.host+path);
        }
    }

    static Destination parse(String raw){
        if(raw==null||raw.length()>2048)return null;
        try{
            String s=raw.strip();
            if(!s.matches("[!-~]+")||s.indexOf('\\')>=0)return null;
            URI uri=URI.create(s);
            if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||
                uri.getRawUserInfo()!=null||uri.getPort()!=-1||!uri.getHost().equalsIgnoreCase(uri.getRawAuthority()))return null;
            String host=uri.getHost().toLowerCase(Locale.ROOT);
            String path=uri.getRawPath();
            if(path.endsWith("/"))path=path.substring(0,path.length()-1);
            // Build a new HTTPS URI from a video identifier only. Never retain
            // redirect parameters, arbitrary paths, fragments or tracking data.
            return switch(host){
                case "www.youtube.com","youtube.com","m.youtube.com" -> {
                    if(path.equals("/watch")&&uri.getRawQuery()!=null){
                        String id=null;
                        for(String pair:uri.getRawQuery().split("&")){
                            if(pair.startsWith("v=")){
                                if(id!=null)yield null;
                                id=pair.substring(2);
                            }
                        }
                        yield youtube(id);
                    }
                    if(path.matches("/shorts/[a-zA-Z0-9_-]{11}"))yield new Destination(Service.YOUTUBE,path);
                    yield null;
                }
                case "youtu.be" -> path.matches("/[a-zA-Z0-9_-]{11}")?youtube(path.substring(1)):null;
                case "instagram.com","www.instagram.com" -> path.matches("/reels?/[a-zA-Z0-9_-]{5,32}")?
                    new Destination(Service.INSTAGRAM,"/reel/"+path.substring(path.lastIndexOf('/')+1)+"/"):null;
                case "www.tiktok.com","tiktok.com","m.tiktok.com" -> path.matches("/@[A-Za-z0-9_][A-Za-z0-9._]{0,23}/video/[0-9]{15,22}")?
                    new Destination(Service.TIKTOK,path):null;
                default -> null;
            };
        }catch(IllegalArgumentException invalid){return null;}
    }
    private static Destination youtube(String id){
        return id!=null&&id.matches("[a-zA-Z0-9_-]{11}")?new Destination(Service.YOUTUBE,"/watch?v="+id):null;
    }

    // Phone-local static page only. MCEF Modern 0.3.3 disables web security
    // and its JCEF revision d3de827 disables the native sandbox. No third-party
    // markup, video, script, frame, URL, text or credentials reach the renderer.
    static final String HTML="""
        <!doctype html><html lang="en"><head><meta charset="utf-8">
        <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'; object-src 'none'; frame-src 'none'; connect-src 'none'">
        <meta name="referrer" content="no-referrer">
        <style>
        *{box-sizing:border-box}body{margin:0;overflow:hidden;user-select:none;
            color:#f6f9ff;background:#101727;font:5vw/1.23 'Segoe UI',Arial,sans-serif}
        header{height:23vh;padding:3vw 6vw 0;background:radial-gradient(ellipse at 80% 15%,#1d3358,transparent 70%)}
        h1{margin:0;font-size:9.5vw;letter-spacing:-.4vw;line-height:1.15}
        p{color:#c0ccdf;font-size:4.4vw;margin:1.5vw 0}
        section{display:flex;align-items:center;height:21vh;margin:0 4vw 3vh;border-radius:5vw;
            border:.3vw solid #ffffff30;padding:0 4vw;gap:3.5vw}
        section:hover{filter:brightness(1.18);border-color:#ffffffa6}
        strong{font-weight:650;font-size:6.3vw;letter-spacing:-.17vw}
        small{display:block;margin-top:.8vw;font-size:4.25vw;color:#ffffffdb}
        i{font-size:7vw;margin-left:auto;font-style:normal}
        b{display:grid;place-items:center;width:15vw;height:15vw;border-radius:4.5vw;
            background:#ffffff20;border:.3vw solid #ffffff33}
        b:before{content:'';display:block;background:white;
            clip-path:polygon(15% 5%,100% 50%,15% 95%);width:7vw;height:8vw}
        .youtube{background:linear-gradient(115deg,#981b34,#db323a)}
        .instagram{background:radial-gradient(circle at 0 120%,#ffa927,transparent 51%),linear-gradient(125deg,#bd346a,#7136bd)}
        .tiktok{background:radial-gradient(circle at 15% 15%,#135762,transparent 55%),linear-gradient(130deg,#152334,#342236)}
        .tiktok b{box-shadow:-.6vw -.6vw #3ee6e9,.6vw .6vw #f54577}
        </style></head><body>
        <header><h1>Videos</h1><p>Pick a feed or paste a video link</p></header>
        <section class="youtube"><b></b><div><strong>YouTube</strong><small>Shorts</small></div><i>&#8599;</i></section>
        <section class="instagram"><b></b><div><strong>Instagram</strong><small>Reels</small></div><i>&#8599;</i></section>
        <section class="tiktok"><b></b><div><strong>TikTok</strong><small>For You</small></div><i>&#8599;</i></section>
        </body></html>
        """;
    static final String LOCAL="data:text/html;charset=utf-8;base64,"+
        Base64.getEncoder().encodeToString(HTML.getBytes(UTF_8));

    // CSS uses viewport units so hit targets stay aligned at every render scale.
    static Service serviceAt(double u,double v){
        if(!(u>=.04&&u<.96))return null;
        for(int i=0;i<3;i++)if(v>=.23+i*.24&&v<.44+i*.24)return Service.values()[i];
        return null;
    }
}
