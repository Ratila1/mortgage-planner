package dev.nosurprise.autotests.tests

import dev.nosurprise.autotests.db.Db
import dev.nosurprise.autotests.support.Steps
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test


@DisplayName("Тест 2 флоу скоринга полный ")
class ScoringFlowTest {

    @Test
    @DisplayName("Монолит → RabbitMQ → credit-policy → монолит: класс B3, 262 балла, RECOMMEND")
    fun `application gets scoring from credit policy`(){
        val client = Db.createClient()
        val applicationId = Steps.submitApplication(client)
        val row = Steps.awaitForScoring(applicationId)

        assertThat(row.scoringStatus).isEqualTo("COMPLETED")
        assertThat(row.ratingClass).isEqualTo("B3")
        assertThat(row.points).isEqualTo(262)
        assertThat(row.decision).isEqualTo("RECOMMENDED")
        assertThat(row.pd).isEqualByComparingTo("0.036558")
        assertThat(row.status).isEqualTo("SUBMITTED")
    }


}