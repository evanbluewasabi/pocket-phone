package dev.pocket;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import static dev.pocket.Suite.*;
import static dev.pocket.PhoneScreen.*;

final class Arcade {
 static final String[] titles={"Arcade","Prism Garden","Cloud Dash","Orchard Snake","Match Pairs","Sky Kite"};
 static final String[] about={"","Plant shapes. Clear lines.","Fly, dodge and leap.","Eat fruit. Avoid walls.","Find eight pairs.","Glide through gates."};
 static final int[] palette={0xff212d45,0xff35d4ae,0xff7397ff,0xffffaf4e,0xffef6990,0xffa887ff,0xffe7db52,0xff72caef,0xffa4e64d};
 static final Random rng=new Random();
 static final int[] best=new int[6];
 static int game,score;
 static boolean over,paused,started;
 static long last;
 static void menu(){game=0;started=paused=over=false;}
 static void start(int n){
   game=n;score=0;last=System.nanoTime();over=paused=false;started=n==1||n==4;
   if(n==1){Arrays.fill(board,0);deal();}
   if(n==2){lane=1;at=1;jump=0;distance=0;gates.clear();spawn(1.0);}
   if(n==3){snake.clear();snake.addAll(List.of(77,76,75));dx=move=1;timer=0;fruit();}
   if(n==4){List<Integer> a=new ArrayList<>();for(int i=0;i<16;i++)a.add(1+i%8);
     Collections.shuffle(a,rng);for(int i=0;i<16;i++)cards[i]=a.get(i);first=second=-1;turns=0;}
 }
 static void finish(){over=true;best[game]=Math.max(best[game],score);}
 static void tap(PhoneScreen s,int x,int y){
    if(game==0){
       if(y<43||y>=193)return;int n=1+(y-43)/30;
       if(n==5){s.apps.kite.reset();s.page=7;return;}
       start(n);return;
    }
    if(y<39){if(x<45)menu();else if(x>80&&!over){paused=!paused;last=System.nanoTime();}return;}
    if(over){if(row(y,123))start(game);return;}
    if(paused||!started){paused=false;started=true;last=System.nanoTime();return;}
    if(game==1){
      if(y>=155){selected=Math.clamp((x-8)/36,0,2);return;}
      if(x>=10&&x<114&&y>=47&&y<151)place((x-10)/13,(y-47)/13);
    }else if(game==2)control(x<45?263:x>79?262:265);
    else if(game==3)control(y<90?265:y>130?264:x<62?263:262);
    else if(game==4&&x>=10&&x<114&&y>=54&&y<166)pick((x-10)/26+4*((y-54)/28));
 }
 static boolean key(int k){
    if(game==0)return false;
    if(k==256){menu();return true;}
    if(k==80){paused=!paused;last=System.nanoTime();return true;}
    if(k==32||k>=262&&k<=265){
       if(over)start(game);
       else{started=true;paused=false;control(k);}
       return true;
    }
    return false;
 }
 static void control(int k){
    if(game==2){
      if(k==263||k==262)lane=Math.clamp(lane+(k==263?-1:1),0,2);
      else if(jump<=0)jump=.62;
    }
    if(game==3){
       int d=switch(k){case 263->-1;case 262->1;case 264->12;case 265->-12;default->dx;};
       if(d!=-dx)move=d;
    }
 }
 static void draw(PhoneScreen s,GuiGraphicsExtractor g,int x,int y){
    if(game==0){
       page(s,g,"Arcade",true);
       for(int i=1;i<=5;i++){
         int top=43+30*(i-1);
         round(g,9,top,106,27,6,row(y,top)?0xff394e77:0xff202e49);
         rect(g,13,top+6,3,15,palette[i]);
         text(s,g,titles[i],65,top+4,.91f,-1);text(s,g,about[i],65,top+16,.66f,0xffbdd1ed);
       }return;
    }
    long now=System.nanoTime();
    boolean focused=Suite.visible(s);
    if(!focused&&started&&(game==2||game==3))paused=true;
    double dt=Math.min(.07,(now-last)/1e9);last=now;
    if(!paused&&!over&&started&&focused)update(dt);
    round(g,4,4,116,214,6,NIGHT);
    text(s,g,"< Games",27,26,.78f,-1);text(s,g,""+score,62,25,1f,palette[3]);text(s,g,paused?"Go":"Pause",98,26,.78f,-1);
    if(game==1)garden(s,g,x,y);if(game==2)dash(s,g);if(game==3)orchard(s,g);if(game==4)memory(s,g);
    if(over||paused||!started){
      round(g,11,76,102,70,9,0xf5162138);
      text(s,g,over?(game==4||game==3&&snake.size()==144?"You win!":"Game over"):paused?"Paused":titles[game],62,85,.99f,-1);
      text(s,g,over?"Best "+best[game]:about[game],62,103,.71f,palette[1]);
      btn(s,g,over?"Play again":paused?"Resume":"Tap to start",20,123,84,BLUE);
    }
 }
 // A garden of colored polyominoes. Clear entire rows and columns together.
 static final int[][] shapes={{0},{0,1},{0,8},{0,1,2},{0,8,16},{0,1,8,9},{0,1,8},{0,8,9},{0,1,2,9},{0,1,9,10},{0,8,16,17},{0,1,2,3},{0,8,16,24},{1,8,9,10,17}};
 static int[] board=new int[64],hand=new int[3];
 static int selected;
 static void deal(){for(int i=0;i<3;i++)hand[i]=rng.nextInt(shapes.length);selected=0;}
 static boolean fits(int shape,int x,int y){
    if(shape<0||x<0||y<0)return false;
    for(int o:shapes[shape])if(x+o%8>=8||y+o/8>=8||board[8*y+x+o]!=0)return false;
    return true;
 }
 static void place(int x,int y){
    int a=hand[selected];if(!fits(a,x,y))return;
    for(int o:shapes[a])board[8*y+x+o]=1+a%6;
    score+=shapes[a].length;
    int lines=0;BitSet clear=new BitSet();
    for(int i=0;i<8;i++){
       boolean row=true,col=true;
       for(int j=0;j<8;j++){row&=board[8*i+j]!=0;col&=board[8*j+i]!=0;}
       if(row){lines++;clear.set(i*8,i*8+8);}
       if(col){lines++;for(int j=0;j<8;j++)clear.set(j*8+i);}
    }
    clear.stream().forEach(i->board[i]=0);score+=12*lines*lines;
    hand[selected]=-1;selected=0;while(selected<3&&hand[selected]<0)selected++;
    if(selected==3)deal();
    for(int piece:hand)for(int i=0;i<64;i++)if(fits(piece,i%8,i/8))return;
    finish();
 }
 static void garden(PhoneScreen s,GuiGraphicsExtractor g,int x,int y){
    for(int i=0;i<64;i++){
       int l=10+13*(i%8),t=47+13*(i/8);
       round(g,l,t,12,12,2,palette[board[i]]);if(board[i]!=0)rect(g,l+2,t+1,8,1,0x66ffffff);
    }
    for(int i=0;i<3;i++){
       int l=10+36*i;round(g,l,155,32,26,5,i==selected?0xff49678c:palette[0]);
       if(hand[i]>=0)for(int o:shapes[hand[i]])rect(g,l+6+5*(o%8),158+5*(o/8),4,4,palette[1+hand[i]%6]);
    }
    if(x>=10&&y>=47&&y<151&&x<114&&fits(hand[selected],(x-10)/13,(y-47)/13))
       for(int o:shapes[hand[selected]])rect(g,10+13*((x-10)/13+o%8),47+13*((y-47)/13+o/8),12,12,0x99ffffff);
    text(s,g,"Pick a shape, tap grid",62,188,.72f,-1);
 }
 // A solar glider follows three floating light paths above the clouds.
 static class Gate {int lane,kind;double z;Gate(int l,int k,double d){lane=l;kind=k;z=d;}}
 static List<Gate> gates=new ArrayList<>();
 static double at,jump,distance;
 static int lane;
 static void spawn(double z){
    int bad=rng.nextInt(3);gates.add(new Gate(bad,rng.nextBoolean()?1:2,z));
    gates.add(new Gate((bad+1+rng.nextInt(2))%3,0,z));
 }
 static void update(double dt){
    if(game==2){
       at+=Math.clamp(lane-at,-dt*8,dt*8);jump=Math.max(0,jump-dt);
       double step=dt*Math.min(1.05,.46+distance*.008);distance+=step;
       double far=0;
       for(var gate:gates){
          double prev=gate.z;gate.z-=step;far=Math.max(far,gate.z);
          if(prev>.12&&gate.z<=.12){
             if(Math.abs(at-gate.lane)<.51){
               if(gate.kind==0)score+=5;
               else if(gate.kind==2||jump<.1||jump>.55){finish();return;}
             }
             if(gate.kind!=0)score++;
          }
       }
       gates.removeIf(k->k.z<-.12);if(far<.52)spawn(far+.52);
    }else if(game==3){
      timer+=dt;if(timer<Math.max(.085,.21-score*.004))return;timer=0;
      dx=move;int old=snake.getFirst(),next=old+dx;
      if(next<0||next>=144||Math.abs(old%12-next%12)>1){finish();return;}
      if(next!=food)snake.removeLast();
      if(snake.contains(next)){finish();return;}
      snake.addFirst(next);if(next==food){score++;if(snake.size()==144)finish();else fruit();}
    }else if(game==4&&second>=0&&System.nanoTime()>hide){
       if(cards[first]==cards[second]){cards[first]=cards[second]=0;score+=10;if(Arrays.stream(cards).sum()==0)finish();}
       first=second=-1;
    }
 }
 static void dash(PhoneScreen s,GuiGraphicsExtractor g){
    for(int i=0;i<12;i++)rect(g,9,42+11*i,106,11,0xff38428c+i*0x0e0704);
    dot(g,73,66,16,0xffffd68b);
    for(int i=0;i<7;i++){int x=19+(i*23)%87,y=75+(i*17)%23;round(g,x-9,y,18,6,3,0xffffe0df);}
    for(int i=0;i<81;i++){
      int w=7+i*45/80;rect(g,62-w,93+i,2*w,1,0xff382869);
      for(int l=-1;l<=1;l++)rect(g,62+l*w*2/3,93+i,2,1,0xff7ae6ec);
    }
    for(int i=gates.size()-1;i>=0;i--){
       Gate k=gates.get(i);double a=Math.clamp(1-k.z,0,1);
       int p=62+(k.lane-1)*(int)(5+30*a),y=93+(int)(78*a),r=(int)(2+5*a);
       if(k.kind==0){dot(g,p,y-4,r,0xffffdf65);dot(g,p,y-4,r/2,0xfffff2b1);}
       else{int h=k.kind==1?r:3*r;round(g,p-r,y-h,2*r,h,2,k.kind==1?0xffff966b:0xffd82f6e);rect(g,p-r,y-h,2*r,2,-1);}
    }
    int cx=62+(int)((at-1)*31),cy=160-(int)(26*Math.sin(Math.PI*jump/.62));
    rect(g,cx-2,cy+4,4,7,0xfffb9c55);
    for(int i=0;i<9;i++)rect(g,cx-i,cy-6+i,1+i*2,1,i<5?-1:0xff45ffce);
    text(s,g,"<          Jump          >",62,184,.93f,-1);
 }
 static final LinkedList<Integer> snake=new LinkedList<>();
 static int food,dx,move;static double timer;
 static void fruit(){do{food=rng.nextInt(144);}while(snake.contains(food));}
 static void orchard(PhoneScreen s,GuiGraphicsExtractor g){
    for(int i=0;i<144;i++)rect(g,8+i%12*9,55+i/12*9,9,9,(i%12+i/12)%2==0?0xff143c3b:0xff194340);
    for(int i:snake)round(g,8+i%12*9,55+i/12*9,8,8,2,i==snake.getFirst()?0xffe4ff7a:0xff4dd3a0);
    dot(g,12+food%12*9,59+food/12*9,4,0xffff6b65);
    text(s,g,"Tap edges or arrows",62,181,.8f,-1);
 }
 static int[] cards=new int[16];static int first,second,turns;static long hide;
 static void pick(int i){
    if(first==i||second!=-1||cards[i]==0)return;
    if(first<0)first=i;else{second=i;turns++;hide=System.nanoTime()+650000000L;}
 }
 static void memory(PhoneScreen s,GuiGraphicsExtractor g){
   for(int i=0;i<16;i++){
     int l=10+i%4*26,t=54+i/4*28;boolean up=i==first||i==second;
     round(g,l,t,24,26,4,cards[i]==0?palette[0]:up?palette[cards[i]]:0xff4d599e);
     if(cards[i]!=0)text(s,g,up?""+cards[i]:"?",l+12,t+8,1.1f,up?INK:-1);
   }
   text(s,g,"Turns  "+turns,62,179,.85f,-1);
 }
}
