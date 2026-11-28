package io.quarkus.hibernate.validator.deployment;

import java.util.List;
import java.util.Set;

import org.jboss.jandex.MethodInfo;

import io.quarkus.builder.item.SimpleBuildItem;

final class KotlinRestNotNullParametersBuildItem extends SimpleBuildItem {

    private final List<NotNullParameters> parameters;

    KotlinRestNotNullParametersBuildItem(List<NotNullParameters> parameters) {
        this.parameters = List.copyOf(parameters);
    }

    List<NotNullParameters> parameters() {
        return parameters;
    }

    record NotNullParameters(MethodInfo method, Set<Integer> positions) {

        NotNullParameters {
            positions = Set.copyOf(positions);
        }
    }
}
