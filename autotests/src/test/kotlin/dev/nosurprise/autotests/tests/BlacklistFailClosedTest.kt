package dev.nosurprise.autotests.tests

import dev.nosurprise.autotests.db.Db
import dev.nosurprise.autotests.stubs.BlacklistStub
import dev.nosurprise.autotests.support.Steps
import org.assertj.core.api.Assertions.assertThat
import org.awaitility.Awaitility.await
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.DisplayName
import java.time.Duration
import kotlin.test.Test

@DisplayName("тЕст 3, fail closed")
class BlacklistFailClosedTest {

    @AfterEach
    fun resetStubs() = BlacklistStub.reset()

    @Test
    @DisplayName("Class F -> auto reject")
    fun `blacklisted applicant is auto rejected`(){

        val client = Db.createClient()
        BlacklistStub.blacklisted(client.phone)
        val applicationId = Steps.submitApplication(client)
        val row = Steps.awaitForScoring(applicationId)

        assertThat(row.decision).isEqualTo("AUTO_REJECT")
        assertThat(row.ratingClass).isEqualTo("F")
        assertThat(row.status).isEqualTo("REJECTED")
        assertThat(row.points).isNull()
    }

    @Test
    @DisplayName("Service BLACKLIST 500 -> 3 retries then DLQ")
    fun `scoring is not calculated while blacklist service fails`(){
        val client = Db.createClient()
        BlacklistStub.fails(client.phone)

        val applicationId = Steps.submitApplication(client)
        await().atMost(Duration.ofSeconds(20)).until { BlacklistStub.callsFor(client.phone) >= 3 }
        Thread.sleep(5_000)

        assertThat { BlacklistStub.callsFor(client.phone) == 3 }
        val row = Db.application(applicationId)

        assertThat(row.scoringStatus).isEqualTo("PENDING")
        assertThat(row.ratingClass).isNull()
        assertThat(row.status).isEqualTo("SUBMITTED")
    }


}