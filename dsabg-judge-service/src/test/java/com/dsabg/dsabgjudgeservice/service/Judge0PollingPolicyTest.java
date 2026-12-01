package com.dsabg.dsabgjudgeservice.service;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;

class Judge0PollingPolicyTest {

    @Test
    void backsOffToConfiguredMaximumInterval() {
        Judge0Service service = new Judge0Service(new RestTemplate());
        ReflectionTestUtils.setField(service, "pollingMaxIntervalMs", 1000L);
        ReflectionTestUtils.setField(service, "pollingBackoffMultiplier", 1.5);

        assertEquals(750, service.nextPollingDelay(500));
        assertEquals(1000, service.nextPollingDelay(750));
        assertEquals(1000, service.nextPollingDelay(1000));
    }

    @Test
    void multiplierOfOneKeepsPollingAtTheCurrentInterval() {
        Judge0Service service = new Judge0Service(new RestTemplate());
        ReflectionTestUtils.setField(service, "pollingMaxIntervalMs", 1000L);
        ReflectionTestUtils.setField(service, "pollingBackoffMultiplier", 1.0);

        assertEquals(500, service.nextPollingDelay(500));
    }
}
