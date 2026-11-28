package io.quarkus.it.kotser

import io.quarkus.test.junit.QuarkusTest
import io.restassured.http.ContentType.JSON
import io.restassured.module.kotlin.extensions.Given
import io.restassured.module.kotlin.extensions.Then
import io.restassured.module.kotlin.extensions.When
import jakarta.ws.rs.core.MediaType
import java.util.Properties
import org.hamcrest.CoreMatchers
import org.hamcrest.CoreMatchers.endsWith
import org.hamcrest.CoreMatchers.`is`
import org.hamcrest.CoreMatchers.nullValue
import org.hamcrest.Matchers.hasSize
import org.junit.jupiter.api.Test

@QuarkusTest
open class ResourceTest {

    val nameField: String
    var defaulted = "defaulted"

    init {
        val properties = Properties()
        properties.load(javaClass.getResourceAsStream("/application.properties"))
        val strategy: String? =
            properties.get("quarkus.kotlin-serialization.json.naming-strategy") as String?
        when (strategy) {
            "JsonNamingStrategy.SnakeCase" -> nameField = "full_name"
            TitleCase::class.qualifiedName -> {
                nameField = "FullName"
                defaulted = "Defaulted"
            }
            null -> nameField = "fullName"
            else -> throw IllegalArgumentException("unknown strategy: $strategy")
        }
    }

    @Test
    fun testGetFlow() {
        When { get("/flow") } Then
            {
                statusCode(200)
                body(`is`("""[{"$nameField":"Jim Halpert","$defaulted":"hi there!"}]"""))
            }
    }

    @Test
    fun testGet() {
        When { get("/") } Then
            {
                statusCode(200)
                body(`is`("""{"$nameField":"Jim Halpert","$defaulted":"hi there!"}"""))
            }
    }

    @Test
    fun testRestResponse() {
        When { get("/restResponse") } Then
            {
                statusCode(200)
                body(`is`("""{"$nameField":"Jim Halpert","$defaulted":"hi there!"}"""))
            }
    }

    @Test
    fun testRestResponseList() {
        When { get("/restResponseList") } Then
            {
                statusCode(200)
                body(`is`("""[{"$nameField":"Jim Halpert","$defaulted":"hi there!"}]"""))
            }
    }

    @Test
    fun testGetUnknownType() {
        When { get("/unknownType") } Then
            {
                statusCode(200)
                body(`is`("""{"$nameField":"Foo Bar","$defaulted":"hey"}"""))
            }
    }

    @Test
    fun testSuspendGet() {
        When { get("/suspend") } Then
            {
                statusCode(200)
                body(`is`("""{"$nameField":"Jim Halpert","$defaulted":"hi there!"}"""))
            }
    }

    @Test
    fun testSuspendGetList() {
        When { get("/suspendList") } Then
            {
                statusCode(200)
                body(`is`("""[{"$nameField":"Jim Halpert","$defaulted":"hi there!"}]"""))
            }
    }

    @Test
    fun testPostPerson() {
        Given {
            body("""{ "$nameField": "Pam Beasley" }""")
            contentType(JSON)
        } When
            {
                post("/")
            } Then
            {
                statusCode(200)
                body(`is`("""{"$nameField":"Pam Halpert","$defaulted":"hi there!"}"""))
            }
    }

    @Test
    fun testPostPeople() {
        Given {
            body("""[{ "$nameField": "Pam Beasley" }, { "$nameField": "Foo Bar" }]""")
            contentType(JSON)
        } When
            {
                post("/many")
            } Then
            {
                statusCode(200)
                body(`is`("""{"$nameField":"Pam Halpert","$defaulted":"hi there!"}"""))
            }
    }

    @Test
    fun testCreateAndFetch() {
        Given { log().ifValidationFails() } When
            {
                accept(MediaType.TEXT_PLAIN)
                get("/create")
            } Then
            {
                log().ifValidationFails()
                statusCode(200)
                body(CoreMatchers.equalTo("hello, world"))
            }
    }

    @Test
    fun testEmptyList() {
        When { get("/emptyList") } Then { statusCode(200) }
    }

    @Test
    fun testEmptyMap() {
        When { get("/emptyList") } Then { statusCode(200) }
    }

    @Test
    fun testEmptySet() {
        When { get("/emptySet") } Then { statusCode(200) }
    }

    @Test
    fun testFoo() {
        When { get("/foo") } Then
            {
                statusCode(200)
                body(CoreMatchers.containsString("a"), CoreMatchers.containsString("b"))
            }
    }

    @Test
    fun testBar() {
        When { get("/bar") } Then
            {
                statusCode(200)
                body(CoreMatchers.containsString("a"), CoreMatchers.containsString("b"))
            }
    }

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
                get("/kotlin-nullability/java-root")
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
                get("/kotlin-nullability/java-root")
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
                get("/kotlin-nullability/generic-root")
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
                get("/kotlin-nullability/generic-root")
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
                get("/kotlin-nullability/unindexed-root")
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
                get("/kotlin-nullability/unindexed-root")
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
