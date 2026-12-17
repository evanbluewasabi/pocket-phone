package dev.pocket;
import java.nio.file.*;
import java.util.*;
public final class HomeLayoutTest {
    static void require(boolean b){if(!b)throw new AssertionError();}
    static void exact(HomeLayout a){
        var seen=new BitSet();
        for(int[] p:a.pages){
            boolean any=false;
            for(int id:p)if(id>=0){require(id<a.grid&&!seen.get(id));seen.set(id);any=true;}
            require(any);
        }
        require(seen.cardinality()==a.grid);
    }
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory(Path.of("."),"home-test-");
        Path file=dir.resolve("layout.properties");
        var names=new String[26];Arrays.setAll(names,i->"App "+i);
        HomeLayout a=new HomeLayout(names);
        require(a.count()==3&&a.at(2,4)==22&&a.at(2,5)<0);
        a.color=4;a.thin=true;a.quiet=true;a.twelve=true;a.paper=2;
        a.move(1,0,3,6);require(a.count()==4&&a.at(3,6)==9);
        a.write(file);require(a.saved);
        HomeLayout b=new HomeLayout(names);b.read(file);
        require(b.count()==4&&b.at(3,6)==9&&b.quiet&&b.thin&&b.twelve&&b.paper==2&&b.color==4);
        b.move(3,6,1,0);require(b.count()==3);exact(b);
        var rand=new Random(2018);
        for(int i=0;i<2500;i++){
            b.move(rand.nextInt(b.count()),rand.nextInt(9),rand.nextInt(b.count()+1),rand.nextInt(9));exact(b);
        }
        b.write(file);
        var expanded=new String[29];Arrays.setAll(expanded,i->"App "+i);
        var next=new HomeLayout(expanded);next.read(file);exact(next);
        Files.writeString(file,"page.0=App 5,App 5,bad,App 22\ntint=oops\nwall=-10\n");
        b.read(file);exact(b);require(b.at(0,0)==5&&b.at(0,3)==22);
        b.reset();require(b.count()==3&&b.at(0,0)==0);
        Files.delete(file);Files.delete(dir);
        System.out.println("PASS Home: 23 app overflow, +3 upgrade, 2500 randomized swaps and page drags, no duplicate/lost apps, restore custom look and reset");
    }
}