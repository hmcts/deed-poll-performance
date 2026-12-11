package uk.gov.hmcts.deedpoll.common

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import io.gatling.http.Predef._

import java.net.URI

/**
 * Signs a virtual user in the way a browser does: `/login` → IDAM's sign-in page → post the credentials → the app's
 * OAuth callback → the persona's landing page. Nothing is short-circuited, so the IDAM round trip is part of the load.
 *
 * The sign-in form is read off IDAM's page rather than assumed: its hidden fields (IDAM's own CSRF token, the OAuth
 * `state`) are posted back as rendered, and only the username and password are filled in. The simulator and CFT IDAM
 * both answer that way; `IDAM_LOGIN_FORM` names the form if a deployed IDAM page holds more than one.
 */
object Login {
  private val LoginForm = sys.env.getOrElse("IDAM_LOGIN_FORM", "form")

  /** `landing` is where `/` sends this persona: `/deed-polls` for staff, `/judicial/referrals/mine` for a Master. */
  def signIn(landing: String): ChainBuilder =
    group("Sign in") {
      exec(
        http("IDAM sign-in page")
          .get("/login")
          .check(currentLocation.saveAs("idamPage"))
          .check(css(LoginForm, "action").saveAs("idamAction"))
          .check(form(LoginForm).saveAs("idamForm"))
      )
        .exec(session => session.set("idamPost", resolve(session("idamPage").as[String], session("idamAction").as[String])))
        .pause(Environment.thinkMin, Environment.thinkMax)
        .exec(
          http("Submit credentials")
            .post("#{idamPost}")
            .form("#{idamForm}")
            .formParam("username", "#{email}")
            .formParam("password", "#{password}")
            // Ends on the persona's landing page only if the callback signed the session in and `/me` gave access.
            .check(currentLocation.transform(_.startsWith(Environment.baseUrl + landing)).is(true))
        )
    }

  /** A POST, as the header's Sign out is; ends this virtual user's Redis session rather than leaving it to expire. */
  val signOut: ChainBuilder =
    exec(http("Sign out").post("/logout").check(status.in(200, 302, 303)))

  private def resolve(page: String, action: String): String =
    URI.create(page).resolve(action.replace("&amp;", "&")).toString
}
