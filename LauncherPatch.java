import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;
/** Preserve the donor's page lifecycle and release gesture. Animate the same app
 * surface into/out of the icon instead of zooming to an unrelated fixed point. */
final class LauncherPatch {
    static int hits;
    static void edit(ClassNode owner,MethodNode m){
        if(!owner.name.equals("dev/pocket/PhoneScreen")||!m.name.equals("method_25394"))return;
        var code=m.instructions;
        boolean entry=false;
        for(var i:code.toArray()){
            if(!(i instanceof MethodInsnNode n))continue;
            if(n.name.equals("dragProgress")){
                var list=new InsnList();
                list.add(new VarInsnNode(ALOAD,0));
                list.add(new MethodInsnNode(INVOKESTATIC,"dev/pocket/GlassHome","transition","(FLdev/pocket/PhoneScreen;)F",false));
                code.insert(i,list);hits++;entry=true;
            }else if(entry&&n.name.equals("method_51448")){
                var first=i;
                var after=first;
                boolean hasZoom=false;
                while(after.getOpcode()!=POP){
                    if(after instanceof MethodInsnNode method&&method.name.equals("scale"))hasZoom=true;
                    after=after.getNext();
                }
                if(!hasZoom)throw new IllegalStateException("Unexpected animation body");
                var list=new InsnList();
                list.add(new VarInsnNode(FLOAD,9));list.add(new VarInsnNode(ALOAD,0));
                list.add(new MethodInsnNode(INVOKESTATIC,"dev/pocket/GlassHome","transform","(Lnet/minecraft/class_332;FLdev/pocket/PhoneScreen;)V",false));
                code.insertBefore(first,list);
                while(first!=after){var next=first.getNext();code.remove(first);first=next;}
                code.remove(after);hits++;break;
            }
        }
    }
}