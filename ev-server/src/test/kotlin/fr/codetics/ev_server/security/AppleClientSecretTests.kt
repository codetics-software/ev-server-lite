// EV Supervision Lite — built by Kevin Vavelin, Codetics
// https://codetics.fr
// Copyright (c) 2026 Kevin Vavelin, Codetics
// SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

package fr.codetics.ev_server.security

import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.mock.env.MockEnvironment
import tools.jackson.databind.json.JsonMapper

class AppleClientSecretTests {
    private val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val pem =
        "-----BEGIN PRIVATE KEY-----\n" + Base64.getEncoder().encodeToString(pair.private.encoded) + "\n-----END PRIVATE KEY-----\n"
    private val mapper = JsonMapper.builder().build()
    private val now = Instant.parse("2026-12-02T09:00:00Z")

    @Test
    fun `the client secret is an ES256 JWT that Apple accepts, valid less than six months`() {
        val secret = AppleClientSecret("TEAM123456", "KEY1234567", "fr.codetics.ev.web", pem, Clock.fixed(now, ZoneOffset.UTC)).current()
        val (header, claims, signature) = secret.split(".")
        val decoder = Base64.getUrlDecoder()
        val head = mapper.readTree(decoder.decode(header))
        assertEquals("ES256", head.path("alg").asText())
        assertEquals("KEY1234567", head.path("kid").asText())
        val body = mapper.readTree(decoder.decode(claims))
        assertEquals("TEAM123456", body.path("iss").asText())
        assertEquals("fr.codetics.ev.web", body.path("sub").asText())
        assertEquals("https://appleid.apple.com", body.path("aud").asText())
        assertEquals(now.epochSecond, body.path("iat").asLong())
        assertTrue(body.path("exp").asLong() - now.epochSecond < 15_777_000)
        val verifier = Signature.getInstance("SHA256withECDSAinP1363Format")
        verifier.initVerify(pair.public)
        verifier.update("$header.$claims".toByteArray())
        assertTrue(verifier.verify(decoder.decode(signature)))
    }

    @Test
    fun `the secret is renewed every month`() {
        val clock = MovingClock(now)
        val signer = AppleClientSecret("TEAM123456", "KEY1234567", "fr.codetics.ev.web", pem, clock)
        val first = signer.current()
        clock.instant = now.plusSeconds(3600)
        assertEquals(first, signer.current())
        clock.instant = now.plusSeconds(31L * 24 * 3600)
        assertNotEquals(first, signer.current())
    }

    @Test
    fun `wrong team or key identifiers are refused at start-up`() {
        assertThrows(IllegalArgumentException::class.java) { AppleClientSecret("team", "KEY1234567", "client", pem) }
    }

    @Test
    fun `with a private key the Apple provider signs its own secret instead of a fixed one`() {
        val environment =
            MockEnvironment()
                .withProperty("app.public-url", "https://ev.example.test")
                .withProperty("APPLE_CLIENT_ID", "fr.codetics.ev.web")
                .withProperty("APPLE_TEAM_ID", "TEAM123456")
                .withProperty("APPLE_KEY_ID", "KEY1234567")
                .withProperty("APPLE_PRIVATE_KEY", pem)
        val apple = requireNotNull(OAuthProviders().providers(environment).findByRegistrationId("apple"))
        assertEquals(3, apple.clientSecret.split(".").size)
        assertEquals("https://ev.example.test/login/oauth2/code/apple", apple.redirectUri)

        val fixed =
            MockEnvironment()
                .withProperty("app.public-url", "https://ev.example.test")
                .withProperty("APPLE_CLIENT_ID", "fr.codetics.ev.web")
                .withProperty("APPLE_CLIENT_SECRET", "static-secret")
        assertEquals("static-secret", OAuthProviders().providers(fixed).findByRegistrationId("apple")?.clientSecret)
    }
}

private class MovingClock(var instant: Instant) : Clock() {
    override fun getZone() = ZoneOffset.UTC

    override fun withZone(zone: java.time.ZoneId?) = this

    override fun instant() = instant
}
