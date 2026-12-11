package dev.bladetetra.kyouka;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;

/** Exact native commit-site observer. No native instructions removed/reordered, no callbacks replayed. */
public final class NativeBladeCommitBridge {
    private static final String COMBO_ARGUMENTS =
            "Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/resources/ResourceLocation;";

    public static void install(ClassNode node) {
        MethodNode commitMethod = null;
        MethodInsnNode commit = null;
        for (MethodNode method : node.methods) {
            // 1.9.67 shares the commit with motion sync in applyComboSeq.
            if (!isComboCommitMethod(method)) continue;
            for (var instruction : method.instructions) {
                if (instruction instanceof MethodInsnNode call && call.owner.equals(node.name)
                        && call.name.equals("setLastActionTime") && call.desc.equals("(J)V")) {
                    if (commit != null) throw new IllegalStateException("Ambiguous native combo commit site");
                    commit = call;
                    commitMethod = method;
                }
            }
        }
        if (commit == null) throw new IllegalStateException("Missing native combo commit site");

        InsnList observer = new InsnList();
        observer.add(new VarInsnNode(Opcodes.ALOAD, 1));
        observer.add(new VarInsnNode(Opcodes.ALOAD, 0));
        observer.add(new MethodInsnNode(Opcodes.INVOKESTATIC,
                "dev/bladetetra/kyouka/NativeBladeActionObserver", "committed",
                "(Lnet/minecraft/world/entity/LivingEntity;L" + node.name + ";)V", false));
        commitMethod.instructions.insert(commit, observer);
        commitMethod.maxStack = Math.max(commitMethod.maxStack, 2);
    }

    private static boolean isComboCommitMethod(MethodNode method) {
        return (method.name.equals("updateComboSeq") && method.desc.equals("(" + COMBO_ARGUMENTS + ")V"))
                || (method.name.equals("applyComboSeq") && method.desc.equals("(" + COMBO_ARGUMENTS + "J)Z"));
    }
    private NativeBladeCommitBridge() {}
}
