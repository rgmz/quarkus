package io.quarkus.hibernate.validator.deployment;

import java.util.List;
import java.util.Set;

import org.jboss.jandex.MethodInfo;

import io.quarkus.builder.item.SimpleBuildItem;

final class KotlinRestNotNullParametersBuildItem extends SimpleBuildItem {

    private final List<NotNullParameters> methods;

    KotlinRestNotNullParametersBuildItem(List<NotNullParameters> methods) {
        this.methods = List.copyOf(methods);
    }

    List<NotNullParameters> methods() {
        return methods;
    }

    record NotNullParameters(MethodInfo method, Set<Integer> positions) {

        NotNullParameters {
            positions = Set.copyOf(positions);
        }
    }
}
