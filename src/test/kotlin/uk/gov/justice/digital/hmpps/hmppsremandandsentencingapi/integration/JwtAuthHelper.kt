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
import uk.gov.justice.hmpps.test.kotlin.auth.JwtAuthorisationHelper
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPublicKey
import java.time.Duration
import java.util.Date

@Component
class JwtAuthHelper : JwtAuthorisationHelper() {
  private val signingKeyPair: KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

  @Bean
  @Primary
  override fun jwtDecoder(): JwtDecoder = NimbusJwtDecoder.withPublicKey(signingKeyPair.public as RSAPublicKey).build()

  override fun createJwtAccessToken(
    clientId: String,
    username: String?,
    scope: List<String>?,
    roles: List<String>?,
    expiryTime: Duration,
    jwtId: String,
    authSource: String,
    grantType: String,
    userUuid: String?,
  ): String {
    val claims = JWTClaimsSet.Builder()
      .jwtID(jwtId)
      .subject(username ?: clientId)
      .expirationTime(Date(System.currentTimeMillis() + expiryTime.toMillis()))
      .claim("client_id", clientId)
      .claim("auth_source", authSource)
      .claim("grant_type", grantType)
    username?.let { claims.claim("user_name", it) }
    userUuid?.let { claims.claim("user_uuid", it) }
    scope?.let { claims.claim("scope", it) }
    roles?.let { claims.claim("authorities", it.map { role -> "ROLE_${role.substringAfter("ROLE_")}" }) }
    return SignedJWT(JWSHeader(JWSAlgorithm.RS256), claims.build())
      .apply { sign(RSASSASigner(signingKeyPair.private)) }
      .serialize()
  }
}
