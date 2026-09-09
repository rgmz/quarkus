package io.quarkus.hibernate.validator.deployment;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;

import io.quarkus.deployment.util.AsmUtil;

final class KotlinNotNullConstraintTransformer extends ClassVisitor {

    static final String JAKARTA_NOT_NULL_DESCRIPTOR = "Ljakarta/validation/constraints/NotNull;";

    private final Map<MethodKey, Set<Integer>> selectedParameters;

    KotlinNotNullConstraintTransformer(ClassVisitor classVisitor, Map<MethodKey, Set<Integer>> selectedParameters) {
        super(AsmUtil.ASM_API_VERSION, classVisitor);
        Map<MethodKey, Set<Integer>> copy = new HashMap<>();
        selectedParameters.forEach((method, positions) -> copy.put(method, Set.copyOf(positions)));
        this.selectedParameters = Map.copyOf(copy);
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
        MethodVisitor methodVisitor = super.visitMethod(access, name, descriptor, signature, exceptions);
        Set<Integer> positions = selectedParameters.get(new MethodKey(name, descriptor));
        if (positions == null || positions.isEmpty()) {
            return methodVisitor;
        }

        return new MethodVisitor(AsmUtil.ASM_API_VERSION, methodVisitor) {

            private final Map<Integer, Set<String>> annotationsByParameter = new HashMap<>();

            @Override
            public AnnotationVisitor visitParameterAnnotation(int parameter, String annotationDescriptor, boolean visible) {
                annotationsByParameter.computeIfAbsent(parameter, ignored -> new HashSet<>()).add(annotationDescriptor);
                return super.visitParameterAnnotation(parameter, annotationDescriptor, visible);
            }

            @Override
            public void visitEnd() {
                for (int position : new TreeSet<>(positions)) {
                    if (!annotationsByParameter.getOrDefault(position, Set.of())
                            .contains(JAKARTA_NOT_NULL_DESCRIPTOR)) {
                        AnnotationVisitor annotationVisitor = super.visitParameterAnnotation(position,
                                JAKARTA_NOT_NULL_DESCRIPTOR, true);
                        if (annotationVisitor != null) {
                            annotationVisitor.visitEnd();
                        }
                    }
                }
                super.visitEnd();
            }
        };
    }

    record MethodKey(String name, String descriptor) {
    }
}
