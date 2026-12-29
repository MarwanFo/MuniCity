import jdk.internal.org.objectweb.asm.*;
import java.nio.file.*;
import java.util.jar.*;
import java.io.*;

public class PatchOidc {
    public static void main(String[] args) throws Exception {
        Path jar = Path.of(args[0]);
        Path output = Path.of(args[0] + ".patched");
        String target = "org/wildfly/security/soteria/original/OpenIdAuthenticationMechanism.class";
        int[] changes = {0};
        try (JarFile input = new JarFile(jar.toFile());
             JarOutputStream result = new JarOutputStream(Files.newOutputStream(output))) {
            var entries = input.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                byte[] bytes;
                try (var stream = input.getInputStream(entry)) { bytes = stream.readAllBytes(); }
                if (entry.getName().equals(target)) {
                    ClassReader reader = new ClassReader(bytes);
                    ClassWriter writer = new ClassWriter(reader, 0);
                    reader.accept(new ClassVisitor(Opcodes.ASM8, writer) {
                        @Override public MethodVisitor visitMethod(int access, String name, String descriptor,
                                                                   String signature, String[] exceptions) {
                            MethodVisitor delegate = super.visitMethod(access, name, descriptor, signature, exceptions);
                            if (!name.equals("validateRequest")) return delegate;
                            return new MethodVisitor(Opcodes.ASM8, delegate) {
                                @Override public void visitMethodInsn(int opcode, String owner, String method,
                                                                      String desc, boolean isInterface) {
                                    if (owner.equals("javax/security/auth/callback/CallbackHandler")
                                            && method.equals("handle")
                                            && desc.equals("([Ljavax/security/auth/callback/Callback;)V")) {
                                        changes[0]++;
                                        super.visitMethodInsn(Opcodes.INVOKESTATIC,
                                                "org/wildfly/security/soteria/original/StableOidcLogin", "registerCached",
                                                "(Ljavax/security/auth/callback/CallbackHandler;[Ljavax/security/auth/callback/Callback;)V", false);
                                    } else super.visitMethodInsn(opcode, owner, method, desc, isInterface);
                                }
                            };
                        }
                    }, 0);
                    bytes = writer.toByteArray();
                }
                result.putNextEntry(new JarEntry(entry.getName()));
                result.write(bytes);
                result.closeEntry();
            }
            String helper = "org/wildfly/security/soteria/original/StableOidcLogin.class";
            result.putNextEntry(new JarEntry(helper));
            result.write(Files.readAllBytes(Path.of(args[1], helper)));
            result.closeEntry();
        }
        if (changes[0] != 1) throw new IllegalStateException("Expected one WildFly Jakarta Security 3.2.1 cached-identity callback, found " + changes[0]);
        Files.move(output, jar, StandardCopyOption.REPLACE_EXISTING);
    }
}
