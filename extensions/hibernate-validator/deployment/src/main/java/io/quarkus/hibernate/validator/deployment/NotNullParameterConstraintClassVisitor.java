package io.quarkus.hibernate.validator.deployment;

import java.util.Map;
import java.util.Set;

import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;

import io.quarkus.deployment.util.AsmUtil;

/**
 * Emits a {@code jakarta.validation.constraints.NotNull} parameter annotation to the delegate visitor for each of the
 * given parameters, at the end of the visit of their method. The class itself is only changed if the delegate chain
 * ends in a writer that records the emitted annotation.
 * <p>
 * This visitor does not check whether a parameter is already annotated. To avoid a duplicate annotation, the caller
 * must only pass parameters that do not have it, as {@link KotlinRestNotNullParameterDiscovery} does.
 */
final class NotNullParameterConstraintClassVisitor extends ClassVisitor {

    static final String JAKARTA_NOT_NULL_DESCRIPTOR = "Ljakarta/validation/constraints/NotNull;";

    private final Map<String, Set<Integer>> parameterPositionsByMethod;

    /**
     * @param parameterPositionsByMethod the positions of the parameters to annotate, by {@link #methodKey(String, String)}
     */
    NotNullParameterConstraintClassVisitor(ClassVisitor classVisitor, Map<String, Set<Integer>> parameterPositionsByMethod) {
        super(AsmUtil.ASM_API_VERSION, classVisitor);
        this.parameterPositionsByMethod = parameterPositionsByMethod;
    }

    /**
     * Returns the key identifying a method in a class. The descriptor is part of it to tell overloads apart.
     */
    static String methodKey(String name, String descriptor) {
        return name + descriptor;
    }

    @Override
    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
        MethodVisitor methodVisitor = super.visitMethod(access, name, descriptor, signature, exceptions);
        // nothing to annotate in this method: let the delegate visit it directly
        Set<Integer> positions = parameterPositionsByMethod.get(methodKey(name, descriptor));
        if (positions == null) {
            return methodVisitor;
        }

        return new MethodVisitor(AsmUtil.ASM_API_VERSION, methodVisitor) {

            @Override
            public void visitEnd() {
                // emitted last, once the delegate has visited everything the method already contains
                for (int position : positions) {
                    // the returned visitor is for the members of the annotation: we set none, so we only have
                    // to end its visit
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
