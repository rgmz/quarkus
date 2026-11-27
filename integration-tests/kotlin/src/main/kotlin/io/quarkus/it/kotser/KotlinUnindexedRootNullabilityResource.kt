package io.quarkus.it.kotser

import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import java.util.function.Function
import org.jboss.resteasy.reactive.RestQuery

/**
 * Overrides a method declared by a JDK type. JDK types are neither part of the Jandex index nor can
 * they be computed by the bean archive index (contrary to the types of a non-indexed dependency),
 * which is the only reason why such an unusual supertype is used for a REST resource here.
 */
@Path("/kotlin-nullability/unindexed-root")
class KotlinUnindexedRootNullabilityResource : Function<String, Map<String, String>> {

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    override fun apply(@RestQuery name: String): Map<String, String> = mapOf("value" to name)
}
