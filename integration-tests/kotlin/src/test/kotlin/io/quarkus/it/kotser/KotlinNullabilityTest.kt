package io.quarkus.it.kotser

import io.quarkus.test.junit.QuarkusTest
import io.restassured.http.ContentType.JSON
import io.restassured.module.kotlin.extensions.Given
import io.restassured.module.kotlin.extensions.Then
import io.restassured.module.kotlin.extensions.When
import org.hamcrest.CoreMatchers.endsWith
import org.hamcrest.CoreMatchers.`is`
import org.hamcrest.CoreMatchers.nullValue
import org.hamcrest.Matchers.hasSize
import org.junit.jupiter.api.Test

/**
 * Tests the implicit `@NotNull` constraint added to the non-null parameters of Kotlin REST methods.
 */
@QuarkusTest
open class KotlinNullabilityTest {

    @Test
    fun testMissingNonNullParameterReturns400WithNotNullViolation() {
        Given { accept(JSON) } When
            {
                get("/kotlin-nullability/required")
            } Then
            {
                statusCode(400)
                header("validation-exception", "true")
                body("violations", hasSize<Any>(1))
                body("violations[0].field", endsWith("required.name"))
                body("violations[0].message", `is`("must not be null"))
            }
    }

    @Test
    fun testPresentNonNullParameterReturns200() {
        Given {
            accept(JSON)
            queryParam("name", "Quarkus")
        } When
            {
                get("/kotlin-nullability/required")
            } Then
            {
                statusCode(200)
                body("value", `is`("Quarkus"))
            }
    }

    @Test
    fun testMissingNullableParameterReturns200() {
        Given { accept(JSON) } When
            {
                get("/kotlin-nullability/nullable")
            } Then
            {
                statusCode(200)
                body("value", `is`("missing"))
            }
    }

    @Test
    fun testMissingNonNullParameterWithDefaultValueReturns200() {
        Given { accept(JSON) } When
            {
                get("/kotlin-nullability/defaulted")
            } Then
            {
                statusCode(200)
                body("value", `is`("default"))
            }
    }

    @Test
    fun testMissingNonNullParameterWithExplicitNotNullReturns400WithSingleViolation() {
        Given { accept(JSON) } When
            {
                get("/kotlin-nullability/explicit")
            } Then
            {
                statusCode(400)
                header("validation-exception", "true")
                body("violations", hasSize<Any>(1))
                body("violations[0].field", endsWith("explicit.name"))
                body("violations[0].message", `is`("must not be null"))
            }
    }

    @Test
    fun testMissingNonNullParameterOfSuspendFunctionReturns400WithNotNullViolation() {
        Given { accept(JSON) } When
            {
                get("/kotlin-nullability/suspend")
            } Then
            {
                statusCode(400)
                header("validation-exception", "true")
                body("violations", hasSize<Any>(1))
                body("violations[0].field", endsWith("suspended.name"))
                body("violations[0].message", `is`("must not be null"))
            }
    }

    @Test
    fun testMissingNonNullParameterDeclaredOnKotlinInterfaceReturns400WithNotNullViolation() {
        Given { accept(JSON) } When
            {
                get("/kotlin-nullability/interface")
            } Then
            {
                statusCode(400)
                header("validation-exception", "true")
                body("violations", hasSize<Any>(1))
                body("violations[0].field", endsWith("inherited.name"))
                body("violations[0].message", `is`("must not be null"))
            }
    }

    @Test
    fun testOverrideOfJavaMethodReturns200() {
        Given {
            accept(JSON)
            queryParam("name", "Quarkus")
        } When
            {
                get("/kotlin-nullability/java-interface")
            } Then
            {
                statusCode(200)
                body("value", `is`("Quarkus"))
            }
    }

    // no implicit constraint is added to an override of a Java method: Kotlin's own null check
    // fails instead
    @Test
    fun testMissingNonNullParameterOfOverrideOfJavaMethodIsNotAValidationError() {
        Given { accept(JSON) } When
            {
                get("/kotlin-nullability/java-interface")
            } Then
            {
                statusCode(500)
                header("validation-exception", nullValue())
            }
    }

    @Test
    fun testOverrideOfGenericMethodReturns200() {
        Given {
            accept(JSON)
            queryParam("name", "Quarkus")
        } When
            {
                get("/kotlin-nullability/generic-interface")
            } Then
            {
                statusCode(200)
                body("value", `is`("Quarkus"))
            }
    }

    // no implicit constraint is added to an override of a generic method: Kotlin's own null check
    // fails instead
    @Test
    fun testMissingNonNullParameterOfOverrideOfGenericMethodIsNotAValidationError() {
        Given { accept(JSON) } When
            {
                get("/kotlin-nullability/generic-interface")
            } Then
            {
                statusCode(500)
                header("validation-exception", nullValue())
            }
    }

    @Test
    fun testOverrideOfJdkMethodReturns200() {
        Given {
            accept(JSON)
            queryParam("name", "Quarkus")
        } When
            {
                get("/kotlin-nullability/jdk-interface")
            } Then
            {
                statusCode(200)
                body("value", `is`("Quarkus"))
            }
    }

    // no implicit constraint is added to an override of a JDK method: Kotlin's own null check fails
    // instead
    @Test
    fun testMissingNonNullParameterOfOverrideOfJdkMethodIsNotAValidationError() {
        Given { accept(JSON) } When
            {
                get("/kotlin-nullability/jdk-interface")
            } Then
            {
                statusCode(500)
                header("validation-exception", nullValue())
            }
    }

    // org.jetbrains.annotations.NotNull is only considered on Kotlin classes
    @Test
    fun testMissingJetBrainsNotNullParameterOfJavaResourceReturns200() {
        Given { accept(JSON) } When
            {
                get("/kotlin-nullability/java-jetbrains")
            } Then
            {
                statusCode(200)
                body("value", `is`("missing"))
            }
    }

    @Test
    fun testNonNullParameterOfNonRestKotlinMethodIsNotConstrained() {
        Given { accept(JSON) } When
            {
                get("/kotlin-nullability/service-metadata")
            } Then
            {
                statusCode(200)
                contentType(JSON)
                body("constrained", `is`(false))
            }
    }
}
