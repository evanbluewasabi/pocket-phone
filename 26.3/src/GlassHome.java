package dev.pocket;

import java.time.LocalDateTime;
import java.nio.file.Path;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import static dev.pocket.PhoneScreen.*;
import static dev.pocket.Suite.*;

/** Gesture arbitration for the portrait launcher only. A down never starts an app. */
final class GlassHome {
    static final int NONE=-1;
    static final float GAP=114;
    private static PhoneScreen host;
    static HomeLayout model;
    private static Path file;
    static boolean locked,editing,custom;
    static int page;
    private static int held=-1, origin, pointer=-1, edge, app=-1;
    private static float x0,y0,x,y,furthest,shift,shiftStart,travel,travelFrom;
    private static float aimX=62,aimY=70;
    private static long raisedAt,downAt,edgeAt,slideAt,settleAt,openAt,editAt;
    private static boolean consumed,dragging,unlocking,paging;
    static long now(){return System.nanoTime();}
    static float ms(long start){return Math.max(0,(now()-start)*.000001f);}
    static float clamp(float p){return Math.clamp(p,0f,1f);}
    static float ease(float p){p=clamp(p);return 1-(1-p)*(1-p)*(1-p)*(1+3*p);}
    static float spring(float p){return p>=1?1:(float)(1-Math.exp(-6.3*p)*(Math.cos(5.3*p)+1.12*Math.sin(5.3*p)));}
    static void bind(PhoneScreen s){
        if(host==s)return;
        host=s;file=folder().resolve("home-layout.properties");
        model=new HomeLayout(names);model.read(file);
        locked=s.page==0&&!Dialer.busy();
        editing=custom=consumed=unlocking=paging=dragging=false;
        edge=page=0;pointer=held=app=-1;
        shift=travel=0;downAt=slideAt=settleAt=openAt=0;
        raisedAt=now();
    }
    static void frame(PhoneScreen s){
        bind(s);
        if(s.page!=0){
            if(locked||custom){locked=custom=unlocking=false;travel=0;}
            if(editing)editing=false;
            if(downAt!=0)cancel(s);
        }
        if(!interactive(s))cancel(s);
    }
    static void close(){host=null;model=null;downAt=openAt=0;WakeArt.close();}
    static void cancel(PhoneScreen s){
        if(s!=host||downAt==0)return;
        downAt=0;held=pointer=-1;dragging=paging=consumed=false;edge=0;
        if(locked&&!unlocking){travelFrom=travel;settleAt=now();}
        if(page>=model.count())page=model.count()-1;
        slideAt=now();shiftStart=shift;
    }
    static int xAt(int slot){return 26+36*(slot%3);}
    static int yAt(int slot){return 49+38*(slot/3);}
    static int slotAt(float x,float y){return x>=8&&x<116&&y>=39&&y<149?(int)((y-35)/38)*3+(int)((x-8)/36):-1;}
    static int dockAt(float x,float y){return x>=8&&x<116&&y>=163&&y<202?model.grid+(int)((x-8)/36):-1;}
    private static void persist(){model.write(file);}
    private static void unlock(){
        settleAt=now();travelFrom=travel;unlocking=true;custom=false;
        if(model.quiet){locked=unlocking=false;travel=0;settleAt=0;}
    }
    static boolean press(PhoneScreen s,float px,float py){
        if(!interactive(s)||s.page!=0)return false;
        bind(s);step();
        if(unlocking||px<4||px>=120||py<4||py>=218)return true;
        if(downAt!=0)cancel(s);
        downAt=now();x=x0=px;y=y0=py;furthest=0;
        edge=0;consumed=dragging=paging=false;
        origin=page;held=pointer=-1;
        if(locked){settleAt=0;travel=0;return true;}
        pointer=slotAt(x,y);
        if(editing&&pointer>=0&&model.at(page,pointer)>=0)held=pointer;
        return true;
    }
    private static void step(){
        if(settleAt!=0){
            float t=ms(settleAt)/(unlocking?345:230);
            travel=travelFrom+((unlocking?1:0)-travelFrom)*ease(t);
            if(t>=1){
                settleAt=0;
                if(unlocking){locked=unlocking=false;travel=0;}
            }
        }
        if(slideAt!=0){
            float p=model.quiet?1:ms(slideAt)/310;
            shift=shiftStart*(1-spring(p));
            if(p>=1){slideAt=0;shift=0;}
        }
        if(downAt==0||consumed)return;
        if(!custom&&!editing&&furthest<4&&ms(downAt)>450){
            if(locked)custom=true;
            else{
                editing=true;editAt=now();
                if(pointer>=0&&model.at(page,pointer)>=0)held=pointer;
            }
            consumed=held<0;travel=0;
        }
        if(held>=0&&dragging&&edge!=0&&ms(edgeAt)>=385){
            go(page+edge,true);edge=0;
        }
    }
    private static void go(int target,boolean extend){
        int last=model.count()-1;
        if(extend&&model.count()<model.grid)last++;
        target=Math.clamp(target,0,last);
        shiftStart=shift+=(target-page)*GAP;page=target;slideAt=now();
        if(model.quiet){shift=0;slideAt=0;}
    }
    static boolean drag(PhoneScreen s,float px,float py){
        if(s!=host||downAt==0)return false;
        if(!interactive(s)||s.page!=0){cancel(s);return true;}
        step();x=px;y=py;
        float dx=x-x0,dy=y-y0;
        furthest=Math.max(furthest,Math.max(Math.abs(dx),Math.abs(dy)));
        if(consumed||custom)return true;
        if(locked){
            if(Math.abs(dy)>Math.abs(dx))travel=clamp(-dy/112)*.84f;
        }else if(held>=0){
            dragging=dragging||furthest>3;
            int next=x<=13?-1:x>=111?1:0;
            if(next!=edge){edgeAt=now();edge=next;}
        }else if(Math.abs(dx)>5&&Math.abs(dx)>Math.abs(dy)*1.15f){
            slideAt=0;paging=true;
            shift=Math.clamp(dx,-GAP,GAP);
            if(page==0&&dx>0||page==model.count()-1&&dx<0)shift*=.19f;
        }
        return true;
    }
    static boolean release(PhoneScreen s,float px,float py){
        if(s!=host||downAt==0)return false;
        drag(s,px,py);
        if(downAt==0)return true;
        float speed=ms(downAt);downAt=0;
        boolean tap=furthest<5;
        if(consumed){consumed=false;return true;}
        if(custom){
            if(tap){
                if(y<104||y>=179)custom=false;
                else if(y<129&&x>=16&&x<=108)model.color=Math.clamp((int)((x-14)/19),0,4);
                else if(y<153){if(x<62)model.thin=!model.thin;else model.twelve=!model.twelve;}
                else if(x<62)model.paper=(model.paper+1)%3;
                else model.quiet=!model.quiet;
                persist();
            }
            return true;
        }
        if(locked){
            float d=y0-y;
            if(d>Math.abs(x-x0)*1.1f&&(d>=32||d>=18&&speed<175))unlock();
            else{settleAt=now();travelFrom=travel;}
            return true;
        }
        if(editing&&held>=0){
            if(dragging){
                int id=model.at(origin,held);
                int hit=slotAt(x,y);
                
                if(edge!=0){
                    if(page==origin)go(page+edge,true);
                    if(page!=origin)hit=slotAt(edge>0?26:98,Math.clamp(y,39f,148f));
                    else hit=-1;
                }
                if(hit>=0){
                    model.move(origin,held,page,hit);page=Math.max(0,model.pageFor(id));persist();
                }else if(page>=model.count())go(origin,false);
            }
            held=-1;edge=0;dragging=false;return true;
        }
        if(paging){
            boolean flip=Math.abs(x-x0)>30||Math.abs(x-x0)>13&&speed<180;
            go(page+(flip?(x<x0?1:-1):0),false);paging=false;return true;
        }
        if(!tap)return true;
        if(editing){
            if(y<35&&x<45){model.reset();page=0;shift=0;slideAt=0;persist();}
            else if(y<35||y>=161){editing=false;persist();}
            return true;
        }
        if(model.count()>1&&y>=149&&y<163){
            int z=Math.round((x-62)/10f+(model.count()-1)*.5f);
            if(z>=0&&z<model.count())go(z,false);
            return true;
        }
        int id=pointer>=0?model.at(page,pointer):dockAt(x0,y0);
        if(id>=0){
            aimX=xAt(pointer>=0?pointer:id-model.grid);
            aimY=pointer>=0?yAt(pointer):180;
            launch(s,id);
            if(s.page!=0){app=s.page;openAt=now();}
        }
        return true;
    }
    static boolean key(PhoneScreen s,int key){
        if(s!=host||s.page!=0)return false;
        if(key==256&&(custom||editing)){custom=editing=false;cancel(s);persist();return true;}
        if(locked&&!custom&&(key==265||key==257)){unlock();return true;}
        if(!locked&&downAt==0&&(key==262||key==263)){go(page+(key==262?1:-1),false);return true;}
        return false;
    }
    // Feed the same transform in both directions. The original swipe-home drag
    // tracks the pointer; the reverse transform opens from the actual app icon.
    static float transition(float actual,PhoneScreen s){
        if(host!=s||s.page==0){openAt=0;return actual;}
        if(actual>0){openAt=0;return model.quiet?.001f:actual;}
        if(model.quiet||s.page!=app||openAt==0||ms(openAt)>255){openAt=0;return 0;}
        return 1-ease(ms(openAt)/255);
    }
    static void transform(GuiGraphicsExtractor g,float t,PhoneScreen s){
        float ax=app==s.page?aimX:62, ay=app==s.page?aimY:53;
        g.pose().pushMatrix().translate(62+(ax-62)*t,111+(ay-111)*t)
            .scale(1-.81f*t).translate(-62,-111);
    }
    private static void pill(GuiGraphicsExtractor g,PhoneScreen s,String label,int cx,int top,int width,boolean active){
        round(g,cx-width/2,top,width,16,8,active?0xffe9f7ff:0xe52c334b);
        text(s,g,label,cx,top+5,.72f,active?0xff1c2542:-1);
    }
    private static void customize(PhoneScreen s,GuiGraphicsExtractor g){
        round(g,8,101,108,102,12,0xf0131525);
        round(g,53,104,18,2,1,0x764a5974);
        for(int i=0;i<5;i++){
            int x=24+i*19;
            if(model.color==i){dot(g,x,117,8,-1);dot(g,x,117,7,0xff121728);}
            dot(g,x,117,5,WakeArt.TINT[i]);
        }
        pill(g,s,model.thin?"Light":"Bold",37,131,47,model.thin);
        pill(g,s,model.twelve?"12 hour":"24 hour",87,131,47,model.twelve);
        pill(g,s,new String[]{"Original","Rose","Tide"}[model.paper],37,155,47,model.paper!=0);
        pill(g,s,model.quiet?"Reduced":"Motion",87,155,47,model.quiet);
        pill(g,s,model.saved?"Done":"Not saved",62,179,96,true);
    }
    static void paint(PhoneScreen s,GuiGraphicsExtractor g,int mx,int my,LocalDateTime time){
        bind(s);step();

        float move=clamp(travel),drop=clamp(1-move*1.24f);
        WakeArt.wallpaper(s,g,model,locked?drop:0);
        if(!locked||travel>.15f)icons(s,g,mx,my,time,locked?clamp((travel-.15f)/.85f):1);
        if(!locked)return;
        if(drop>0){
            float sc=1-.5f*move;
            g.pose().pushMatrix().translate(62,44-30*move).scale(sc).translate(-62,-44);
            try{
                if(move<.24f)WakeArt.mark(g,model.quiet?1:clamp(ms(raisedAt)/1060),WakeArt.TINT[model.color]);
                if(move<.58f)WakeArt.paint(s,g,time,model,1-ease((move-.12f)/.46f));
            }finally{g.pose().popMatrix();}
            if(custom){customize(s,g);return;}
            if(move<.34f){
                if(Locator.on)text(s,g,"Location sharing on",62,159,.68f,0xff70ffd0);
                int py=182-(int)(move*80);
                int bump=model.quiet?0:(int)(1.9*Math.sin(ms(raisedAt)*.005));
                int a=WakeArt.alpha(0xffffff,1-move*3);
                for(int k=-4;k<=4;k++)rect(g,62+k,py+bump+Math.abs(k),1,1,a);
                text(s,g,"Swipe up to unlock",62,py+9,.78f,a);
                if(move==0)text(s,g,"Hold to customize",62,201,.56f,0xc3ffffff);
            }
        }
    }
    private static void icons(PhoneScreen s,GuiGraphicsExtractor g,int mx,int my,LocalDateTime time,float reveal){
        if(!locked){
            if(editing){
                pill(g,s,"Reset",27,20,35,false);pill(g,s,"Done",97,20,34,true);
                text(s,g,"Move",62,25,.7f,-1);
            }else text(s,g,!model.saved?"Layout not saved":Locator.on?"Sharing":Apps.TIME.format(time),62,25,.73f,Locator.on?0xff69ffd0:-1);
        }
        int lift=(int)((1-reveal)*11);
        round(g,7,163+lift,110,40,11,WakeArt.alpha(0xb9d6fa,reveal*.34f));
        round(g,8,164+lift,108,38,10,WakeArt.alpha(0x232a41,reveal*.50f));
        rect(g,17,163+lift,90,1,WakeArt.alpha(0xe5edff,reveal*.26f));
        for(int i=0;i<3;i++){
            int a=model.grid+i;
            drawIcon(s,g,a,xAt(i),178+lift,mx,my,reveal,false);
        }
        for(int j=Math.max(page-1,0);j<=Math.min(page+1,model.count()-1);j++){
            for(int slot=0;slot<9;slot++){
                int id=model.at(j,slot);
                if(id<0||(dragging&&j==origin&&slot==held))continue;
                float x=xAt(slot)+shift+(j-page)*GAP;
                float lag=.155f*(2-slot/3);
                float pop=spring(clamp((reveal-lag)/(1-lag)));
                float yy=yAt(slot)+(1-pop)*5;
                drawIcon(s,g,id,x,yy,mx,my,pop,true);
            }
        }
        if(dragging){
            int drop=slotAt(x,y);
            if(drop>=0)round(g,xAt(drop)-14,yAt(drop)-14,28,28,8,0x774de9ee);
            int id=model.at(origin,held);
            float rx=Math.clamp(x,21,103),ry=Math.clamp(y,38,144);
            drawIcon(s,g,id,rx,ry,-50,-50,1.1f,false);
        }
        if(editing&&page==model.count())text(s,g,"Drop an app here",62,76,.8f,-1);
        if(editing&&!dragging)text(s,g,"Drag to edge for new page",62,150,.60f,-1);
        else if(model.count()>1||editing){
            int n=model.count()+(editing&&model.count()<model.grid?1:0);
            int start=62-(n-1)*5;
            for(int j=0;j<n;j++)dot(g,start+j*10,155,2,0x9fc8d0e1);
            dot(g,Math.round(start+10*(page-shift/GAP)),155,2,-1);
        }
    }
    static void drawIcon(PhoneScreen s,GuiGraphicsExtractor g,int id,float cx,float cy,int mx,int my,float pop,boolean grid){
        if(id<0||pop<.025f)return;
        float room=Math.min(cx-5,119-cx);
        if(room<=1)return;
        boolean hover=Math.abs(mx-cx)<16&&my>=cy-14&&my<cy+22;
        boolean pressed=hover&&downAt!=0&&furthest<5&&!editing;
        float scale=Math.min(room/16.9f,pop*(pressed?.89f:1));
        float angle=grid&&editing&&!model.quiet?(float)Math.sin(ms(editAt)*.021+id*2)*.042f:0;
        g.pose().pushMatrix().translate(cx,cy).rotate(angle).scale(scale);
        try{Suite.icon(s,g,id,0,0,hover&&!dragging);}
        finally{g.pose().popMatrix();}
    }
}
