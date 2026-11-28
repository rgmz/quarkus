package io.quarkus.hibernate.validator.deployment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.MethodInfo;
import org.jboss.jandex.Type;
import org.jboss.logging.Logger;

/**
 * Discovers the non-null parameters of Kotlin REST methods that must get an implicit
 * {@code jakarta.validation.constraints.NotNull} constraint.
 * <p>
 * Jakarta Validation does not allow a method overriding another method to alter the parameter constraints, nor
 * methods declared in parallel types of a hierarchy to be constrained. A parameter is consequently only selected
 * on the root declaration of a method, provided this root declaration is itself a Kotlin REST method.
 */
final class KotlinRestNotNullParameterDiscovery {

    private static final Logger LOG = Logger.getLogger(KotlinRestNotNullParameterDiscovery.class);

    static final DotName JAKARTA_NOT_NULL = DotName.createSimple("jakarta.validation.constraints.NotNull");

    private static final DotName KOTLIN_METADATA = DotName.createSimple("kotlin.Metadata");
    private static final DotName KOTLIN_CONTINUATION = DotName.createSimple("kotlin.coroutines.Continuation");
    private static final DotName JETBRAINS_NOT_NULL = DotName.createSimple("org.jetbrains.annotations.NotNull");

    /** The index in which the candidate methods and the parallel declarations are looked up. */
    private final IndexView index;
    /** The index used to resolve supertypes, including the ones that are not part of {@link #index}. */
    private final IndexView hierarchyIndex;
    /** The annotations making a method a REST method, e.g. {@code jakarta.ws.rs.GET}. */
    private final Set<DotName> restMethodAnnotations;

    /**
     * @param index the index in which the Kotlin REST methods are looked up
     * @param hierarchyIndex the index used to resolve the supertypes of the classes declaring these methods: as
     *        supertypes are not necessarily part of {@code index} (e.g. JDK types), it should be able to compute
     *        the missing classes
     * @param restMethodAnnotations the annotations making a method a REST method
     */
    KotlinRestNotNullParameterDiscovery(IndexView index, IndexView hierarchyIndex, Set<DotName> restMethodAnnotations) {
        this.index = index;
        this.hierarchyIndex = hierarchyIndex;
        this.restMethodAnnotations = restMethodAnnotations;
    }

    /**
     * Returns the parameters to constrain, grouped by the method declaring them.
     * <p>
     * A method is only returned if it is a candidate, is the single root declaration of the candidates overriding it,
     * and has no parallel declaration.
     */
    List<KotlinRestNotNullParametersBuildItem.NotNullParameters> discover() {
        Map<MethodKey, Candidate> candidates = findCandidates();

        // Step 1: assign the parameters of each candidate to the root declaration that must carry the constraints.
        Map<MethodKey, Set<Integer>> selected = new LinkedHashMap<>();
        // the parameters of the root declarations found for the candidates whose hierarchy could not be resolved
        Map<MethodKey, Set<Integer>> unresolved = new HashMap<>();
        for (Candidate candidate : candidates.values()) {
            Map<MethodKey, MethodInfo> roots = new HashMap<>();
            if (!collectRootDeclarations(candidate.method(), roots)) {
                // we cannot tell if the method overrides a declaration of a supertype we know nothing about,
                // in which case adding a constraint would be illegal: ignore the method and the roots we found for it
                LOG.debugf("Not adding an implicit @NotNull constraint to the parameters of %s#%s"
                        + " as the hierarchy of the declaring class could not be resolved",
                        candidate.method().declaringClass().name(), candidate.method().name());
                for (MethodKey root : roots.keySet()) {
                    unresolved.computeIfAbsent(root, ignored -> new HashSet<>()).addAll(candidate.positions());
                }
                continue;
            }

            // the constraints go on the candidate itself if it overrides nothing, or on its only root declaration;
            // if it has several root declarations, none of them can be constrained
            MethodKey declaration;
            if (roots.isEmpty()) {
                declaration = new MethodKey(candidate.method());
            } else if (roots.size() == 1) {
                declaration = roots.keySet().iterator().next();
            } else {
                continue;
            }

            // the root declaration must be a candidate too, as we only constrain Kotlin REST methods
            Candidate declarationCandidate = candidates.get(declaration);
            if (declarationCandidate == null) {
                continue;
            }
            // only keep the parameters that are non-null in both the candidate and its root declaration
            Set<Integer> positions = new TreeSet<>(candidate.positions());
            positions.retainAll(declarationCandidate.positions());
            selected.computeIfAbsent(declaration, ignored -> new TreeSet<>()).addAll(positions);
        }

        // Step 2: drop the parameters and the methods that cannot be constrained safely.
        List<KotlinRestNotNullParametersBuildItem.NotNullParameters> parameters = new ArrayList<>();
        for (Map.Entry<MethodKey, Set<Integer>> entry : selected.entrySet()) {
            MethodInfo method = candidates.get(entry.getKey()).method();
            Set<Integer> positions = entry.getValue();
            // an ignored candidate also overrides this root declaration, so constraining it could be illegal
            positions.removeAll(unresolved.getOrDefault(entry.getKey(), Set.of()));
            if (positions.isEmpty() || hasParallelDeclaration(method)) {
                continue;
            }
            parameters.add(new KotlinRestNotNullParametersBuildItem.NotNullParameters(method, positions));
        }
        return parameters;
    }

    /**
     * Finds the Kotlin REST methods having non-null parameters that are not explicitly constrained.
     * <p>
     * The Kotlin compiler marks a parameter of a non-null reference type with the JetBrains {@code @NotNull}
     * annotation, so the lookup starts from the usages of this annotation.
     */
    private Map<MethodKey, Candidate> findCandidates() {
        Map<MethodKey, Candidate> candidates = new LinkedHashMap<>();
        for (AnnotationInstance annotation : index.getAnnotations(JETBRAINS_NOT_NULL)) {
            // the annotation is also used on fields, methods (return type) and so on
            if (annotation.target().kind() != AnnotationTarget.Kind.METHOD_PARAMETER) {
                continue;
            }

            MethodInfo method = annotation.target().asMethodParameter().method();
            int position = annotation.target().asMethodParameter().position();
            // Java code may use the JetBrains annotation too, hence the check on the Kotlin metadata
            if (!method.declaringClass().hasDeclaredAnnotation(KOTLIN_METADATA)
                    || !hasDeclaredAnnotation(method, restMethodAnnotations)
                    || isKotlinContinuationParameter(method, position)
                    || hasParameterAnnotation(method, position, JAKARTA_NOT_NULL)) {
                continue;
            }

            candidates.computeIfAbsent(new MethodKey(method), ignored -> new Candidate(method, new TreeSet<>()))
                    .positions().add(position);
        }
        return candidates;
    }

    /**
     * Determines whether the method itself, not one of its parameters, has at least one of the given annotations.
     */
    private static boolean hasDeclaredAnnotation(MethodInfo method, Set<DotName> annotationNames) {
        for (DotName annotationName : annotationNames) {
            if (method.hasDeclaredAnnotation(annotationName)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Determines whether the parameter at the given position has the given annotation.
     */
    private static boolean hasParameterAnnotation(MethodInfo method, int position, DotName annotationName) {
        for (AnnotationInstance annotation : method.annotations(annotationName)) {
            if (annotation.target().kind() == AnnotationTarget.Kind.METHOD_PARAMETER
                    && annotation.target().asMethodParameter().position() == position) {
                return true;
            }
        }
        return false;
    }

    /**
     * Determines whether the parameter is the {@code Continuation} that the Kotlin compiler appends to the parameters
     * of a suspend function. It is non-null but is not a parameter of the REST method.
     */
    private static boolean isKotlinContinuationParameter(MethodInfo method, int position) {
        return position == method.parametersCount() - 1
                && KOTLIN_CONTINUATION.equals(method.parameterType(position).name());
    }

    /**
     * Collects the root declarations of the given method, i.e. the methods it overrides that do not override
     * another method themselves.
     *
     * @return {@code false} if a supertype could not be resolved, in which case the collected roots may be incomplete
     */
    private boolean collectRootDeclarations(MethodInfo method, Map<MethodKey, MethodInfo> roots) {
        return collectRootDeclarations(method.declaringClass(), method, new HashSet<>(), roots);
    }

    /**
     * Walks up the supertypes of {@code declaringClass} to collect the root declarations of {@code method}.
     *
     * @param visited the supertypes already walked, as a type can be reached through several paths
     * @return {@code false} if a supertype could not be resolved
     */
    private boolean collectRootDeclarations(ClassInfo declaringClass, MethodInfo method, Set<DotName> visited,
            Map<MethodKey, MethodInfo> roots) {
        boolean resolved = true;
        for (DotName superTypeName : directSuperTypes(declaringClass)) {
            if (!visited.add(superTypeName)) {
                continue;
            }
            // keep walking the other supertypes so that the roots we can find are still reported
            ClassInfo superType = hierarchyIndex.getClassByName(superTypeName);
            if (superType == null) {
                resolved = false;
                continue;
            }

            // the supertype does not declare the method: look for it further up
            List<MethodInfo> matchingMethods = declaredMethods(superType, method);
            if (matchingMethods.isEmpty()) {
                resolved &= collectRootDeclarations(superType, method, visited, roots);
                continue;
            }

            // the supertype declares the method: this declaration is a root unless it overrides another method itself
            for (MethodInfo matchingMethod : matchingMethods) {
                Map<MethodKey, MethodInfo> ancestorRoots = new HashMap<>();
                resolved &= collectRootDeclarations(matchingMethod, ancestorRoots);
                if (ancestorRoots.isEmpty()) {
                    roots.put(new MethodKey(matchingMethod), matchingMethod);
                } else {
                    roots.putAll(ancestorRoots);
                }
            }
        }
        return resolved;
    }

    /**
     * Returns the methods declared by {@code declaringClass} that {@code method} may override. Synthetic methods,
     * such as the bridge methods generated by the compiler, are ignored.
     */
    private static List<MethodInfo> declaredMethods(ClassInfo declaringClass, MethodInfo method) {
        List<MethodInfo> methods = new ArrayList<>();
        for (MethodInfo candidate : declaringClass.methods()) {
            if (!candidate.isSynthetic() && isPotentiallyOverriddenBy(candidate, method)) {
                methods.add(candidate);
            }
        }
        return methods;
    }

    /**
     * Determines whether {@code method} may override {@code superMethod}, which is declared by one of its supertypes.
     * <p>
     * A parameter declared with a type variable has a different erasure than the parameter of the method overriding
     * it in a subtype binding that type variable, so comparing descriptors is not enough. We do not resolve the type
     * arguments: any reference type is considered a match for a type variable. This may report methods that are
     * actually overloads, which is fine as the result is only used to refrain from adding a constraint.
     */
    private static boolean isPotentiallyOverriddenBy(MethodInfo superMethod, MethodInfo method) {
        if (!superMethod.name().equals(method.name()) || superMethod.parametersCount() != method.parametersCount()) {
            return false;
        }
        for (int i = 0; i < method.parametersCount(); i++) {
            Type superParameterType = superMethod.parameterType(i);
            Type parameterType = method.parameterType(i);
            // compare the element types of arrays, e.g. T[] is overridden by String[]
            while (superParameterType.kind() == Type.Kind.ARRAY && parameterType.kind() == Type.Kind.ARRAY) {
                superParameterType = superParameterType.asArrayType().constituent();
                parameterType = parameterType.asArrayType().constituent();
            }
            // the name of a type is the name of its erasure
            if (superParameterType.name().equals(parameterType.name())) {
                continue;
            }
            // a type variable can be bound to any reference type, but never to a primitive type
            if (!isTypeVariable(superParameterType) || parameterType.kind() == Type.Kind.PRIMITIVE) {
                return false;
            }
        }
        return true;
    }

    /**
     * Determines whether the type is a type variable, in any of the forms Jandex uses to represent one.
     */
    private static boolean isTypeVariable(Type type) {
        return type.kind() == Type.Kind.TYPE_VARIABLE
                || type.kind() == Type.Kind.UNRESOLVED_TYPE_VARIABLE
                || type.kind() == Type.Kind.TYPE_VARIABLE_REFERENCE;
    }

    /**
     * Determines whether both methods have the same name and the same erased parameter types. The return type is
     * ignored.
     */
    private static boolean hasSameParameterSignature(MethodInfo first, MethodInfo second) {
        return first.name().equals(second.name())
                && parameterDescriptor(first.descriptor()).equals(parameterDescriptor(second.descriptor()));
    }

    /**
     * Returns the parameter part of a method descriptor, e.g. {@code (Ljava/lang/String;)} for
     * {@code (Ljava/lang/String;)V}.
     */
    private static String parameterDescriptor(String descriptor) {
        return descriptor.substring(0, descriptor.indexOf(')') + 1);
    }

    /**
     * Returns the interfaces and the superclass of the given class, except {@code java.lang.Object}.
     */
    private static Set<DotName> directSuperTypes(ClassInfo classInfo) {
        Set<DotName> result = new LinkedHashSet<>(classInfo.interfaceNames());
        if (classInfo.superName() != null && !DotName.OBJECT_NAME.equals(classInfo.superName())) {
            result.add(classInfo.superName());
        }
        return result;
    }

    /**
     * Determines whether a type that is not part of the hierarchy of the class declaring the given method declares
     * the same method, while both types have a common subtype.
     * <p>
     * Such a common subtype implements both declarations with a single method, and Jakarta Validation does not allow
     * the parameters of a method declared in parallel types to be constrained.
     */
    private boolean hasParallelDeclaration(MethodInfo selected) {
        ClassInfo selectedClass = selected.declaringClass();
        for (ClassInfo candidateClass : index.getKnownClasses()) {
            // a subtype or a supertype of the declaring class is not a parallel type
            if (candidateClass.name().equals(selectedClass.name())
                    || isInHierarchy(candidateClass, selectedClass.name())
                    || isInHierarchy(selectedClass, candidateClass.name())) {
                continue;
            }
            for (MethodInfo candidateMethod : candidateClass.methods()) {
                if (!candidateMethod.isSynthetic()
                        && hasSameParameterSignature(candidateMethod, selected)
                        && hasCommonSubtype(selectedClass.name(), candidateClass.name())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Determines whether a class of the index has both given types in its hierarchy.
     */
    private boolean hasCommonSubtype(DotName first, DotName second) {
        for (ClassInfo knownClass : index.getKnownClasses()) {
            if (isInHierarchy(knownClass, first) && isInHierarchy(knownClass, second)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Determines whether {@code ancestor} is the given class or one of its direct or indirect supertypes.
     */
    private boolean isInHierarchy(ClassInfo classInfo, DotName ancestor) {
        return isInHierarchy(classInfo, ancestor, new HashSet<>());
    }

    private boolean isInHierarchy(ClassInfo classInfo, DotName ancestor, Set<DotName> visited) {
        if (classInfo.name().equals(ancestor)) {
            return true;
        }
        if (!visited.add(classInfo.name())) {
            return false;
        }
        for (DotName superTypeName : directSuperTypes(classInfo)) {
            // compare the name first: the ancestor is found even if it is not part of the index
            if (superTypeName.equals(ancestor)) {
                return true;
            }
            ClassInfo superType = index.getClassByName(superTypeName);
            if (superType != null && isInHierarchy(superType, ancestor, visited)) {
                return true;
            }
        }
        return false;
    }

    /**
     * A Kotlin REST method and the positions of its non-null parameters that are not explicitly constrained.
     */
    private record Candidate(MethodInfo method, Set<Integer> positions) {
    }

    /**
     * Identifies a method across indexes, which may each hold their own {@link MethodInfo} of a given method.
     */
    private record MethodKey(DotName declaringClass, String name, String descriptor) {

        private MethodKey(MethodInfo method) {
            this(method.declaringClass().name(), method.name(), method.descriptor());
        }
    }
}
