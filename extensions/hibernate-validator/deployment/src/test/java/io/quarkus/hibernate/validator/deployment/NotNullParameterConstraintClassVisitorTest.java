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

/**
 * The fixture is a class generated with ASM. It is only read back with ASM, never loaded.
 */
class NotNullParameterConstraintClassVisitorTest {

    private static final String JETBRAINS_NOT_NULL_DESCRIPTOR = "Lorg/jetbrains/annotations/NotNull;";
    private static final String STRING_METHOD_DESCRIPTOR = "(Ljava/lang/String;Ljava/lang/String;)V";
    private static final String INTEGER_METHOD_DESCRIPTOR = "(Ljava/lang/Integer;)V";
    private static final String OBJECT_METHOD_DESCRIPTOR = "(Ljava/lang/Object;)V";
    // What the Kotlin compiler generates for a suspend function: a trailing Continuation parameter, returning Object.
    private static final String SUSPEND_METHOD_DESCRIPTOR = "(Ljava/lang/String;Lkotlin/coroutines/Continuation;)Ljava/lang/Object;";

    @Test
    void addsRuntimeVisibleAnnotationsOnlyToSelectedMethodsAndParameters() {
        byte[] transformed = transform(fixtureClass(), Map.of(
                method("endpoint", STRING_METHOD_DESCRIPTOR), Set.of(1),
                method("suspendEndpoint", SUSPEND_METHOD_DESCRIPTOR), Set.of(0)));

        Map<String, Map<Integer, List<ParameterAnnotation>>> annotations = annotations(
                transformed);

        // The JetBrains annotation is not visible at runtime, the added Jakarta one is.
        assertThat(annotations.get(method("endpoint", STRING_METHOD_DESCRIPTOR)).get(0))
                .containsExactly(new ParameterAnnotation(JETBRAINS_NOT_NULL_DESCRIPTOR, false));
        assertThat(annotations.get(method("endpoint", STRING_METHOD_DESCRIPTOR)).get(1))
                .containsExactlyInAnyOrder(
                        new ParameterAnnotation(JETBRAINS_NOT_NULL_DESCRIPTOR, false),
                        new ParameterAnnotation(NotNullParameterConstraintClassVisitor.JAKARTA_NOT_NULL_DESCRIPTOR, true));
        // The overload with another descriptor was not selected.
        assertThat(annotations.get(method("endpoint", INTEGER_METHOD_DESCRIPTOR)).get(0))
                .containsExactly(new ParameterAnnotation(JETBRAINS_NOT_NULL_DESCRIPTOR, false));
        assertThat(annotations.get(method("untouched", OBJECT_METHOD_DESCRIPTOR)).get(0))
                .containsExactly(new ParameterAnnotation(JETBRAINS_NOT_NULL_DESCRIPTOR, false));
        assertThat(annotations.get(method("suspendEndpoint", SUSPEND_METHOD_DESCRIPTOR)).get(0))
                .containsExactlyInAnyOrder(
                        new ParameterAnnotation(JETBRAINS_NOT_NULL_DESCRIPTOR, false),
                        new ParameterAnnotation(NotNullParameterConstraintClassVisitor.JAKARTA_NOT_NULL_DESCRIPTOR, true));
        // The Continuation parameter has no annotation at all.
        assertThat(annotations.get(method("suspendEndpoint", SUSPEND_METHOD_DESCRIPTOR))).doesNotContainKey(1);
    }

    @Test
    void emptySelectionLeavesParameterAnnotationsUnchanged() {
        byte[] fixture = fixtureClass();

        assertThat(annotations(transform(fixture, Map.of()))).isEqualTo(annotations(fixture));
    }

    private static String method(String name, String descriptor) {
        return NotNullParameterConstraintClassVisitor.methodKey(name, descriptor);
    }

    private static byte[] transform(byte[] bytes,
            Map<String, Set<Integer>> selectedParameters) {
        ClassReader reader = new ClassReader(bytes);
        // Flags 0: the visitor adds no code, so there are no frames or max sizes to recompute.
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new NotNullParameterConstraintClassVisitor(writer, selectedParameters), 0);
        return writer.toByteArray();
    }

    /**
     * Reads the parameter annotations of each method, by method key and then by parameter position.
     */
    private static Map<String, Map<Integer, List<ParameterAnnotation>>> annotations(
            byte[] bytes) {
        Map<String, Map<Integer, List<ParameterAnnotation>>> result = new HashMap<>();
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
                        // The annotation members are not needed.
                        return null;
                    }
                };
            }
            // Only the annotations are read, so skip the rest.
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return result;
    }

    /**
     * Generates a class with two {@code endpoint} overloads, an {@code untouched} method and a suspend function.
     * Their parameters have the JetBrains {@code @NotNull} annotation, as the Kotlin compiler would add it.
     */
    private static byte[] fixtureClass() {
        // Flags 0: ASM computes nothing, so each method sets its max stack and locals itself.
        ClassWriter writer = new ClassWriter(0);
        // The class file version is arbitrary, as the class is never loaded. Java 17 has no special meaning here.
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, "io/quarkus/test/Resource", null, "java/lang/Object", null);

        addVoidMethod(writer, "endpoint", STRING_METHOD_DESCRIPTOR, Set.of(0, 1));
        addVoidMethod(writer, "endpoint", INTEGER_METHOD_DESCRIPTOR, Set.of(0));
        addVoidMethod(writer, "untouched", OBJECT_METHOD_DESCRIPTOR, Set.of(0));

        MethodVisitor suspendMethod = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "suspendEndpoint",
                SUSPEND_METHOD_DESCRIPTOR, null, null);
        // Only the first parameter is annotated, the Continuation is not.
        suspendMethod.visitParameterAnnotation(0, JETBRAINS_NOT_NULL_DESCRIPTOR, false).visitEnd();
        suspendMethod.visitCode();
        suspendMethod.visitInsn(Opcodes.ACONST_NULL);
        suspendMethod.visitInsn(Opcodes.ARETURN);
        // One stack slot for the returned null, two locals for the parameters.
        suspendMethod.visitMaxs(1, 2);
        suspendMethod.visitEnd();

        writer.visitEnd();
        return writer.toByteArray();
    }

    /**
     * Adds a static method with an empty body and the JetBrains {@code @NotNull} annotation at the given positions.
     */
    private static void addVoidMethod(ClassWriter writer, String name, String descriptor,
            Set<Integer> jetbrainsNotNullParameters) {
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, descriptor, null, null);
        for (int position : jetbrainsNotNullParameters) {
            method.visitParameterAnnotation(position, JETBRAINS_NOT_NULL_DESCRIPTOR, false).visitEnd();
        }
        method.visitCode();
        method.visitInsn(Opcodes.RETURN);
        // Empty stack, and one local per parameter: the method is static and no parameter is a long or double.
        method.visitMaxs(0, Type.getArgumentTypes(descriptor).length);
        method.visitEnd();
    }

    /**
     * @param visible whether the annotation is visible at runtime
     */
    private record ParameterAnnotation(String descriptor, boolean visible) {
    }
}
