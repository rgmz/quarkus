package io.quarkus.hibernate.validator.deployment;

import java.util.List;
import java.util.Set;

import org.jboss.jandex.DotName;

import io.quarkus.builder.item.SimpleBuildItem;

final class KotlinRestNotNullParametersBuildItem extends SimpleBuildItem {

    private final List<Method> methods;

    KotlinRestNotNullParametersBuildItem(List<Method> methods) {
        this.methods = List.copyOf(methods);
    }

    List<Method> methods() {
        return methods;
    }

    record Method(DotName declaringClass, String name, String descriptor, Set<Integer> parameterPositions) {

        Method {
            parameterPositions = Set.copyOf(parameterPositions);
        }
    }
}
