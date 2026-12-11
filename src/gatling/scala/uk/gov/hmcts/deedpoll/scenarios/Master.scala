package uk.gov.hmcts.deedpoll.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import io.gatling.http.Predef._
import uk.gov.hmcts.deedpoll.common.Environment

/**
 * A Master reading My referrals and one referral, modelled on e2e-tests/tests/judicial.spec.ts. Read only: a
 * direction changes the referral for the office and cannot be repeated on the same referral.
 */
object Master {
  val Landing = "/judicial/referrals/mine"

  private val ReferralLink = """href="(/judicial/referrals/[0-9a-fA-F-]{36})""""

  private def think = pause(Environment.thinkMin, Environment.thinkMax)

  val myReferrals: ChainBuilder =
    exec(
      http("My referrals")
        .get(Landing)
        .check(regex(ReferralLink).findAll.optional.saveAs("referralHrefs"))
    )

  val referral: ChainBuilder =
    doIf(_.contains("referralHrefs")) {
      exec(http("Judicial referral").get("#{referralHrefs.random()}"))
    }

  val journey: ChainBuilder =
    exec(myReferrals)
      .exec(think)
      .exec(referral)
      .exec(think)
}
