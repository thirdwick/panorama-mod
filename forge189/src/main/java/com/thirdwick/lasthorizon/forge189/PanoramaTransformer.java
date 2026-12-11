package com.thirdwick.lasthorizon.forge189;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.util.HashSet;
import java.util.Set;

public final class PanoramaTransformer implements IClassTransformer {
    private static final String MAIN_MENU = "net.minecraft.client.gui.GuiMainMenu";
    private static final String MINECRAFT = "net.minecraft.client.Minecraft";
    private static final String GL11 = "org/lwjgl/opengl/GL11";
    private static final String DISPLAY = "org/lwjgl/opengl/Display";
    private static final String PROJECT = "org/lwjgl/util/glu/Project";
    private static final String CAPTURE_DISPLAY_STATE = "com/thirdwick/lasthorizon/forge189/CaptureDisplayState";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return basicClass;
        }
        if (MINECRAFT.equals(transformedName) || MINECRAFT.equals(name)) {
            return transformMinecraft(basicClass);
        }
        if (!MAIN_MENU.equals(transformedName) && !MAIN_MENU.equals(name)) {
            return basicClass;
        }

        ClassReader reader = new ClassReader(basicClass);
        Set<String> highResolutionTextureInitializers = findHighResolutionTextureInitializers(reader);
        Set<String> renderSkyboxMethods = findRenderSkyboxMethods(reader);
        Set<String> drawPanoramaMethods = findDrawPanoramaMethods(reader);
        Set<String> menuGradientMethods = findMenuGradientMethods(reader);
        ClassWriter writer = new ClassWriter(reader, 0);
        final String[] currentClass = new String[1];
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public void visit(int version, int access, String className, String signature, String superName,
                    String[] interfaces) {
                currentClass[0] = className;
                super.visit(version, access, className, signature, superName, interfaces);
            }

            @Override
            public MethodVisitor visitMethod(int access, String methodName, String descriptor, String signature,
                    String[] exceptions) {
                MethodVisitor visitor = super.visitMethod(access, methodName, descriptor, signature, exceptions);
                boolean renderSkybox = renderSkyboxMethods.contains(methodName) && "(IIF)V".equals(descriptor);
                boolean drawPanorama = drawPanoramaMethods.contains(methodName) && "(IIF)V".equals(descriptor);
                boolean drawMenu = menuGradientMethods.contains(methodName);
                boolean copyPanorama = (access & Opcodes.ACC_PRIVATE) != 0 && "(F)V".equals(descriptor);
                boolean initializeViewportTexture = highResolutionTextureInitializers.contains(methodName);
                if (!renderSkybox && !drawPanorama && !drawMenu && !copyPanorama && !initializeViewportTexture) {
                    return visitor;
                }

                return new MethodVisitor(Opcodes.ASM5, visitor) {
                    private boolean retainedPanoramaCall;

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String calledName, String calledDescriptor,
                            boolean isInterface) {
                        if (renderSkybox && opcode == Opcodes.INVOKESPECIAL && currentClass[0].equals(owner)
                                && "(F)V".equals(calledDescriptor)) {
                            if (retainedPanoramaCall) {
                                // Discard the float argument and receiver for this skipped invocation.
                                super.visitInsn(Opcodes.POP);
                                super.visitInsn(Opcodes.POP);
                                return;
                            }
                            retainedPanoramaCall = true;
                        }
                        super.visitMethodInsn(opcode, owner, calledName, calledDescriptor, isInterface);
                        if (copyPanorama && GL11.equals(owner) && "glCopyTexSubImage2D".equals(calledName)
                                && "(IIIIIIII)V".equals(calledDescriptor)) {
                            super.visitInsn(Opcodes.RETURN);
                        }
                    }

                    @Override
                    public void visitFieldInsn(int opcode, String owner, String fieldName, String fieldDescriptor) {
                        if (drawMenu && opcode == Opcodes.GETSTATIC && "java/lang/Integer".equals(owner)
                                && "MIN_VALUE".equals(fieldName) && "I".equals(fieldDescriptor)) {
                            super.visitInsn(Opcodes.ICONST_0);
                        } else {
                            super.visitFieldInsn(opcode, owner, fieldName, fieldDescriptor);
                        }
                    }

                    @Override
                    public void visitIntInsn(int opcode, int operand) {
                        if ((renderSkybox || initializeViewportTexture || copyPanorama) && operand == 256) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, CAPTURE_DISPLAY_STATE, "getPanoramaResolution",
                                    "()I", false);
                        } else if (copyPanorama && operand == 9729) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, CAPTURE_DISPLAY_STATE, "getTextureFilter",
                                    "()I", false);
                        } else {
                            super.visitIntInsn(opcode, operand);
                        }
                    }

                    @Override
                    public void visitLdcInsn(Object value) {
                        if (renderSkybox && value instanceof Float && ((Float) value).floatValue() == 256.0F) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, CAPTURE_DISPLAY_STATE, "getPanoramaResolution",
                                    "()I", false);
                            super.visitInsn(Opcodes.I2F);
                        } else if (drawPanorama && value instanceof Float && ((Float) value).floatValue() == 120.0F) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, CAPTURE_DISPLAY_STATE, "getFieldOfView", "()F",
                                    false);
                        } else if (drawPanorama && value instanceof Float && ((Float) value).floatValue() == 0.1F) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, CAPTURE_DISPLAY_STATE, "getRotationSpeed",
                                    "()F", false);
                        } else if (drawMenu && value instanceof Integer
                                && isGradientColor(((Integer) value).intValue())) {
                            super.visitLdcInsn(value);
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, CAPTURE_DISPLAY_STATE, "getMenuGradientColor",
                                    "(I)I", false);
                        } else {
                            super.visitLdcInsn(value);
                        }
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }

    private Set<String> findRenderSkyboxMethods(ClassReader reader) {
        Set<String> methods = new HashSet<String>();
        final String[] className = new String[1];
        reader.accept(new ClassVisitor(Opcodes.ASM5) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName,
                    String[] interfaces) {
                className[0] = name;
            }

            @Override
            public MethodVisitor visitMethod(int access, final String methodName, String descriptor, String signature,
                    String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM5) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String calledName, String calledDescriptor,
                            boolean isInterface) {
                        if (opcode == Opcodes.INVOKESPECIAL && className[0].equals(owner)
                                && "(F)V".equals(calledDescriptor)) {
                            methods.add(methodName);
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return methods;
    }

    private Set<String> findDrawPanoramaMethods(ClassReader reader) {
        Set<String> methods = new HashSet<String>();
        reader.accept(new ClassVisitor(Opcodes.ASM5) {
            @Override
            public MethodVisitor visitMethod(int access, final String methodName, String descriptor, String signature,
                    String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM5) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String calledName, String calledDescriptor,
                            boolean isInterface) {
                        if (PROJECT.equals(owner) && "gluPerspective".equals(calledName)
                                && "(FFFF)V".equals(calledDescriptor)) {
                            methods.add(methodName);
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return methods;
    }

    private Set<String> findMenuGradientMethods(ClassReader reader) {
        Set<String> methods = new HashSet<String>();
        reader.accept(new ClassVisitor(Opcodes.ASM5) {
            @Override
            public MethodVisitor visitMethod(int access, final String methodName, String descriptor, String signature,
                    String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM5) {
                    private boolean hasGradientColor;

                    @Override
                    public void visitLdcInsn(Object value) {
                        if (value instanceof Integer && isGradientColor(((Integer) value).intValue())) {
                            hasGradientColor = true;
                        }
                    }

                    @Override
                    public void visitEnd() {
                        if (hasGradientColor) {
                            methods.add(methodName);
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return methods;
    }

    private boolean isGradientColor(int color) {
        return color == 0x80FFFFFF || color == 0x00FFFFFF || color == 0x80000000;
    }

    private byte[] transformMinecraft(byte[] basicClass) {
        ClassReader reader = new ClassReader(basicClass);
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String methodName, String descriptor, String signature,
                    String[] exceptions) {
                MethodVisitor visitor = super.visitMethod(access, methodName, descriptor, signature, exceptions);
                return new MethodVisitor(Opcodes.ASM5, visitor) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String calledName, String calledDescriptor,
                            boolean isInterface) {
                        if (opcode == Opcodes.INVOKESTATIC && DISPLAY.equals(owner) && "update".equals(calledName)
                                && "()V".equals(calledDescriptor)) {
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, CAPTURE_DISPLAY_STATE, "updateDisplay", "()V",
                                    false);
                        } else {
                            super.visitMethodInsn(opcode, owner, calledName, calledDescriptor, isInterface);
                        }
                    }
                };
            }
        }, 0);
        return writer.toByteArray();
    }

    private Set<String> findHighResolutionTextureInitializers(ClassReader reader) {
        Set<String> methods = new HashSet<String>();
        reader.accept(new ClassVisitor(Opcodes.ASM5) {
            @Override
            public MethodVisitor visitMethod(int access, final String methodName, String descriptor, String signature,
                    String[] exceptions) {
                if (!"()V".equals(descriptor)) {
                    return null;
                }
                return new MethodVisitor(Opcodes.ASM5) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String calledName, String calledDescriptor,
                            boolean isInterface) {
                        if (opcode == Opcodes.INVOKESPECIAL && "<init>".equals(calledName)
                                && "(II)V".equals(calledDescriptor)) {
                            methods.add(methodName);
                        }
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return methods;
    }
}
