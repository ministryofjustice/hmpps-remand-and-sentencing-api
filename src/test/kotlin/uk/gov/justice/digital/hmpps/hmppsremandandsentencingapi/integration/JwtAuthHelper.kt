package uk.gov.justice.digital.hmpps.hmppsremandandsentencingapi.integration

import com.nimbusds.jose.JWSAlgorithm
import com.nimbusds.jose.JWSHeader
import com.nimbusds.jose.crypto.RSASSASigner
import com.nimbusds.jwt.JWTClaimsSet
import com.nimbusds.jwt.SignedJWT
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.stereotype.Component
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.time.Duration
import java.util.Date
import java.util.UUID

@Component
class JwtAuthHelper {
  private val keyPair: KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

  @Bean
  @Primary
  fun jwtDecoder(): JwtDecoder = NimbusJwtDecoder.withPublicKey(keyPair.public as RSAPublicKey).build()

  fun createJwtAccessToken(
    clientId: String = "test-client-id",
    username: String? = null,
    scope: List<String>? = null,
    roles: List<String>? = null,
    expiryTime: Duration = Duration.ofHours(2),
    jwtId: String = UUID.randomUUID().toString(),
  ): String {
    val claims = JWTClaimsSet.Builder()
      .jwtID(jwtId)
      .subject(username ?: clientId)
      .expirationTime(Date(System.currentTimeMillis() + expiryTime.toMillis()))
      .claim("client_id", clientId)
      .claim("auth_source", "none")
      .claim("grant_type", "client_credentials")
    username?.let { claims.claim("user_name", it) }
    scope?.let { claims.claim("scope", it) }
    roles?.let { claims.claim("authorities", it.map { role -> "ROLE_${role.substringAfter("ROLE_")}" }) }
    return SignedJWT(JWSHeader(JWSAlgorithm.RS256), claims.build())
      .apply { sign(RSASSASigner(keyPair.private)) }
      .serialize()
  }
}
