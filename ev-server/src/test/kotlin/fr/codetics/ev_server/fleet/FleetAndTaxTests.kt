// EV Supervision Lite — built by Kevin Vavelin, Codetics
// https://codetics.fr
// Copyright (c) 2026 Kevin Vavelin, Codetics
// SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

package fr.codetics.ev_server.fleet

import fr.codetics.ev_server.core.Database
import fr.codetics.ev_server.models.entities.ChargingTokenEntity
import fr.codetics.ev_server.models.entities.ChargingTokenKey
import fr.codetics.ev_server.models.entities.StationEntity
import fr.codetics.ev_server.models.entities.StationKey
import fr.codetics.ev_server.models.entities.TenantEntity
import fr.codetics.ev_server.models.entities.TransactionEntity
import fr.codetics.ev_server.models.entities.UserEntity
import fr.codetics.ev_server.models.people.UserRole
import fr.codetics.ev_server.ocpp.AuthorizationStatus
import fr.codetics.ev_server.repositories.ChargingTokenRepository
import fr.codetics.ev_server.repositories.StationRepository
import fr.codetics.ev_server.repositories.TenantRepository
import fr.codetics.ev_server.repositories.TransactionRepository
import fr.codetics.ev_server.repositories.UserRepository
import fr.codetics.ev_server.security.AccountService
import fr.codetics.ev_server.services.fiscal.FrenchTaxRules
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.hasItem
import org.hamcrest.Matchers.not
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext

@ActiveProfiles("local")
@SpringBootTest(properties = ["app.bootstrap.email=", "app.mail-enabled=false"])
class FleetAndTaxTests
@Autowired
constructor(
    private val context: WebApplicationContext,
    private val db: Database,
    private val tenants: TenantRepository,
    private val users: UserRepository,
    private val stations: StationRepository,
    private val tokens: ChargingTokenRepository,
    private val transactions: TransactionRepository,
    private val passwords: PasswordEncoder,
    private val accounts: AccountService,
) {
    private lateinit var mvc: MockMvc
    private lateinit var tenant: TenantEntity
    private lateinit var admin: UserEntity
    private lateinit var manager: UserEntity
    private lateinit var employee: UserEntity
    private lateinit var outsider: UserEntity
    private val paris = ZoneId.of("Europe/Paris")

    @BeforeEach
    fun prepare() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        tenant = tenants.save(TenantEntity(slug = "fleet-${UUID.randomUUID()}", name = "Fleet customer"))
        admin = account(UserRole.ADMIN, "Alice Admin")
        manager = account(UserRole.MANAGER, "Marc Manager")
        employee = account(UserRole.DRIVER, "Emma Employee", manager.id, "C-42", "E001")
        outsider = account(UserRole.DRIVER, "Oscar Outsider", null, "C-99", "E002")
        stations.save(StationEntity(StationKey(tenant.id, "WORK-1"), "Borne bureau", "unused-test-hash", connected = true))
        stations.save(StationEntity(StationKey(tenant.id, "HOME-1"), "Borne domicile", "unused-test-hash", connected = true))
        stations.save(
            StationEntity(StationKey(tenant.id, "PUB-1"), "Borne publique", "unused-test-hash", connected = true, publicStation = true)
        )
    }

    private fun account(role: UserRole, name: String, managerId: UUID? = null, costCenter: String? = null, number: String? = null) =
        users.save(
            UserEntity(
                tenantId = tenant.id,
                email = "${name.lowercase().replace(' ', '.')}-${UUID.randomUUID()}@example.test",
                displayName = name,
                passwordHash = passwords.encode("a-long-password-for-testing"),
                role = role,
                emailVerified = true,
                managerId = managerId,
                costCenter = costCenter,
                employeeNumber = number,
            )
        )

    private fun MockHttpServletRequestBuilder.as_(user: UserEntity) =
        header(HttpHeaders.AUTHORIZATION, "Bearer ${accounts.issue(requireNotNull(accounts.findUser(user.id)))}")

    private fun json(builder: MockHttpServletRequestBuilder, user: UserEntity, body: Any) =
        builder.with(csrf()).as_(user).contentType(MediaType.APPLICATION_JSON).content(db.encode(body))

    private fun record(kind: String, name: String, data: Map<String, Any?>): UUID {
        val result =
            mvc.perform(json(post("/api/v1/records/$kind"), admin, mapOf("name" to name, "data" to data)))
                .andExpect(status().isOk)
                .andReturn()
        return UUID.fromString(db.decode(result.response.contentAsString).path("id").asText())
    }

    private fun session(
        station: String,
        user: UserEntity?,
        day: LocalDate,
        kwh: Int,
        price: String? = null,
        siteId: UUID? = null,
        token: String = "B-1",
        stopped: Boolean = true,
    ) =
        transactions.save(
            TransactionEntity(
                tenantId = tenant.id,
                stationId = station,
                connectorId = 1,
                tokenUid = token,
                userId = user?.id,
                startedAt = day.atTime(9, 0).atZone(paris).toInstant(),
                stoppedAt = if (stopped) day.atTime(11, 0).atZone(paris).toInstant() else null,
                meterStartWh = BigDecimal.ZERO,
                meterStopWh = if (stopped) BigDecimal(kwh * 1000) else null,
                lastEnergyWh = BigDecimal(kwh * 1000),
                authorizationStatus = AuthorizationStatus.Accepted,
                price = price?.let(::BigDecimal),
                currency = price?.let { "EUR" },
                siteId = siteId,
            )
        )

    @Test
    fun `a manager is created with a reporting line, and reporting lines never loop`() {
        mvc.perform(
                json(
                    post("/api/v1/users"),
                    admin,
                    mapOf(
                        "email" to "new.manager@example.test",
                        "name" to "New manager",
                        "role" to "MANAGER",
                        "managerId" to admin.id.toString(),
                        "costCenter" to "C-1",
                        "employeeNumber" to "M-7",
                    ),
                )
            )
            .andExpect(status().isOk)
        val created = requireNotNull(users.findByTenantIdAndEmail(tenant.id, "new.manager@example.test"))
        assertEquals(UserRole.MANAGER, created.role)
        assertEquals(admin.id, created.managerId)
        mvc.perform(get("/api/v1/users/${created.id}").as_(admin))
            .andExpect(jsonPath("$.manager_name").value("Alice Admin"))
            .andExpect(jsonPath("$.employee_number").value("M-7"))

        // A driver cannot be a manager, and Marc cannot report to someone who reports to him.
        mvc.perform(
                json(
                    put("/api/v1/users/${outsider.id}"),
                    admin,
                    mapOf("email" to outsider.email, "name" to outsider.displayName, "role" to "DRIVER", "managerId" to employee.id.toString()),
                )
            )
            .andExpect(status().isBadRequest)
        val second = account(UserRole.MANAGER, "Second manager", manager.id)
        mvc.perform(
                json(
                    put("/api/v1/users/${manager.id}"),
                    admin,
                    mapOf("email" to manager.email, "name" to manager.displayName, "role" to "MANAGER", "managerId" to second.id.toString()),
                )
            )
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `a manager sees the charging of their team only, the administrator sees everyone, a driver nothing`() {
        val day = LocalDate.now(paris).withDayOfMonth(1)
        session("WORK-1", employee, day, 12, "3.60")
        session("WORK-1", outsider, day, 30, "9.00")
        session("WORK-1", manager, day, 5, "1.50")

        mvc.perform(get("/api/v1/fleet").as_(manager))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.scope").value("team"))
            .andExpect(jsonPath("$.totals.sessions").value(2))
            .andExpect(jsonPath("$.totals.energy_kwh").value(17.0))
            .andExpect(jsonPath("$.employees[*].name").value(not(hasItem("Oscar Outsider"))))
            .andExpect(jsonPath("$.employees[*].name").value(hasItem("Emma Employee")))
        mvc.perform(get("/api/v1/fleet").as_(admin))
            .andExpect(jsonPath("$.scope").value("workspace"))
            .andExpect(jsonPath("$.totals.sessions").value(3))
            .andExpect(jsonPath("$.totals.cost").value(14.1))
        mvc.perform(get("/api/v1/fleet/sessions").param("userId", outsider.id.toString()).as_(manager))
            .andExpect(jsonPath("$.total").value(0))
        mvc.perform(get("/api/v1/fleet/export").as_(manager))
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("Emma Employee")))
            .andExpect(content().string(not(containsString("Oscar Outsider"))))
        mvc.perform(get("/api/v1/fleet").as_(employee)).andExpect(status().isForbidden)
        mvc.perform(get("/api/v1/fleet/employees").as_(manager))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items[*].display_name").value(hasItem("Emma Employee")))
            .andExpect(jsonPath("$.items[*].display_name").value(not(hasItem("Oscar Outsider"))))
        mvc.perform(get("/api/v1/fleet/employees").param("search", "oscar").as_(admin))
            .andExpect(jsonPath("$.total").value(1))

        // In the driver views a manager stays limited to their own sessions.
        mvc.perform(get("/api/v1/transactions").as_(manager)).andExpect(jsonPath("$.total").value(1))
        mvc.perform(get("/api/v1/fiscal/fr").as_(manager)).andExpect(status().isForbidden)
    }

    @Test
    fun `HR reassigns a badge in one step, with its history, but never during a session`() {
        tokens.save(ChargingTokenEntity(ChargingTokenKey(tenant.id, "B-1"), userId = employee.id, defaultToken = true))
        mvc.perform(
                json(post("/api/v1/tokens/B-1/reassign"), admin, mapOf("userId" to outsider.id.toString(), "reason" to "Départ de l’entreprise"))
            )
            .andExpect(status().isOk)
        val token = tokens.findById(ChargingTokenKey(tenant.id, "B-1")).orElseThrow()
        assertEquals(outsider.id, token.userId)
        assertFalse(token.defaultToken)
        mvc.perform(get("/api/v1/tokens/B-1/history").as_(admin))
            .andExpect(jsonPath("$[0].from_user_name").value("Emma Employee"))
            .andExpect(jsonPath("$[0].to_user_name").value("Oscar Outsider"))
            .andExpect(jsonPath("$[0].actor_name").value("Alice Admin"))
            .andExpect(jsonPath("$[0].reason").value("Départ de l’entreprise"))

        // Same holder, an open session on the badge, a manager outside their team: refused.
        mvc.perform(json(post("/api/v1/tokens/B-1/reassign"), admin, mapOf("userId" to outsider.id.toString())))
            .andExpect(status().isBadRequest)
        mvc.perform(json(post("/api/v1/tokens/B-1/reassign"), manager, mapOf("userId" to employee.id.toString())))
            .andExpect(status().isForbidden)
        val running = session("WORK-1", outsider, LocalDate.now(paris), 1, stopped = false)
        mvc.perform(json(post("/api/v1/tokens/B-1/reassign"), admin, mapOf("userId" to employee.id.toString())))
            .andExpect(status().isConflict)
        transactions.delete(running)

        // Within the team, the manager can move it, and disable it until the new holder has it.
        tokens.save(ChargingTokenEntity(ChargingTokenKey(tenant.id, "B-2"), userId = employee.id))
        mvc.perform(json(post("/api/v1/tokens/B-2/reassign"), manager, mapOf("userId" to manager.id.toString(), "disable" to true)))
            .andExpect(status().isOk)
        val moved = tokens.findById(ChargingTokenKey(tenant.id, "B-2")).orElseThrow()
        assertEquals(manager.id, moved.userId)
        assertFalse(moved.enabled)
        mvc.perform(json(post("/api/v1/tokens/B-2/reassign"), employee, mapOf("userId" to employee.id.toString())))
            .andExpect(status().isForbidden)
    }

    @Test
    fun `a driver cannot edit or delete the company car assigned to them`() {
        val car =
            record(
                "cars",
                "Megane E-Tech",
                mapOf("userId" to employee.id.toString(), "ownership" to "COMPANY", "usage" to "FUNCTION", "energy" to "BEV"),
            )
        mvc.perform(json(put("/api/v1/account/cars/$car"), employee, mapOf("name" to "Mine", "data" to emptyMap<String, Any>())))
            .andExpect(status().isBadRequest)
        mvc.perform(delete("/api/v1/account/cars/$car").with(csrf()).as_(employee)).andExpect(status().isBadRequest)
        // A personal car cannot carry a company usage.
        mvc.perform(
                json(post("/api/v1/records/cars"), admin, mapOf("name" to "Perso", "data" to mapOf("ownership" to "PERSONAL", "usage" to "FUNCTION")))
            )
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `the French tax report values workplace and home charging, VAT and public electricity`() {
        val year = 2026
        val company = record("companies", "Client B2B", mapOf("country" to "FR"))
        val home =
            record(
                "sites",
                "Domicile Emma",
                mapOf("companyId" to company.toString(), "employeeHomeUserId" to employee.id.toString(), "homeElectricityPriceKwh" to 0.25),
            )
        val outsiderHome =
            record(
                "sites",
                "Domicile Oscar",
                mapOf("companyId" to company.toString(), "employeeHomeUserId" to outsider.id.toString(), "homeElectricityPriceKwh" to 0.20),
            )
        val public = record("sites", "Parking public", mapOf("companyId" to company.toString(), "public" to true))
        record(
            "cars",
            "Megane E-Tech",
            mapOf(
                "userId" to employee.id.toString(),
                "ownership" to "COMPANY",
                "usage" to "FUNCTION",
                "energy" to "BEV",
                "availableSince" to "2025-03-01",
                "ecoScoreEligible" to true,
            ),
        )
        val day = LocalDate.of(year, 1, 15)
        session("WORK-1", employee, day, 20, null)
        session("HOME-1", employee, day, 40, null, home)
        session("HOME-1", outsider, day, 10, null, outsiderHome)
        session("PUB-1", null, day, 50, "24.00", public)

        val report =
            db.decode(
                mvc.perform(get("/api/v1/fiscal/fr").param("year", year.toString()).param("referencePriceKwh", "0.20").as_(admin))
                    .andExpect(status().isOk)
                    .andReturn()
                    .response
                    .contentAsString
            )
        val emma = report.path("employees").first { it.path("name").asText() == "Emma Employee" }
        assertEquals(0, BigDecimal(emma.path("workplace_value").asText()).compareTo(BigDecimal("4.00")))
        assertEquals(0, BigDecimal(emma.path("workplace_benefit").asText()).compareTo(BigDecimal.ZERO))
        assertEquals(0, BigDecimal(emma.path("home_reimbursement").asText()).compareTo(BigDecimal("10.00")))
        assertEquals(0, BigDecimal(emma.path("home_exempt").asText()).compareTo(BigDecimal("10.00")))
        assertEquals("E001", emma.path("employee_number").asText())
        val oscar = report.path("employees").first { it.path("name").asText() == "Oscar Outsider" }
        assertEquals(0, BigDecimal(oscar.path("home_subject_to_contributions").asText()).compareTo(BigDecimal("2.00")))

        val car = report.path("vehicles").first()
        assertEquals(0, BigDecimal(car.path("abatement_rate").asText()).compareTo(BigDecimal("0.70")))
        assertFalse(car.path("electricity_in_benefit").asBoolean())

        val january = report.path("vat").first { it.path("month").asText() == "$year-01" }
        assertEquals(0, BigDecimal(january.path("amount_excluding_vat").asText()).compareTo(BigDecimal("20.00")))
        assertEquals(0, BigDecimal(january.path("vat_amount").asText()).compareTo(BigDecimal("4.00")))

        val electricity = report.path("renewable_energy")
        assertEquals(1, electricity.size())
        assertEquals("PUB-1", electricity.first().path("station_id").asText())
        assertEquals("$year-T1", electricity.first().path("quarter").asText())

        mvc.perform(get("/api/v1/fiscal/fr/export/payroll").param("year", year.toString()).as_(admin))
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("E001")))
        mvc.perform(get("/api/v1/fiscal/fr/export/renewable-energy").param("year", year.toString()).as_(admin))
            .andExpect(content().string(containsString("PUB-1")))
        mvc.perform(get("/api/v1/fiscal/fr/export/other").as_(admin)).andExpect(status().isNotFound)
    }

    @Test
    fun `tax rules of a year not yet published reuse the latest values and say so`() {
        val known = FrenchTaxRules.of(2026)
        assertTrue(known.confirmed)
        assertEquals(LocalDate.of(2027, 12, 31), known.workplaceChargingExemptUntil)
        val later = FrenchTaxRules.of(2031)
        assertFalse(later.confirmed)
        assertEquals(2031, later.year)
        assertEquals(known.electricCarAbatementCeiling, later.electricCarAbatementCeiling)
        assertNull(FrenchTaxRules.of(2026).sources.firstOrNull { !it.url.startsWith("https://") })
    }
}
