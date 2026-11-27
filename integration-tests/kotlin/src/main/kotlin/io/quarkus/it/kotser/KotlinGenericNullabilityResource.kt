package io.quarkus.it.kotser

import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import org.jboss.resteasy.reactive.RestQuery

interface KotlinGenericNullabilityRoot<T> {

    fun genericRoot(name: T): Map<String, String>
}

@Path("/kotlin-nullability/generic-root")
class KotlinGenericNullabilityResource : KotlinGenericNullabilityRoot<String> {

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    override fun genericRoot(@RestQuery name: String): Map<String, String> = mapOf("value" to name)
}
