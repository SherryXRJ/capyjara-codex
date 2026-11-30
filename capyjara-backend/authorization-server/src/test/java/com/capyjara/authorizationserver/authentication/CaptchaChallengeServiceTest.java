package com.capyjara.authorizationserver.authentication;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CaptchaChallengeServiceTest {

    @Test
    void createsSingleDigitAdditionQuestion() {
        CaptchaChallengeService.ArithmeticQuestion question =
                CaptchaChallengeService.createQuestion(8, 9, true);

        assertThat(question.expression()).isEqualTo("8 + 9 = ?");
        assertThat(question.answer()).isEqualTo(17);
    }

    @Test
    void keepsSubtractionResultNonNegative() {
        CaptchaChallengeService.ArithmeticQuestion question =
                CaptchaChallengeService.createQuestion(2, 7, false);

        assertThat(question.expression()).isEqualTo("7 − 2 = ?");
        assertThat(question.answer()).isEqualTo(5);
    }
}
