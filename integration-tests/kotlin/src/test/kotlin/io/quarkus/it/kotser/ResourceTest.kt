package io.quarkus.it.kotser

import io.quarkus.test.junit.QuarkusTest
import io.restassured.RestAssured.given
import io.restassured.http.ContentType.JSON
import io.restassured.module.kotlin.extensions.Given
import io.restassured.module.kotlin.extensions.Then
import io.restassured.module.kotlin.extensions.When
import jakarta.ws.rs.core.MediaType
import java.util.Properties
import java.util.function.Consumer
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.CoreMatchers
import org.hamcrest.CoreMatchers.`is`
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
    fun testMissingRequiredKotlinParameterIsAValidationError() {
        val invocationsBefore = requiredInvocations()

        assertNotNullViolation("/kotlin-nullability/required", "required")

        assertThat(requiredInvocations()).isEqualTo(invocationsBefore)
    }

    @Test
    fun testPresentRequiredKotlinParameter() {
        Given {
            accept(JSON)
            queryParam("name", "Quarkus")
        } When
            {
                get("/kotlin-nullability/required")
            } Then
            {
                statusCode(200)
                contentType(JSON)
                body("value", `is`("Quarkus"))
            }
    }

    @Test
    fun testNullableKotlinParameter() {
        Given { accept(JSON) } When
            {
                get("/kotlin-nullability/nullable")
            } Then
            {
                statusCode(200)
                contentType(JSON)
                body("value", `is`("missing"))
            }
    }

    @Test
    fun testDefaultValueSatisfiesNonNullKotlinParameter() {
        Given { accept(JSON) } When
            {
                get("/kotlin-nullability/defaulted")
            } Then
            {
                statusCode(200)
                contentType(JSON)
                body("value", `is`("default"))
            }
    }

    @Test
    fun testExplicitNotNullIsNotDuplicated() {
        assertNotNullViolation("/kotlin-nullability/explicit", "explicit")
    }

    @Test
    fun testSuspendParameterDoesNotSelectContinuation() {
        assertNotNullViolation("/kotlin-nullability/suspend", "suspended")
    }

    @Test
    fun testKotlinInterfaceEndpointParameter() {
        assertNotNullViolation("/kotlin-nullability/interface", "inherited")
    }

    @Test
    fun testKotlinOverrideRootedInJavaIsSkipped() {
        Given {
            accept(JSON)
            queryParam("name", "Quarkus")
        } When
            {
                get("/kotlin-nullability/java-root")
            } Then
            {
                statusCode(200)
                contentType(JSON)
                body("value", `is`("Quarkus"))
            }
    }

    @Test
    fun testKotlinOverrideRootedInGenericDeclarationIsSkipped() {
        Given {
            accept(JSON)
            queryParam("name", "Quarkus")
        } When
            {
                get("/kotlin-nullability/generic-root")
            } Then
            {
                statusCode(200)
                contentType(JSON)
                body("value", `is`("Quarkus"))
            }
    }

    @Test
    fun testKotlinOverrideRootedInUnindexedDeclarationIsSkipped() {
        Given {
            accept(JSON)
            queryParam("name", "Quarkus")
        } When
            {
                get("/kotlin-nullability/unindexed-root")
            } Then
            {
                statusCode(200)
                contentType(JSON)
                body("value", `is`("Quarkus"))
            }
    }

    @Test
    fun testJavaJetBrainsNotNullIsNotAConstraint() {
        Given { accept(JSON) } When
            {
                get("/kotlin-nullability/java-jetbrains")
            } Then
            {
                statusCode(200)
                contentType(JSON)
                body("value", `is`("missing"))
            }
    }

    @Test
    fun testNonRestKotlinServiceMethodIsNotConstrained() {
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

    private fun assertNotNullViolation(path: String, method: String) {
        val response = given().accept(JSON).get(path)

        response.then().statusCode(400).contentType(JSON).header("validation-exception", "true")
        val violations = response.jsonPath().getList("violations", Map::class.java)
        assertThat(violations)
            .singleElement()
            .satisfies(
                Consumer<Map<*, *>> { violation ->
                    assertThat(violation["field"] as String).endsWith("$method.name")
                    assertThat(violation["message"]).isEqualTo("must not be null")
                }
            )
    }

    private fun requiredInvocations(): Int =
        given()
            .accept(JSON)
            .get("/kotlin-nullability/required-invocations")
            .jsonPath()
            .getInt("count")
}
