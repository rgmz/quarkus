package io.quarkus.hibernate.validator.deployment;

import java.util.List;
import java.util.Set;

import org.jboss.jandex.MethodInfo;

import io.quarkus.builder.item.SimpleBuildItem;

/**
 * The parameters of Kotlin REST methods that get an implicit {@code jakarta.validation.constraints.NotNull}
 * constraint, as found by {@link KotlinRestNotNullParameterDiscovery}.
 */
final class KotlinRestNotNullParametersBuildItem extends SimpleBuildItem {

    private final List<NotNullParameters> parameters;

    KotlinRestNotNullParametersBuildItem(List<NotNullParameters> parameters) {
        this.parameters = List.copyOf(parameters);
    }

    List<NotNullParameters> parameters() {
        return parameters;
    }

    /**
     * A method and the positions of its parameters to constrain. Positions start at 0.
     */
    record NotNullParameters(MethodInfo method, Set<Integer> positions) {

        NotNullParameters {
            positions = Set.copyOf(positions);
        }
    }
}
