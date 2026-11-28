package io.quarkus.hibernate.validator.deployment;

import java.util.Map;
import java.util.Set;

import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;

import io.quarkus.deployment.util.AsmUtil;

/**
 * Adds a {@code jakarta.validation.constraints.NotNull} annotation to the given parameters, which are expected not to
 * have one already.
 */
final class KotlinNotNullConstraintClassVisitor extends ClassVisitor {

    static final String JAKARTA_NOT_NULL_DESCRIPTOR = "Ljakarta/validation/constraints/NotNull;";

    private final Map<String, Set<Integer>> parameterPositionsByMethod;

    /**
     * @param parameterPositionsByMethod the positions of the parameters to annotate, by {@link #methodKey(String, String)}
     */
    KotlinNotNullConstraintClassVisitor(ClassVisitor classVisitor, Map<String, Set<Integer>> parameterPositionsByMethod) {
        super(AsmUtil.ASM_API_VERSION, classVisitor);
        this.parameterPositionsByMethod = parameterPositionsByMethod;
    }

    static String methodKey(String name, String descriptor) {
        return name + descriptor;
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
        MethodVisitor methodVisitor = super.visitMethod(access, name, descriptor, signature, exceptions);
        Set<Integer> positions = parameterPositionsByMethod.get(methodKey(name, descriptor));
        if (positions == null) {
            return methodVisitor;
        }

        return new MethodVisitor(AsmUtil.ASM_API_VERSION, methodVisitor) {

            @Override
            public void visitEnd() {
                for (int position : positions) {
                    AnnotationVisitor annotationVisitor = super.visitParameterAnnotation(position,
                            JAKARTA_NOT_NULL_DESCRIPTOR, true);
                    if (annotationVisitor != null) {
                        annotationVisitor.visitEnd();
                    }
                }
                super.visitEnd();
            }
        };
    }
}
