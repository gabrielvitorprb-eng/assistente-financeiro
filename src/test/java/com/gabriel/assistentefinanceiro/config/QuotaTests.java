package com.gabriel.assistentefinanceiro.config;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

class QuotaTests {
    @Test void onlyTrustConfiguredPeers(){
        var quota=new Quota(null);
        var request=new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.1");
        request.addHeader("X-Forwarded-For","198.51.100.20, 203.0.113.8, 192.0.2.2");
        ReflectionTestUtils.setField(quota,"peers","");
        assertEquals("192.0.2.1",quota.client(request));
        ReflectionTestUtils.setField(quota,"peers","192.0.2.1,192.0.2.2");
        assertEquals("203.0.113.8",quota.client(request));
        request.addHeader("X-Forwarded-For","198.51.100.20");
        assertEquals("192.0.2.1",quota.client(request));
    }
}
