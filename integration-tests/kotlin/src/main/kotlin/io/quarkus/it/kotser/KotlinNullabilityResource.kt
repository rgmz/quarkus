package io.quarkus.it.kotser

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.validation.Validator
import jakarta.validation.constraints.NotNull
import jakarta.ws.rs.DefaultValue
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import java.util.concurrent.atomic.AtomicInteger
import org.jboss.resteasy.reactive.RestQuery

interface KotlinNullabilityEndpoint {

    @GET
    @Path("interface")
    @Produces(MediaType.APPLICATION_JSON)
    fun inherited(@RestQuery name: String): Map<String, String>
}

@Path("/kotlin-nullability")
class KotlinNullabilityResource : KotlinNullabilityEndpoint, JavaNullabilityRoot {

    @Inject lateinit var validator: Validator

    @GET
    @Path("required")
    @Produces(MediaType.APPLICATION_JSON)
    fun required(@RestQuery name: String): Map<String, String> {
        requiredInvocations.incrementAndGet()
        return mapOf("value" to name)
    }

    @GET
    @Path("nullable")
    @Produces(MediaType.APPLICATION_JSON)
    fun nullable(@RestQuery name: String?): Map<String, String> =
        mapOf("value" to (name ?: "missing"))

    @GET
    @Path("defaulted")
    @Produces(MediaType.APPLICATION_JSON)
    fun defaulted(@DefaultValue("default") @RestQuery name: String): Map<String, String> =
        mapOf("value" to name)

    @GET
    @Path("explicit")
    @Produces(MediaType.APPLICATION_JSON)
    fun explicit(@NotNull @RestQuery name: String): Map<String, String> = mapOf("value" to name)

    @GET
    @Path("suspend")
    @Produces(MediaType.APPLICATION_JSON)
    suspend fun suspended(@RestQuery name: String): Map<String, String> = mapOf("value" to name)

    override fun inherited(name: String): Map<String, String> = mapOf("value" to name)

    @GET
    @Path("java-root")
    @Produces(MediaType.APPLICATION_JSON)
    override fun javaRoot(@RestQuery name: String): Map<String, String> = mapOf("value" to name)

    @GET
    @Path("service-metadata")
    @Produces(MediaType.APPLICATION_JSON)
    fun serviceMetadata(): Map<String, Boolean> {
        val method =
            validator.constraintsForClass.getConstraintsForMethod("echo", String::class.java)
        return mapOf("constrained" to (method != null && method.hasConstrainedParameters()))
    }

    @GET
    @Path("required-invocations")
    @Produces(MediaType.APPLICATION_JSON)
    fun requiredInvocations(): Map<String, Int> = mapOf("count" to requiredInvocations.get())

    private val Validator.constraintsForClass
        get() = getConstraintsForClass(KotlinNullabilityService::class.java)

    companion object {
        private val requiredInvocations = AtomicInteger()
    }
}

@ApplicationScoped
class KotlinNullabilityService {

    fun echo(value: String): String = value
}
