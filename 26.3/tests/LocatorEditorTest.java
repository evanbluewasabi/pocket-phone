package dev.pocket;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.*;
import java.util.*;

public class LocatorEditorTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static long seed(String who)throws Exception{
    var value=Locator.class.getDeclaredMethod("seed",String.class);
    value.setAccessible(true);
    return (Long)value.invoke(null,who);
 }
 public static void main(String[] args)throws Exception {
    net.minecraft.SharedConstants.tryDetectVersion();
    net.minecraft.server.Bootstrap.bootStrap();
    Locator.tap(94,29);
    for(char c:"-12345".toCharArray())check(Locator.typed(new CharacterEvent(c)));
    check(Locator.key(new KeyEvent(InputConstants.KEY_BACKSPACE,0,0)));
    Locator.tap(85,129);
    check(!Locator.typed(new CharacterEvent(65)));
    check(seed("")==-1234L&&seed("Atlas")==-1234L&&!Locator.on);
    Locator.pins=List.of(new Locator.Pin("Atlas",123,65,-888,"minecraft:overworld",Long.MAX_VALUE));
    Locator.tap(105,152);
    check(Locator.focus.equals("Atlas"));
    Locator.tap(94,29);
    Locator.insert("9223372036854775808");
    Locator.tap(85,129);
    check(seed("Atlas")==-1234L);
    check(Locator.key(new KeyEvent(InputConstants.KEY_A,0,InputConstants.MOD_CONTROL)));
    Locator.insert("12345");
    check(Locator.key(new KeyEvent(InputConstants.KEY_RETURN,0,0)));
    check(seed("")==-1234L&&seed("Atlas")==12345L&&!Locator.on);
    Locator.tap(94,29);
    Locator.insert("6789");
    check(Locator.key(new KeyEvent(InputConstants.KEY_ESCAPE,0,0)));
    check(seed("Atlas")==12345L);
    Locator.tap(94,29);Locator.tap(60,150);
    check(seed("Atlas")==-1234L);
    Locator.tap(15,152);
    check(Locator.focus.equals(""));
    Locator.stop();
    check(Locator.pins.isEmpty()&&Locator.focus.equals("")&&!Locator.on&&seed("")==-1234L);
    System.out.println("Local seed editor, invalid input, overrides, key controls & sharing stop passed");
 }
}
