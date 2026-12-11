package uk.gov.hmcts.deedpoll.common

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import io.gatling.http.protocol.HttpProtocolBuilder

/**
 * Pages only. Static assets are not fetched (no `inferHtmlResources`): they carry long cache lifetimes, a real
 * browser mostly reads them from its cache, and they are not what api or the app's pods are sized for.
 */
object Protocol {
  val http: HttpProtocolBuilder = io.gatling.http.Predef.http
    .baseUrl(Environment.baseUrl)
    .acceptHeader("text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
    .acceptLanguageHeader("en-GB,en;q=0.9")
    .userAgentHeader("deed-poll-performance (Gatling)")
    // deed-poll-admin refuses a signed-in write that carries no fetch metadata (src/auth/same-origin.ts). A browser
    // always sends it, so every request here does too.
    .header("Sec-Fetch-Site", "same-origin")
}
