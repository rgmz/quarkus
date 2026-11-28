package io.quarkus.hibernate.validator.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

import jakarta.ws.rs.GET;

import org.jboss.jandex.DotName;
import org.jboss.jandex.Index;
import org.jboss.jandex.IndexView;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import kotlin.Metadata;
import kotlin.coroutines.Continuation;

/**
 * The fixtures are Java classes mimicking what the Kotlin compiler generates: a {@link Metadata} annotation on the
 * class and a {@link NotNull} annotation on the parameters having a non-null type.
 */
class KotlinRestNotNullParameterDiscoveryTest {

    @Test
    void selectsNonNullParametersOfKotlinRestMethod() throws IOException {
        assertThat(discover(KotlinResource.class))
                .contains(entry("KotlinResource#required", Set.of(0, 2)));
    }

    @Test
    void ignoresParameterWithExplicitJakartaNotNull() throws IOException {
        assertThat(discover(KotlinResource.class)).doesNotContainKey("KotlinResource#explicit");
    }

    @Test
    void ignoresMethodWithoutRestAnnotation() throws IOException {
        assertThat(discover(KotlinResource.class)).doesNotContainKey("KotlinResource#notRest");
    }

    @Test
    void ignoresContinuationParameterOfSuspendFunction() throws IOException {
        assertThat(discover(KotlinResource.class))
                .contains(entry("KotlinResource#suspended", Set.of(0)));
    }

    @Test
    void ignoresJavaClass() throws IOException {
        assertThat(discover(JavaResource.class)).isEmpty();
    }

    @Test
    void selectsOnlyTheRootDeclarationOfOverriddenMethod() throws IOException {
        assertThat(discover(KotlinRestRoot.class, KotlinRestRootedResource.class, KotlinRestRootedSubResource.class))
                .containsExactly(entry("KotlinRestRoot#inherited", Set.of(0)));
    }

    @Test
    void ignoresOverrideOfJavaMethod() throws IOException {
        assertThat(discover(JavaRoot.class, JavaRootedResource.class)).isEmpty();
    }

    @Test
    void ignoresOverrideOfGenericMethod() throws IOException {
        assertThat(discover(GenericRoot.class, GenericRootedResource.class)).isEmpty();
    }

    @Test
    void ignoresOverrideOfMethodDeclaredByTypeResolvedOutsideOfTheIndex() throws IOException {
        Index index = Index.of(JdkRootedResource.class);
        Index hierarchyIndex = Index.of(JdkRootedResource.class, Function.class);

        assertThat(discover(index, hierarchyIndex)).isEmpty();
    }

    @Test
    void ignoresMethodWhenSupertypeCannotBeResolved() throws IOException {
        // java.util.function.Function is unknown: we cannot tell whether apply() is an override
        assertThat(discover(JdkRootedResource.class)).isEmpty();
    }

    @Test
    void ignoresMethodsDeclaredInParallelTypesHavingCommonSubtype() throws IOException {
        assertThat(discover(FirstParallelRoot.class, SecondParallelRoot.class, ParallelRootedResource.class)).isEmpty();
    }

    @Test
    void selectsMethodsDeclaredInUnrelatedTypesWithoutCommonSubtype() throws IOException {
        assertThat(discover(FirstParallelRoot.class, SecondParallelRoot.class))
                .containsExactly(
                        entry("FirstParallelRoot#parallel", Set.of(0)),
                        entry("SecondParallelRoot#parallel", Set.of(0)));
    }

    private static Map<String, Set<Integer>> discover(Class<?>... classes) throws IOException {
        Index index = Index.of(classes);
        return discover(index, index);
    }

    private static Map<String, Set<Integer>> discover(IndexView index, IndexView hierarchyIndex) {
        Map<String, Set<Integer>> result = new TreeMap<>();
        for (KotlinRestNotNullParametersBuildItem.NotNullParameters parameters : new KotlinRestNotNullParameterDiscovery(index,
                hierarchyIndex, Set.of(DotName.createSimple(GET.class))).discover()) {
            result.put(parameters.method().declaringClass().name().local() + "#" + parameters.method().name(),
                    parameters.positions());
        }
        return result;
    }

    @Metadata
    static class KotlinResource {

        @GET
        public String required(@NotNull String first, String nullable, @NotNull String third) {
            return first;
        }

        @GET
        public String explicit(@NotNull @jakarta.validation.constraints.NotNull String name) {
            return name;
        }

        public String notRest(@NotNull String name) {
            return name;
        }

        @GET
        public Object suspended(@NotNull String name, @NotNull Continuation<? super String> continuation) {
            return name;
        }
    }

    static class JavaResource {

        @GET
        public String get(@NotNull String name) {
            return name;
        }
    }

    @Metadata
    interface KotlinRestRoot {

        @GET
        String inherited(@NotNull String name);
    }

    @Metadata
    static class KotlinRestRootedResource implements KotlinRestRoot {

        @Override
        public String inherited(@NotNull String name) {
            return name;
        }
    }

    @Metadata
    static class KotlinRestRootedSubResource extends KotlinRestRootedResource {

        @GET
        @Override
        public String inherited(@NotNull String name) {
            return name;
        }
    }

    interface JavaRoot {

        String javaRoot(String name);
    }

    @Metadata
    static class JavaRootedResource implements JavaRoot {

        @GET
        @Override
        public String javaRoot(@NotNull String name) {
            return name;
        }
    }

    @Metadata
    interface GenericRoot<T> {

        String generic(T value);
    }

    @Metadata
    static class GenericRootedResource implements GenericRoot<String> {

        @GET
        @Override
        public String generic(@NotNull String value) {
            return value;
        }
    }

    @Metadata
    static class JdkRootedResource implements Function<String, String> {

        @GET
        @Override
        public String apply(@NotNull String name) {
            return name;
        }
    }

    @Metadata
    interface FirstParallelRoot {

        @GET
        String parallel(@NotNull String name);
    }

    @Metadata
    interface SecondParallelRoot {

        @GET
        String parallel(@NotNull String name);
    }

    @Metadata
    static class ParallelRootedResource implements FirstParallelRoot, SecondParallelRoot {

        @GET
        @Override
        public String parallel(@NotNull String name) {
            return name;
        }
    }
}
