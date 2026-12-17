package dev.pocket;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Slots contain stable app IDs; the fixed three-item dock is never paged. */
final class HomeLayout {
    static final int CAP=9;
    final String[] catalog;
    final int grid;
    final ArrayList<int[]> pages=new ArrayList<>();
    int color, paper;
    boolean thin, twelve, quiet;
    boolean saved=true;
    HomeLayout(String[] names) {
        this.catalog=names;
        grid=names.length-3;
        reset();
    }
    int[] blank(){var a=new int[CAP]; Arrays.fill(a,-1);return a;}
    int count(){return pages.size();}
    int at(int page,int slot){return page>=0&&page<count()&&slot>=0&&slot<CAP?pages.get(page)[slot]:-1;}
    int pageFor(int id){
        for(int i=0;i<count();i++)for(int a:pages.get(i))if(a==id)return i;
        return -1;
    }
    void add(int id){
        for(var p:pages)for(int i=0;i<CAP;i++)if(p[i]<0){p[i]=id;return;}
        var next=blank();next[0]=id;pages.add(next);
    }
    void reset(){pages.clear();for(int id=0;id<grid;id++)add(id);}
    void move(int page,int slot,int to,int dest){
        int id=at(page,slot);
        if(id<0||dest<0||dest>=CAP||to<0||to>count()||to>=grid)return;
        if(to==count())pages.add(blank());
        pages.get(page)[slot]=at(to,dest);
        pages.get(to)[dest]=id;
        pages.removeIf(p->{for(int a:p)if(a>=0)return false;return true;});
    }
    private static int choose(Properties p,String key,int limit){
        try{return Math.floorMod(Integer.parseInt(p.getProperty(key,"0")),limit);}
        catch(NumberFormatException bad){return 0;}
    }
    void read(Path file){
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))return;
        var p=new Properties();
        try{
            if(Files.size(file)>32768L)return;
            try(var in=Files.newInputStream(file)){p.load(in);}
        }catch(IOException|IllegalArgumentException invalid){return;}
        color=choose(p,"tint",5); paper=choose(p,"wall",3);
        thin=Boolean.parseBoolean(p.getProperty("thin"));
        twelve=Boolean.parseBoolean(p.getProperty("twelve"));
        quiet=Boolean.parseBoolean(p.getProperty("reducedMotion"));
        pages.clear();
        var seen=new BitSet(grid);
        var labels=Arrays.asList(catalog);
        for(int i=0;i<grid;i++){
            String row=p.getProperty("page."+i);
            if(row==null)break;
            var fields=row.split(",",-1);
            var page=blank();
            boolean any=false;
            for(int j=0;j<Math.min(CAP,fields.length);j++){
                int id=labels.indexOf(fields[j]);
                if(id>=0&&id<grid&&!seen.get(id)){
                    seen.set(id);page[j]=id;any=true;
                }
            }
            if(any)pages.add(page);
        }
        for(int i=0;i<grid;i++)if(!seen.get(i))add(i);
    }
    void write(Path file){
        var p=new Properties();
        for(int i=0;i<count();i++){
            var row=new StringJoiner(",");
            for(int id:pages.get(i))row.add(id<0?"":catalog[id]);
            p.setProperty("page."+i,row.toString());
        }
        p.setProperty("tint",Integer.toString(color));
        p.setProperty("wall",Integer.toString(paper));
        p.setProperty("thin",Boolean.toString(thin));
        p.setProperty("twelve",Boolean.toString(twelve));
        p.setProperty("reducedMotion",Boolean.toString(quiet));
        Path temp=null;saved=false;
        try{
            Files.createDirectories(file.getParent());
            temp=Files.createTempFile(file.getParent(),"home-",".tmp");
            try(var out=Files.newOutputStream(temp)){p.store(out,"Pocket Phone | Lock and Home");}
            try{Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException unsupported){Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);}
            saved=true;
        }catch(IOException|SecurityException fail){
            System.err.println("[PocketPhone] Layout save failed; using this session's layout.");
        }finally{if(temp!=null&&!saved)try{Files.deleteIfExists(temp);}catch(IOException ignored){}}
    }
}
