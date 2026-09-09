package io.quarkus.hibernate.validator.deployment;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import io.quarkus.deployment.util.AsmUtil;

class KotlinNotNullConstraintTransformerTest {

    private static final String JETBRAINS_NOT_NULL_DESCRIPTOR = "Lorg/jetbrains/annotations/NotNull;";
    private static final String STRING_METHOD_DESCRIPTOR = "(Ljava/lang/String;Ljava/lang/String;)V";
    private static final String INTEGER_METHOD_DESCRIPTOR = "(Ljava/lang/Integer;)V";
    private static final String OBJECT_METHOD_DESCRIPTOR = "(Ljava/lang/Object;)V";
    private static final String SUSPEND_METHOD_DESCRIPTOR = "(Ljava/lang/String;Lkotlin/coroutines/Continuation;)Ljava/lang/Object;";

    @Test
    void addsRuntimeVisibleAnnotationsOnlyToSelectedMethodsAndParameters() {
        byte[] transformed = transform(fixtureClass(), Map.of(
                new KotlinNotNullConstraintTransformer.MethodKey("endpoint", STRING_METHOD_DESCRIPTOR), Set.of(1),
                new KotlinNotNullConstraintTransformer.MethodKey("explicit", OBJECT_METHOD_DESCRIPTOR), Set.of(0),
                new KotlinNotNullConstraintTransformer.MethodKey("suspendEndpoint", SUSPEND_METHOD_DESCRIPTOR), Set.of(0)));

        Map<KotlinNotNullConstraintTransformer.MethodKey, Map<Integer, List<ParameterAnnotation>>> annotations = annotations(
                transformed);

        assertThat(annotations.get(method("endpoint", STRING_METHOD_DESCRIPTOR)).get(0))
                .containsExactly(new ParameterAnnotation(JETBRAINS_NOT_NULL_DESCRIPTOR, false));
        assertThat(annotations.get(method("endpoint", STRING_METHOD_DESCRIPTOR)).get(1))
                .containsExactlyInAnyOrder(
                        new ParameterAnnotation(JETBRAINS_NOT_NULL_DESCRIPTOR, false),
                        new ParameterAnnotation(KotlinNotNullConstraintTransformer.JAKARTA_NOT_NULL_DESCRIPTOR, true));
        assertThat(annotations.get(method("endpoint", INTEGER_METHOD_DESCRIPTOR)).get(0))
                .containsExactly(new ParameterAnnotation(JETBRAINS_NOT_NULL_DESCRIPTOR, false));
        assertThat(annotations.get(method("untouched", OBJECT_METHOD_DESCRIPTOR)).get(0))
                .containsExactly(new ParameterAnnotation(JETBRAINS_NOT_NULL_DESCRIPTOR, false));
        assertThat(annotations.get(method("suspendEndpoint", SUSPEND_METHOD_DESCRIPTOR)).get(0))
                .containsExactlyInAnyOrder(
                        new ParameterAnnotation(JETBRAINS_NOT_NULL_DESCRIPTOR, false),
                        new ParameterAnnotation(KotlinNotNullConstraintTransformer.JAKARTA_NOT_NULL_DESCRIPTOR, true));
        assertThat(annotations.get(method("suspendEndpoint", SUSPEND_METHOD_DESCRIPTOR))).doesNotContainKey(1);
    }

    @Test
    void doesNotDuplicateAnExistingJakartaNotNullAnnotation() {
        byte[] transformed = transform(fixtureClass(), Map.of(
                new KotlinNotNullConstraintTransformer.MethodKey("explicit", OBJECT_METHOD_DESCRIPTOR), Set.of(0)));

        assertThat(annotations(transformed).get(method("explicit", OBJECT_METHOD_DESCRIPTOR)).get(0))
                .containsExactlyInAnyOrder(
                        new ParameterAnnotation(JETBRAINS_NOT_NULL_DESCRIPTOR, false),
                        new ParameterAnnotation(KotlinNotNullConstraintTransformer.JAKARTA_NOT_NULL_DESCRIPTOR, true));
    }

    @Test
    void emptySelectionLeavesParameterAnnotationsUnchanged() {
        byte[] fixture = fixtureClass();

        assertThat(annotations(transform(fixture, Map.of()))).isEqualTo(annotations(fixture));
    }

    private static KotlinNotNullConstraintTransformer.MethodKey method(String name, String descriptor) {
        return new KotlinNotNullConstraintTransformer.MethodKey(name, descriptor);
    }

    private static byte[] transform(byte[] bytes,
            Map<KotlinNotNullConstraintTransformer.MethodKey, Set<Integer>> selectedParameters) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new KotlinNotNullConstraintTransformer(writer, selectedParameters), 0);
        return writer.toByteArray();
    }

    private static Map<KotlinNotNullConstraintTransformer.MethodKey, Map<Integer, List<ParameterAnnotation>>> annotations(
            byte[] bytes) {
        Map<KotlinNotNullConstraintTransformer.MethodKey, Map<Integer, List<ParameterAnnotation>>> result = new HashMap<>();
        new ClassReader(bytes).accept(new ClassVisitor(AsmUtil.ASM_API_VERSION) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature,
                    String[] exceptions) {
                Map<Integer, List<ParameterAnnotation>> methodAnnotations = new HashMap<>();
                result.put(method(name, descriptor), methodAnnotations);
                return new MethodVisitor(AsmUtil.ASM_API_VERSION) {
                    @Override
                    public AnnotationVisitor visitParameterAnnotation(int parameter, String annotationDescriptor,
                            boolean visible) {
                        methodAnnotations.computeIfAbsent(parameter, ignored -> new ArrayList<>())
                                .add(new ParameterAnnotation(annotationDescriptor, visible));
                        return null;
                    }
                };
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return result;
    }

    private static byte[] fixtureClass() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "io/quarkus/test/KotlinEndpoint", null, "java/lang/Object", null);

        addVoidMethod(writer, "endpoint", STRING_METHOD_DESCRIPTOR, Set.of(0, 1), false);
        addVoidMethod(writer, "endpoint", INTEGER_METHOD_DESCRIPTOR, Set.of(0), false);
        addVoidMethod(writer, "explicit", OBJECT_METHOD_DESCRIPTOR, Set.of(0), true);
        addVoidMethod(writer, "untouched", OBJECT_METHOD_DESCRIPTOR, Set.of(0), false);

        MethodVisitor suspendMethod = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "suspendEndpoint",
                SUSPEND_METHOD_DESCRIPTOR, null, null);
        suspendMethod.visitParameterAnnotation(0, JETBRAINS_NOT_NULL_DESCRIPTOR, false).visitEnd();
        suspendMethod.visitCode();
        suspendMethod.visitInsn(Opcodes.ACONST_NULL);
        suspendMethod.visitInsn(Opcodes.ARETURN);
        suspendMethod.visitMaxs(1, 2);
        suspendMethod.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void addVoidMethod(ClassWriter writer, String name, String descriptor,
            Set<Integer> jetbrainsNotNullParameters, boolean explicitJakartaNotNull) {
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, descriptor, null, null);
        for (int position : jetbrainsNotNullParameters) {
            method.visitParameterAnnotation(position, JETBRAINS_NOT_NULL_DESCRIPTOR, false).visitEnd();
        }
        if (explicitJakartaNotNull) {
            method.visitParameterAnnotation(0, KotlinNotNullConstraintTransformer.JAKARTA_NOT_NULL_DESCRIPTOR, true)
                    .visitEnd();
        }
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, Type.getArgumentTypes(descriptor).length);
        method.visitEnd();
    }

    private record ParameterAnnotation(String descriptor, boolean visible) {
    }
}
