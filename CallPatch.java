import org.objectweb.asm.tree.*;
import static org.objectweb.asm.Opcodes.*;

/** Isolated donor hooks for call-only behavior. */
final class CallPatch {
    static final String p="dev/pocket/", S="Ldev/pocket/PhoneScreen;", G="Lnet/minecraft/class_332;", M="Lorg/joml/Matrix3x2f;";
    static MethodInsnNode call(String target,String name,String sig){
        return new MethodInsnNode(INVOKESTATIC,p+target,name,sig,false);
    }
    static int hits;
    static void edit(ClassNode c,MethodNode m){
        var code=m.instructions;
        if(c.name.equals(p+"PocketClient")){
            if(m.name.equals("onInitializeClient")){
                code.insert(call("FaceCall","init","()V"));hits++;
            }
            for(var i:code.toArray())if(i instanceof FieldInsnNode f&&f.getOpcode()==PUTSTATIC&&
                f.owner.equals(c.name)&&f.name.equals("active")){
                var list=new InsnList();
                list.add(new InsnNode(DUP));list.add(call("FaceCall","active","("+S+")V"));
                code.insertBefore(i,list);hits++;
            }
        }
        if(c.name.equals(p+"Dialer")){
            if(m.name.equals("reset")){code.insert(call("CallDefaults","clear","()V"));hits++;}
            if(m.name.equals("tick"))for(var i:code.toArray())if(i instanceof MethodInsnNode n){
                if(n.owner.equals(p+"CameraFeed")&&n.name.equals("update")){
                    n.owner=p+"CallDefaults";n.name="ready";hits++;
                }else if(n.owner.equals(p+"PocketClient")&&n.name.equals("askVideo")){
                    n.owner=p+"CallDefaults";n.name="legacyPrompt";hits++;
                }
            }
        }
        if(c.name.equals(p+"Sound")&&m.name.startsWith("lambda$capture$")&&m.desc.startsWith("(J")){
            for(var n:code.toArray()){
                if(n instanceof MethodInsnNode k&&k.owner.equals("java/lang/Runnable")&&k.name.equals("run")
                   &&k.getPrevious() instanceof FieldInsnNode f&&f.name.equals("error")){
                    code.remove(f);
                    code.insertBefore(k,new VarInsnNode(LLOAD,1));
                    code.set(k,call("CallDefaults","micUnavailable","(Ldev/pocket/Sound;J)V"));hits++;
                }
            }
        }
        if(c.name.equals(p+"Cloud")){
            var list=new InsnList();
            list.add(new VarInsnNode(ALOAD,0));list.add(new VarInsnNode(ALOAD,1));
            if(m.name.equals("command")){
                list.add(call("CallDefaults","request","(Ldev/pocket/Cloud;Ljava/lang/String;)V"));
                code.insert(list);hits++;
            }
            if(m.name.equals("exchange"))for(var i:code.toArray())if(i instanceof VarInsnNode v&&v.getOpcode()==ASTORE&&v.var==4){
                list.add(new VarInsnNode(ALOAD,4));
                list.add(call("CallDefaults","response","(Ldev/pocket/Cloud;Ljava/lang/String;Lcom/google/gson/JsonObject;)V"));
                code.insert(i,list);hits++;break;
            }
        }
        if(c.name.equals(p+"PhoneScreen")&&m.name.equals("method_25394")){
            var start=new InsnList();var regular=new LabelNode();
            start.add(new VarInsnNode(ALOAD,0));
            start.add(call("FaceCall","show","("+S+")Z"));
            start.add(new JumpInsnNode(IFEQ,regular));
            start.add(new VarInsnNode(ALOAD,0));start.add(new VarInsnNode(ALOAD,1));
            for(String matrix:new String[]{"pose","inverse"}){
                start.add(new VarInsnNode(ALOAD,0));start.add(new FieldInsnNode(GETFIELD,c.name,matrix,M));
            }
            start.add(new VarInsnNode(ALOAD,0));
            start.add(new MethodInsnNode(INVOKEVIRTUAL,c.name,"dragProgress","()F",false));
            start.add(call("FaceCall","paint","("+S+G+M+M+"F)V"));
            start.add(new InsnNode(RETURN));
            start.add(regular);start.add(new FrameNode(F_SAME,0,null,0,null));
            code.insert(start);hits++;
        }
    }
}